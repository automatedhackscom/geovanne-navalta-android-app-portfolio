# Release validation — v3.0.0 (2026-12-19)

## Completed checks
- Original v2.0.1 AGP Fix ZIP inspected and extracted.
- Application ID, existing command names, Gradle plugin 8.10.0, Gradle distribution 8.11.1, old examples, and previous workflow preference retained.
- Three Android Java source units parsed successfully with JDK compiler API using Java 17 source/target flags.
- Workflow/Runner compiled against isolated host-side API fixtures, then tested using a deterministic simulated main-thread scheduler and WebView response. All 40 action names validated, 29 generated JavaScript programs parsed in Node, HTTPS/URL rejection and variable substitution tested.
- Simulated runner passed repetition, step, pause/resume, stop, missing-selector timeout and JavaScript-error scenarios.
- XML resources and manifest, all example JSON files and ZIP integrity checked.
- Wrapper bootstrap JAR opens, contains GradleWrapperMain, and its SHA-256 matches Gradle's published 8.9 wrapper checksum. The distribution points to Gradle 8.11.1 and pins its official binary-only checksum.
- Test harness in qa/ uses stand-in Android/JSON classes only; it is deliberately outside app/src and is not included in the APK.

## Not completed
Android SDK / platform android.jar, installed Gradle distribution and emulator were not available in the generation environment. No actual Android compile, APK build, install, runtime WebView test, or on-device visual verification was performed. The source checks are not an Android build or Playwright integration test. Run the manual release checklist in README.md before relying on production automation.
