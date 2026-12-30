# Changelog

## 1.1.0 — 2026-12-29
- Version code 2; same package `com.geo.smarttextscanner`, min SDK 24, target and compile SDK 35.
- Gradle wrapper/AGP versions carried from supplied project. Added four script OCR dependencies, on-device translation and ExifInterface.
- Original TextMerger.newLines API and implementation maintained; exact-match optimization and conservative >4096 character guard added.
- Expanded MainActivity with lifecycle-aware camera, document/ROI transforms, multi-image pipeline, file history, editor, language options and diagnostics.
- Added separate pure-Java processing, quad detection, undo, export formats and Android adapters. Original session data files are compatible.
- Material 3 UI, system/light/dark themes, edge-to-edge insets, and Settings.
- Source release: no reused or stale APK. Gradle build was attempted but blocked by unavailable distribution/network and SDK. See validation logs.

Original v1.0.0 ZIP remains separate and unmodified.
