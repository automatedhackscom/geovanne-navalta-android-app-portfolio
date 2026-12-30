# Geo Neon Blocks — v1.0.0

Native Android Studio Java project for an original, offline falling-block puzzle with a premium neon arcade appearance. Not affiliated with or licensed by the Tetris brand. All visual effects are drawn by Android Canvas; all audio effects are original synthesized WAV files. No accounts, ads, network requests, or runtime permissions.

## Open and build on Windows / Android Studio

1. Extract the ZIP into `D:\AndroidProjects\GeoNeonBlocks` (or your preferred folder). Open the folder containing `settings.gradle` using Android Studio > File > Open.
2. Install Android SDK Platform 35 using Tools > SDK Manager. The project uses Android Gradle Plugin 8.7.3, Gradle 8.9, Java 17, minSdk 23 (Android 6.0) and targetSdk 35. Android Studio's embedded JDK 17 or a compatible newer JDK can be used for Gradle; Java source/target is 17.
3. **Gradle distribution:** This ZIP includes the Gradle build configuration but not the Gradle wrapper JAR or Gradle distribution. If Android Studio does not resolve Gradle automatically, download and extract Gradle 8.9 from https://gradle.org/releases/ and set its local directory in File > Settings > Build, Execution, Deployment > Build Tools > Gradle. Choose the compatible Gradle JDK and sync. An internet connection is required for the initial SDK/plugin dependencies.
4. Select an Android device/emulator and click Run. To create a debug APK, use Build > Build App Bundle(s) / APK(s) > Build APK(s) (wording varies by Android Studio version). Output: `app/build/outputs/apk/debug/app-debug.apk`.
5. Optional: once Gradle 8.9 is available locally, run `gradle wrapper --gradle-version 8.9` in the project root to create the conventional wrapper scripts/JAR, then use `gradlew.bat assembleDebug`.

## Gameplay

- Classic 10×20 falling-block field, seven-piece shuffled bag, three upcoming pieces, hold slot and landing preview.
- Left/right buttons move the active piece; press and hold for repeat. Soft drop moves it downward; hard drop locks it immediately. Rotate clockwise or counterclockwise. Hold swaps the piece once per lock.
- Touch the field to rotate, drag horizontally to move, drag down to soft drop, flick down quickly to hard drop, swipe up to hold.
- Score: soft drop +1/cell; hard drop +2/cell; one to four cleared rows earn 100/300/500/800 × level, plus consecutive-clear combo bonuses. Level increases every 10 lines; falling speed increases up to a minimum interval of 65 ms. This is a custom ruleset with basic wall kicks rather than an exact competitive SRS implementation.
- Pause/resume, restart, replay, mute, system haptic feedback, and locally persisted best score. Active play pauses on loss of focus or backgrounding. In-progress games are not saved across process termination.
- Beveled 3D-style blocks, smooth active-piece motion, press animations, line flash, particle bursts, screen shake, level-up alerts and original arcade sound effects. The blocks use 2.5D Canvas shading, not a polygonal 3D engine.

## Source structure

- `Engine.java` — platform-independent gameplay and scoring.
- `GameView.java` — responsive Canvas layout, game loop, touch/gesture handling, effects.
- `MainActivity.java` — fullscreen portrait window and activity lifecycle.
- `Sounds.java` — Android SoundPool and original WAV resources.
- `tests/EngineTest.java` — independent Java 17 engine tests.

## Test without Android SDK

From the project root (Windows CMD, JDK 17+):

```cmd
mkdir engine-test-out
javac --release 17 -d engine-test-out app\src\main\java\com\geo\neonblocks\Engine.java tests\EngineTest.java
java -cp engine-test-out com.geo.neonblocks.EngineTest
```

The engine was tested with 3,161 passing assertions, including seeded randomized games, scoring, bag, rotations, boundaries, hold, line clear and level progression. The Android SDK/Gradle distribution and emulator were unavailable in the creation environment, so an Android APK build, device rendering, touch interaction and audio playback have not been verified. The ZIP contains source code rather than a prebuilt APK.
