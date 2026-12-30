GEO STUDIO DEMO v1.0.0 — Android Studio native project

1. Extract this ZIP. Open the GeoAndroidStudioDemo folder (not app/).
2. IMPORTANT: The official Gradle wrapper binary could not be bundled in this environment.
   Download the official JAR from:
   https://raw.githubusercontent.com/gradle/gradle/v8.9.0/gradle/wrapper/gradle-wrapper.jar
   Save as gradle/wrapper/gradle-wrapper.jar in the project.
   Official SHA-256: 498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17
   https://gradle.org/release-checksums/
   Android Studio can use wrapper properties directly. The CLI launchers are not required
   for IDE builds. If needed, use the official Gradle 8.9 scripts from the same tagged repo.
3. In Android Studio SDK Manager install Android API 35 and Build Tools 34.0.0.
4. Set Gradle JDK to 17 (or compatible JDK 21). Select wrapper distribution.
5. File > Open, choose this folder, trust after review, then sync Gradle.
6. Run app on emulator or connected phone. Test counter and reset. Count persists locally.
7. Build > Generate App Bundles or APKs > Generate APKs (menu label varies).
   Debug output: app/build/outputs/apk/debug/app-debug.apk
8. AAB/release requires your own signing key and current Play target SDK compliance.
   This is a local test demo (target SDK 34), not Play-ready production software.

No external app builder, no custom BAT/PowerShell, no third-party app dependencies.
Source and XML checked statically; actual Android compilation not verified here.
