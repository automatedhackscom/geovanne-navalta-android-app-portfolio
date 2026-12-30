# Geo Smart Text Scanner v1.1.0

**Advanced Intelligent OCR, Smart Document Processing, Multilingual Recognition & Professional Text Management Edition**

Developed for Geovanne Navalta. Based on the uploaded v1.0.0 Android Studio project; original application ID, Java architecture, CameraX, bundled Latin ML Kit, existing edit/capture/pause/torch/new/export/share/autosave flows and session directory are retained. The original ZIP remains untouched.

## Build and install (Windows / Android Studio)

1. Extract this ZIP to a normal writable folder. Open the inner `Geo_Smart_Text_Scanner` folder (contains `settings.gradle`).
2. Use Android Studio with JDK 17, Android SDK Platform 35 and Android SDK Build Tools 35.x. Gradle wrapper 8.12 and Android Gradle Plugin 8.7.3 are included/configured; the wrapper downloads Gradle if not cached. SDK location is configured by Android Studio; do not copy another machine's local.properties.
3. Connect to the Internet for the first dependency sync. Additional bundled ML Kit OCR libraries increase the app size. Wait for Gradle sync.
4. In PowerShell from the project root:

   ```powershell
   .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
   ```

   APK output after successful build: `app\build\outputs\apk\debug\app-debug.apk`.
5. On a Samsung Galaxy A16 5G, enable Developer options and USB debugging if installing from Android Studio; accept the device authorization. Or transfer the debug APK and install using Android's normal package installer. Enable camera permission only when needed.
6. An in-place upgrade from v1.0.0 retains existing sessions IF the signing key matches and Android permits the upgrade. Use the same debug/release signing configuration; **do not uninstall the previous version before exporting valuable sessions**, because uninstall removes private files. Version code is 2; package ID is unchanged.

## Quick use

- **Point at text:** automatic scanning waits for 3 similar frames and a one-second acceptance cooldown by default. The base interval is 500 ms, adaptive by default.
- **Capture:** manually append a frame even if it repeats earlier text. Manual capture is allowed when paused.
- **Pause:** stops new live OCR work (not only result appending). Tapping the editor pauses scanning for safe editing. Resume manually.
- **Area:** drag a region over the preview; only OCR lines whose centers fall inside the selected area are included. Tap Clear area to reset. Pinch to zoom, tap to focus, Flip switches cameras, Light uses device flash, and Exposure opens the device-supported compensation range.
- **Settings:** OCR script, scan interval, stability, confidence %, adaptive/battery options, boxes, scroll mode, cleanup, paragraph mode, document detection, perspective correction, backups, theme, translation Wi-Fi condition.
- **Document correction:** turn on Detect bright document boundary / Perspective correction in Settings. For a single imported image, enabling correction opens draggable four-corner adjustment. Batch import automatically uses detected corners when reliable. A yellow outline is the auto-detected live document; green rectangles mark OCR lines. Original image is used if no reliable quadrilateral is detected.
- **Import images:** use Android's system picker to select one or several images (up to 100). Import is sequential; Cancel import keeps completed pages. Imported pages deliberately preserve repetitions.
- **Editor tools:** find/replace, clipboard, cleanup, paragraph reconstruction, text-to-speech, translation, folder assignment, backup restore and diagnostics. Undo/Redo covers manual edits and appends.
- **History:** search names, folder labels, and recognized text. Open an earlier session or explicitly confirm deletion. Folders are logical labels, not external filesystem directories.
- **Export:** select TXT, PDF, DOCX, CSV, JSON or complete backup ZIP, then choose a save location. Share uses Android's share sheet for plain text.
- **Offline translation:** choose source and target language. First use requires downloading language models (Wi-Fi by default); text translation happens on-device after the model is present. No translation API key is required. OCR itself uses bundled models once the app is installed.

## Data and privacy

The app stores editable UTF-8 session files in app-private storage using the original GeoScan naming convention and Android AtomicFile. The last session preference is migrated automatically. Additional folder labels and one periodically refreshed backup snapshot per session are stored privately. Export backup ZIP before uninstalling or changing signing keys. Local snapshots are not cloud backup; no account or background upload is added. Export ZIP includes plain text session contents, folder labels and available snapshots; treat it as sensitive.

Model downloads require Internet permission. Android TTS is supplied by the installed device engine; voice availability and network behavior depend on that engine. Diagnostics retain bounded operational events without OCR text during the current activity instance.

## Validation status

- Pure Java host regression: **46 assertions passed**; the original two merge cases are included.
- Java syntax parsing: all production and JUnit sources parsed using Java 17 source level.
- XML and sample TXT-related export verification: see validation logs.
- Android Gradle assemble, JUnit execution through Gradle, lint, resource linking, emulator and physical device testing: **NOT VERIFIED**. This environment has no SDK or cached Gradle, and network access to the Gradle distribution was unavailable. No updated APK is shipped and no installability guarantee is implied.
- No stale debug APK, build directories, local SDK paths or machine caches from the original archive are included.

See `docs/FEATURE_MATRIX.md`, `docs/DEVICE_TEST_CHECKLIST.md`, `docs/CHANGELOG.md` and `validation/` for details. Run the host regression separately with JDK 17+:

```powershell
java validation/HostRegression.java
```
