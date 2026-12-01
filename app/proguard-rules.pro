# Preserve CameraX configuration providers and annotations
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class * implements androidx.camera.core.CameraXConfig$Provider { *; }
-keepattributes *Annotation*
