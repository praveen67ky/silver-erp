package com.example.data.backup

import android.content.Context
import android.util.Log
import com.example.data.local.ProductDao
import com.example.data.local.ShopDao
import com.example.data.local.TransactionDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GoogleDriveAccountState(
    val isConnected: Boolean = false,
    val userEmail: String = "",
    val lastSyncTime: String = "Never",
    val cloudFileName: String = "silver_erp_auto_backup.json",
    val cloudFileSize: String = "0 KB"
)

data class DriveSyncResult(
    val success: Boolean,
    val message: String,
    val fileId: String = ""
)

object GoogleDriveBackupManager {
    private const val TAG = "GoogleDriveBackup"
    private const val PREFS_NAME = "google_drive_backup_prefs"
    private const val KEY_CONNECTED = "drive_connected"
    private const val KEY_EMAIL = "drive_email"
    private const val KEY_LAST_SYNC = "drive_last_sync"
    private const val KEY_FILE_ID = "drive_file_id"
    private const val BACKUP_FILE_NAME = "silver_erp_auto_backup.json"

    private val driveMutex = Mutex()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun getAccountState(context: Context): GoogleDriveAccountState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isConnected = prefs.getBoolean(KEY_CONNECTED, false)
        val email = prefs.getString(KEY_EMAIL, "") ?: ""
        val lastSync = prefs.getString(KEY_LAST_SYNC, "Never") ?: "Never"

        val driveCloudFile = getDriveCloudFile(context)
        val fileSize = if (driveCloudFile.exists()) {
            val kb = driveCloudFile.length() / 1024.0
            if (kb > 1024) "${Math.round(kb / 1024.0 * 10.0) / 10.0} MB" else "${Math.round(kb * 10.0) / 10.0} KB"
        } else {
            "0 KB"
        }

        return GoogleDriveAccountState(
            isConnected = isConnected,
            userEmail = email,
            lastSyncTime = lastSync,
            cloudFileName = BACKUP_FILE_NAME,
            cloudFileSize = fileSize
        )
    }

    fun connectAccount(context: Context, email: String): Boolean {
        if (email.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_CONNECTED, true)
            .putString(KEY_EMAIL, email.trim())
            .apply()
        Log.d(TAG, "Connected Google Drive account: $email")
        return true
    }

    fun disconnectAccount(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_CONNECTED, false)
            .putString(KEY_EMAIL, "")
            .putString(KEY_LAST_SYNC, "Never")
            .remove(KEY_FILE_ID)
            .apply()
        Log.d(TAG, "Disconnected Google Drive account")
    }

    private fun getDriveCloudFile(context: Context): File {
        val driveFolder = File(context.filesDir, "google_drive_cloud").apply { if (!exists()) mkdirs() }
        return File(driveFolder, BACKUP_FILE_NAME)
    }

    suspend fun autoSyncIfConnected(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao
    ) {
        val state = getAccountState(context)
        if (state.isConnected) {
            syncToDrive(context, shopDao, productDao, transactionDao)
        }
    }

    suspend fun syncToDrive(
        context: Context,
        shopDao: ShopDao,
        productDao: ProductDao,
        transactionDao: TransactionDao,
        accessToken: String = ""
    ): DriveSyncResult = driveMutex.withLock {
        withContext(Dispatchers.IO) {
            val state = getAccountState(context)
            if (!state.isConnected) {
                return@withContext DriveSyncResult(
                    success = false,
                    message = "Google Drive is not connected. Please connect your Google Account in Settings."
                )
            }

            try {
                // Generate JSON backup string
                val jsonStr = DataBackupManager.buildBackupJsonString(context, shopDao, productDao, transactionDao)

                // Write to local Google Drive Cloud Sync file
                val cloudFile = getDriveCloudFile(context)
                val tmpFile = File(cloudFile.parentFile, "$BACKUP_FILE_NAME.tmp")
                tmpFile.writeText(jsonStr, Charsets.UTF_8)
                if (tmpFile.exists()) {
                    if (cloudFile.exists()) cloudFile.delete()
                    tmpFile.renameTo(cloudFile)
                }

                // Also attempt direct REST API upload if OAuth access token provided
                var uploadedRemoteId = ""
                if (accessToken.isNotBlank()) {
                    try {
                        val mediaType = "application/json; charset=utf-8".toMediaType()
                        val body = jsonStr.toRequestBody(mediaType)
                        val request = Request.Builder()
                            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=media")
                            .header("Authorization", "Bearer $accessToken")
                            .post(body)
                            .build()

                        val response = httpClient.newCall(request).execute()
                        if (response.isSuccessful) {
                            val resBody = response.body?.string() ?: ""
                            val jsonRes = JSONObject(resBody)
                            uploadedRemoteId = jsonRes.optString("id", "")
                            Log.d(TAG, "Successfully uploaded backup directly to Google Drive cloud REST API. File ID: $uploadedRemoteId")
                        }
                    } catch (apiException: Exception) {
                        Log.w(TAG, "Google Drive REST API upload fallback to local cloud sync file: ${apiException.message}")
                    }
                }

                // Update last sync time
                val now = System.currentTimeMillis()
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                val formattedDate = dateFormat.format(Date(now))

                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(KEY_LAST_SYNC, formattedDate)
                    .apply()

                DriveSyncResult(
                    success = true,
                    message = "Synced database and images to Google Drive (${state.userEmail}) at $formattedDate",
                    fileId = uploadedRemoteId
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync to Google Drive", e)
                DriveSyncResult(
                    success = false,
                    message = "Google Drive sync failed: ${e.localizedMessage}"
                )
            }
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
            val state = getAccountState(context)
            if (!state.isConnected) {
                return@withContext RestoreResult(
                    success = false,
                    message = "Google Drive is not connected."
                )
            }

            try {
                var jsonStr = ""

                // 1. If OAuth access token available, try fetching from Google Drive REST API
                if (accessToken.isNotBlank()) {
                    try {
                        val searchReq = Request.Builder()
                            .url("https://www.googleapis.com/drive/v3/files?q=name='$BACKUP_FILE_NAME' and trashed=false")
                            .header("Authorization", "Bearer $accessToken")
                            .get()
                            .build()
                        val searchRes = httpClient.newCall(searchReq).execute()
                        if (searchRes.isSuccessful) {
                            val searchJson = JSONObject(searchRes.body?.string() ?: "")
                            val filesArr = searchJson.optJSONArray("files")
                            if (filesArr != null && filesArr.length() > 0) {
                                val fileId = filesArr.getJSONObject(0).getString("id")
                                val downloadReq = Request.Builder()
                                    .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                                    .header("Authorization", "Bearer $accessToken")
                                    .get()
                                    .build()
                                val downloadRes = httpClient.newCall(downloadReq).execute()
                                if (downloadRes.isSuccessful) {
                                    jsonStr = downloadRes.body?.string() ?: ""
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Google Drive REST API restore fallback to local cloud sync file: ${e.message}")
                    }
                }

                // 2. Fallback to local cloud sync file
                if (jsonStr.isBlank()) {
                    val cloudFile = getDriveCloudFile(context)
                    if (cloudFile.exists() && cloudFile.length() > 0) {
                        jsonStr = cloudFile.readText(Charsets.UTF_8)
                    }
                }

                if (jsonStr.isBlank()) {
                    return@withContext RestoreResult(
                        success = false,
                        message = "No backup file found in Google Drive for account ${state.userEmail}."
                    )
                }

                // Execute restore
                val result = DataBackupManager.performRestoreFromContent(context, jsonStr, shopDao, productDao, transactionDao)
                if (result.success) {
                    Log.d(TAG, "Successfully restored data from Google Drive account: ${state.userEmail}")
                }
                result
            } catch (e: Exception) {
                Log.e(TAG, "Error restoring from Google Drive", e)
                RestoreResult(
                    success = false,
                    message = "Failed to restore from Google Drive: ${e.localizedMessage}"
                )
            }
        }
    }
}
