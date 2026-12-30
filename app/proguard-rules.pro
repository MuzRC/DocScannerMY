# Kekalkan model data & utiliti DocScannerMY
-keep class com.muzrc.docscannermy.data.** { *; }

# ML Kit Document Scanner & Text Recognition
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# CameraX
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# Kotlin Coroutines
-dontwarn kotlinx.coroutines.**
