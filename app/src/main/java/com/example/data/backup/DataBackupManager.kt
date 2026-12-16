package com.example.data.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import com.example.data.local.BusinessProfileManager
import com.example.data.local.ProductDao
import com.example.data.local.ShopDao
import com.example.data.local.TransactionDao
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.model.Transaction
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupFileInfo(
    val fileExists: Boolean,
    val filePath: String,
    val publicFolderPath: String,
    val lastModifiedMs: Long,
    val formattedDate: String,
    val shopCount: Int,
    val productCount: Int,
    val transactionCount: Int,
    val imageCount: Int,
    val fileSizeFormatted: String
)

data class BackupResult(
    val success: Boolean,
    val message: String,
    val info: BackupFileInfo? = null
)

data class RestoreResult(
    val success: Boolean,
    val message: String,
    val restoredShops: Int = 0,
    val restoredProducts: Int = 0,
    val restoredTransactions: Int = 0,
    val restoredImages: Int = 0,
    val resolutionIntent: android.app.PendingIntent? = null
)

object DataBackupManager {
    private const val TAG = "DataBackupManager"
    private const val BACKUP_DIR_NAME = "silver_erp_backups"
    private const val BACKUP_FILE_NAME = "silver_erp_auto_backup.json"
    private const val APP_IMAGES_DIR_NAME = "app_images"
    private const val BACKUP_PREFS_NAME = "silver_erp_backup_prefs"
    private const val KEY_DOCUMENTS_ERP_URI = "documents_erp_backup_uri"

    private val backupMutex = Mutex()

    fun getPrimaryBackupFile(context: Context): File {
        val dir = File(context.filesDir, BACKUP_DIR_NAME).apply { if (!exists()) mkdirs() }
        return File(dir, BACKUP_FILE_NAME)
    }

    fun getSecondaryBackupFile(context: Context): File? {
        val extDir = context.getExternalFilesDir(BACKUP_DIR_NAME) ?: return null
        if (!extDir.exists()) extDir.mkdirs()
        return File(extDir, BACKUP_FILE_NAME)
    }

    fun getPublicDocumentsBackupFolder(): File {
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val erpDir = File(docsDir, "ERP")
        if (!erpDir.exists()) {
            try { erpDir.mkdirs() } catch (e: Exception) { Log.e(TAG, "Cannot create Documents/ERP dir", e) }
        }
        return erpDir
    }

    fun getPublicDocumentsBackupFile(): File {
        return File(getPublicDocumentsBackupFolder(), BACKUP_FILE_NAME)
    }

    private fun findMediaStoreDocumentsErpUri(context: Context): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val prefs = context.getSharedPreferences(BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
        val expectedRelPath = "${Environment.DIRECTORY_DOCUMENTS}/ERP"
        val savedUriStr = prefs.getString(KEY_DOCUMENTS_ERP_URI, null)
        if (!savedUriStr.isNullOrBlank()) {
            try {
                val savedUri = Uri.parse(savedUriStr)
                val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        MediaStore.MediaColumns.IS_TRASHED
                    )
                } else {
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.RELATIVE_PATH
                    )
                }
                context.contentResolver.query(
                    savedUri,
                    projection,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)) ?: ""
                        val relPath = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)) ?: ""
                        val isTrashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            cursor.getInt(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)) == 1
                        } else {
                            false
                        }
                        if (!isTrashed && name == BACKUP_FILE_NAME && relPath.startsWith(expectedRelPath, ignoreCase = true)) {
                            return savedUri
                        }
                    }
                }
                prefs.edit { remove(KEY_DOCUMENTS_ERP_URI) }
            } catch (_: Exception) {
                prefs.edit { remove(KEY_DOCUMENTS_ERP_URI) }
            }
        }

        return try {
            val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val projection = arrayOf(MediaStore.MediaColumns._ID)
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_TRASHED} = 0"
            } else {
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            }
            val selectionArgs = arrayOf(BACKUP_FILE_NAME, "$expectedRelPath%")
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                    val foundUri = ContentUris.withAppendedId(collection, id)
                    prefs.edit { putString(KEY_DOCUMENTS_ERP_URI, foundUri.toString()) }
                    foundUri
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query MediaStore for Documents/ERP backup: ${e.message}")
            null
        }
    }

    private fun writeBackupToDocumentsErp(context: Context, jsonStr: String): Boolean {
        val bytes = jsonStr.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val prefs = context.getSharedPreferences(BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
            val existingUri = findMediaStoreDocumentsErpUri(context)
            if (existingUri != null) {
                try {
                    val outStream = context.contentResolver.openOutputStream(existingUri, "wt")
                        ?: throw IllegalStateException("Null OutputStream for $existingUri")
                    outStream.use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                    return true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed updating existing MediaStore backup, recreating: ${e.message}")
                    try {
                        context.contentResolver.delete(existingUri, null, null)
                    } catch (_: Exception) {
                    }
                    prefs.edit { remove(KEY_DOCUMENTS_ERP_URI) }
                }
            }

            return try {
                val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, BACKUP_FILE_NAME)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/ERP")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val newUri = context.contentResolver.insert(collection, values) ?: return false
                try {
                    context.contentResolver.openOutputStream(newUri, "w")?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: return false
                } finally {
                    val doneValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    context.contentResolver.update(newUri, doneValues, null, null)
                }
                prefs.edit { putString(KEY_DOCUMENTS_ERP_URI, newUri.toString()) }
                true
            } catch (e: Exception) {
                Log.w(TAG, "MediaStore write to Documents/ERP failed: ${e.message}")
                false
            }
        } else {
            return try {
                val publicDir = getPublicDocumentsBackupFolder()
                if (publicDir.exists() || publicDir.mkdirs()) {
                    val publicFile = File(publicDir, BACKUP_FILE_NAME)
                    val publicTmp = File(publicDir, "$BACKUP_FILE_NAME.tmp")
                    publicTmp.writeText(jsonStr, Charsets.UTF_8)
                    if (publicTmp.exists()) {
                        if (publicFile.exists()) publicFile.delete()
                        publicTmp.renameTo(publicFile)
                    }
                    publicFile.exists()
                } else {
                    false
                }
            } catch (e: Exception) {
                Log.w(TAG, "Legacy File write to Documents/ERP failed: ${e.message}")
                false
            }
        }
    }

    private fun readBackupFromDocumentsErp(context: Context): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uri = findMediaStoreDocumentsErpUri(context)
            if (uri != null) {
                try {
                    val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    }
                    if (!content.isNullOrBlank()) return content
                } catch (e: Exception) {
                    Log.w(TAG, "Failed reading MediaStore Documents/ERP backup: ${e.message}")
                }
            }
        }

        return try {
            val publicFile = getPublicDocumentsBackupFile()
            if (publicFile.exists() && publicFile.canRead() && publicFile.length() > 0L) {
                publicFile.readText(Charsets.UTF_8)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading File Documents/ERP backup: ${e.message}")
            null
        }
    }

    private fun getActiveBackupFile(context: Context): File? {
        val primary = getPrimaryBackupFile(context)
        if (primary.exists() && primary.length() > 0) return primary

        val publicFile = getPublicDocumentsBackupFile()
        if (publicFile.exists() && publicFile.canRead() && publicFile.length() > 0) return publicFile

        val secondary = getSecondaryBackupFile(context)
        if (secondary != null && secondary.exists() && secondary.length() > 0) return secondary

        return if (primary.exists()) primary else publicFile
    }

    fun collectReferencedImageFiles(
        context: Context,
        products: List<Product>,
        transactions: List<Transaction>
    ): Map<String, File> {
        val result = linkedMapOf<String, File>()
        fun collect(rawUriStr: String) {
            if (rawUriStr.isBlank()) return
            val uris = ImageUtils.parseImageUris(rawUriStr)
            for (uriStr in uris) {
                try {
                    val file = resolveImageFile(context, uriStr)
                    if (file != null && file.exists() && file.isFile) {
                        result.putIfAbsent(file.name, file)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to resolve image file: $uriStr", e)
                }
            }
        }
        products.forEach { collect(it.imageUri) }
        transactions.forEach { collect(it.imageUri) }
        return result
    }

    fun clearAllLocalImages(context: Context) {
        val appImagesDir = File(context.filesDir, APP_IMAGES_DIR_NAME)
        if (!appImagesDir.exists()) return
        appImagesDir.listFiles()?.forEach { file ->
            try {
                if (file.isFile) file.delete()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun buildBackupJsonString(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        includeImagesBase64: Boolean = true,
        driveImages: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val shops = shopDao.getAllShops().first()
        val products = productDao.getAllProducts().first()
        val transactions = transactionDao.getAllTransactions().first()

        val imagesMap = mutableMapOf<String, String>()
        if (includeImagesBase64) {
            val referencedFiles = collectReferencedImageFiles(context, products, transactions)
            referencedFiles.forEach { (fileName, file) ->
                try {
                    val bytes = file.readBytes()
                    if (bytes.isNotEmpty()) {
                        imagesMap[fileName] = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to encode image to Base64: ${file.absolutePath}", e)
                }
            }
        }

        val rootJson = JSONObject()
        rootJson.put("version", 1)
        if (!includeImagesBase64) {
            rootJson.put("cloudBackupVersion", 2)
        }
        rootJson.put("appName", "Silver ERP")
        rootJson.put("businessName", BusinessProfileManager.getBusinessName(context))
        val now = System.currentTimeMillis()
        rootJson.put("timestamp", now)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        rootJson.put("formattedDate", dateFormat.format(Date(now)))

        // Shops Array
        val shopsArray = JSONArray()
        shops.forEach { shop ->
            val item = JSONObject().apply {
                put("id", shop.id)
                put("shopName", shop.shopName)
                put("ownerName", shop.ownerName)
                put("phone", shop.phone)
                put("address", shop.address)
                put("gstNumber", shop.gstNumber)
                put("notes", shop.notes)
                put("createdAt", shop.createdAt)
            }
            shopsArray.put(item)
        }
        rootJson.put("shops", shopsArray)

        // Products Array
        val productsArray = JSONArray()
        products.forEach { prod ->
            val item = JSONObject().apply {
                put("id", prod.id)
                put("productName", prod.productName)
                put("category", prod.category)
                put("defaultWeight", prod.defaultWeight)
                put("imageUri", prod.imageUri)
                put("createdAt", prod.createdAt)
            }
            productsArray.put(item)
        }
        rootJson.put("products", productsArray)

        // Transactions Array
        val txsArray = JSONArray()
        transactions.forEach { tx ->
            val item = JSONObject().apply {
                put("id", tx.id)
                put("date", tx.date)
                put("shopId", tx.shopId)
                put("shopName", tx.shopName)
                put("type", tx.type)
                put("weight", tx.weight)
                put("touch", tx.touch)
                put("touchAdjustment", tx.touchAdjustment)
                put("pureWeight", tx.pureWeight)
                put("remarks", tx.remarks)
                put("imageUri", tx.imageUri)
                put("createdAt", tx.createdAt)
            }
            txsArray.put(item)
        }
        rootJson.put("transactions", txsArray)

        // Images Object (Base64 for portable local/URI backups, empty {} for cloud v2)
        val imagesJson = JSONObject()
        imagesMap.forEach { (fileName, base64) ->
            imagesJson.put(fileName, base64)
        }
        rootJson.put("images", imagesJson)

        if (driveImages.isNotEmpty()) {
            val driveImagesJson = JSONObject()
            driveImages.forEach { (fileName, driveId) ->
                driveImagesJson.put(fileName, driveId)
            }
            rootJson.put("driveImages", driveImagesJson)
        }

        rootJson.toString(2)
    }

    private fun writeBackupCopies(context: Context, jsonStr: String): Boolean {
        // 1. Primary Internal Storage
        val primaryFile = getPrimaryBackupFile(context)
        val primaryTmp = File(primaryFile.parentFile, "$BACKUP_FILE_NAME.tmp")
        primaryTmp.writeText(jsonStr, Charsets.UTF_8)
        if (primaryTmp.exists()) {
            if (primaryFile.exists()) primaryFile.delete()
            primaryTmp.renameTo(primaryFile)
        }

        // 2. Public Documents/ERP Storage (MediaStore on Android 10+, File on <10)
        val documentsSaved = writeBackupToDocumentsErp(context, jsonStr)

        // 3. Secondary App External Storage (if available)
        val secondaryFile = getSecondaryBackupFile(context)
        if (secondaryFile != null) {
            try {
                val secondaryTmp = File(secondaryFile.parentFile, "$BACKUP_FILE_NAME.tmp")
                secondaryTmp.writeText(jsonStr, Charsets.UTF_8)
                if (secondaryTmp.exists()) {
                    if (secondaryFile.exists()) secondaryFile.delete()
                    secondaryTmp.renameTo(secondaryFile)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to write secondary backup: ${e.message}")
            }
        }
        return documentsSaved
    }

    suspend fun createAutoBackup(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): BackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val jsonStr = buildBackupJsonString(context, shopDao, productDao, transactionDao)
                val documentsSaved = writeBackupCopies(context, jsonStr)

                val info = getBackupFileInfo(context)
                Log.d(TAG, "Auto JSON backup updated. Documents/ERP saved=$documentsSaved")
                BackupResult(
                    success = true,
                    message = if (documentsSaved) {
                        "Exported backup to Documents/ERP/$BACKUP_FILE_NAME"
                    } else {
                        "Backup saved internally (Documents/ERP write unavailable on this device)"
                    },
                    info = info
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error creating JSON auto backup", e)
                BackupResult(
                    success = false,
                    message = "Backup failed: ${e.localizedMessage}"
                )
            }
        }
    }

    suspend fun exportToUri(
        context: Context,
        targetUri: Uri,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): BackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val jsonStr = buildBackupJsonString(context, shopDao, productDao, transactionDao)
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(jsonStr.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                val info = getBackupFileInfo(context)
                BackupResult(
                    success = true,
                    message = "Exported backup to custom location successfully",
                    info = info
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to export backup to URI", e)
                BackupResult(
                    success = false,
                    message = "Export failed: ${e.localizedMessage}"
                )
            }
        }
    }

    suspend fun importFromUri(
        context: Context,
        sourceUri: Uri,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): RestoreResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val jsonStr = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: return@withContext RestoreResult(success = false, message = "Cannot read from selected file.")

                val result = performRestoreFromContent(context, jsonStr, shopDao, productDao, transactionDao)
                if (result.success) {
                    writeBackupCopies(context, jsonStr)
                }
                result
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import backup from URI", e)
                RestoreResult(
                    success = false,
                    message = "Import failed: ${e.localizedMessage}"
                )
            }
        }
    }

    suspend fun autoRestoreIfDatabaseEmpty(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): RestoreResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                // If an active Google account already owns this device workspace (e.g., new shop starting clean),
                // do not silently overwrite it with an older local Documents/ERP file from another session.
                if (GoogleDriveBackupManager.hasAssignedLocalOwner(context)) {
                    return@withContext RestoreResult(
                        success = false,
                        message = "Workspace managed by connected Google Drive account."
                    )
                }

                val shopCount = shopDao.getShopCount().first()
                val prodCount = productDao.getAllProducts().first().size
                val txCount = transactionDao.getAllTransactions().first().size

                if (shopCount > 0 || prodCount > 0 || txCount > 0) {
                    return@withContext RestoreResult(
                        success = false,
                        message = "Database is not empty; skipping auto restore."
                    )
                }

                val jsonStr = readBackupFromDocumentsErp(context)
                    ?: getActiveBackupFile(context)?.takeIf { it.exists() && it.length() > 0L }?.readText(Charsets.UTF_8)

                if (jsonStr.isNullOrBlank()) {
                    return@withContext RestoreResult(
                        success = false,
                        message = "No valid backup file found."
                    )
                }

                Log.d(TAG, "Database is empty. Triggering auto-restore from JSON backup.")
                return@withContext performRestoreFromContent(context, jsonStr, shopDao, productDao, transactionDao)
            } catch (e: Exception) {
                Log.e(TAG, "Error during auto-restore check", e)
                RestoreResult(success = false, message = "Auto restore failed: ${e.localizedMessage}")
            }
        }
    }

    suspend fun performManualRestore(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): RestoreResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            val jsonStr = readBackupFromDocumentsErp(context)
                ?: getActiveBackupFile(context)?.takeIf { it.exists() && it.canRead() && it.length() > 0L }?.readText(Charsets.UTF_8)

            if (jsonStr.isNullOrBlank()) {
                return@withContext RestoreResult(
                    success = false,
                    message = "No accessible backup found in Documents/ERP. Use 'Choose File' to select $BACKUP_FILE_NAME."
                )
            }
            val result = performRestoreFromContent(context, jsonStr, shopDao, productDao, transactionDao)
            if (result.success) {
                writeBackupCopies(context, jsonStr)
            }
            result
        }
    }

    suspend fun performRestoreFromContent(
        context: Context,
        jsonStr: String,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        externalImageFiles: Map<String, File> = emptyMap()
    ): RestoreResult = withContext(Dispatchers.IO) {
        try {
            val rootJson = JSONObject(jsonStr)
            if (!rootJson.has("shops") && !rootJson.has("products") && !rootJson.has("transactions")) {
                return@withContext RestoreResult(
                    success = false,
                    message = "Invalid backup file format."
                )
            }

            // Parse everything in memory first so invalid JSON does not wipe existing data
            val parsedImages = mutableMapOf<String, ByteArray>()
            val imagesJson = rootJson.optJSONObject("images")
            if (imagesJson != null) {
                val keys = imagesJson.keys()
                while (keys.hasNext()) {
                    val fileName = keys.next()
                    val base64Str = imagesJson.optString(fileName)
                    if (fileName.isNotBlank() && base64Str.isNotBlank()) {
                        try {
                            parsedImages[fileName] = Base64.decode(base64Str, Base64.DEFAULT)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to decode image file: $fileName", e)
                        }
                    }
                }
            }

            val shopsArray = rootJson.optJSONArray("shops") ?: JSONArray()
            val parsedShops = ArrayList<Shop>(shopsArray.length())
            for (i in 0 until shopsArray.length()) {
                val item = shopsArray.getJSONObject(i)
                parsedShops.add(
                    Shop(
                        id = item.getLong("id"),
                        shopName = item.getString("shopName"),
                        ownerName = item.optString("ownerName", ""),
                        phone = item.optString("phone", ""),
                        address = item.optString("address", ""),
                        gstNumber = item.optString("gstNumber", ""),
                        notes = item.optString("notes", ""),
                        createdAt = item.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            val productsArray = rootJson.optJSONArray("products") ?: JSONArray()
            val parsedProducts = ArrayList<Product>(productsArray.length())
            for (i in 0 until productsArray.length()) {
                val item = productsArray.getJSONObject(i)
                parsedProducts.add(
                    Product(
                        id = item.getLong("id"),
                        productName = item.getString("productName"),
                        category = item.optString("category", ""),
                        defaultWeight = item.optDouble("defaultWeight", 0.0),
                        imageUri = item.optString("imageUri", ""),
                        createdAt = item.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            val txsArray = rootJson.optJSONArray("transactions") ?: JSONArray()
            val parsedTransactions = ArrayList<Transaction>(txsArray.length())
            for (i in 0 until txsArray.length()) {
                val item = txsArray.getJSONObject(i)
                parsedTransactions.add(
                    Transaction(
                        id = item.getLong("id"),
                        date = item.getString("date"),
                        shopId = item.getLong("shopId"),
                        shopName = item.getString("shopName"),
                        type = item.getString("type"),
                        weight = item.getDouble("weight"),
                        touch = item.getDouble("touch"),
                        touchAdjustment = item.optDouble("touchAdjustment", 0.0),
                        pureWeight = item.getDouble("pureWeight"),
                        remarks = item.optString("remarks", ""),
                        imageUri = item.optString("imageUri", ""),
                        createdAt = item.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            // Override existing images (preserving any pre-resolved externalImageFiles already in app_images)
            val appImagesDir = File(context.filesDir, APP_IMAGES_DIR_NAME).apply { if (!exists()) mkdirs() }
            val preservedNames = externalImageFiles.mapNotNull { (fileName, srcFile) ->
                if (srcFile.exists() && srcFile.parentFile?.absolutePath == appImagesDir.absolutePath) {
                    fileName
                } else {
                    null
                }
            }.toSet()

            appImagesDir.listFiles()?.forEach { file ->
                try {
                    if (file.isFile && !preservedNames.contains(file.name)) file.delete()
                } catch (_: Exception) {
                }
            }

            var restoredImagesCount = 0
            externalImageFiles.forEach { (fileName, srcFile) ->
                try {
                    if (srcFile.exists() && srcFile.isFile) {
                        val targetFile = File(appImagesDir, fileName)
                        if (srcFile.absolutePath != targetFile.absolutePath) {
                            srcFile.copyTo(targetFile, overwrite = true)
                        }
                        restoredImagesCount++
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to restore external image file: $fileName", e)
                }
            }

            parsedImages.forEach { (fileName, bytes) ->
                try {
                    val targetFile = File(appImagesDir, fileName)
                    if (!externalImageFiles.containsKey(fileName)) {
                        restoredImagesCount++
                    }
                    targetFile.writeBytes(bytes)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to restore image file: $fileName", e)
                }
            }

            fun fixImageUri(rawUriStr: String): String {
                if (rawUriStr.isBlank()) return ""
                val uris = ImageUtils.parseImageUris(rawUriStr)
                val fixedUris = uris.map { uriStr ->
                    val file = resolveImageFile(context, uriStr)
                    if (file != null && file.exists()) {
                        Uri.fromFile(file).toString()
                    } else {
                        val fileName = uriStr.substringAfterLast("/")
                        val restoredFile = File(appImagesDir, fileName)
                        if (restoredFile.exists()) {
                            Uri.fromFile(restoredFile).toString()
                        } else {
                            uriStr
                        }
                    }
                }
                return ImageUtils.joinImageUris(fixedUris)
            }

            val shopIdSet = parsedShops.map { it.id }.toHashSet()
            val shopIdByName = parsedShops
                .filter { it.shopName.isNotBlank() }
                .associate { it.shopName.trim().lowercase(Locale.ROOT) to it.id }

            // Override existing database records completely
            transactionDao.deleteAllTransactions()
            shopDao.deleteAllShops()
            productDao.deleteAllProducts()

            parsedShops.forEach { shop ->
                shopDao.insertShop(shop)
            }

            parsedProducts.forEach { product ->
                productDao.insertProduct(product.copy(imageUri = fixImageUri(product.imageUri)))
            }

            parsedTransactions.forEach { tx ->
                val resolvedShopId = if (tx.shopId in shopIdSet) {
                    tx.shopId
                } else {
                    shopIdByName[tx.shopName.trim().lowercase(Locale.ROOT)] ?: tx.shopId
                }
                transactionDao.insertTransaction(
                    tx.copy(
                        shopId = resolvedShopId,
                        imageUri = fixImageUri(tx.imageUri)
                    )
                )
            }

            val restoredBusinessName = rootJson.optString("businessName", "").trim()
            if (restoredBusinessName.isNotBlank()) {
                BusinessProfileManager.setBusinessName(context, restoredBusinessName)
            }

            Log.d(
                TAG,
                "Overrode data from JSON backup: ${parsedShops.size} shops, ${parsedProducts.size} products, ${parsedTransactions.size} txs, $restoredImagesCount images"
            )
            RestoreResult(
                success = true,
                message = "Imported & overrode data successfully",
                restoredShops = parsedShops.size,
                restoredProducts = parsedProducts.size,
                restoredTransactions = parsedTransactions.size,
                restoredImages = restoredImagesCount
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring from JSON backup", e)
            RestoreResult(
                success = false,
                message = "Failed to import: ${e.localizedMessage}"
            )
        }
    }

    fun getBackupFileInfo(context: Context): BackupFileInfo {
        val file = getActiveBackupFile(context)
        val documentsDisplayPath = "Documents/ERP/$BACKUP_FILE_NAME"

        if (file == null || !file.exists() || file.length() == 0L) {
            val primary = getPrimaryBackupFile(context)
            return BackupFileInfo(
                fileExists = false,
                filePath = primary.absolutePath,
                publicFolderPath = documentsDisplayPath,
                lastModifiedMs = 0L,
                formattedDate = "No backup created yet",
                shopCount = 0,
                productCount = 0,
                transactionCount = 0,
                imageCount = 0,
                fileSizeFormatted = "0 KB"
            )
        }

        return try {
            val jsonStr = file.readText(Charsets.UTF_8)
            val rootJson = JSONObject(jsonStr)

            val shopCount = rootJson.optJSONArray("shops")?.length() ?: 0
            val prodCount = rootJson.optJSONArray("products")?.length() ?: 0
            val txCount = rootJson.optJSONArray("transactions")?.length() ?: 0
            val imgCount = rootJson.optJSONObject("images")?.length() ?: 0

            val lastModified = file.lastModified()
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val formattedDate = if (lastModified > 0) dateFormat.format(Date(lastModified)) else rootJson.optString("formattedDate", "Unknown")

            val sizeKb = Math.round(file.length() / 1024.0 * 10.0) / 10.0
            val sizeFormatted = if (sizeKb > 1024) {
                "${Math.round(sizeKb / 1024.0 * 10.0) / 10.0} MB"
            } else {
                "$sizeKb KB"
            }

            BackupFileInfo(
                fileExists = true,
                filePath = file.absolutePath,
                publicFolderPath = documentsDisplayPath,
                lastModifiedMs = lastModified,
                formattedDate = formattedDate,
                shopCount = shopCount,
                productCount = prodCount,
                transactionCount = txCount,
                imageCount = imgCount,
                fileSizeFormatted = sizeFormatted
            )
        } catch (e: java.io.FileNotFoundException) {
            Log.w(TAG, "Backup file not accessible by current app UID yet: ${e.message}")
            val primary = getPrimaryBackupFile(context)
            BackupFileInfo(
                fileExists = false,
                filePath = primary.absolutePath,
                publicFolderPath = documentsDisplayPath,
                lastModifiedMs = 0L,
                formattedDate = "No backup created yet",
                shopCount = 0,
                productCount = 0,
                transactionCount = 0,
                imageCount = 0,
                fileSizeFormatted = "0 KB"
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Backup file permission denied by Scoped Storage: ${e.message}")
            val primary = getPrimaryBackupFile(context)
            BackupFileInfo(
                fileExists = false,
                filePath = primary.absolutePath,
                publicFolderPath = documentsDisplayPath,
                lastModifiedMs = 0L,
                formattedDate = "No backup created yet",
                shopCount = 0,
                productCount = 0,
                transactionCount = 0,
                imageCount = 0,
                fileSizeFormatted = "0 KB"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error reading backup file info", e)
            BackupFileInfo(
                fileExists = true,
                filePath = file.absolutePath,
                publicFolderPath = documentsDisplayPath,
                lastModifiedMs = file.lastModified(),
                formattedDate = "Corrupted or invalid backup file",
                shopCount = 0,
                productCount = 0,
                transactionCount = 0,
                imageCount = 0,
                fileSizeFormatted = "${file.length() / 1024} KB"
            )
        }
    }

    private fun resolveImageFile(context: Context, uriStr: String): File? {
        if (uriStr.isBlank()) return null
        return try {
            when {
                uriStr.startsWith("file://") -> File(Uri.parse(uriStr).path ?: "")
                uriStr.startsWith("/") -> File(uriStr)
                else -> {
                    val fileName = uriStr.substringAfterLast("/")
                    val appImagesDir = File(context.filesDir, APP_IMAGES_DIR_NAME)
                    File(appImagesDir, fileName)
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}
