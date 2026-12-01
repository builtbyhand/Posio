<p align="center">
  <a href="https://github.com/builtbyhand/Posio">
    <img src="docs/icon.png" alt="Posio Logo" width="100" height="100" style="border-radius: 20px;">
  </a>
</p>

<div align="center">

# Posio

### Native Android pose-guide camera app. Import any reference photo, align your pose over a live translucent overlay, and capture clean sensor-only photos — built natively with Kotlin, XML ViewBinding, and CameraX.

<br/>

<a href="#quick-start"><img src="https://img.shields.io/badge/Docs-Quickstart-111111?style=for-the-badge&logo=gitbook&logoColor=white" alt="Docs"></a>
<a href="https://github.com/builtbyhand/Posio"><img src="https://img.shields.io/badge/Source-GitHub-111111?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Source"></a>
<a href="https://github.com/builtbyhand/Posio/issues"><img src="https://img.shields.io/badge/Community-Issues%20%26%20Feedback-111111?style=for-the-badge&logo=github&logoColor=white" alt="Issues"></a>

<a href="#quick-start"><img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024%2B)-2E7D32?style=for-the-badge&logo=android&logoColor=white" alt="Android"></a>
<a href="#project-structure"><img src="https://img.shields.io/badge/UI-XML%20ViewBinding%20%2B%20Material%203-111111?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3"></a>

<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square" alt="License"></a>
<img src="https://img.shields.io/badge/Camera-CameraX%201.7.0-4285F4?style=flat-square" alt="CameraX 1.7.0">
<img src="https://img.shields.io/badge/Compile%20SDK-37-black?style=flat-square" alt="Compile SDK 37">
<img src="https://img.shields.io/badge/Network-Zero%20Internet%20Permission-2E7D32?style=flat-square" alt="Zero Internet Permission">

</div>

> [!IMPORTANT]
> **Overlay-Free Capture Guarantee:** The reference pose overlay (`ReferenceOverlayView`) is a UI-only Android `View` placed above `PreviewView`. It is **never** passed to CameraX (no `OverlayEffect`, `CameraEffect`, or `ViewPort` compositing). Photos are captured exclusively via CameraX `ImageCapture.takePicture(...)` from the camera sensor pipeline—never via screenshots, `View.draw()`, `PixelCopy`, or `PreviewView.getBitmap()`. The reference image can never appear in a saved photo.

---

## Posio Overview

**Posio** is a minimal, camera-first Android app designed to help people frame and match poses effortlessly. Instead of switching back and forth between a gallery reference and the camera, Posio places your chosen reference photo directly over the live camera preview at adjustable opacity—while guaranteeing the saved JPEG contains only the real camera shot.

Built with **Kotlin**, **XML ViewBinding**, **Material 3**, and **CameraX 1.7.0**, Posio runs 100% offline with zero analytics, zero third-party image libraries, and zero internet permissions.

### Key Capabilities

- **Translucent Pose Overlay** — Import any image (`JPEG`, `JPG`, `PNG`, etc.) via the Android Photo Picker (`PickVisualMedia`), displayed over the live preview at 40% default opacity (adjustable from 10% to 90%).
- **Interactive Transform & Touch Lock** — One-finger drag to position, two-finger pinch to scale (`0.3x–4x`), horizontal mirror flip, show/hide without losing placement, and a lock toggle that passes pinch-to-zoom and tap-to-focus through to the camera.
- **All Aspect Ratios** — Switch seamlessly between `4:3`, `16:9`, `1:1`, and `Full` screen framing, synced across `PreviewView`, `GridOverlayView`, and `ImageCapture` via CameraX `UseCaseGroup` + `ViewPort`.
- **Complete Camera Controls** — Back/front camera switching (with mirrored front-camera saves matching preview), flash cycling (`Off` / `Auto` / `On`), rule-of-thirds grid, self-timer (`Off` / `3s` / `10s`) with cancellable countdown, and a quick-view thumbnail of the last shot.
- **Off-Thread Image Decoding** — Downsamples reference images to screen resolution with `BitmapFactory` and applies EXIF orientation via `ExifInterface` off the main thread.
- **100% Offline & Private** — Reference images are never copied or persisted across restarts, and the app declares no `INTERNET` permission.

<br>

<div align="center">
  <pre>
┌─────────────────────────────────────────────────────────────────────────────────┐
│                                     Posio                                       │
│              Import Pose ➔ Align Live Preview ➔ Capture Clean Shot             │
├───────────────────────────────┬─────────────────────────────────────────────────┤
│  📷 CameraX Pipeline          │  🖼️ UI-Only Pose Overlay                        │
│   • Preview + ImageCapture    │    • ReferenceOverlayView (above PreviewView)   │
│   • UseCaseGroup + ViewPort   │    • Matrix drag, pinch (0.3x–4x), flip, alpha  │
│   • Sensor-only MediaStore    │    • Touch pass-through when locked             │
├───────────────────────────────┼─────────────────────────────────────────────────┤
│  🎛️ Framing & Timing          │  🔒 Privacy & Lifecycle                         │
│   • 4:3, 16:9, 1:1, Full      │    • Zero INTERNET permission                   │
│   • Rule-of-thirds grid       │    • State retained in ViewModel only           │
│   • 3s / 10s self-timer       │    • Proper pause/resume camera release         │
└───────────────────────────────┴─────────────────────────────────────────────────┘
  </pre>
</div>

---

## Capture & Overlay Flow

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant Picker as System Photo Picker
    participant Loader as ReferenceImageLoader
    participant Overlay as ReferenceOverlayView (UI Only)
    participant Camera as CameraController (CameraX)
    participant Saver as PhotoSaver (MediaStore)

    User->>Picker: Tap Import Reference
    Picker-->>Loader: Return Image URI
    Loader->>Overlay: Downsampled, EXIF-oriented Bitmap
    User->>Overlay: Drag, Pinch, Flip, Adjust Opacity (10%–90%)
    User->>Overlay: Tap Lock (Pass touches to camera)
    User->>Camera: Pinch-to-Zoom / Tap-to-Focus / Tap Shutter
    Camera->>Saver: ImageCapture.takePicture (Sensor Output Only)
    Saver-->>User: Save POSIO_yyyyMMdd_HHmmss.jpg to Pictures/Posio
```

---

## Core Features

### 1. Pose Reference Overlay
- **System Photo Picker:** Uses `ActivityResultContracts.PickVisualMedia(ImageOnly)` with no storage-read permission required.
- **Gestures & Controls:** Drag, pinch-scale (`0.3x–4x`), opacity slider (`10%–90%`), horizontal flip, visibility toggle, clear, and lock/unlock.
- **Configuration Resilience:** Overlay URI, decoded bitmap, alpha, transform, flip, visibility, and lock state are preserved in `MainViewModel` across configuration changes and cleared on app restart.

### 2. Camera & Aspect Ratios
- **Aspect Ratios:** `4:3`, `16:9`, `1:1`, and `Full` screen powered by CameraX `UseCaseGroup` and `ViewPort` (`FILL_CENTER` inside an aspect-matched viewport).
- **Front & Back Lenses:** Automatic fallback on single-camera devices; front-camera photos set `ImageCapture.Metadata.isReversedHorizontal = true` so saved selfies match the preview.
- **Extras:** Flash cycling (hidden when active lens has no flash unit), rule-of-thirds grid, and `3s`/`10s` self-timer.

### 3. Saving & Gallery
- **MediaStore Output:** Saves JPEGs as `POSIO_yyyyMMdd_HHmmss.jpg` in `Pictures/Posio` (`RELATIVE_PATH` on API 29+, `WRITE_EXTERNAL_STORAGE` on API 24–28).
- **Instant Preview:** Displays a corner thumbnail of the last captured photo; tapping opens it in the system gallery.

---

## UI Showcase

<p align="center">
  <img src="docs/Screenshots/1.png" alt="Posio Screenshot 1" width="16%" style="border-radius: 8px; margin: 4px;" />
  <img src="docs/Screenshots/2.png" alt="Posio Screenshot 2" width="16%" style="border-radius: 8px; margin: 4px;" />
  <img src="docs/Screenshots/3.png" alt="Posio Screenshot 3" width="16%" style="border-radius: 8px; margin: 4px;" />
  <img src="docs/Screenshots/4.png" alt="Posio Screenshot 4" width="16%" style="border-radius: 8px; margin: 4px;" />
  <img src="docs/Screenshots/5.png" alt="Posio Screenshot 5" width="16%" style="border-radius: 8px; margin: 4px;" />
  <img src="docs/Screenshots/6.png" alt="Posio Screenshot 6" width="16%" style="border-radius: 8px; margin: 4px;" />
</p>

---

## Quick Start

### Prerequisites
- Android SDK with **API 37** installed (`local.properties` pointing to `$HOME/Android/Sdk`)
- **JDK 17+**

### Building from Source

```bash
# Build debug APK
./gradlew assembleDebug

# Run Android Lint
./gradlew lint

# Build R8-minified release APK
./gradlew assembleRelease
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

---

## Permissions & Privacy

| Permission | Scope | Purpose |
| :--- | :--- | :--- |
| `CAMERA` | Runtime (All APIs) | Live camera preview and photo capture |
| `WRITE_EXTERNAL_STORAGE` | Runtime (`maxSdkVersion="28"`) | Saving JPEGs to `Pictures/Posio` on Android 7.0–9.0 |

- **No `INTERNET` permission** — Posio cannot send data over the network.
- **No storage-read permission** — Reference images are accessed strictly via the system Photo Picker URI.

---

## Project Structure

```text
Posio/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── DECISIONS.md
├── README.md
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/mizan/posio/
        │   ├── MainActivity.kt              # Permission flow & UI wiring
        │   ├── MainViewModel.kt             # Camera, timer, aspect ratio & overlay state
        │   ├── camera/
        │   │   ├── CameraController.kt      # CameraX UseCaseGroup, ViewPort, zoom & focus
        │   │   └── PhotoSaver.kt            # Sensor-only ImageCapture -> MediaStore
        │   ├── overlay/
        │   │   ├── ReferenceOverlayView.kt  # Custom ImageView: drag, pinch, flip, alpha, lock
        │   │   └── ReferenceImageLoader.kt  # Off-thread downsampled decoding & EXIF rotation
        │   └── ui/
        │       ├── GridOverlayView.kt       # Rule-of-thirds Canvas grid
        │       └── CountdownController.kt   # Self-timer coroutine countdown
        └── res/
            ├── layout/activity_main.xml
            ├── drawable/                    # Vector icons & shapes
            ├── values/                      # strings, colors, themes, dimens
            └── mipmap-*/                    # Adaptive & fallback launcher icons
```

---

## Open Source & Licence

Posio is free and open-source software licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for full details.
