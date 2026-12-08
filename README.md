# Time Camera — Phase 2

This archive contains the complete Phase 1 foundation plus Phase 2 CameraX preview/controller implementation.

## Open and build
1. Extract the ZIP.
2. Open the `TimeCamera-Phase2` folder in Android Studio.
3. Sync Gradle and install Android SDK Platform 36 if prompted.
4. Run the `app` configuration on a camera-capable Android device.

Build verification is pending; this archive has not been compiled in this environment.
The Gradle wrapper is not included. Use Android Studio's Gradle integration or generate a wrapper locally.

## Build via GitHub Actions (tanpa Android Studio)
1. Upload ISI folder ini (bukan ZIP-nya) ke root repository GitHub, branch `main`. Pastikan folder `.github/` ikut ter-upload.
2. Buka tab Actions > "Build Time Camera APK" > Run workflow.
3. Unduh `TimeCamera-Debug-APK` dari bagian Artifacts.

Workflow memakai Gradle 9.5.0 langsung (bukan `./gradlew`) karena AGP 9.3.0 mensyaratkan Gradle >= 9.5.0.

## Phase 2 features
- CameraX Preview binding with lifecycle ownership
- Runtime detection of front/rear cameras and flash
- Runtime zoom and exposure capability discovery
- Pinch-to-zoom and tap-to-focus/metering
- Camera lens switching when both lenses exist
- 4:3 and 16:9 aspect ratio strategy
- Light Liquid Glass focus indicator and preview status UI

## Project
- Namespace / application ID: `com.time.camera`
- Minimum SDK: 24
- Compile / target SDK: 36
