GEO WIFI DETECTOR v1.2.0 — Android Studio update

Based on the working Geo Studio Demo v1.0.0. The original package ID,
Gradle 8.9, AGP 8.7.3, Java 17, compile SDK 35, target SDK 34 and minimum
SDK 24 remain unchanged. Version code 3. The original counter and its
SharedPreferences data remain accessible via the original counter demo button.

RECOMMENDED UPDATE (existing project):
1. Close the project in Android Studio. Back up the entire existing project.
2. Extract this ZIP into a temporary directory, then copy the CONTENTS of its
   GeoAndroidStudioDemo folder into your existing GeoAndroidStudioDemo folder.
   Allow overwrite. Do not delete local.properties, .idea, .gradle or .git,
   gradle/wrapper/gradle-wrapper.jar, or your signing keys. This update contains
   no file deletions. Do not accidentally create a nested project folder.
3. Open the existing root project in Android Studio. Sync Gradle if prompted.
4. Run on your physical Android device or use Build > Generate APKs.
   Output: app/build/outputs/apk/debug/app-debug.apk.
5. Install over the old debug app using the same signing key. App ID is unchanged.
   Do not uninstall first if you wish to preserve the counter data.
6. Turn on Wi-Fi and device Location; tap Scan nearby Wi-Fi. Grant precise
   location while using the app. Android 12+ requires selecting Precise.
7. Tap a result to view details. Filters and sorting do not trigger scans.

SCAN NOTES:
- Uses public WifiManager APIs; no Internet permission, background scanning,
  passwords, packet capture or automatic network connections.
- Results may be cached. Check the scan status and last-seen age. Android may
  throttle requests (on Android 9+ generally four foreground scans per two
  minutes). The app does not bypass this limit. It stops waiting after 25 seconds.
- Only frequencies visible to the device hardware are available. An emulator
  generally cannot scan the real nearby networks. Use a physical phone.
- Signal percentage is a heuristic, not link speed or physical distance.
- Security labels summarize advertised capabilities, not an independent audit.
- Requires precise location for Wi-Fi scan results even on Android 13+.
- Original counter still available via bottom button.

FRESH PROJECT ONLY: the official Gradle wrapper binary is not bundled, same
as v1.0.0. Reuse the existing working wrapper JAR or download from:
https://raw.githubusercontent.com/gradle/gradle/v8.9.0/gradle/wrapper/gradle-wrapper.jar
Save as gradle/wrapper/gradle-wrapper.jar. Verify official checksum at
https://gradle.org/release-checksums/ . Install API 35 and Build Tools 34.0.0.
No external builder is required. For Play distribution, review current target
SDK and privacy requirements and use your own release signing configuration.

Official API references:
https://developer.android.com/develop/connectivity/wifi/wifi-scan
https://developer.android.com/reference/android/net/wifi/ScanResult

Testing: source/XML checks and host-side helper tests; Android APK build and
physical-device Wi-Fi behavior require testing in Android Studio.

V1.2.0 UPDATE (versionCode 3)
Overwrite the existing project as above; no removals. Preserve your working
wrapper JAR and local configuration. Gradle, SDK, app ID and permissions
are unchanged. New features:
1. Scan dashboard (band breakdown, RSSI summaries, hidden and named SSIDs).
2. Channel occupancy bars (observed primary-channel AP counts, not airtime).
3. 2.4 GHz 1/6/11 recommendation using estimated weighted spectral overlap.
4. Persistent BSSID favorites, filter and removal management.
5. Optional foreground auto scan every 60 seconds; stops when paused.
6. Session signal graph (60 unique samples per BSSID; up to 256 tracks).
7. Advertised security overview, legacy/open/unknown labels.
8. Connected Wi-Fi details (device-reported link rates, IPv4, DHCP info).
9. Comparison of two recent updated nonempty scan snapshots.
10. CSV export using Android's document picker; no storage permission.

All analyses operate on device-reported results; results may be cached and
hardware/Android permissions can limit fields. History/comparison are in-memory
and reset when the activity is recreated; favorites survive normal restarts.
Auto scan is OFF by default and does not bypass Android throttling. Manual
scan requests can still be throttled. CSV exports all current results, not
just filters; identifier strings are escaped against common spreadsheet formula
injection. User selects destination, which may be a cloud document provider.
No Internet permission, additional library, background service, or network
probing. Existing counter and existing scan functions remain accessible.

Build verification: host-side analytics tests and structural checks; actual
APK build and Wi-Fi behavior require your Android Studio and physical phone.
