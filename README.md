# Geovanne Navalta — Android Studio Projects

Complete source-project editions recovered from the original Android Studio release archives. Each directory is a standalone Android Studio project, with its own app module, build configuration, native Java source, resources and original documentation. These replace the previous partial samples.

**Developer:** [Geovanne Navalta](https://geovannenavalta.com/)

## Projects

| Project | Original version | Preserved archive files |
|---|---:|---:|
| [FaceGuard Cam](apps/faceguard-cam/) | 1.0.0 | 21 |
| [Geo Auto Caller](apps/auto-caller/) | 1.3.0 | 16 |
| [Geo Countdown Pro](apps/countdown-pro/) | 2.1.0 | 32 |
| [Geo Dynamic UI](apps/dynamic-ui/) | 1.0.1 | 28 |
| [GeoFlow](apps/geoflow/) | 2.0.4 | 54 |
| [Geo GPS](apps/geogps/) | 1.3.0 | 8 |
| [Geo Neon Blocks](apps/neon-blocks/) | 1.0.0 | 24 |
| [Geo Android Browser Automation](apps/browser-automation/) | 3.0.0 | 31 |
| [Geo Android Studio Demo](apps/studio-demo/) | 1.0.0 | 15 |
| [Geo AppShare](apps/appshare/) | 2.0.0 | 31 |
| [Geo Camera Recorder](apps/camera-recorder/) | 1.2.2 | 32 |
| [Geo Remote Control](apps/remote-control/) | 1.2.5 | 43 |
| [Geo SMS Automation](apps/sms-automation/) | 1.1.0 | 20 |
| [Geo Smart Flashlight](apps/smart-flashlight/) | 1.0.1 | 25 |
| [Geo Smart Text Scanner](apps/smart-text-scanner/) | 1.1.0 | 40 |
| [Geo WiFi Detector](apps/wifi-detector/) | 1.2.0 | 18 |
| [Geo WiFi Hotspot Manager](apps/wifi-hotspot-manager/) | 1.0.0 | 29 |

## Build and validate

Open the individual project directory in Android Studio. Use the SDK and AGP specified by its Gradle configuration. Some original archives do not include a wrapper; follow their documented Gradle setup. Run local source validation with `python3 tests/verify.py`, `java tests/ParseJava.java apps` and `bash tests/run-core.sh`.

Original implementation is preserved. A prebuilt APK, recipient-list example and generated DOCX were excluded; Geo GPS uses an example-invalid server URL in place of the live endpoint. Per-project publication notes identify the exact differences. APK builds and physical Android device tests were not performed here.

## Individual source downloads

Each ZIP was CRC-tested and every file compared against the corresponding currently published source directory using Git blob hashes. APK binaries are not included.

- [appshare.zip](downloads/appshare.zip) — 33 files
- [auto-caller.zip](downloads/auto-caller.zip) — 18 files
- [browser-automation.zip](downloads/browser-automation.zip) — 33 files
- [camera-recorder.zip](downloads/camera-recorder.zip) — 34 files
- [countdown-pro.zip](downloads/countdown-pro.zip) — 34 files
- [dynamic-ui.zip](downloads/dynamic-ui.zip) — 30 files
- [faceguard-cam.zip](downloads/faceguard-cam.zip) — 23 files
- [geoflow.zip](downloads/geoflow.zip) — 56 files
- [geogps.zip](downloads/geogps.zip) — 10 files
- [neon-blocks.zip](downloads/neon-blocks.zip) — 26 files
- [remote-control.zip](downloads/remote-control.zip) — 45 files
- [smart-flashlight.zip](downloads/smart-flashlight.zip) — 27 files
- [smart-text-scanner.zip](downloads/smart-text-scanner.zip) — 42 files
- [sms-automation.zip](downloads/sms-automation.zip) — 22 files
- [studio-demo.zip](downloads/studio-demo.zip) — 17 files
- [wifi-detector.zip](downloads/wifi-detector.zip) — 20 files
- [wifi-hotspot-manager.zip](downloads/wifi-hotspot-manager.zip) — 31 files

Verify the downloaded files using [SHA256SUMS](downloads/SHA256SUMS.txt).
