package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Base64
import android.util.Log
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
    val restoredImages: Int = 0
)

object DataBackupManager {
    private const val TAG = "DataBackupManager"
    private const val BACKUP_DIR_NAME = "silver_erp_backups"
    private const val BACKUP_FILE_NAME = "silver_erp_auto_backup.json"
    private const val APP_IMAGES_DIR_NAME = "app_images"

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

    private fun getActiveBackupFile(context: Context): File? {
        val primary = getPrimaryBackupFile(context)
        if (primary.exists() && primary.length() > 0) return primary

        val publicFile = getPublicDocumentsBackupFile()
        if (publicFile.exists() && publicFile.length() > 0) return publicFile

        val secondary = getSecondaryBackupFile(context)
        if (secondary != null && secondary.exists() && secondary.length() > 0) return secondary

        return if (primary.exists()) primary else publicFile
    }

    suspend fun buildBackupJsonString(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): String = withContext(Dispatchers.IO) {
        val shops = shopDao.getAllShops().first()
        val products = productDao.getAllProducts().first()
        val transactions = transactionDao.getAllTransactions().first()

        val imagesMap = mutableMapOf<String, String>()

        fun extractAndEncodeImages(rawUriStr: String) {
            if (rawUriStr.isBlank()) return
            val uris = ImageUtils.parseImageUris(rawUriStr)
            for (uriStr in uris) {
                try {
                    val file = resolveImageFile(context, uriStr)
                    if (file != null && file.exists() && file.isFile) {
                        val fileName = file.name
                        if (!imagesMap.containsKey(fileName)) {
                            val bytes = file.readBytes()
                            if (bytes.isNotEmpty()) {
                                val base64Str = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                imagesMap[fileName] = base64Str
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to encode image to Base64: $uriStr", e)
                }
            }
        }

        products.forEach { extractAndEncodeImages(it.imageUri) }
        transactions.forEach { extractAndEncodeImages(it.imageUri) }

        val rootJson = JSONObject()
        rootJson.put("version", 1)
        rootJson.put("appName", "Silver ERP")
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

        // Images Object
        val imagesJson = JSONObject()
        imagesMap.forEach { (fileName, base64) ->
            imagesJson.put(fileName, base64)
        }
        rootJson.put("images", imagesJson)

        rootJson.toString(2)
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

                // 1. Primary Internal Storage
                val primaryFile = getPrimaryBackupFile(context)
                val primaryTmp = File(primaryFile.parentFile, "$BACKUP_FILE_NAME.tmp")
                primaryTmp.writeText(jsonStr, Charsets.UTF_8)
                if (primaryTmp.exists()) {
                    if (primaryFile.exists()) primaryFile.delete()
                    primaryTmp.renameTo(primaryFile)
                }

                // 2. Public Documents/ERP Storage
                try {
                    val publicDir = getPublicDocumentsBackupFolder()
                    if (publicDir.exists() || publicDir.mkdirs()) {
                        val publicFile = File(publicDir, BACKUP_FILE_NAME)
                        val publicTmp = File(publicDir, "$BACKUP_FILE_NAME.tmp")
                        publicTmp.writeText(jsonStr, Charsets.UTF_8)
                        if (publicTmp.exists()) {
                            if (publicFile.exists()) publicFile.delete()
                            publicTmp.renameTo(publicFile)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to write public Documents/ERP backup: ${e.message}")
                }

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

                val info = getBackupFileInfo(context)
                Log.d(TAG, "Auto JSON backup updated in internal & Documents/ERP folders. Path: ${getPublicDocumentsBackupFile().absolutePath}")
                BackupResult(
                    success = true,
                    message = "Backup created successfully in Documents/ERP/",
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

                val primaryFile = getPrimaryBackupFile(context)
                primaryFile.writeText(jsonStr, Charsets.UTF_8)

                performRestoreFromContent(context, jsonStr, shopDao, productDao, transactionDao)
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
                val shopCount = shopDao.getShopCount().first()
                val prodCount = productDao.getAllProducts().first().size
                val txCount = transactionDao.getAllTransactions().first().size

                if (shopCount > 0 || prodCount > 0 || txCount > 0) {
                    return@withContext RestoreResult(
                        success = false,
                        message = "Database is not empty; skipping auto restore."
                    )
                }

                val backupFile = getActiveBackupFile(context)
                if (backupFile == null || !backupFile.exists() || backupFile.length() == 0L) {
                    return@withContext RestoreResult(
                        success = false,
                        message = "No valid backup file found."
                    )
                }

                Log.d(TAG, "Database is empty. Triggering auto-restore from JSON backup: ${backupFile.absolutePath}")
                val jsonStr = backupFile.readText(Charsets.UTF_8)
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
            val backupFile = getActiveBackupFile(context)
            if (backupFile == null || !backupFile.exists() || backupFile.length() == 0L) {
                return@withContext RestoreResult(
                    success = false,
                    message = "No backup file available to restore."
                )
            }
            val jsonStr = backupFile.readText(Charsets.UTF_8)
            performRestoreFromContent(context, jsonStr, shopDao, productDao, transactionDao)
        }
    }

    suspend fun performRestoreFromContent(
        context: Context,
        jsonStr: String,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): RestoreResult = withContext(Dispatchers.IO) {
        try {
            val rootJson = JSONObject(jsonStr)
            val appImagesDir = File(context.filesDir, APP_IMAGES_DIR_NAME).apply { if (!exists()) mkdirs() }
            var restoredImagesCount = 0

            // 1. Restore Base64 Images
            val imagesJson = rootJson.optJSONObject("images")
            if (imagesJson != null) {
                val keys = imagesJson.keys()
                while (keys.hasNext()) {
                    val fileName = keys.next()
                    val base64Str = imagesJson.optString(fileName)
                    if (fileName.isNotBlank() && base64Str.isNotBlank()) {
                        try {
                            val targetFile = File(appImagesDir, fileName)
                            val bytes = Base64.decode(base64Str, Base64.DEFAULT)
                            targetFile.writeBytes(bytes)
                            restoredImagesCount++
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to restore image file: $fileName", e)
                        }
                    }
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

            // 2. Restore Shops
            val shopsArray = rootJson.optJSONArray("shops") ?: JSONArray()
            var restoredShopsCount = 0
            for (i in 0 until shopsArray.length()) {
                val item = shopsArray.getJSONObject(i)
                val shop = Shop(
                    id = item.getLong("id"),
                    shopName = item.getString("shopName"),
                    ownerName = item.optString("ownerName", ""),
                    phone = item.optString("phone", ""),
                    address = item.optString("address", ""),
                    gstNumber = item.optString("gstNumber", ""),
                    notes = item.optString("notes", ""),
                    createdAt = item.optLong("createdAt", System.currentTimeMillis())
                )
                shopDao.insertShop(shop)
                restoredShopsCount++
            }

            // 3. Restore Products
            val productsArray = rootJson.optJSONArray("products") ?: JSONArray()
            var restoredProductsCount = 0
            for (i in 0 until productsArray.length()) {
                val item = productsArray.getJSONObject(i)
                val rawImage = item.optString("imageUri", "")
                val fixedImage = fixImageUri(rawImage)
                val product = Product(
                    id = item.getLong("id"),
                    productName = item.getString("productName"),
                    category = item.optString("category", ""),
                    defaultWeight = item.optDouble("defaultWeight", 0.0),
                    imageUri = fixedImage,
                    createdAt = item.optLong("createdAt", System.currentTimeMillis())
                )
                productDao.insertProduct(product)
                restoredProductsCount++
            }

            // 4. Restore Transactions
            val txsArray = rootJson.optJSONArray("transactions") ?: JSONArray()
            var restoredTxsCount = 0
            for (i in 0 until txsArray.length()) {
                val item = txsArray.getJSONObject(i)
                val rawImage = item.optString("imageUri", "")
                val fixedImage = fixImageUri(rawImage)
                val tx = Transaction(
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
                    imageUri = fixedImage,
                    createdAt = item.optLong("createdAt", System.currentTimeMillis())
                )
                transactionDao.insertTransaction(tx)
                restoredTxsCount++
            }

            Log.d(
                TAG,
                "Restored data from JSON backup: $restoredShopsCount shops, $restoredProductsCount products, $restoredTxsCount txs, $restoredImagesCount images"
            )
            RestoreResult(
                success = true,
                message = "Restored successfully",
                restoredShops = restoredShopsCount,
                restoredProducts = restoredProductsCount,
                restoredTransactions = restoredTxsCount,
                restoredImages = restoredImagesCount
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring from JSON backup", e)
            RestoreResult(
                success = false,
                message = "Failed to restore: ${e.localizedMessage}"
            )
        }
    }

    fun getBackupFileInfo(context: Context): BackupFileInfo {
        val file = getActiveBackupFile(context)
        val publicFolder = getPublicDocumentsBackupFile()

        if (file == null || !file.exists() || file.length() == 0L) {
            val primary = getPrimaryBackupFile(context)
            return BackupFileInfo(
                fileExists = false,
                filePath = primary.absolutePath,
                publicFolderPath = publicFolder.absolutePath,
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
                publicFolderPath = publicFolder.absolutePath,
                lastModifiedMs = lastModified,
                formattedDate = formattedDate,
                shopCount = shopCount,
                productCount = prodCount,
                transactionCount = txCount,
                imageCount = imgCount,
                fileSizeFormatted = sizeFormatted
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error reading backup file info", e)
            BackupFileInfo(
                fileExists = true,
                filePath = file.absolutePath,
                publicFolderPath = publicFolder.absolutePath,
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
