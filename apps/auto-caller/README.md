# Geo Auto Caller 1.3.0 — Graphite / Champagne edition
Native Android Studio project • Java 17 • Android 10+ (API 29) • compile/target SDK 35 • AGP 8.7.3 / Gradle 8.9.

## What's changed from 1.2.0
- Removed the audio recording screen, microphone permission, recording classes, MP3 library and recording-related storage operations. Existing audio files created by an older installation are not deleted automatically.
- Redesigned the UI: graphite theme, champagne-gold accents, custom bordered cards and ripple buttons, new launcher icon, session dashboard, large countdown, countdown bar and attempt progress. Native Android widgets are retained; no additional UI dependency.
- Added a user-started `SessionService` (`phoneCall` foreground service type), ongoing notification with Cancel queue and Stop & end controls, bounded partial CPU wake lock during unanswered attempts and short queue transitions, and a persisted **Continue with screen locked** preference (on by default; shown again at session confirmation).
- The previous 100-number limit, searchable contact picker, Select visible, TXT import, speakerphone request, timeout and call controls remain. No batch/PowerShell setup scripts.

## Windows / Android Studio
1. Extract the ZIP into a **new folder** (for example `D:\AndroidProjects\GeoAutoCaller_v1.3.0`). Do not simply overlay the old project, because deleted recording classes would remain.
2. Open the extracted `GeoAutoCaller` folder directly in Android Studio (File > Open). No custom Windows setup script is required.
3. In Settings > Build, Execution, Deployment > Build Tools > Gradle, select Android Studio's embedded JDK/JBR (JDK 17 or compatible). Use Gradle 8.9. Install Android SDK Platform 35 if prompted.
4. Sync. The wrapper properties specify the official Gradle 8.9 distribution and SHA-256 checksum. The wrapper JAR and launcher scripts are not included; the official files could not be retrieved in this environment. If the IDE cannot sync from the wrapper properties, use a local Gradle 8.9 distribution in Gradle settings, or a verified Gradle 8.9 distribution from another Android project. Official download: https://services.gradle.org/distributions/gradle-8.9-bin.zip . No JAVA_HOME change is required when the Gradle JDK is configured in the IDE.
5. Build and run on a real phone with a SIM. APK output: `app/build/outputs/apk/debug/app-debug.apk`. Version code 4, application ID `com.geo.autocaller` unchanged. Installing over the existing app requires the same signing key; otherwise uninstall the old app first (its local settings will be lost).

## Use and background behavior
1. Set Geo Auto Caller as the default Phone app and grant call and notification permissions. Grant contacts permission when picking contacts. Notifications must stay enabled, including the Active calling session channel.
2. Choose one or more saved phone numbers, or import a TXT file and review a batch. Maximum **100 unique phone numbers per session**; one attempt per number, no automatic redial. Only call people expecting your calls.
3. Set the timeout (5–120 seconds). Enable Continue with screen locked in Session preferences if you want the confirmed queue to continue with screen off or while using another app. Tap Start selected calls and confirm the number of contacts and background mode.
4. The app starts a foreground phone-call service before placing the first call. Android Telecom and InCallService remain responsible for call state. The foreground-service notification displays the active session, attempt count and countdown. Use **Cancel queue** to stop automation but leave the current call alone, or **Stop & end** to also disconnect the tracked automated call. Lock-screen notification details depend on privacy settings; open the app if action buttons are not visible.
5. On no-answer timeout, the app requests disconnect of the tracked outgoing call. After Telecom confirms removal, the next selected number is attempted after 5 seconds, including with the screen locked if background mode is enabled and the OS allows the call. With background mode disabled, the current timeout still operates but no new automated call starts while the app is hidden/locked. An answered or manually ended call, unexpected state, lost dialer role or another call stops the queue. A call ending before timeout also stops the queue, as before. Voicemail may register as answered.
6. A partial CPU wake lock is held only during unanswered attempts and short transitions (bounded to 160 seconds per acquisition; released on connection, SIM selection, stop or service destruction). It does not keep the display awake. Calls requiring manual SIM selection may need you to open the app. Select a default calling SIM in Android if supported. The service never auto-starts at boot, never schedules new sessions, and does not restore an interrupted queue after process death. Swiping the task away is treated as a stop; force-stop, system termination and revoked permissions can also stop it.
7. The app shows only live-call controls if opened directly from the appropriate call notification over the lock screen. Ordinary workspace screens require unlock. Notification display and full-screen incoming alerts depend on system settings.

## TXT import and call controls
- Use the system document picker for UTF-8 TXT, one number per line or comma/semicolon separated. Normalization, duplicate filtering and invalid/emergency number checks are retained. No fixed import count limit; memory is the practical limit. Enter a 1-based starting row and review up to 100 numbers. For the next batch, enter e.g. 101 and explicitly confirm a new session. No unattended advance across batches.
- Speakerphone is requested at outgoing call start using `TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE`; Android/carrier/OEM routing can override the request. Existing speaker/earpiece controls remain. Manual dialer has no timeout. Incoming call answer/decline, hold, mute, end and DTMF controls remain.
- No internet permission, contact upload or microphone capture. Queue and logs are in memory; timeout and background preference are local. No recording files are generated by this release.

## Samsung / Android battery settings
If Android suspends the session when locked, verify the default Phone app role, notification channel and permissions first. On Samsung devices, the available paths are typically Settings > Apps > Geo Auto Caller > Battery > Unrestricted, and Settings > Battery (or Battery and device care) > Background usage limits > Never sleeping apps. Labels and availability differ by One UI version. These are optional user-controlled settings; the app does not request battery-optimization exemptions or bypass Android policy. Background dialing is best effort and can be restricted by the device, carrier or Android version. No guarantee of uninterrupted operation after system termination or force stop.

## Validation and device test checklist
- Java 17 parser syntax check, XML parse and archive integrity were checked in the development environment. No Android SDK build, APK install, UI rendering on a real phone, or SIM call testing was performed here.
- Test upgrading with the same signing key. Verify no microphone permission, no recording buttons, no MP3 dependency and no new audio files.
- Verify default dialer grant/denial, notifications granted/disabled, 21/100/101 contacts, TXT import and batch review, and speakerphone routing.
- Use two consenting contacts. Set a short timeout, enable background mode, confirm Start and lock the phone. Verify timeout, notification updates, the 5-second transition, and the next call. Answer the second call and verify the countdown and queue stop without disconnecting it.
- Test screen-off with background mode disabled, cancel from notification during dialing and gap, Stop & end, manual hang-up, incoming call, busy/declined call, SIM selection, role change, task swipe and force-stop. Verify no automatic restart and wake-lock release after the session.
- Test locked call controls, text scaling, dark dialog contrast, rotation and Android 15 system bar insets. Existing dialer remains intentionally minimal (not a full replacement for all OEM features). Restore the usual Phone app through Android Settings after testing if desired.
- Carrier charges may apply. Exact receiving-phone ring time and race behavior are not guaranteed; countdown is based on Android dialing/connecting state.

Android references:
- https://developer.android.com/develop/connectivity/telecom/dialer-app
- https://developer.android.com/develop/background-work/services/fgs/service-types#phone-call
