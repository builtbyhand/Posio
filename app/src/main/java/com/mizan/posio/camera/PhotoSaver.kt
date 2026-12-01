package com.mizan.posio.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/**
 * Captures and saves photos directly from CameraX ImageCapture into MediaStore (Pictures/Posio).
 */
class PhotoSaver(
    private val context: Context,
    private val ioExecutor: Executor
) {

    suspend fun captureAndSave(
        imageCapture: ImageCapture,
        isFrontCamera: Boolean
    ): Result<Uri> = suspendCancellableCoroutine { continuation ->
        val fileName = buildFileName()
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE_JPEG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER"
                )
            } else {
                @Suppress("DEPRECATION")
                val picturesDir =
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val posioDir = File(picturesDir, ALBUM_FOLDER)
                if (!posioDir.exists()) {
                    posioDir.mkdirs()
                }
                val outputFile = File(posioDir, fileName)
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, outputFile.absolutePath)
            }
        }

        val metadata = ImageCapture.Metadata().apply {
            // Match the mirrored front-camera preview in the saved JPEG.
            isReversedHorizontal = isFrontCamera
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        )
            .setMetadata(metadata)
            .build()

        // CRITICAL GUARANTEE: Capture exclusively via CameraX ImageCapture (sensor pipeline).
        // Never capture via screenshot, View.draw(), PixelCopy, or PreviewView.getBitmap().
        // Because ReferenceOverlayView is a UI-only View above PreviewView and is never attached
        // to CameraX, the reference pose can never appear in the saved photo.
        imageCapture.takePicture(
            outputOptions,
            ioExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = outputFileResults.savedUri
                    if (continuation.isActive) {
                        if (savedUri != null) {
                            continuation.resume(Result.success(savedUri))
                        } else {
                            continuation.resume(
                                Result.failure(IllegalStateException("MediaStore returned null URI"))
                            )
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(exception))
                    }
                }
            }
        )
    }

    private fun buildFileName(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "POSIO_$timestamp.jpg"
    }

    private companion object {
        const val ALBUM_FOLDER = "Posio"
        const val MIME_TYPE_JPEG = "image/jpeg"
    }
}
