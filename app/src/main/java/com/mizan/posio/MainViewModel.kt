package com.mizan.posio

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mizan.posio.camera.CameraController
import com.mizan.posio.overlay.ReferenceImageLoader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FlashMode(val cameraXMode: Int) {
    OFF(ImageCapture.FLASH_MODE_OFF),
    AUTO(ImageCapture.FLASH_MODE_AUTO),
    ON(ImageCapture.FLASH_MODE_ON);

    fun next(): FlashMode = when (this) {
        OFF -> AUTO
        AUTO -> ON
        ON -> OFF
    }
}

enum class TimerOption(val seconds: Int) {
    OFF(0),
    THREE(3),
    TEN(10);

    fun next(): TimerOption = when (this) {
        OFF -> THREE
        THREE -> TEN
        TEN -> OFF
    }
}

enum class CameraAspectRatio {
    RATIO_4_3,
    RATIO_16_9,
    RATIO_1_1,
    FULL;

    fun next(): CameraAspectRatio = when (this) {
        RATIO_4_3 -> RATIO_16_9
        RATIO_16_9 -> RATIO_1_1
        RATIO_1_1 -> FULL
        FULL -> RATIO_4_3
    }
}

data class OverlayState(
    val uri: Uri? = null,
    val bitmap: Bitmap? = null,
    val alpha: Float = DEFAULT_ALPHA,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val isFlipped: Boolean = false,
    val scale: Float = 1f,
    val translationX: Float = 0f,
    val translationY: Float = 0f,
    val isLoading: Boolean = false
) {
    val hasReference: Boolean get() = uri != null && bitmap != null

    companion object {
        const val DEFAULT_ALPHA = 0.4f
        const val MIN_ALPHA = 0.1f
        const val MAX_ALPHA = 0.9f
    }
}

data class PosioUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val hasBackCamera: Boolean = false,
    val hasFrontCamera: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val aspectRatio: CameraAspectRatio = CameraAspectRatio.RATIO_4_3,
    val countdownSecondsRemaining: Int? = null,
    val isGridEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val lastSavedPhotoUri: Uri? = null,
    val lastSavedThumbnail: Bitmap? = null,
    val overlay: OverlayState = OverlayState()
) {
    val canSwitchCamera: Boolean get() = hasBackCamera && hasFrontCamera
}

class MainViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PosioUiState())
    val uiState: StateFlow<PosioUiState> = _uiState.asStateFlow()

    fun updateCapabilities(capabilities: CameraController.CameraCapabilities) {
        _uiState.update { state ->
            state.copy(
                lensFacing = capabilities.activeLensFacing,
                hasBackCamera = capabilities.hasBackCamera,
                hasFrontCamera = capabilities.hasFrontCamera,
                hasFlashUnit = capabilities.hasFlashUnit
            )
        }
    }

    fun toggleLensFacing(): Int {
        val current = _uiState.value
        val nextLens = if (current.lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        _uiState.update { it.copy(lensFacing = nextLens) }
        return nextLens
    }

    fun cycleFlashMode(): FlashMode {
        val next = _uiState.value.flashMode.next()
        _uiState.update { it.copy(flashMode = next) }
        return next
    }

    fun cycleTimerOption() {
        _uiState.update { it.copy(timerOption = it.timerOption.next()) }
    }

    fun cycleAspectRatio(): CameraAspectRatio {
        val next = _uiState.value.aspectRatio.next()
        _uiState.update { it.copy(aspectRatio = next) }
        return next
    }

    fun toggleGrid() {
        _uiState.update { it.copy(isGridEnabled = !it.isGridEnabled) }
    }

    fun setCountdownRemaining(seconds: Int?) {
        _uiState.update { it.copy(countdownSecondsRemaining = seconds) }
    }

    fun setCapturing(capturing: Boolean) {
        _uiState.update { it.copy(isCapturing = capturing) }
    }

    fun onPhotoSaved(context: Context, uri: Uri, thumbnailSizePx: Int) {
        _uiState.update { it.copy(lastSavedPhotoUri = uri) }
        val appContext = context.applicationContext
        viewModelScope.launch {
            val result = ReferenceImageLoader.loadDownsampled(appContext, uri, thumbnailSizePx)
            result.onSuccess { thumb ->
                _uiState.update { it.copy(lastSavedThumbnail = thumb) }
            }
        }
    }

    fun importReference(
        context: Context,
        uri: Uri,
        maxDimension: Int,
        onFailure: () -> Unit
    ) {
        val appContext = context.applicationContext
        _uiState.update { it.copy(overlay = it.overlay.copy(isLoading = true)) }
        viewModelScope.launch {
            val result = ReferenceImageLoader.loadDownsampled(appContext, uri, maxDimension)
            result.onSuccess { bitmap ->
                _uiState.update { state ->
                    state.copy(
                        overlay = OverlayState(
                            uri = uri,
                            bitmap = bitmap,
                            alpha = OverlayState.DEFAULT_ALPHA,
                            isVisible = true,
                            isLocked = false,
                            isFlipped = false,
                            scale = 1f,
                            translationX = 0f,
                            translationY = 0f,
                            isLoading = false
                        )
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(overlay = it.overlay.copy(isLoading = false)) }
                onFailure()
            }
        }
    }

    fun setOverlayAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(OverlayState.MIN_ALPHA, OverlayState.MAX_ALPHA)
        _uiState.update { it.copy(overlay = it.overlay.copy(alpha = clamped)) }
    }

    fun toggleOverlayFlip() {
        _uiState.update { it.copy(overlay = it.overlay.copy(isFlipped = !it.overlay.isFlipped)) }
    }

    fun toggleOverlayLock() {
        _uiState.update { it.copy(overlay = it.overlay.copy(isLocked = !it.overlay.isLocked)) }
    }

    fun toggleOverlayVisibility() {
        _uiState.update { it.copy(overlay = it.overlay.copy(isVisible = !it.overlay.isVisible)) }
    }

    fun clearOverlay() {
        _uiState.update { it.copy(overlay = OverlayState()) }
    }

    fun updateOverlayTransform(scale: Float, translationX: Float, translationY: Float) {
        _uiState.update { state ->
            state.copy(
                overlay = state.overlay.copy(
                    scale = scale,
                    translationX = translationX,
                    translationY = translationY
                )
            )
        }
    }
}
