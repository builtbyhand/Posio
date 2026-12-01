package com.mizan.posio

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.snackbar.Snackbar
import com.mizan.posio.camera.CameraController
import com.mizan.posio.databinding.ActivityMainBinding
import com.mizan.posio.ui.CountdownController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    private lateinit var cameraController: CameraController
    private val countdownController = CountdownController()

    private var hasRequestedCameraPermission = false
    private var isCameraBound = false

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            binding.permissionOverlay.isVisible = false
            bindCameraIfPermitted()
        } else {
            val permanentlyDenied =
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            showPermissionOverlay(showOpenSettings = permanentlyDenied)
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            performCapture()
        } else {
            showMessage(getString(R.string.storage_permission_required))
        }
    }

    private val pickReferenceLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val metrics = resources.displayMetrics
            val maxDim = max(metrics.widthPixels, metrics.heightPixels)
            viewModel.importReference(this, uri, maxDim) {
                showMessage(getString(R.string.reference_load_failed))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraController = CameraController(this)

        setupSplashOverlay(isColdStart = savedInstanceState == null)
        setupWindowInsets()
        setupPreviewGestures()
        setupControls()
        observeUiState()
    }

    private fun setupSplashOverlay(isColdStart: Boolean) {
        if (!isColdStart) {
            binding.splashOverlay.isVisible = false
            return
        }
        binding.splashOverlay.isVisible = true
        binding.splashOverlay.alpha = 1f
        lifecycleScope.launch {
            delay(900L)
            binding.splashOverlay.animate()
                .alpha(0f)
                .setDuration(250L)
                .withEndAction { binding.splashOverlay.isVisible = false }
                .start()
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasCameraPermission()) {
            binding.permissionOverlay.isVisible = false
            cameraController.startOrientationTracking()
            bindCameraIfPermitted()
        } else {
            showPermissionOverlay(
                showOpenSettings = hasRequestedCameraPermission &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            )
            if (!hasRequestedCameraPermission) {
                hasRequestedCameraPermission = true
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        cancelCountdownIfRunning()
        cameraController.stopOrientationTracking()
        cameraController.unbind()
        isCameraBound = false
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraController.shutdown()
    }

    private fun setupWindowInsets() {
        val topPaddingBase = binding.topBar.paddingTop
        val bottomPaddingBase = binding.bottomContainer.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.topBar.updatePadding(top = topPaddingBase + systemBars.top)
            binding.bottomContainer.updatePadding(bottom = bottomPaddingBase + systemBars.bottom)
            insets
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPreviewGestures() {
        val scaleDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    cameraController.scaleZoomBy(detector.scaleFactor)
                    return true
                }
            }
        )

        val tapDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    cameraController.tapToFocus(binding.previewView, e.x, e.y)
                    showFocusRing(e.x, e.y)
                    return true
                }
            }
        )

        binding.previewView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (!scaleDetector.isInProgress) {
                tapDetector.onTouchEvent(event)
            }
            true
        }
    }

    private fun setupControls() {
        binding.btnGrantPermission.setOnClickListener {
            hasRequestedCameraPermission = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        binding.btnOpenSettings.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
            startActivity(intent)
        }

        binding.btnFlash.setOnClickListener {
            val newFlash = viewModel.cycleFlashMode()
            cameraController.setFlashMode(newFlash.cameraXMode)
        }

        binding.btnTimer.setOnClickListener {
            if (!countdownController.isRunning) {
                viewModel.cycleTimerOption()
            }
        }

        binding.btnGrid.setOnClickListener {
            viewModel.toggleGrid()
        }

        binding.btnAspectRatio.setOnClickListener {
            if (countdownController.isRunning || viewModel.uiState.value.isCapturing) return@setOnClickListener
            val newRatio = viewModel.cycleAspectRatio()
            updatePreviewContainerSize(newRatio)
            isCameraBound = false
            bindCameraWithLens(viewModel.uiState.value.lensFacing)
        }

        binding.btnSwitchCamera.setOnClickListener {
            if (countdownController.isRunning || viewModel.uiState.value.isCapturing) return@setOnClickListener
            val nextLens = viewModel.toggleLensFacing()
            isCameraBound = false
            bindCameraWithLens(nextLens)
        }

        binding.btnShutter.setOnClickListener {
            onShutterClicked()
        }

        binding.btnImportReference.setOnClickListener {
            pickReferenceLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.btnLastPhoto.setOnClickListener {
            val uri = viewModel.uiState.value.lastSavedPhotoUri ?: return@setOnClickListener
            openInGallery(uri)
        }

        binding.opacitySlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                viewModel.setOverlayAlpha(value / 100f)
            }
        }

        binding.btnFlipOverlay.setOnClickListener {
            viewModel.toggleOverlayFlip()
        }

        binding.btnLockOverlay.setOnClickListener {
            viewModel.toggleOverlayLock()
        }

        binding.btnVisibilityOverlay.setOnClickListener {
            viewModel.toggleOverlayVisibility()
        }

        binding.btnRemoveOverlay.setOnClickListener {
            viewModel.clearOverlay()
        }

        binding.referenceOverlay.onTransformChanged = { scale, tx, ty ->
            viewModel.updateOverlayTransform(scale, tx, ty)
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: PosioUiState) {
        // Top bar
        binding.btnFlash.isVisible = state.hasFlashUnit
        val (flashIcon, flashCd) = when (state.flashMode) {
            FlashMode.OFF -> R.drawable.ic_flash_off to R.string.cd_flash_off
            FlashMode.AUTO -> R.drawable.ic_flash_auto to R.string.cd_flash_auto
            FlashMode.ON -> R.drawable.ic_flash_on to R.string.cd_flash_on
        }
        binding.btnFlash.setImageResource(flashIcon)
        binding.btnFlash.contentDescription = getString(flashCd)

        val (timerIcon, timerCd) = when (state.timerOption) {
            TimerOption.OFF -> R.drawable.ic_timer_off to R.string.cd_timer_off
            TimerOption.THREE -> R.drawable.ic_timer_3s to R.string.cd_timer_3s
            TimerOption.TEN -> R.drawable.ic_timer_10s to R.string.cd_timer_10s
        }
        binding.btnTimer.setImageResource(timerIcon)
        binding.btnTimer.contentDescription = getString(timerCd)

        binding.btnGrid.setImageResource(
            if (state.isGridEnabled) R.drawable.ic_grid_on else R.drawable.ic_grid_off
        )
        binding.gridOverlay.isVisible = state.isGridEnabled

        binding.btnAspectRatio.text = when (state.aspectRatio) {
            CameraAspectRatio.RATIO_4_3 -> getString(R.string.aspect_4_3)
            CameraAspectRatio.RATIO_16_9 -> getString(R.string.aspect_16_9)
            CameraAspectRatio.RATIO_1_1 -> getString(R.string.aspect_1_1)
            CameraAspectRatio.FULL -> getString(R.string.aspect_full)
        }
        updatePreviewContainerSize(state.aspectRatio)

        binding.btnSwitchCamera.isVisible = state.canSwitchCamera

        // Countdown & shutter
        val countdown = state.countdownSecondsRemaining
        binding.countdownText.isVisible = countdown != null
        if (countdown != null) {
            binding.countdownText.text = String.format(Locale.getDefault(), "%d", countdown)
            binding.btnShutter.contentDescription = getString(R.string.cd_shutter_cancel)
            binding.shutterInner.setBackgroundColor(
                ContextCompat.getColor(this, R.color.accent_primary)
            )
        } else {
            binding.btnShutter.contentDescription = getString(R.string.cd_shutter)
            binding.shutterInner.setBackgroundResource(R.drawable.bg_shutter_inner)
        }
        binding.btnShutter.isEnabled = !state.isCapturing

        // Last photo thumbnail
        val thumb = state.lastSavedThumbnail
        if (thumb != null && state.lastSavedPhotoUri != null) {
            binding.btnLastPhoto.isVisible = true
            binding.btnLastPhoto.setImageBitmap(thumb)
        } else {
            binding.btnLastPhoto.visibility = View.INVISIBLE
        }

        // Reference overlay
        val overlay = state.overlay
        binding.referenceLoading.isVisible = overlay.isLoading
        binding.overlayControlsPanel.isVisible = overlay.hasReference

        if (overlay.hasReference) {
            binding.referenceOverlay.setReferenceBitmap(overlay.bitmap)
            binding.referenceOverlay.isVisible = overlay.isVisible
            binding.referenceOverlay.setTransformState(
                scale = overlay.scale,
                translationX = overlay.translationX,
                translationY = overlay.translationY,
                flipped = overlay.isFlipped,
                alphaValue = overlay.alpha,
                locked = overlay.isLocked
            )

            val percent = (overlay.alpha * 100f).roundToInt().coerceIn(10, 90)
            binding.opacityValueText.text = getString(R.string.overlay_opacity_label, percent)
            if (binding.opacitySlider.value.roundToInt() != percent) {
                binding.opacitySlider.value = percent.toFloat()
            }

            binding.btnLockOverlay.setImageResource(
                if (overlay.isLocked) R.drawable.ic_lock else R.drawable.ic_unlock
            )
            binding.btnLockOverlay.contentDescription = getString(
                if (overlay.isLocked) R.string.cd_unlock_overlay else R.string.cd_lock_overlay
            )

            binding.btnVisibilityOverlay.setImageResource(
                if (overlay.isVisible) R.drawable.ic_visibility else R.drawable.ic_visibility_off
            )
            binding.btnVisibilityOverlay.contentDescription = getString(
                if (overlay.isVisible) R.string.cd_hide_overlay else R.string.cd_show_overlay
            )
        } else {
            binding.referenceOverlay.setReferenceBitmap(null)
            binding.referenceOverlay.isVisible = false
        }
    }

    private fun onShutterClicked() {
        if (countdownController.isRunning) {
            cancelCountdownIfRunning()
            return
        }
        if (viewModel.uiState.value.isCapturing) return

        val delaySeconds = viewModel.uiState.value.timerOption.seconds
        if (delaySeconds > 0) {
            countdownController.start(
                seconds = delaySeconds,
                scope = lifecycleScope,
                onTick = { remaining -> viewModel.setCountdownRemaining(remaining) },
                onFinished = {
                    viewModel.setCountdownRemaining(null)
                    triggerCapture()
                }
            )
        } else {
            triggerCapture()
        }
    }

    private fun cancelCountdownIfRunning() {
        if (countdownController.isRunning) {
            countdownController.cancel()
            viewModel.setCountdownRemaining(null)
        }
    }

    private fun triggerCapture() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        performCapture()
    }

    private fun performCapture() {
        if (viewModel.uiState.value.isCapturing) return
        viewModel.setCapturing(true)

        val isFront = viewModel.uiState.value.lensFacing == CameraSelector.LENS_FACING_FRONT
        lifecycleScope.launch {
            val result = cameraController.capturePhoto(isFrontCamera = isFront)
            viewModel.setCapturing(false)

            result.onSuccess { uri ->
                val thumbSize = (52 * resources.displayMetrics.density).roundToInt()
                viewModel.onPhotoSaved(this@MainActivity, uri, thumbSize)
                showMessage(getString(R.string.photo_saved))
            }.onFailure { error ->
                val detail = error.localizedMessage ?: "Unknown error"
                showMessage(getString(R.string.photo_save_failed, detail))
            }
        }
    }

    private fun bindCameraIfPermitted() {
        if (!hasCameraPermission() || isCameraBound) return
        bindCameraWithLens(viewModel.uiState.value.lensFacing)
    }

    private fun bindCameraWithLens(lensFacing: Int) {
        if (!hasCameraPermission()) return
        val state = viewModel.uiState.value
        val flashMode = state.flashMode.cameraXMode
        val fullW = binding.rootContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val fullH = binding.rootContainer.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        cameraController.bind(
            lifecycleOwner = this,
            previewView = binding.previewView,
            requestedLensFacing = lensFacing,
            flashMode = flashMode,
            aspectRatio = state.aspectRatio,
            fullScreenWidth = fullW,
            fullScreenHeight = fullH,
            onBound = { capabilities ->
                isCameraBound = true
                viewModel.updateCapabilities(capabilities)
            },
            onError = { error ->
                isCameraBound = false
                val msg = if (error is IllegalStateException && error.message == "No camera available") {
                    getString(R.string.camera_unavailable)
                } else {
                    getString(R.string.camera_init_failed, error.localizedMessage ?: "Unknown error")
                }
                showMessage(msg)
            }
        )
    }

    private fun updatePreviewContainerSize(aspectRatio: CameraAspectRatio) {
        val rootW = binding.rootContainer.width
        val rootH = binding.rootContainer.height
        if (rootW <= 0 || rootH <= 0) {
            binding.rootContainer.post { updatePreviewContainerSize(aspectRatio) }
            return
        }

        val (targetW, targetH) = when (aspectRatio) {
            CameraAspectRatio.FULL -> rootW to rootH
            CameraAspectRatio.RATIO_1_1 -> {
                val side = kotlin.math.min(rootW, rootH)
                side to side
            }
            CameraAspectRatio.RATIO_4_3 -> fitAspect(rootW, rootH, 3, 4)
            CameraAspectRatio.RATIO_16_9 -> fitAspect(rootW, rootH, 9, 16)
        }

        val params = binding.previewContainer.layoutParams
        if (params.width != targetW || params.height != targetH) {
            params.width = targetW
            params.height = targetH
            binding.previewContainer.layoutParams = params
        }
    }

    private fun fitAspect(maxW: Int, maxH: Int, ratioW: Int, ratioH: Int): Pair<Int, Int> {
        val heightFromWidth = maxW * ratioH / ratioW
        return if (heightFromWidth <= maxH) {
            maxW to heightFromWidth
        } else {
            val widthFromHeight = maxH * ratioW / ratioH
            widthFromHeight to maxH
        }
    }

    private fun showFocusRing(x: Float, y: Float) {
        val ring = binding.focusIndicator
        val halfW = ring.width / 2f
        val halfH = ring.height / 2f
        val size = resources.getDimensionPixelSize(R.dimen.focus_ring_size) / 2f
        ring.x = x - (if (halfW > 0f) halfW else size)
        ring.y = y - (if (halfH > 0f) halfH else size)
        ring.animate().cancel()
        ring.alpha = 1f
        ring.scaleX = 1.2f
        ring.scaleY = 1.2f
        ring.isVisible = true
        ring.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(0f)
            .setDuration(700L)
            .withEndAction { ring.isVisible = false }
            .start()
    }

    private fun openInGallery(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.gallery_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showPermissionOverlay(showOpenSettings: Boolean) {
        binding.permissionOverlay.isVisible = true
        binding.btnOpenSettings.isVisible = showOpenSettings
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun showMessage(message: String) {
        Snackbar.make(binding.rootContainer, message, Snackbar.LENGTH_SHORT).show()
    }
}
