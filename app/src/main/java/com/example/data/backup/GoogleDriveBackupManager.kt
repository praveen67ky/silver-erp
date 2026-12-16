package com.example.data.backup

import android.app.PendingIntent
import android.content.Context
import android.util.Log
import com.example.data.local.BusinessProfileManager
import com.example.data.local.ProductDao
import com.example.data.local.ShopDao
import com.example.data.local.TransactionDao
import com.example.util.ImageUtils
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GoogleDriveAccountState(
    val isConnected: Boolean = false,
    val userEmail: String = "",
    val displayName: String = "",
    val lastSyncTime: String = "Never",
    val cloudFileName: String = "silver_erp_auto_backup.json",
    val cloudFileSize: String = "0 KB",
    val hasActiveToken: Boolean = false,
    val syncedImageCount: Int = 0
)

data class DriveSyncResult(
    val success: Boolean,
    val message: String,
    val fileId: String = "",
    val needsReauth: Boolean = false,
    val resolutionIntent: PendingIntent? = null,
    val uploadedImagesCount: Int = 0
)

data class GoogleUserProfile(
    val email: String,
    val displayName: String = ""
)

object GoogleDriveBackupManager {
    private const val TAG = "GoogleDriveBackup"
    private const val PREFS_NAME = "google_drive_backup_prefs"
    private const val KEY_CONNECTED = "drive_connected"
    private const val KEY_EMAIL = "drive_email"
    private const val KEY_DISPLAY_NAME = "drive_display_name"
    private const val KEY_LAST_SYNC = "drive_last_sync"
    private const val KEY_FILE_ID = "drive_file_id"
    private const val KEY_ACCESS_TOKEN = "drive_access_token"
    private const val KEY_TOKEN_EXPIRY_MS = "drive_token_expiry_ms"
    private const val KEY_CLOUD_FILE_SIZE_BYTES = "drive_cloud_file_size_bytes"
    private const val KEY_LOCAL_OWNER_EMAIL = "drive_local_owner_email"
    private const val KEY_IMAGE_DRIVE_MAP_JSON = "drive_image_file_ids_json"
    private const val KEY_SYNCED_IMAGE_COUNT = "drive_synced_image_count"

    const val BACKUP_FILE_NAME = "silver_erp_auto_backup.json"
    const val APP_DATA_FOLDER_SPACE = "appDataFolder"
    private const val TOKEN_VALIDITY_MS = 50L * 60L * 1000L
    private const val AUTO_SYNC_DEBOUNCE_MS = 3500L

    private val driveMutex = Mutex()
    private val autoSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoSyncLock = Any()
    private var pendingAutoSyncJob: Job? = null

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    fun hasAssignedLocalOwner(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val owner = prefs.getString(KEY_LOCAL_OWNER_EMAIL, "").orEmpty()
        return owner.isNotBlank()
    }

    fun getAccountState(context: Context): GoogleDriveAccountState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isConnected = prefs.getBoolean(KEY_CONNECTED, false)
        val email = prefs.getString(KEY_EMAIL, "") ?: ""
        val displayName = prefs.getString(KEY_DISPLAY_NAME, "") ?: ""
        val lastSync = prefs.getString(KEY_LAST_SYNC, "Never") ?: "Never"
        val cachedToken = prefs.getString(KEY_ACCESS_TOKEN, "") ?: ""
        val tokenExpiry = prefs.getLong(KEY_TOKEN_EXPIRY_MS, 0L)
        val syncedImages = prefs.getInt(KEY_SYNCED_IMAGE_COUNT, 0)

        val driveCloudFile = getDriveCloudFile(context)
        val sizeBytes = when {
            prefs.contains(KEY_CLOUD_FILE_SIZE_BYTES) -> prefs.getLong(KEY_CLOUD_FILE_SIZE_BYTES, 0L)
            driveCloudFile.exists() -> driveCloudFile.length()
            else -> 0L
        }

        return GoogleDriveAccountState(
            isConnected = isConnected && email.isNotBlank(),
            userEmail = email,
            displayName = displayName,
            lastSyncTime = lastSync,
            cloudFileName = BACKUP_FILE_NAME,
            cloudFileSize = formatByteSize(sizeBytes),
            hasActiveToken = cachedToken.isNotBlank() && System.currentTimeMillis() < tokenExpiry,
            syncedImageCount = syncedImages
        )
    }

    internal fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        return if (kb > 1024.0) {
            "${Math.round(kb / 1024.0 * 10.0) / 10.0} MB"
        } else {
            "${Math.round(kb * 10.0) / 10.0} KB"
        }
    }

    fun connectAccount(
        context: Context,
        email: String,
        displayName: String = "",
        accessToken: String = ""
    ): Boolean {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevEmail = prefs.getString(KEY_EMAIL, "") ?: ""
        val editor = prefs.edit()
            .putBoolean(KEY_CONNECTED, true)
            .putString(KEY_EMAIL, cleanEmail)
            .putString(KEY_DISPLAY_NAME, displayName.trim())

        if (!prevEmail.equals(cleanEmail, ignoreCase = true)) {
            editor.remove(KEY_FILE_ID)
            editor.remove(KEY_CLOUD_FILE_SIZE_BYTES)
            editor.remove(KEY_IMAGE_DRIVE_MAP_JSON)
            editor.remove(KEY_SYNCED_IMAGE_COUNT)
            editor.putString(KEY_LAST_SYNC, "Never")
        }

        if (accessToken.isNotBlank()) {
            editor.putString(KEY_ACCESS_TOKEN, accessToken)
            editor.putLong(KEY_TOKEN_EXPIRY_MS, System.currentTimeMillis() + TOKEN_VALIDITY_MS)
        }

        editor.apply()
        Log.d(TAG, "Connected Google Drive account: $cleanEmail")
        return true
    }

    fun disconnectAccount(context: Context, clearOwnerClaim: Boolean = false) {
        cancelPendingAutoSync()
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_CONNECTED, false)
            .remove(KEY_EMAIL)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_LAST_SYNC)
            .remove(KEY_FILE_ID)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_TOKEN_EXPIRY_MS)
            .remove(KEY_CLOUD_FILE_SIZE_BYTES)
            .remove(KEY_IMAGE_DRIVE_MAP_JSON)
            .remove(KEY_SYNCED_IMAGE_COUNT)
        if (clearOwnerClaim) {
            editor.remove(KEY_LOCAL_OWNER_EMAIL)
        }
        editor.apply()
        Log.d(TAG, "Disconnected Google Drive account")
    }

    private fun cancelPendingAutoSync() {
        synchronized(autoSyncLock) {
            pendingAutoSyncJob?.cancel()
            pendingAutoSyncJob = null
        }
    }

    fun scheduleAutoSync(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        debounceMs: Long = AUTO_SYNC_DEBOUNCE_MS
    ) {
        val state = getAccountState(context)
        if (!state.isConnected) return
        val appContext = context.applicationContext
        synchronized(autoSyncLock) {
            pendingAutoSyncJob?.cancel()
            pendingAutoSyncJob = autoSyncScope.launch {
                delay(debounceMs)
                val latestState = getAccountState(appContext)
                if (latestState.isConnected) {
                    syncToDrive(appContext, shopDao, productDao, transactionDao)
                }
            }
        }
    }

    suspend fun connectAndInitializeAccount(
        context: Context,
        email: String,
        displayName: String = "",
        accessToken: String = "",
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): DriveSyncResult = driveMutex.withLock {
        withContext(Dispatchers.IO) {
            val cleanEmail = email.trim()
            if (cleanEmail.isBlank()) {
                return@withContext DriveSyncResult(
                    success = false,
                    message = "Could not verify your Google account email."
                )
            }

            cancelPendingAutoSync()
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val prevOwner = prefs.getString(KEY_LOCAL_OWNER_EMAIL, "").orEmpty().trim()
            val isSwitchingOwner = prevOwner.isNotBlank() && !prevOwner.equals(cleanEmail, ignoreCase = true)

            connectAccount(context, cleanEmail, displayName, accessToken)

            if (isSwitchingOwner) {
                prepareWorkspaceForAccountSwitch(
                    context = context,
                    prevOwner = prevOwner,
                    newEmail = cleanEmail,
                    shopDao = shopDao,
                    productDao = productDao,
                    transactionDao = transactionDao
                )

                val restoreOutcome = restoreFromDriveLocked(
                    context = context,
                    shopDao = shopDao,
                    productDao = productDao,
                    transactionDao = transactionDao,
                    accessToken = accessToken
                )
                return@withContext when {
                    restoreOutcome.resolutionIntent != null -> DriveSyncResult(
                        success = false,
                        message = restoreOutcome.message,
                        needsReauth = true,
                        resolutionIntent = restoreOutcome.resolutionIntent
                    )
                    restoreOutcome.success -> {
                        DataBackupManager.createAutoBackup(context, shopDao, productDao, transactionDao)
                        DriveSyncResult(
                            success = true,
                            message = "Switched to $cleanEmail & restored ${restoreOutcome.restoredShops} shops, ${restoreOutcome.restoredProducts} products, ${restoreOutcome.restoredTransactions} transactions, ${restoreOutcome.restoredImages} photos."
                        )
                    }
                    restoreOutcome.message.contains("No '", ignoreCase = true) ||
                        restoreOutcome.message.contains("No backup file", ignoreCase = true) -> {
                        DriveSyncResult(
                            success = true,
                            message = "Switched to $cleanEmail. Started a clean isolated workspace for this account."
                        )
                    }
                    else -> DriveSyncResult(
                        success = false,
                        message = restoreOutcome.message
                    )
                }
            }

            // First-time sign-in or reconnecting same owner
            prefs.edit().putString(KEY_LOCAL_OWNER_EMAIL, cleanEmail).apply()

            val hasLocalData = shopDao.getShopCount().first() > 0 ||
                productDao.getAllProducts().first().isNotEmpty() ||
                transactionDao.getAllTransactions().first().isNotEmpty()

            if (!hasLocalData) {
                val restoreOutcome = restoreFromDriveLocked(
                    context = context,
                    shopDao = shopDao,
                    productDao = productDao,
                    transactionDao = transactionDao,
                    accessToken = accessToken
                )
                return@withContext when {
                    restoreOutcome.resolutionIntent != null -> DriveSyncResult(
                        success = false,
                        message = restoreOutcome.message,
                        needsReauth = true,
                        resolutionIntent = restoreOutcome.resolutionIntent
                    )
                    restoreOutcome.success -> {
                        DataBackupManager.createAutoBackup(context, shopDao, productDao, transactionDao)
                        DriveSyncResult(
                            success = true,
                            message = "Connected $cleanEmail & restored ${restoreOutcome.restoredShops} shops, ${restoreOutcome.restoredProducts} products, ${restoreOutcome.restoredTransactions} transactions, ${restoreOutcome.restoredImages} photos."
                        )
                    }
                    restoreOutcome.message.contains("No '", ignoreCase = true) ||
                        restoreOutcome.message.contains("No backup file", ignoreCase = true) -> {
                        DriveSyncResult(
                            success = true,
                            message = "Connected $cleanEmail. Private appDataFolder cloud auto-backup is active."
                        )
                    }
                    else -> DriveSyncResult(
                        success = false,
                        message = restoreOutcome.message
                    )
                }
            }

            // Local device already has merchant data and user is connecting this account -> back it up
            syncToDriveLocked(
                context = context,
                shopDao = shopDao,
                productDao = productDao,
                transactionDao = transactionDao,
                accessToken = accessToken
            )
        }
    }

    internal suspend fun prepareWorkspaceForAccountSwitch(
        context: Context,
        prevOwner: String,
        newEmail: String,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ) {
        Log.d(TAG, "Switching local ERP workspace owner from $prevOwner to $newEmail")
        transactionDao.deleteAllTransactions()
        shopDao.deleteAllShops()
        productDao.deleteAllProducts()
        DataBackupManager.clearAllLocalImages(context)
        BusinessProfileManager.clearBusinessName(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_LOCAL_OWNER_EMAIL, newEmail)
            .remove(KEY_FILE_ID)
            .remove(KEY_IMAGE_DRIVE_MAP_JSON)
            .remove(KEY_SYNCED_IMAGE_COUNT)
            .remove(KEY_CLOUD_FILE_SIZE_BYTES)
            .putString(KEY_LAST_SYNC, "Never")
            .apply()
        // Clear local auto-backup mirror so old owner's data never bleeds into the new account
        DataBackupManager.createAutoBackup(context, shopDao, productDao, transactionDao)
    }

    private fun saveCachedToken(context: Context, accessToken: String) {
        if (accessToken.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putLong(KEY_TOKEN_EXPIRY_MS, System.currentTimeMillis() + TOKEN_VALIDITY_MS)
            .apply()
    }

    private fun clearCachedToken(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_TOKEN_EXPIRY_MS)
            .apply()
    }

    private fun loadImageDriveIdMap(context: Context): MutableMap<String, String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_IMAGE_DRIVE_MAP_JSON, "")
            .orEmpty()
        if (raw.isBlank()) return mutableMapOf()
        val result = mutableMapOf<String, String>()
        runCatching {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                val id = obj.optString(name, "")
                if (name.isNotBlank() && id.isNotBlank()) {
                    result[name] = id
                }
            }
        }
        return result
    }

    private fun saveImageDriveIdMap(context: Context, map: Map<String, String>, syncedCount: Int? = null) {
        val obj = JSONObject()
        map.forEach { (name, id) ->
            if (name.isNotBlank() && id.isNotBlank()) obj.put(name, id)
        }
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_IMAGE_DRIVE_MAP_JSON, obj.toString())
        if (syncedCount != null) {
            editor.putInt(KEY_SYNCED_IMAGE_COUNT, syncedCount)
        }
        editor.apply()
    }

    private fun getDriveCloudFile(context: Context): File {
        val driveFolder = File(context.filesDir, "google_drive_cloud").apply { if (!exists()) mkdirs() }
        return File(driveFolder, BACKUP_FILE_NAME)
    }

    internal fun buildDriveMetadataJson(
        fileName: String = BACKUP_FILE_NAME,
        mimeType: String = "application/json",
        parents: List<String> = listOf(APP_DATA_FOLDER_SPACE)
    ): String {
        return JSONObject().apply {
            put("name", fileName)
            put("mimeType", mimeType)
            if (parents.isNotEmpty()) {
                put("parents", JSONArray(parents))
            }
        }.toString()
    }

    internal fun buildMultipartUploadBody(
        jsonContent: String,
        fileName: String = BACKUP_FILE_NAME
    ): MultipartBody {
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        val metadataBody = buildDriveMetadataJson(fileName, "application/json", listOf(APP_DATA_FOLDER_SPACE))
            .toRequestBody(jsonMediaType)
        val fileBody = jsonContent.toRequestBody(jsonMediaType)
        return MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataBody)
            .addPart(fileBody)
            .build()
    }

    internal fun buildMultipartBinaryUploadBody(
        bytes: ByteArray,
        fileName: String,
        mimeType: String = "image/jpeg"
    ): MultipartBody {
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        val metadataBody = buildDriveMetadataJson(fileName, mimeType, listOf(APP_DATA_FOLDER_SPACE))
            .toRequestBody(jsonMediaType)
        val fileBody = bytes.toRequestBody(mimeType.toMediaType())
        return MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataBody)
            .addPart(fileBody)
            .build()
    }

    private fun imageMimeTypeForFile(fileName: String): String {
        return when {
            fileName.endsWith(".png", ignoreCase = true) -> "image/png"
            fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
            else -> "image/jpeg"
        }
    }

    internal fun parseDriveFileId(responseBody: String): String {
        if (responseBody.isBlank()) return ""
        return runCatching {
            val json = JSONObject(responseBody)
            if (json.has("id")) {
                json.optString("id", "")
            } else {
                val files = json.optJSONArray("files")
                if (files != null && files.length() > 0) {
                    files.getJSONObject(0).optString("id", "")
                } else ""
            }
        }.getOrDefault("")
    }

    internal fun parseUserProfileJson(responseBody: String): GoogleUserProfile? {
        if (responseBody.isBlank()) return null
        return runCatching {
            val json = JSONObject(responseBody)
            val userObj = json.optJSONObject("user") ?: json
            val email = userObj.optString("email", "").ifBlank {
                userObj.optString("emailAddress", "")
            }
            if (email.isBlank()) return null
            val displayName = userObj.optString("name", "").ifBlank {
                userObj.optString("displayName", "")
            }
            GoogleUserProfile(email = email.trim(), displayName = displayName.trim())
        }.getOrNull()
    }

    internal fun extractGoogleErrorMessage(responseBody: String, fallbackCode: Int): String {
        if (responseBody.isNotBlank()) {
            val parsed = runCatching {
                val root = JSONObject(responseBody)
                val err = root.optJSONObject("error")
                err?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: root.optString("error_description").takeIf { it.isNotBlank() }
            }.getOrNull()
            if (!parsed.isNullOrBlank()) return parsed
        }
        return "HTTP $fallbackCode"
    }

    suspend fun fetchAuthenticatedUserProfile(accessToken: String): GoogleUserProfile? =
        withContext(Dispatchers.IO) {
            if (accessToken.isBlank()) return@withContext null

            runCatching {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/oauth2/v3/userinfo")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val profile = parseUserProfileJson(res.body?.string().orEmpty())
                        if (profile != null) return@withContext profile
                    }
                }
            }

            runCatching {
                val url = "https://www.googleapis.com/drive/v3/about".toHttpUrl().newBuilder()
                    .addQueryParameter("fields", "user(emailAddress,displayName)")
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val profile = parseUserProfileJson(res.body?.string().orEmpty())
                        if (profile != null) return@withContext profile
                    }
                }
            }

            null
        }

    private data class TokenResolution(
        val accessToken: String = "",
        val pendingIntent: PendingIntent? = null,
        val errorMessage: String = ""
    )

    private suspend fun resolveAccessToken(
        context: Context,
        explicitToken: String,
        accountEmail: String,
        forceRefresh: Boolean = false
    ): TokenResolution {
        if (explicitToken.isNotBlank() && !forceRefresh) {
            saveCachedToken(context, explicitToken)
            return TokenResolution(accessToken = explicitToken)
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!forceRefresh) {
            val cached = prefs.getString(KEY_ACCESS_TOKEN, "").orEmpty()
            val expiry = prefs.getLong(KEY_TOKEN_EXPIRY_MS, 0L)
            if (cached.isNotBlank() && System.currentTimeMillis() < expiry - 60_000L) {
                return TokenResolution(accessToken = cached)
            }
        }

        return try {
            val request = GoogleDriveAuthHelper.buildAuthorizationRequest(accountEmail.ifBlank { null })
            val authResult = withTimeoutOrNull(15_000L) {
                Identity.getAuthorizationClient(context)
                    .authorize(request)
                    .awaitTask()
            } ?: return TokenResolution(errorMessage = "Google Drive authorization timed out.")
            val pendingIntent = authResult.pendingIntent
            if (authResult.hasResolution() && pendingIntent != null) {
                TokenResolution(
                    pendingIntent = pendingIntent,
                    errorMessage = "Google Drive authorization required for $accountEmail."
                )
            } else {
                val freshToken = authResult.accessToken.orEmpty()
                if (freshToken.isNotBlank()) {
                    saveCachedToken(context, freshToken)
                    TokenResolution(accessToken = freshToken)
                } else {
                    TokenResolution(errorMessage = "Could not obtain Google Drive access token.")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Silent Drive token refresh failed: ${e.message}")
            TokenResolution(errorMessage = GoogleDriveAuthHelper.formatPlayServicesError(context, e))
        }
    }

    suspend fun autoSyncIfConnected(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ): DriveSyncResult? {
        val state = getAccountState(context)
        if (!state.isConnected) return null
        return syncToDrive(context, shopDao, productDao, transactionDao)
    }

    suspend fun syncToDrive(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        accessToken: String = ""
    ): DriveSyncResult = driveMutex.withLock {
        withContext(Dispatchers.IO) {
            cancelPendingAutoSync()
            syncToDriveLocked(context, shopDao, productDao, transactionDao, accessToken)
        }
    }

    private suspend fun syncToDriveLocked(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        accessToken: String = ""
    ): DriveSyncResult {
        val state = getAccountState(context)
        if (!state.isConnected) {
            return DriveSyncResult(
                success = false,
                message = "Google Drive is not connected. Please connect your Google Account in Settings."
            )
        }

        try {
            var tokenRes = resolveAccessToken(context, accessToken, state.userEmail)
            if (tokenRes.accessToken.isBlank()) {
                return DriveSyncResult(
                    success = false,
                    message = tokenRes.errorMessage.ifBlank { "Google Drive sign-in required." },
                    needsReauth = true,
                    resolutionIntent = tokenRes.pendingIntent
                )
            }
            var activeToken = tokenRes.accessToken

            val products = productDao.getAllProducts().first()
            val transactions = transactionDao.getAllTransactions().first()
            val referencedImages = DataBackupManager.collectReferencedImageFiles(context, products, transactions)

            // Incremental photo upload: only upload image files not yet in appDataFolder
            val imageDriveMap = loadImageDriveIdMap(context)
            val missingImages = referencedImages.filterKeys { !imageDriveMap.containsKey(it) }
            var newlyUploadedPhotos = 0

            if (missingImages.isNotEmpty()) {
                val (listCode, existingRemoteFiles) = listAllAppDataFiles(activeToken)
                val resolvedRemoteFiles = if (listCode == 401) {
                    clearCachedToken(context)
                    val refreshed = resolveAccessToken(context, "", state.userEmail, forceRefresh = true)
                    if (refreshed.accessToken.isBlank()) {
                        return DriveSyncResult(
                            success = false,
                            message = refreshed.errorMessage,
                            needsReauth = true,
                            resolutionIntent = refreshed.pendingIntent
                        )
                    }
                    activeToken = refreshed.accessToken
                    listAllAppDataFiles(activeToken).second
                } else {
                    existingRemoteFiles
                }

                resolvedRemoteFiles.forEach { (name, id) ->
                    if (name != BACKUP_FILE_NAME && id.isNotBlank()) {
                        imageDriveMap.putIfAbsent(name, id)
                    }
                }

                val stillToUpload = referencedImages.filterKeys { !imageDriveMap.containsKey(it) }
                for ((fileName, file) in stillToUpload) {
                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
                    if (bytes.isEmpty()) continue
                    val mime = imageMimeTypeForFile(fileName)
                    var photoOutcome = uploadBinaryFileToAppData(activeToken, fileName, mime, bytes)
                    if (photoOutcome.httpCode == 401) {
                        clearCachedToken(context)
                        val refreshed = resolveAccessToken(context, "", state.userEmail, forceRefresh = true)
                        if (refreshed.accessToken.isBlank()) {
                            saveImageDriveIdMap(context, imageDriveMap)
                            return DriveSyncResult(
                                success = false,
                                message = refreshed.errorMessage,
                                needsReauth = true,
                                resolutionIntent = refreshed.pendingIntent
                            )
                        }
                        activeToken = refreshed.accessToken
                        photoOutcome = uploadBinaryFileToAppData(activeToken, fileName, mime, bytes)
                    }
                    if (!photoOutcome.success) {
                        saveImageDriveIdMap(context, imageDriveMap)
                        return DriveSyncResult(
                            success = false,
                            message = photoOutcome.message,
                            needsReauth = (photoOutcome.httpCode == 401 || photoOutcome.httpCode == 403)
                        )
                    }
                    if (photoOutcome.fileId.isNotBlank()) {
                        imageDriveMap[fileName] = photoOutcome.fileId
                        newlyUploadedPhotos++
                        saveImageDriveIdMap(context, imageDriveMap)
                    }
                }
            }

            // Build lightweight v2 cloud JSON without Base64 image bloat
            val activeDriveImages = referencedImages.keys
                .mapNotNull { name -> imageDriveMap[name]?.let { id -> name to id } }
                .toMap()

            val jsonStr = DataBackupManager.buildBackupJsonString(
                context = context,
                shopDao = shopDao,
                productDao = productDao,
                transactionDao = transactionDao,
                includeImagesBase64 = false,
                driveImages = activeDriveImages
            )
            val jsonBytesSize = jsonStr.toByteArray(Charsets.UTF_8).size.toLong()

            // Keep local cloud mirror updated
            val cloudFile = getDriveCloudFile(context)
            val tmpFile = File(cloudFile.parentFile, "$BACKUP_FILE_NAME.tmp")
            tmpFile.writeText(jsonStr, Charsets.UTF_8)
            if (tmpFile.exists()) {
                if (cloudFile.exists()) cloudFile.delete()
                tmpFile.renameTo(cloudFile)
            }

            var uploadOutcome = uploadBackupToDriveRestApi(
                context = context,
                accessToken = activeToken,
                jsonStr = jsonStr
            )

            if (uploadOutcome.httpCode == 401) {
                clearCachedToken(context)
                tokenRes = resolveAccessToken(context, "", state.userEmail, forceRefresh = true)
                if (tokenRes.accessToken.isNotBlank()) {
                    activeToken = tokenRes.accessToken
                    uploadOutcome = uploadBackupToDriveRestApi(
                        context = context,
                        accessToken = activeToken,
                        jsonStr = jsonStr
                    )
                } else if (tokenRes.pendingIntent != null) {
                    return DriveSyncResult(
                        success = false,
                        message = tokenRes.errorMessage,
                        needsReauth = true,
                        resolutionIntent = tokenRes.pendingIntent
                    )
                }
            }

            if (!uploadOutcome.success) {
                return DriveSyncResult(
                    success = false,
                    message = uploadOutcome.message,
                    needsReauth = (uploadOutcome.httpCode == 401 || uploadOutcome.httpCode == 403)
                )
            }

            val now = System.currentTimeMillis()
            val formattedDate = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(now))
            val remoteSize = if (uploadOutcome.remoteSizeBytes > 0L) uploadOutcome.remoteSizeBytes else jsonBytesSize

            saveImageDriveIdMap(context, imageDriveMap, syncedCount = activeDriveImages.size)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_LAST_SYNC, formattedDate)
                .putString(KEY_FILE_ID, uploadOutcome.fileId)
                .putLong(KEY_CLOUD_FILE_SIZE_BYTES, remoteSize)
                .putString(KEY_LOCAL_OWNER_EMAIL, state.userEmail)
                .apply()

            val photoNote = if (newlyUploadedPhotos > 0) " + $newlyUploadedPhotos new photos" else ""
            return DriveSyncResult(
                success = true,
                message = "Backed up to private Drive ($APP_DATA_FOLDER_SPACE)$photoNote for ${state.userEmail} at $formattedDate",
                fileId = uploadOutcome.fileId,
                uploadedImagesCount = newlyUploadedPhotos
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync to Google Drive", e)
            return DriveSyncResult(
                success = false,
                message = "Google Drive sync failed: ${e.localizedMessage ?: "Network error"}"
            )
        }
    }

    private data class RestUploadOutcome(
        val success: Boolean,
        val fileId: String = "",
        val remoteSizeBytes: Long = 0L,
        val httpCode: Int = 0,
        val message: String = ""
    )

    private fun listAllAppDataFiles(accessToken: String): Pair<Int, Map<String, String>> {
        val result = linkedMapOf<String, String>()
        var pageToken: String? = null
        do {
            val urlBuilder = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("spaces", APP_DATA_FOLDER_SPACE)
                .addQueryParameter("q", "trashed = false")
                .addQueryParameter("orderBy", "modifiedTime desc")
                .addQueryParameter("pageSize", "1000")
                .addQueryParameter("fields", "nextPageToken,files(id,name)")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) return res.code to result
                val root = runCatching { JSONObject(body) }.getOrNull() ?: return res.code to result
                val files = root.optJSONArray("files")
                if (files != null) {
                    for (i in 0 until files.length()) {
                        val obj = files.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "")
                        val id = obj.optString("id", "")
                        if (name.isNotBlank() && id.isNotBlank()) {
                            result.putIfAbsent(name, id)
                        }
                    }
                }
                pageToken = root.optString("nextPageToken", "").takeIf { it.isNotBlank() }
            }
        } while (!pageToken.isNullOrBlank())

        return 200 to result
    }

    private fun uploadBinaryFileToAppData(
        accessToken: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): RestUploadOutcome {
        val createUrl = "https://www.googleapis.com/upload/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", "id,name,size")
            .build()
        val multipartBody = buildMultipartBinaryUploadBody(bytes, fileName, mimeType)
        val createReq = Request.Builder()
            .url(createUrl)
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()

        httpClient.newCall(createReq).execute().use { res ->
            val resBody = res.body?.string().orEmpty()
            if (res.isSuccessful) {
                val jsonRes = runCatching { JSONObject(resBody) }.getOrNull()
                val newId = jsonRes?.optString("id", "").orEmpty()
                return RestUploadOutcome(
                    success = true,
                    fileId = newId,
                    remoteSizeBytes = jsonRes?.optString("size", "0")?.toLongOrNull() ?: bytes.size.toLong(),
                    httpCode = res.code
                )
            }
            val err = extractGoogleErrorMessage(resBody, res.code)
            return RestUploadOutcome(
                success = false,
                httpCode = res.code,
                message = "Photo upload failed ($fileName): $err"
            )
        }
    }

    private fun findExistingDriveFileId(context: Context, accessToken: String): Pair<Int, String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedId = prefs.getString(KEY_FILE_ID, "").orEmpty()
        if (cachedId.isNotBlank()) return 200 to cachedId

        val searchUrl = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces", APP_DATA_FOLDER_SPACE)
            .addQueryParameter("q", "name = '$BACKUP_FILE_NAME' and trashed = false")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "1")
            .addQueryParameter("fields", "files(id,name,size,modifiedTime)")
            .build()

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(searchReq).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) return res.code to ""
            return res.code to parseDriveFileId(body)
        }
    }

    private fun uploadBackupToDriveRestApi(
        context: Context,
        accessToken: String,
        jsonStr: String
    ): RestUploadOutcome {
        val (lookupCode, existingId) = findExistingDriveFileId(context, accessToken)
        if (lookupCode == 401) {
            return RestUploadOutcome(success = false, httpCode = 401, message = "Google Drive session expired.")
        }

        if (existingId.isNotBlank()) {
            val patchUrl = "https://www.googleapis.com/upload/drive/v3/files/$existingId".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "media")
                .addQueryParameter("fields", "id,name,size,modifiedTime")
                .build()
            val patchBody = jsonStr.toRequestBody("application/json; charset=utf-8".toMediaType())
            val patchReq = Request.Builder()
                .url(patchUrl)
                .header("Authorization", "Bearer $accessToken")
                .patch(patchBody)
                .build()

            httpClient.newCall(patchReq).execute().use { res ->
                val resBody = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    val jsonRes = runCatching { JSONObject(resBody) }.getOrNull()
                    return RestUploadOutcome(
                        success = true,
                        fileId = jsonRes?.optString("id", existingId).orEmpty().ifBlank { existingId },
                        remoteSizeBytes = jsonRes?.optString("size", "0")?.toLongOrNull() ?: 0L,
                        httpCode = res.code
                    )
                }
                if (res.code == 401) {
                    return RestUploadOutcome(success = false, httpCode = 401, message = "Google Drive session expired.")
                }
                if (res.code != 404) {
                    val err = extractGoogleErrorMessage(resBody, res.code)
                    return RestUploadOutcome(
                        success = false,
                        httpCode = res.code,
                        message = "Google Drive update failed: $err"
                    )
                }
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .remove(KEY_FILE_ID)
                    .apply()
            }
        }

        val createUrl = "https://www.googleapis.com/upload/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", "id,name,size,modifiedTime")
            .build()
        val multipartBody = buildMultipartUploadBody(jsonStr, BACKUP_FILE_NAME)
        val createReq = Request.Builder()
            .url(createUrl)
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()

        httpClient.newCall(createReq).execute().use { res ->
            val resBody = res.body?.string().orEmpty()
            if (res.isSuccessful) {
                val jsonRes = runCatching { JSONObject(resBody) }.getOrNull()
                val newId = jsonRes?.optString("id", "").orEmpty()
                Log.d(TAG, "Uploaded backup to Google Drive appDataFolder. File ID: $newId")
                return RestUploadOutcome(
                    success = true,
                    fileId = newId,
                    remoteSizeBytes = jsonRes?.optString("size", "0")?.toLongOrNull() ?: 0L,
                    httpCode = res.code
                )
            }
            val err = extractGoogleErrorMessage(resBody, res.code)
            return RestUploadOutcome(
                success = false,
                httpCode = res.code,
                message = "Google Drive upload failed: $err"
            )
        }
    }

    suspend fun restoreFromDrive(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        accessToken: String = ""
    ): RestoreResult = driveMutex.withLock {
        withContext(Dispatchers.IO) {
            cancelPendingAutoSync()
            restoreFromDriveLocked(context, shopDao, productDao, transactionDao, accessToken)
        }
    }

    private suspend fun restoreFromDriveLocked(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        accessToken: String = ""
    ): RestoreResult {
        val state = getAccountState(context)
        if (!state.isConnected) {
            return RestoreResult(
                success = false,
                message = "Google Drive is not connected."
            )
        }

        val stagingDir = File(context.filesDir, "drive_restore_tmp")
        try {
            var tokenRes = resolveAccessToken(context, accessToken, state.userEmail)
            if (tokenRes.accessToken.isBlank()) {
                return RestoreResult(
                    success = false,
                    message = tokenRes.errorMessage.ifBlank { "Google Drive sign-in required." },
                    resolutionIntent = tokenRes.pendingIntent
                )
            }
            var activeToken = tokenRes.accessToken

            var downloadOutcome = downloadBackupFromDriveRestApi(activeToken)
            if (downloadOutcome.httpCode == 401) {
                clearCachedToken(context)
                tokenRes = resolveAccessToken(context, "", state.userEmail, forceRefresh = true)
                if (tokenRes.accessToken.isNotBlank()) {
                    activeToken = tokenRes.accessToken
                    downloadOutcome = downloadBackupFromDriveRestApi(activeToken)
                } else if (tokenRes.pendingIntent != null) {
                    return RestoreResult(
                        success = false,
                        message = tokenRes.errorMessage,
                        resolutionIntent = tokenRes.pendingIntent
                    )
                }
            }

            if (!downloadOutcome.success) {
                return RestoreResult(
                    success = false,
                    message = downloadOutcome.message
                )
            }

            val jsonStr = downloadOutcome.jsonContent
            if (jsonStr.isBlank()) {
                return RestoreResult(
                    success = false,
                    message = "No backup file found in Google Drive for ${state.userEmail}."
                )
            }

            // Prepare any separate v2 Drive photos from appDataFolder
            val rootJson = JSONObject(jsonStr)
            val driveImagesObj = rootJson.optJSONObject("driveImages")
            val embeddedImagesObj = rootJson.optJSONObject("images")
            val externalImages = linkedMapOf<String, File>()
            val restoredDriveMap = mutableMapOf<String, String>()

            val neededFileNames = linkedSetOf<String>()
            fun collectNamesFromArray(arr: JSONArray?) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val raw = arr.optJSONObject(i)?.optString("imageUri", "").orEmpty()
                    if (raw.isBlank()) continue
                    ImageUtils.parseImageUris(raw).forEach { uriStr ->
                        val name = uriStr.substringAfterLast("/").trim()
                        if (name.isNotBlank() && !uriStr.startsWith("data:image/")) {
                            neededFileNames.add(name)
                        }
                    }
                }
            }
            collectNamesFromArray(rootJson.optJSONArray("products"))
            collectNamesFromArray(rootJson.optJSONArray("transactions"))

            if (driveImagesObj != null) {
                val keys = driveImagesObj.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    val driveId = driveImagesObj.optString(name, "")
                    if (name.isNotBlank() && driveId.isNotBlank()) {
                        restoredDriveMap[name] = driveId
                        neededFileNames.add(name)
                    }
                }
            }

            val appImagesDir = File(context.filesDir, "app_images")
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            // Determine which photos aren't embedded as Base64 and aren't already cached locally
            val missingLocally = neededFileNames.filter { fileName ->
                val hasEmbedded = embeddedImagesObj?.has(fileName) == true &&
                    !embeddedImagesObj.optString(fileName).isNullOrBlank()
                val localExisting = File(appImagesDir, fileName)
                if (!hasEmbedded && localExisting.exists() && localExisting.length() > 0L) {
                    externalImages[fileName] = localExisting
                    false
                } else {
                    !hasEmbedded
                }
            }

            if (missingLocally.isNotEmpty()) {
                val needsLookup = missingLocally.any { !restoredDriveMap.containsKey(it) }
                if (needsLookup) {
                    val (listCode, allRemote) = listAllAppDataFiles(activeToken)
                    if (listCode == 200) {
                        allRemote.forEach { (name, id) ->
                            if (name != BACKUP_FILE_NAME) restoredDriveMap.putIfAbsent(name, id)
                        }
                    }
                }

                for (fileName in missingLocally) {
                    val driveFileId = restoredDriveMap[fileName] ?: continue
                    var bytesOutcome = downloadBinaryFromDrive(activeToken, driveFileId)
                    if (bytesOutcome.first == 401) {
                        clearCachedToken(context)
                        val refreshed = resolveAccessToken(context, "", state.userEmail, forceRefresh = true)
                        if (refreshed.accessToken.isNotBlank()) {
                            activeToken = refreshed.accessToken
                            bytesOutcome = downloadBinaryFromDrive(activeToken, driveFileId)
                        }
                    }
                    val bytes = bytesOutcome.second
                    if (bytes != null && bytes.isNotEmpty()) {
                        val staged = File(stagingDir, fileName)
                        staged.writeBytes(bytes)
                        externalImages[fileName] = staged
                    }
                }
            }

            // Update local cloud mirror
            val cloudFile = getDriveCloudFile(context)
            cloudFile.writeText(jsonStr, Charsets.UTF_8)

            val result = DataBackupManager.performRestoreFromContent(
                context = context,
                jsonStr = jsonStr,
                shopDao = shopDao,
                productDao = productDao,
                transactionDao = transactionDao,
                externalImageFiles = externalImages
            )
            if (result.success) {
                val nowFormatted = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                saveImageDriveIdMap(context, restoredDriveMap, syncedCount = restoredDriveMap.size)
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(KEY_FILE_ID, downloadOutcome.fileId)
                    .putLong(KEY_CLOUD_FILE_SIZE_BYTES, jsonStr.toByteArray(Charsets.UTF_8).size.toLong())
                    .putString(KEY_LOCAL_OWNER_EMAIL, state.userEmail)
                    .putString(KEY_LAST_SYNC, nowFormatted)
                    .apply()
                Log.d(TAG, "Restored data from Google Drive account: ${state.userEmail}")
            }
            return result
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring from Google Drive", e)
            return RestoreResult(
                success = false,
                message = "Failed to restore from Google Drive: ${e.localizedMessage ?: "Network error"}"
            )
        } finally {
            runCatching {
                if (stagingDir.exists()) stagingDir.deleteRecursively()
            }
        }
    }

    private fun downloadBinaryFromDrive(accessToken: String, fileId: String): Pair<Int, ByteArray?> {
        val downloadUrl = "https://www.googleapis.com/drive/v3/files/$fileId".toHttpUrl().newBuilder()
            .addQueryParameter("alt", "media")
            .build()
        val downloadReq = Request.Builder()
            .url(downloadUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(downloadReq).execute().use { res ->
                if (!res.isSuccessful) {
                    res.code to null
                } else {
                    res.code to res.body?.bytes()
                }
            }
        }.getOrDefault(500 to null)
    }

    private data class RestDownloadOutcome(
        val success: Boolean,
        val fileId: String = "",
        val jsonContent: String = "",
        val httpCode: Int = 0,
        val message: String = ""
    )

    private fun downloadBackupFromDriveRestApi(
        accessToken: String
    ): RestDownloadOutcome {
        val searchUrl = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces", APP_DATA_FOLDER_SPACE)
            .addQueryParameter("q", "name = '$BACKUP_FILE_NAME' and trashed = false")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "1")
            .addQueryParameter("fields", "files(id,name,size,modifiedTime)")
            .build()

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        var fileId = ""
        httpClient.newCall(searchReq).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return RestDownloadOutcome(
                    success = false,
                    httpCode = res.code,
                    message = "Google Drive search failed: ${extractGoogleErrorMessage(body, res.code)}"
                )
            }
            fileId = parseDriveFileId(body)
        }

        if (fileId.isBlank()) {
            return RestDownloadOutcome(
                success = false,
                httpCode = 404,
                message = "No '$BACKUP_FILE_NAME' backup file found in Google Drive."
            )
        }

        val downloadUrl = "https://www.googleapis.com/drive/v3/files/$fileId".toHttpUrl().newBuilder()
            .addQueryParameter("alt", "media")
            .build()
        val downloadReq = Request.Builder()
            .url(downloadUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(downloadReq).execute().use { res ->
            val content = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return RestDownloadOutcome(
                    success = false,
                    httpCode = res.code,
                    message = "Google Drive download failed: ${extractGoogleErrorMessage(content, res.code)}"
                )
            }
            return RestDownloadOutcome(
                success = true,
                fileId = fileId,
                jsonContent = content,
                httpCode = res.code
            )
        }
    }
}
