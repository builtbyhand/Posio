package com.mizan.posio.camera

import android.content.Context
import android.net.Uri
import android.util.Rational
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.mizan.posio.CameraAspectRatio
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Encapsulates CameraX lifecycle binding, lens selection, flash, pinch-zoom, tap-to-focus,
 * and photo capture via PhotoSaver.
 */
class CameraController(private val context: Context) {

    data class CameraCapabilities(
        val activeLensFacing: Int,
        val hasBackCamera: Boolean,
        val hasFrontCamera: Boolean,
        val hasFlashUnit: Boolean
    )

    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val photoSaver = PhotoSaver(context.applicationContext, ioExecutor)

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null

    private var orientationListener: OrientationEventListener? = null

    fun startOrientationTracking() {
        if (orientationListener != null) return
        orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val rotation = when (orientation) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                imageCapture?.targetRotation = rotation
            }
        }.also { listener ->
            if (listener.canDetectOrientation()) {
                listener.enable()
            }
        }
    }

    fun stopOrientationTracking() {
        orientationListener?.disable()
        orientationListener = null
    }

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        requestedLensFacing: Int,
        flashMode: Int,
        aspectRatio: CameraAspectRatio,
        fullScreenWidth: Int,
        fullScreenHeight: Int,
        onBound: (CameraCapabilities) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    cameraProvider = provider

                    val hasBack = runCatching {
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    }.getOrDefault(false)
                    val hasFront = runCatching {
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    }.getOrDefault(false)

                    if (!hasBack && !hasFront) {
                        onError(IllegalStateException("No camera available"))
                        return@addListener
                    }

                    val resolvedLens = when {
                        requestedLensFacing == CameraSelector.LENS_FACING_BACK && hasBack ->
                            CameraSelector.LENS_FACING_BACK
                        requestedLensFacing == CameraSelector.LENS_FACING_FRONT && hasFront ->
                            CameraSelector.LENS_FACING_FRONT
                        hasBack -> CameraSelector.LENS_FACING_BACK
                        else -> CameraSelector.LENS_FACING_FRONT
                    }

                    val selector = CameraSelector.Builder()
                        .requireLensFacing(resolvedLens)
                        .build()

                    val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                    val aspectStrategy = when (aspectRatio) {
                        CameraAspectRatio.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                        CameraAspectRatio.RATIO_4_3,
                        CameraAspectRatio.RATIO_1_1,
                        CameraAspectRatio.FULL -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    }
                    val resolutionSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(aspectStrategy)
                        .build()

                    val newPreview = Preview.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setTargetRotation(rotation)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val newImageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setResolutionSelector(resolutionSelector)
                        .setFlashMode(flashMode)
                        .setTargetRotation(rotation)
                        .build()

                    val viewPortRational = when (aspectRatio) {
                        CameraAspectRatio.RATIO_4_3 -> Rational(3, 4)
                        CameraAspectRatio.RATIO_16_9 -> Rational(9, 16)
                        CameraAspectRatio.RATIO_1_1 -> Rational(1, 1)
                        CameraAspectRatio.FULL -> {
                            val w = if (fullScreenWidth > 0) fullScreenWidth else 9
                            val h = if (fullScreenHeight > 0) fullScreenHeight else 16
                            Rational(w, h)
                        }
                    }

                    val viewPort = ViewPort.Builder(viewPortRational, rotation)
                        .setScaleType(ViewPort.FILL_CENTER)
                        .build()

                    val useCaseGroup = UseCaseGroup.Builder()
                        .setViewPort(viewPort)
                        .addUseCase(newPreview)
                        .addUseCase(newImageCapture)
                        .build()

                    provider.unbindAll()
                    val boundCamera = provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        useCaseGroup
                    )

                    preview = newPreview
                    imageCapture = newImageCapture
                    camera = boundCamera

                    onBound(
                        CameraCapabilities(
                            activeLensFacing = resolvedLens,
                            hasBackCamera = hasBack,
                            hasFrontCamera = hasFront,
                            hasFlashUnit = boundCamera.cameraInfo.hasFlashUnit()
                        )
                    )
                } catch (t: Throwable) {
                    onError(t)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun setFlashMode(flashMode: Int) {
        imageCapture?.flashMode = flashMode
    }

    fun scaleZoomBy(scaleFactor: Float) {
        val cam = camera ?: return
        val zoomState = cam.cameraInfo.zoomState.value ?: return
        val targetZoom = (zoomState.zoomRatio * scaleFactor)
            .coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        cam.cameraControl.setZoomRatio(targetZoom)
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    suspend fun capturePhoto(isFrontCamera: Boolean): Result<Uri> {
        val capture = imageCapture
            ?: return Result.failure(IllegalStateException("Camera is not ready"))
        return photoSaver.captureAndSave(capture, isFrontCamera)
    }

    fun unbind() {
        cameraProvider?.unbindAll()
        camera = null
        preview = null
        imageCapture = null
    }

    fun shutdown() {
        stopOrientationTracking()
        unbind()
        ioExecutor.shutdown()
    }
}
