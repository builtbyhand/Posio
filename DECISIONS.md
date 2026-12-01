# Posio Architectural Decisions

- `PreviewView.ScaleType.FILL_CENTER` inside an aspect-ratio-sized `previewContainer` paired with CameraX `UseCaseGroup` and `ViewPort` (`4:3`, `16:9`, `1:1`, `Full`), so preview framing always matches the captured JPEG aspect ratio without compositing any UI overlay.
- Front-camera captures set `ImageCapture.Metadata.isReversedHorizontal = true` so saved selfies match the mirrored live preview.
- `MainActivity` is locked to `portrait` in `AndroidManifest.xml` for consistent camera UI ergonomics; `OrientationEventListener` updates `ImageCapture.targetRotation` so photos held in landscape are still tagged upright.
- `ReferenceOverlayView` uses `ScaleType.MATRIX` (`imageMatrix`) rather than View-level `scaleX`/`translationX` so touch coordinates stay in stable screen space during drag and pinch gestures.
- Added `androidx.constraintlayout:constraintlayout` for the bottom shutter bar so the shutter stays centered regardless of thumbnail visibility.
- Added `androidx.exifinterface:exifinterface` to read and apply EXIF orientation when decoding reference images off the main thread.
- Set `compileSdk = 37` and `targetSdk = 37` (latest stable Android SDK installed in the build environment) with `minSdk = 24`.
- Used AGP `9.5.0` with Gradle `9.6.0` and built-in Kotlin support instead of the legacy `org.jetbrains.kotlin.android` plugin.
- Included PNG fallback launcher icons in `mipmap-mdpi` through `mipmap-xxxhdpi` alongside `mipmap-anydpi-v26` adaptive icons for API 24–25 compatibility.
- Tap-to-focus configures `FocusMeteringAction` with `FLAG_AF or FLAG_AE` and a 3-second auto-cancel duration.
