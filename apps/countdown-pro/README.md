# Geo Countdown Pro Android v2.1.0

**Native Seconds-Only Countdown, Modern Floating Overlay, Automated Screen & Camera Capture and Intelligent Offline Session Tracking Edition**

Source project based on GeoCountdownPro v2.0.2. Application ID remains
`com.geo.countdown`, version code 5, version name 2.1.0. Native Java 17, min SDK 26,
compile/target SDK 35, Android Gradle Plugin 8.7.3. No Google or network dependencies.

## Install/build

1. Extract the entire ZIP. Open the **GeoCountdownPro** folder in Android Studio
   (the folder containing settings.gradle, build.gradle and app).
2. Install Android SDK Platform 35 and compatible Android build tools through SDK
   Manager; use JDK 17 for Gradle (Settings → Build Tools → Gradle).
3. Sync the project. This source archive preserves the original Gradle project
   structure; it does not contain a Gradle wrapper binary or Android SDK. Android
   Studio can use an installed Gradle 8.9 distribution compatible with AGP 8.7.3.
4. Build → Build Bundle(s) / APK(s) → Build APK(s), or use installed Gradle
   `gradle :app:assembleDebug` from the project directory.
5. Find the debug APK in app/build/outputs/apk/debug. Install on your own phone
   after authorizing USB debugging or using Android's install flow.
6. To update an existing installation without losing history, use the same
   package/signing certificate as the installed version. Do not uninstall or
   clear app data. If signatures differ, Android requires separate migration;
   uninstalling removes private app files.

## Seconds only

- The original exact BigInteger duration and deadline math remains; no fixed
  maximum duration, no hours/minutes conversion in the user interface.
- Type 50000, for example. The original ring displays 50000, 49999, 49998 … 0.
- Original presets (60, 300, 900, 3600), pause, resume, stop, reset, saved
  countdowns, alarm volume/duration, vibration, exact-alarm settings, battery
  settings, and deadline recovery remain.
- Only one countdown runs at a time. Start another only after confirming
  replacement. The previous session stays in the local history.
- Extremely long numbers are abbreviated in a constrained ring as in the prior
  version; the full seconds value is available in the main screen and history.

## Floating timer

1. Tap **Floating timer** in Timer, or enable it from Settings.
2. Grant Android's Display over other apps permission when prompted.
3. Start a countdown. The floating ring follows the active countdown on top of
   other apps. Drag using the GEO handle; release to snap to an edge.
4. Pause/resume and Stop directly from the expanded overlay. Open timer returns
   to the main app. Minus/plus toggles compact layout. X disables the overlay
   without stopping the countdown. Adjust size, opacity, lock, snap, ring color
   and light/dark appearance in Settings.
5. Some system surfaces and apps can hide overlays. Android may reposition or
   restrict an overlay on orientation changes and secure surfaces.

## Visual activity capture

In Settings enable **Capture screen on session events**, **Capture camera on
session events**, or both. Choose front/rear camera, output JPEG or PNG, image
edge cap, quality and optional timestamp watermark. Tap **Enable / stop capture**
while the app is visible and accept the disclosure, notification permission,
camera permission and/or Android screen sharing dialog. Wait for the visible
Geo visual documentation notification and ready status before starting the timer.
On Android 14+ the screen sharing picker may offer a single app or entire
display; choose entire display if you want captures across multiple apps.

The capture session is deliberately separate from the countdown service. It
uses native Android MediaProjection and Camera2 (no CameraX or external library).
The projection uses one consent token and one virtual display per consent;
content resize changes the existing surface/display. It consumes the screen
frames in memory and writes an image only for a requested event. Camera opens
for a still image, warms up briefly and closes afterward; no audio or video
recording. Camera is not opened from boot or a background broadcast.

| Event | Capture |
|---|---|
| START | Screen and/or camera, if opted in and armed |
| PAUSE | Same |
| RESUME | Same |
| COMPLETED | Same, followed by automatic disarm after requests settle |
| STOP, RESET | Optional switch; Stop disarms after requests settle |
| MANUAL | Settings action, armed active session required |

Capture is optional, initially disabled. Use the persistent notification's
**Stop capture** action or tap Enable / stop capture in the app. A system screen
sharing stop ends the capture session. Changing capture source while armed
requires re-arming. Restarting the device or OS killing the app does not
automatically resume capture consent. The countdown can still recover.
If capture options are selected but not armed, START asks before continuing
without images.

Each event is recorded when its timer state changes, independent of capture
success. Event time, capture time, and outcome are separate fields. Screen
capture uses a recent frame or waits briefly for a new frame. Camera warm-up,
hardware availability, OS scheduling and processing may introduce delay; rapid
events can be queued or rejected as stale/busy. A camera or screen request may
fail without stopping the timer. Images are never falsely claimed to have been
saved when permission, device, storage or frame availability prevents capture.
An OS-protected screen may be blank. Lock screen, sensitive apps, device policy
and Samsung/Android background controls can restrict capture. Capture is skipped
when the device is locked or its screen is off. No secure-content bypass.

## Offline history and documentation

- Existing SQLite tasks table is retained. Migration v1 → v2 adds events and an
  index; old title/details/sync columns remain as unused compatibility fields
  so the previous records are not destroyed. New sessions use seconds only.
- Old Google API configuration is removed locally; all network permissions,
  OAuth UI, workers, sync and dependencies are removed. Previously uploaded
  spreadsheet data is never modified by the new app.
- Each transition creates a unique event with ID, event kind, wall timestamp,
  remaining seconds and individual image status/path/capture timestamps.
  Interrupted old requests are marked interrupted on recovery.
- Open History. Search by duration/status/created date, reuse a saved duration,
  open an event timeline and view screenshot, camera image or both side by side.
  Tracked active time is calculated from recorded run/resume segments; the older
  pre-v2.1 period may lack event history.
- Export uses Android's system document picker. ZIP includes sessions.json,
  sessions.csv, index.html and available images. Standalone CSV/JSON/HTML
  contain event metadata; standalone HTML does not embed images.
- All durations and remaining values exported as decimal seconds strings;
  timestamps use device local zone with offset. No secret or cloud service.
- Delete old images (7, 30, 90 days or all) by explicit confirmation; event
  metadata remains. Optional automatic retention runs when the app is opened
  with capture off. Default is to keep all images.
- Settings backup/restore uses a local JSON document. It never restores capture
  permission, screen consent or an enabled camera/screen/overlay state.
- The app stores images in private internal files. An explicit export may
  contain sensitive material; keep it private. Uninstall/clear data deletes
  both the database and images. No Internet permission.

## Local validation

Run from the project root:
- `sh tests/run-math-tests.sh` (JDK 17+): syntax-parse native Java source, then
  compile and run exact timer math and session-event tests.
- `python3 tests/check_project.py` (Python 3): XML manifest/resource parsing,
  offline feature checks, SQLite migration fixture and event recovery defaults.

These checks are not an Android compilation or instrumentation test. In the
creation environment no Android SDK, Gradle, ADB, emulator or physical phone
was available. Run the manual acceptance list in TEST_ON_ANDROID.md, including
upgrade, orientation, notification, screen share and camera tests, before
treating this package as device-verified.
