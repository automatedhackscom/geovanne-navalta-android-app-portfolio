# Geo WiFi Hotspot Manager 1.0.0

Native Android Studio **source project**, not a precompiled APK. Written in Java 17; AGP 8.10.0, Gradle 8.11.1, minSdk 26, compileSdk/targetSdk 36. Native Android views and bundled local browser receiver. ZXing core is the only external app dependency (for QR codes).

## Setup in Android Studio (Windows 11)
1. Extract the ZIP. Open the **GeoWiFiHotspotManager** folder (the one containing settings.gradle).
2. In Android Studio SDK Manager, install Android SDK Platform 36 and Android SDK Build-Tools 35.0.0 or the version requested by AGP. Install Android platform-tools.
3. Use Gradle JDK 17 (or a compatible Android Studio JBR). Sync with Gradle files. Internet access is necessary for the first sync to download official Gradle and dependencies.
4. Connect the Samsung Galaxy A16 5G (USB debugging) or an Android 8+ physical phone. Select **app**, then Run. For local installable APK: Build > Generate App Bundles or APKs > Generate APKs; or run gradlew.bat assembleDebug in the project directory.
5. On first use, grant Nearby Wi-Fi Devices (Android 13+) or Location (Android 8–12), plus Notifications (Android 13+). Older Android versions may also need Location turned on. If the phone aggressively kills apps, review app battery settings, without disabling device-wide security.

## Host mode
- Open Home > Start background monitor. The service has a permanent notification with a Stop action.
- To share internet on an ordinary phone: open Android internet hotspot settings and enable Mobile Hotspot. Geo is the management interface, not a replacement system tethering service.
- For offline local communications: Start local-only hotspot. Android generates the SSID/password; use Show local hotspot credentials & QR. LocalOnlyHotspot does not forward Internet.
- Choose interface & start server. Select the private IPv4 of the hotspot network (not another LAN/VPN interface). On the client, the hotspot gateway IPv4 is normally the intended host. Server port 8787. Open status and copy pairing code.
- On another connected device, install this same app or open the browser URL shown on the host. Pair with the code and desired display name. The host registry shows paired clients only. Use the Devices page to select, rename, revoke, group, or quota registered clients.
- Messages allows broadcast or selected recipients, titles, text, links, attachments, priority, sound, saved templates, future scheduling and repeated messaging. Offline queue is local on the host and expires when capped history is pruned.

## Receiver mode
- Enter the host's private IPv4, pairing code and your display name in the Receiver page. Pair and start receiving.
- Receiver polls over local Wi-Fi, approximately every 3 seconds; Android scheduling, Wi-Fi association and permissions determine actual delivery. It saves messages then acknowledges delivery to the host. Selecting Acknowledge sends the explicit read receipt.
- Open the Inbox to download an attachment using Android's document picker or send a reply. Notifications use native Android channels with sound configurable in system settings (including user-defined sounds where supported).
- Browser: open http://HOST:8787/ on the connected device, enter pairing code. Keep the browser page open; browser/OS may throttle or suspend inactive pages. Browser uses in-page messaging, not native background push. Session history is capped and lasts for that browser tab session.
- For a phone without mobile data or Internet, connection may be marked "No internet." Keep the Wi-Fi association. Where Android supplies multiple networks, native receiver tries the Wi-Fi Network explicitly. OEM client isolation or Android network restrictions may still prevent connectivity.

## Automation
The foreground service evaluates conditions roughly every 3 seconds. Use a single condition or AND/OR pair with cooldown. Rules trigger when the condition becomes true and re-arm after it becomes false.
- Schedules: Daily time HH:mm; use Start local hotspot or Stop local hotspot.
- Battery percentage, battery temperature, charger state, number of paired receivers, paired receiver idle duration, or device-wide traffic threshold.
- Warn then stop sends a local notice and stops the app's local hotspot after 60 seconds.
- Pairing code rotation, custom announcements and host notifications.
- Emergency guard can stop app-local hotspot at chosen battery/temperature threshold.
- Scheduled messages are checked while the monitor is alive. Missed one-shot/recurring schedule sends one instance when monitoring restarts (no backfill flood). Boot restore is opt-in/best effort, falls back to a reminder if Android refuses service start. Does not restore server address automatically or resume the receiver without action.

## Permissions and limitations
- Internet hotspot controls are system-managed. No Android default-app role for hotspot. Android 16 public tethering API branch requires real system-granted TETHER_PRIVILEGED and can still fail due to carrier/OEM policies. Stock installation cannot grant it. Shizuku/root indicator screen is read-only; no elevated bridge, root commands, kernel modification, or firmware replacement is provided.
- Wi-Fi device list and access policies cover **Geo messaging registrations**, not every connected Wi-Fi client. Block/whitelist restricts messaging and local file downloads, not Internet or Wi-Fi access. Local file quotas are reserved bytes per accepted download (including interrupted downloads); throttle is per file stream, not per-device Internet speed or aggregate stream shaping.
- TrafficStats is device-wide sampled throughput and total byte counters, not per-client or an Internet speed test. Minute samples and hourly roll-ups only cover periods when service is active; no historical backfill. Approximate hourly rollups are used for 7/30-day views.
- Profiles are saved references and QR credentials; actual SSID/password/band/DNS/client limits are applied manually in Android Settings on stock phones. Pairing code rotation is distinct from Wi-Fi password rotation.
- Channel view uses cached Wi-Fi scans if permitted. DNS/TCP diagnostics report TCP connection tests, not ICMP packet loss.
- No arbitrary captive portal injection or silent notification on unpaired devices. Browser UI must be opened voluntarily. No FCM/cloud backend. Android notification priority and sound ultimately obey OS notification channel and DND settings.
- Host and receiver modes are opt-in. Boot restoration is best effort; foreground service can be stopped by user, OS or vendor. Do not rely on this app for guaranteed emergency notification delivery.
- Security: private IPv4 binding, random 192-bit pairing codes and per-receiver tokens, no public Internet listener, pair attempt throttling, recipient authorization, bounded requests, no arbitrary server file paths, explicit HTTP-only link validation, local app-private storage and redacted report export. **Local HTTP is not TLS or end-to-end encrypted.** Use a trusted password-protected Wi-Fi network only; no valuable or confidential messages on untrusted networks. Close pairing after intended devices join; revoking a token is not a network-level block. No personal data or telemetry is sent to a cloud service.
- Files may be up to 10 MB each, stored in private local storage. Clear app storage to remove local data and stored files. Report export deliberately omits tokens/passwords and internal file paths, but messages and device names remain private content.
- Limits: 300 registrations; default 30, adjustable. Up to 2,000 sent/received records, 200 scheduled messages, 500 rules, 100 groups/templates/profiles and 744 hourly buckets. These bounds are intentional for storage and processing on a phone.

## Project layout
- MainActivity.java: native dashboard, paired clients, composer, inbox, rules, reports, profile vault and capability UI.
- HotspotService.java: foreground service, Android LocalOnlyHotspot reservation, gated API-36 tether request, monitor, scheduler, automation and native notification channels.
- Data.java: synchronized app-private persistent registry, message queues, receipts, quota reservation, rollups and settings.
- LocalServer.java: private LAN HTTP server and authenticated endpoints.
- ReceiverClient.java: local Android receiver transport.
- NetworkTools.java: interfaces, Wi-Fi QR formatting, password generation and diagnostics.
- HotspotTile.java / HotspotWidget.java / BootReceiver.java: shortcuts and boot fallback.
- assets/portal.html: local browser client served by host, no external assets.
- FEATURES.md: status of all 50 originally proposed items.
- VALIDATION.md: static verification and on-device test matrix.
