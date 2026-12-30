# Validation and acceptance checklist

## Performed in authoring environment
- Java 17 syntax parsing of all 9 Java compilation units via JDK compiler parser: PASS. This is not Android symbol resolution or actual APK compilation.
- All 6 XML resources/manifests parsed for well-formedness: PASS. This is not Android resource linking.
- Bundled portal JavaScript parsed with Node --check: PASS.
- Wrapper JAR SHA-256 matches Gradle official release checksum for 8.11.1; distribution pinned to official SHA-256.
- Gradle wrapper launch attempted. It reached the distribution download then failed: java.net.UnknownHostException: services.gradle.org. Android SDK is not installed in this environment. Consequently no APK, no instrumentation tests, and no Samsung hardware validation are claimed.
- Project ZIP archive checked for integrity and expected files.

## Run after first Gradle sync
1. Run gradlew.bat :app:assembleDebug (or gradlew :app:assembleDebug on Mac/Linux). Resolve any dependency or SDK downloads. Install generated debug APK from app/build/outputs/apk/debug/.
2. On Android 13+ deny and grant Nearby Wi-Fi/notification permissions. Verify local hotspot failure displays actual reason and app remains usable.
3. On host turn on LocalOnlyHotspot, scan QR with second phone, ensure SSID/password match. Verify no Internet on local-only hotspot.
4. Start host server on the correct interface, verify browser URL opens. Test wrong pairing code, pairing and new-device notification.
5. Pair a second native receiver, background/lock its screen, send normal/high/urgent messages. Verify notification permission, sound settings, inbox and delivery/read distinction. Confirm browser only receives while page/network available.
6. Create individual, selected group and broadcast messages; disconnect a receiver, queue message, reconnect and confirm delivery.
7. Share an image, an ordinary file, and a link; confirm only chosen authenticated receiver can download, size limit enforced; set local transfer quota/rate and test quota rejection.
8. Block/revoke a paired device and close pairing, verify messaging access denied and note Android Wi-Fi remains connected.
9. Verify single/daily/recurring schedules and rule AND/OR matching, cooldown, battery protection and idle shutdown while service active; test timing after app backgrounding.
10. Verify CSV/JSON exports via SAF. Confirm tokens/profile passwords and private internal paths absent.
11. Test Wi-Fi diagnostics, traffic chart, profile QR, quick settings tile, widget, stop notification and boot monitoring restore/reminder.
12. On a stock non-root phone, verify privileged tether buttons disabled and system hotspot settings open. On a separately authorized system image with TETHER_PRIVILEGED and Android 16, test API tether branch carefully. Never expect automatic privilege elevation on retail devices.

## Official API references
- https://developer.android.com/reference/android/net/wifi/WifiManager
- https://developer.android.com/reference/android/net/TetheringManager
- https://developer.android.com/build/releases/past-releases/agp-8-10-0-release-notes
- https://gradle.org/release-checksums/
