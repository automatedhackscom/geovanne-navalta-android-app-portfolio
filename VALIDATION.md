# Validation

- 17 distinct Android source archives: ZIP CRC and path checks passed.
- 93 preserved original source/configuration files: SHA-256 and XML checks passed.
- 49 Java source files parsed with Java 17 language mode on the available Java 21 runtime; no syntax errors.
- Archived standalone regression suites for countdown calculations, game engine, flashlight engine, camera zoom/dimensions, and viewport geometry are included. Run `bash tests/run-core.sh` for their assertions.
- No full Android SDK/Gradle build, APK installation, emulator or physical-device verification was performed. Dependencies/binary assets may be missing by design.
- GPS is represented by documentation only. Automated calling, SMS and browser automation are represented by presentation resources only; sensitive services were not published.
- The original ZIPs in the owner's private library remain unchanged.
