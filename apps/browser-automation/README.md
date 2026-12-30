# Geo Android Browser Automation v3.0.0

A native Java Android Studio project and on-device browser automation workspace. This release builds upon Geo Android Browser Automation v2.0.1 AGP Fix. The application ID, previous JSON action names, legacy saved workflow key, and examples remain compatible. Old app-specific screenshots are listed alongside new private captures.

## Build and install (Windows / Android Studio)
1. Extract the complete ZIP. Open the **GeoAndroidAutomation** folder (the folder containing settings.gradle) in Android Studio.
2. Install Android SDK Platform 36 in SDK Manager. Use JDK 17 for the Gradle JDK. Set Gradle to use the included wrapper.
3. Sync and select the app configuration, then Run on a phone/emulator or choose Build > Build Bundle(s) / APK(s) > Build APK(s).
4. CLI equivalent: `gradlew.bat assembleDebug` on Windows, or `./gradlew assembleDebug` on Linux/macOS. Expected APK: `app/build/outputs/apk/debug/app-debug.apk`.

| Component | Version |
| --- | --- |
| Android Gradle Plugin | 8.10.0 (kept for the user's IDE compatibility) |
| Gradle distribution | 8.11.1 with pinned official SHA-256 |
| Java source/target | 17 |
| compileSdk / targetSdk | 36 / 36 |
| minimum SDK | 26 (Android 8.0) |
| app ID | com.geo.automation |
| versionCode / versionName | 4 / 3.0.0 |

A genuine Gradle 8.9 bootstrap JAR (official published matching SHA-256) is bundled to launch the pinned Gradle 8.11.1 distribution. Gradle wrapper launch scripts and configuration are included. No additional setup batch file, remote server, or third-party app dependency. Initial Gradle/SDK sync needs network access. Android Studio may offer to upgrade AGP; keep 8.10.0 if your IDE only supports that version. Installing over a prior APK requires the same signing key.

Official compatibility references:
- https://developer.android.com/build/releases/agp-8-10-0-release-notes
- https://developer.android.com/build/releases/about-agp
- https://gradle.org/release-checksums/

## Workspace
- **Browser:** HTTPS, URL/search bar, back/forward/reload, up to eight shared-session tabs, home, bookmarks/history, find, zoom, desktop layout, stop loading, share URL, site data cleanup.
- **Workflow:** JSON editor and action-specific form builder, validation/formatting, view/edit/reorder/duplicate/delete steps, named local library (up to 50), template workflows, import/export documents.
- **Run controls:** run, pause/resume, single-step, stop, progress, configurable step delays, timeout and repetitions (1–100); automatically pauses when app moves to background. An in-flight page action cannot be rolled back.
- **Inspector:** list DOM elements, copy a CSS selector, highlight an element, add click/text extraction actions.
- **Recorder:** explicitly start/stop to capture trusted user click selectors; does not record typed values. Navigation-triggering clicks can be missed because the document changes.
- **Activity:** time-stamped log, recent run history (30), variables, observed resource requests, app-private viewport captures with preview/export/delete, and document exports.
- **Privacy:** HTTPS main navigation, default TLS certificate rejection, mixed-content blocked, file/content URL access disabled, third-party cookies off, no Android JS bridge, no root or accessibility permission, no background automation. Site tabs share cookies.

## JSON action reference (40 commands)
Group | Actions and fields
--- | ---
Navigation | goto (url), reload, back, forward, newPage, switchPage (index, zero-based), closePage (current)
Interaction | click, doubleClick, fill, type (append), press (synthetic key event), check, uncheck, focus, scrollIntoView, selectOption (CSS selector; value where applicable)
Waiting | wait (ms), waitForSelector, waitForHidden (selector); scroll (y, pixels)
Reading | textContent, innerText, html, inputValue, isVisible, isEnabled, count (selector), getAttribute (selector/name), title, url, extractTable (selector), extractLinks
Verification | assertText (selector/value), assertVisible (selector), assertCount (selector/value), assertVariable (name/value)
Variables | setVariable (name/value), saveAs (optional result name), valueFrom (saved name), `${name}` substitution in URL/selector/value
Evidence | screenshot, evaluate (code, synchronous webpage JavaScript)

Optional per-step `timeoutMs` (250–120000) and `delayMs` (0–60000) override run settings. `wait` supports 0–60000 ms. Max 1000 steps per workflow, 8 tabs, 100 repetitions. Values are cleared per repetition. Extracted data remains in current run variables until the next run or app closes; export explicitly if needed.

The synchronous `evaluate` subset retains `Geo.title()` and `Geo.locator(selector).textContent()`, `.count()`, `.click()`, `.fill(value)`. This is webpage-local JavaScript, not the Playwright Node SDK. Custom evaluate commands can access page-visible information, so review all imported workflows.

## Quick start
1. Open the Browser tab and verify https://example.com.
2. Open Workflow > Templates > Website smoke test, then Validate.
3. Tap Run. The browser displays the actions, progress, assertion and screenshot.
4. Open Activity to inspect execution logs, current variables and captures.
5. Try the existing `examples/advanced.json` or new `examples/data-extraction.json` via Import.
6. Create a named workflow using Library; Save is the legacy current-workflow slot.
7. Export JSON, logs, report, variables or PNG into a location you choose using Android's document picker.

## Boundaries and testing
- Designed for authorized browser testing and repetitive tasks, not stealth or CAPTCHA/security bypass. Synthetic DOM clicks and keyboard events are not trusted hardware events; websites may ignore them. No guarantee of compatibility with login providers or bot-detection systems.
- No real Playwright/Selenium runtime, headless mode, Chromium CDP, separate session profiles, native application control, extension engine, background scheduled execution, video recorder, response bodies or complete HAR. Cross-origin iframes and shadow DOM are not automatically traversed.
- Data such as screenshots, workflows, history, variables, and exported logs can contain private website information. No typed value recording; normal browser history is local. Explicitly stored workflow values are not a password vault; don't embed sensitive credentials. Android may destroy the app process when backgrounded; a run or pending document export is not persisted.
- The downloadable package is a **source project**, not a compiled or signed APK. Java syntax, XML/JSON parsing, wrapper checksum and simulated engine checks passed in the generation environment. Full Android Gradle compilation, visual QA, installation, and real WebView/device testing still require Android Studio/SDK. See QA_REPORT.md.

## Manual release checklist
- Sync with AGP 8.10.0 / SDK 36 / JDK 17 and assembleDebug.
- Install on Samsung Galaxy A16 5G (or API 26–36 emulator). Check portrait, landscape, keyboard and edge-to-edge layout.
- Run existing and new examples. Test Run, Pause, Resume, Step, Stop; repeated runs; invalid URL, failed selector/assertion; reload, tab management and load failures.
- Test stored v2 workflow migration, local named library, JSON import/export, screenshots including v2, report and network exports.
- Test recording, inspector and bookmark/history tools with a static authorized page. Verify site data cleanup and app background auto-pause.
