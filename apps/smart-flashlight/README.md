# Geo Smart Flashlight — v1.0.1

A native Android Studio Java project for configurable LED flashlight automation.
Package: `com.geo.smartflashlight` | Java 17 | Android API 23–36 | target SDK 36

## Compatibility patch v1.0.1

AGP 8.10.0 and Gradle 8.11.1 replace the incompatible AGP 8.13.2 / Gradle 8.13 combination. Java 17, compile SDK 36, target SDK 36 and all existing application logic are unchanged. This matches Android Studio versions that report a maximum supported AGP of 8.10.0. Use File > Open to open this fresh extracted project, and let Gradle sync complete.

## Quick install (optional test APK)

1. Extract this ZIP.
2. In the `GeoSmartFlashlight/prebuilt/` folder, find `GeoSmartFlashlight-v1.0.1-debug.apk`.
3. Transfer it to your own Android device, open it and use Android's normal installation flow. Android may ask you to allow installation from the file manager.
4. Open the app, select a mode, set the desired parameters, and tap **Start automation** or **Turn flashlight on**. Grant Camera permission. Notification permission is recommended for the persistent stop action and reboot reminder.

This is an independently assembled, locally debug-signed APK (not a production release), built from the included source with Android SDK platform 36, aapt2, javac and D8. The debug signing key is intentionally not distributed. This APK uses the same debug signing key as the original v1.0.0 prebuilt APK. Upgrading that APK preserves settings. An independently signed Android Studio build may require uninstalling the test APK first, which removes saved settings. No physical-device installation has been performed here.

## Open in Android Studio (recommended for development)

1. Extract the ZIP, then open the **GeoSmartFlashlight** directory (the folder containing `settings.gradle` and `app/`) in Android Studio.
2. Use Android Studio's embedded Gradle JDK or an installed JDK 17 or later compatible with Gradle 8.11.1.
3. In SDK Manager install Android SDK Platform 36 and Android SDK Build-Tools 35.0.0. Let Android Studio create `local.properties` for your local SDK installation.
4. Allow Gradle sync to fetch Android Gradle Plugin 8.10.0 and Gradle 8.11.1. The official Gradle wrapper and a distribution checksum are included.
5. Select a real Android device with a flashlight. Run the app using Android Studio, or build a debug APK from **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
6. Command line on Windows: `gradlew.bat :app:assembleDebug`. macOS/Linux: `./gradlew :app:assembleDebug`.
7. Output: `app/build/outputs/apk/debug/app-debug.apk`.

Internet is needed for the *first Gradle sync* to obtain build dependencies. The app itself works offline; it does not request INTERNET permission.

## Features

| Mode | Operation |
| --- | --- |
| Manual | Turns on the flashlight until stopped or protection/timer triggers. |
| Darkness sensor | Turns on after the configured low-light threshold and delay; turns off after the higher threshold and delay. |
| Daily schedule | Activates within a recurring local-time window, including overnight. |
| Countdown | Keeps the torch on for a user-defined duration. |
| Blink | Separate ON/OFF intervals, 1–3600 seconds each. |
| SOS | Repeating three short, three long, three short signal. |
| Shake to toggle | Shake detection with sensitivity and cooldown. |
| Motion activation | Accelerometer movement activates the torch for the configured hold. |
| Schedule + darkness | Both time window and stable darkness must match. |
| Custom rules | Multiple editable rules using time, darkness, motion, and minimum battery conditions; ON/OFF actions. All matching conditions are ANDed; matching OFF rules take priority. |

Other features:
- Native dark UI with status, ambient lux (in sensor modes), battery, and remaining timer.
- Intensity control (Android 13 or later and hardware with more than one supported torch strength level); otherwise fixed intensity.
- Session timer works in all modes: 0 = no time limit, or 1–31,536,000 seconds.
- User-started foreground service, persistent notification with stop action, optional partial wake lock.
- Low-battery cutoff (5–95% configurable); severe thermal/battery heat cutoff at 48°C.
- Automatic local settings storage, and optional notification after a reboot if the previous session was active.
- No camera preview, photos, videos, accounts, cloud services, advertising, network traffic, or root access.

## Recommended initial darkness configuration

- Dark threshold (ON): 10 lux.
- Bright threshold (OFF): 80 lux.
- Dark delay: 3 seconds.
- Bright delay: 5 seconds.
- Minimum 8-second dwell after each dark/bright state transition.
- Keep the ambient sensor uncovered and adjust thresholds for your environment. Because phone flashlight reflections can influence its light sensor, no app can guarantee elimination of self-triggered changes in all environments.

## Samsung / locked screen setup

- Start automation while the app is open and visible.
- Turn on **Locked-screen monitoring** to request a partial wake lock. This consumes extra battery. The foreground service continues independently of the visible Activity.
- In system Settings > Apps > Geo Smart Flashlight > Battery, review available background settings for the app (the exact labels differ across Samsung/Android versions). Consider Unrestricted only if needed, and monitor battery drain.
- Grant notification permission on Android 13+ to keep the stop action and reboot reminder visible.
- Test by selecting Manual, setting a 60-second timer, starting it, locking the screen and checking that the LED stops after the duration.
- Repeat with the Darkness sensor and Daily schedule modes on your device.

## Known limitations

- A flashlight and ambient light sensor are hardware-dependent. A phone without a sensor cannot run sensor-dependent modes. Android 13+ hardware may or may not allow intensity steps.
- The schedule and countdown are evaluated by the running foreground service, **not** exact alarms that independently launch a stopped app. Android Doze and vendor battery controls can delay execution or stop the service, even when the wake-lock option is enabled.
- Modern Android restricts starting camera-type foreground services from the background, including reboot. After restart, the app posts a resume reminder when allowed; a user must open it and start the session again. The app does not bypass force-stop or camera-use restrictions.
- Another app using the camera may make the flashlight temporarily unavailable. The service displays this state and retries when available. Stop automation before taking over the flashlight via system Quick Settings.
- Changes made in the UI while a session is active apply to the **next** session. Stop it first, adjust settings, then restart.
- Blink/SOS shows a warning before start. Flashing lights can be harmful to photosensitive people; never aim at people, traffic or drivers.
- Motion/accelerometer detection is movement of the phone itself, not motion of people around the phone.
- The service is intended for user-initiated sideload/development use. Google Play submissions need review of foreground service policy, permissions, declarations and app listing, in addition to device tests.
- Android runtime and Samsung Galaxy A16 5G physical-device compatibility have not been verified. The test APK has been checked for package identity, API levels, resource compilation, DEX conversion and cryptographic APK signature only.
- The original version’s full Gradle build was blocked by dependency resolution in this workspace. For this compatibility patch, AGP and its Gradle wrapper were changed using the official compatibility matrix. The included APK was assembled with official Android build tools, not Gradle. An internet-enabled Android Studio installation is still required to confirm full Gradle sync/build.

## Source layout

```
GeoSmartFlashlight/
  app/src/main/
    AndroidManifest.xml
    java/com/geo/smartflashlight/
      MainActivity.java
      LightService.java
      TorchHardware.java
      Engine.java
      SettingsStore.java
      BootReceiver.java
    res/
  gradle/wrapper/
  tests/
  prebuilt/
  build.gradle
  settings.gradle
  gradlew
  gradlew.bat
```

## Regression tests

From the project root with a full JDK:
```bash
mkdir -p test-classes
javac --release 17 -d test-classes app/src/main/java/com/geo/smartflashlight/Engine.java tests/EngineTest.java
java -cp test-classes EngineTest
```
Windows CMD can use `mkdir test-classes` and the same two Java commands.
See `tests/engine-test-results.txt` and `tests/VALIDATION.md`.

## Permission explanations

- CAMERA + FLASHLIGHT: Android torch API access, no image capture.
- FOREGROUND_SERVICE + FOREGROUND_SERVICE_CAMERA: keep a user-started active lighting session running when the activity is minimized.
- POST_NOTIFICATIONS: active service controls and reboot reminder.
- WAKE_LOCK: optional locked-screen monitoring; the lock is released when the session ends.
- RECEIVE_BOOT_COMPLETED: notify the user to manually resume an interrupted session.
