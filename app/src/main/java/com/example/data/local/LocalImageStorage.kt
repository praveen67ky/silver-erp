package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

object LocalImageStorage {
    private const val TAG = "LocalImageStorage"
    private const val DIRECTORY_NAME = "app_images"
    private const val MAX_IMAGE_DIMENSION = 1280
    private const val JPEG_QUALITY = 80

    suspend fun saveImageLocally(context: Context, rawUriString: String): String = withContext(Dispatchers.IO) {
        val trimmedStr = rawUriString.trim()
        if (trimmedStr.isBlank()) return@withContext ""

        // If already saved in our local app_images folder, return as is
        if (trimmedStr.contains("/files/$DIRECTORY_NAME/")) {
            return@withContext trimmedStr
        }

        try {
            val uri = Uri.parse(trimmedStr)
            val inputStream: InputStream? = when {
                trimmedStr.startsWith("content://") || trimmedStr.startsWith("file://") -> {
                    context.contentResolver.openInputStream(uri)
                }
                trimmedStr.startsWith("/") -> {
                    File(trimmedStr).inputStream()
                }
                else -> null
            }

            if (inputStream == null) {
                // Return as is if it cannot be read as a file stream (e.g. data:image/ or blank)
                return@withContext trimmedStr
            }

            val bytes = inputStream.readBytes()
            inputStream.close()

            if (bytes.isEmpty()) return@withContext trimmedStr

            // Decode dimensions first to downsample
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            val (width, height) = options.outWidth to options.outHeight

            var sampleSize = 1
            if (width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION) {
                val maxDim = maxOf(width, height)
                sampleSize = Math.round(maxDim.toFloat() / MAX_IMAGE_DIMENSION.toFloat())
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                ?: return@withContext trimmedStr

            val storageDir = File(context.filesDir, DIRECTORY_NAME).apply {
                if (!exists()) mkdirs()
            }

            val fileName = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            val file = File(storageDir, fileName)

            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            bitmap.recycle()

            val savedUriStr = Uri.fromFile(file).toString()
            Log.d(TAG, "Saved compressed image locally to $savedUriStr")
            return@withContext savedUriStr
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save image locally", e)
            return@withContext trimmedStr
        }
    }

    suspend fun deleteImage(context: Context, uriString: String): Boolean = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext false
        try {
            val file = if (uriString.startsWith("file://")) {
                File(Uri.parse(uriString).path ?: "")
            } else if (uriString.startsWith("/")) {
                File(uriString)
            } else {
                null
            }

            if (file != null && file.exists() && file.absolutePath.contains("/$DIRECTORY_NAME/")) {
                val deleted = file.delete()
                Log.d(TAG, "Deleted local image file: ${file.name}, success=$deleted")
                return@withContext deleted
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting local image", e)
        }
        return@withContext false
    }
}
