# Pure Java app with zero third-party dependencies.
# Android components (MainActivity, CaptionService, AdbVpnService, Updater$InstallResult)
# are automatically kept by AAPT2 from AndroidManifest.xml.

# Keep line numbers for readable crash reports without inflating APK size.
-keepattributes SourceFile,LineNumberTable

# AdbPairClient uses reflection on Android < 12 to access platform Conscrypt.
-dontwarn com.android.org.conscrypt.**
