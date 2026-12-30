# FaceGuard Cam v1.0.0

Native Android Studio project (Java 17, package `com.geo.facecam`) na ginawa gamit ang **GeoCountdownPro v2.0.2** bilang reference sa istraktura, Gradle configuration (`AGP 8.7.3`, `compileSdk 35`, `minSdk 26`), adaptive icons, dark navy / mint UI design system, local-first SQLite history, at JDK 17 `SourceCheck` test suite.

## Mga Pangunahing Feature

- **Real-time Face Detection (On-Device)**: Gamit ang **Google ML Kit Face Detection (`16.1.7`)** na tumatakbo nang direkta sa device (walang internet o cloud upload na kailangan).
- **Auto-Record on Face Detection**: Kapag naka-ON ang **AUTO: ON**, agad na nagre-record ng MP4 video ang camera sa oras na makita ang mukha (gamit ang **CameraX `1.4.1`** `VideoCapture<Recorder>`).
- **Modern Dark Navy + Mint UI**:
  - **Camera Tab**: Rounded viewfinder card na may glowing corner-bracket face reticle (`FaceOverlayView`), pulsing status pill (`ARMED`, `FACE LOCKED`, `REC • AUTO FACE`, `COOLDOWN`), live face counter, recording timer, circular shutter button, front/back lens switch, at rear torch toggle.
  - **Recordings Tab**: Offline SQLite history (`RecordingStore`) na may KPI summary (Clips, Auto count, Total duration) at action buttons (**Play**, **Share**, **Delete**).
  - **Settings Tab**: Duration target (5s, 10s, 15s, 30s, 60s, o Continuous habang nakikita ang mukha), cooldown timer, face size sensitivity, audio toggle, Full HD 1080p / HD 720p quality, overlay toggle, keep-screen-on, at permission status.
- **Local Storage**: Direktang sine-save ang mga video sa `Movies/FaceGuardCam` gamit ang `MediaStore`.

## Paano I-build sa Android Studio

1. I-extract ang `FaceGuardCam_v1.0.0.zip`.
2. Buksan ang **FaceGuardCam** folder sa **Android Studio**.
3. Gamitin ang **JDK 17**, **Android SDK Platform 35**, at hayaan ang Gradle Sync na i-download ang CameraX at ML Kit dependencies.
4. Pindutin ang **Build > Build APK(s)**. Ang debug APK ay lalabas sa:
   `app/build/outputs/apk/debug/app-debug.apk`
5. Sa unang pagbukas ng app, i-grant ang **Camera** (at opsyonal na **Microphone**) permission.

## Automated Checks (JDK 17+)

Mula sa root directory ng project:

```sh
java tests/SourceCheck.java
```

## Istraktura ng Project

- `app/src/main/java/com/geo/facecam/MainActivity.java` — Modern 3-tab UI, CameraX preview/analysis/recording, ML Kit face detection.
- `app/src/main/java/com/geo/facecam/FaceOverlayView.java` — Animated glowing corner-bracket reticle overlay (may front-camera mirroring).
- `app/src/main/java/com/geo/facecam/TriggerLogic.java` — Pure-Java auto-recording decision engine (may cooldown at grace period).
- `app/src/main/java/com/geo/facecam/RecordingStore.java` — Local-first SQLite history ng mga naitalang video.
- `app/src/main/java/com/geo/facecam/Prefs.java` — SharedPreferences helper para sa lahat ng settings.
- `tests/SourceCheck.java` & `tests/TriggerLogicTest.java` — Syntax check at unit tests.
