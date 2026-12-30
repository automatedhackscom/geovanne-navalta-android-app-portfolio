# Geo AppShare v2.0.0 — Direct Wi-Fi Install

Native Android Studio Java project with a new preferred **Pair & install** workflow for local phone-to-phone installation. No standalone APK, split ZIP or downloaded file is created by direct mode on either phone: the sender reads its existing installed package parts in place and streams them over TLS into the receiving Android PackageInstaller session. Android still requires APK-format signed package bytes internally; this is not an alternative package format, not ADB, and cannot bypass OS security.

The original vault, Bluetooth ZIP sharing, browser/file Wi-Fi export, search, sorting and history remain as explicitly selected legacy/backup features.

## Build on Windows

- Android Studio with AGP 8.10.0 support (chosen to match Geo's reported Studio limit).
- Gradle JDK 17 (or a compatible newer JDK; Java source/target level 17).
- Android SDK Platform 36, SDK Build-Tools 35.0.0, Android SDK Platform-Tools.
- Minimum Android 8.0 (API 26); compile/target Android 16 (API 36).
- Gradle wrapper 8.11.1; no third-party runtime libraries.
- Internet access is needed for the first Gradle/SDK dependency download, but not app-to-app local transfers.

1. Extract the ZIP.
2. In Android Studio, open the **GeoAppShare** folder containing settings.gradle.
3. Set Gradle JDK to 17 in File > Settings > Build, Execution, Deployment > Build Tools > Gradle.
4. Install missing SDK platforms/components through SDK Manager and let Gradle Sync finish.
5. Select an Android device and press Run, or Build > Generate App Bundles or APKs > Generate APKs.
6. The debug APK will be in app/build/outputs/apk/debug/app-debug.apk.
7. Alternative Windows command from the project folder: gradlew.bat assembleDebug

Do not open only the app folder. No batch setup installer or local.properties is included; Android Studio generates your SDK path.

## Bagong feature: Direct Wi-Fi Install (Filipino)

### Sa sender phone
1. I-install ang Geo AppShare v2.0.0 sa parehong phone. Parehong dapat ang bagong version para magamit ang direct mode.
2. Ikonekta ang dalawang phone sa parehong Wi-Fi o hotspot. Hindi kailangan ng Internet o USB cable.
3. Sa **Wi-Fi** tab, piliin ang expiration ng bagong pairing (5, 15, 30 o 60 minuto). Default: 15 minuto.
4. Sa **Apps**, piliin ang isa o higit pang app na may pahintulot kang i-share.
5. Pindutin ang **Pair & install** (hindi Legacy Wi-Fi export, Save o Bluetooth).
6. Piliin ang IP address ng lokal na Wi-Fi/hotspot. Hintaying makagawa ang sender ng SHA-256 digests at temporary TLS key. Walang duplicate APK/ZIP sa vault.
7. Pindutin ang **Copy code** o **Share code**. Ibigay ang buong temporary code sa taong pinagkakatiwalaan mo. May private IP, port, random 128-bit token at SHA-256 certificate fingerprint ito. Hindi kailangang mag-type ng anim na digit na wireless debugging code.
8. Iwan ang sender service running habang nag-i-install ang receiver. Pindutin ang **Stop sharing** pagkatapos. Automatic ding mag-e-expire ang session.

### Sa receiver phone
1. Buksan ang Geo AppShare > **Wi-Fi** at i-paste ang buong `geoappshare://pair/…` code sa receive field.
2. Pindutin ang **Pair and choose app**. Chine-check ang certificate fingerprint at private token bago ipakita ang catalog.
3. Piliin ang app na nais i-install. Nakikita ang package name, version, total package bytes at bilang ng parts.
4. Kung hinihingi ng Android, piliin ang **Open settings** at payagan ang installation from Geo AppShare kung pinapahintulutan ito ng device. Bumalik, i-pair muli, at piliin ang app.
5. I-review ang package at pindutin ang **Stream & install**. Direktang pumapasok ang data sa Android-owned installer session kasama ang existing base at split parts; walang APK file sa Downloads o Vault.
6. Hintaying matapos ang streaming at SHA-256 checks. Kapag nag-fail o naputol bago commit, ina-abandon ang session at walang partial install.
7. Sundin ang confirmation dialog ng Android kung lumabas. Ang **Installation successful** na callback sa History ang indikasyon ng final successful install; ang submitted session o completed stream ay hindi pa installed.
8. Para sa susunod na app, i-paste muli ang parehong buhay pang code at pumili ulit. Isa-isang installation ang ginagawa para hindi magsabay-sabay ang confirmation dialogs.

### Importanteng limitasyon
- Hindi nito pinapatay ang Play Protect, Samsung Auto Blocker, unknown-app source controls, administrative restrictions, signature checks o version/architecture requirements. Huwag baguhin ang security settings para lampasan ang policy ng ibang tao o organization.
- Ang aktwal na Android Studio **Wireless debugging / ADB** ay isang OS-authorized developer workflow na Android 11+; kailangan ng explicit pairing/authorization sa isang workstation. Hindi public app installation API ang silent install sa isang arbitrary na phone. Geo AppShare direct mode is analogous in UX only; it does not send ADB commands, open shell access or claim to be a developer console.
- Kung kailangan ang tunay na Android Studio Run, mag-build ng sarili mong app sa workstation, i-enable ang Wireless debugging sa sarili mong test phone, gamitin ang Device Manager > Pair Devices Using Wi-Fi at sundin ang prompts. Official documentation: https://developer.android.com/studio/run/device
- May mga app na galing sa Play Store na ang installed splits ay para sa partikular na architecture/density/language; maaaring hindi sapat ang sender splits para sa ibang phone. Use an authorized compatible build or the official store when needed. App private data, credentials, OBB and licenses are not transferred.
- Direct mode uses TLS 1.2/1.3 with a temporary AndroidKeyStore RSA key and pinned certificate. The pairing code is a bearer credential: share it privately, stop the session when finished. The receiver does not trust arbitrary certificates. The direct pairing code is not a browser download link.
- Keep the receiver open during install. Sender has a bounded foreground service and expiry; both may still be interrupted by Android, OEM policies, network loss or process termination. No silent installation, no automatic retry, no root. If security checks prevent install, the app reports failure rather than bypassing them.

## Features

### Ten basic features
1. Installed package inventory with application icons.
2. Search by app label and package name.
3. Sort by name, size or package.
4. Filter user apps / include installed system apps.
5. Details: package, version code/name, approximate APK byte size, package format.
6. Select one or multiple apps (up to 100 per batch), select visible, clear selection.
7. Extract readable single APKs without root.
8. **Preferred: Direct Wi-Fi Install**; optional legacy HTTP download page.
9. Bluetooth transfer using a portable ZIP and the system sharing chooser.
10. Export APK or batch ZIP through Android's Storage Access Framework.

### Ten advanced features
1. Split APK capture: retain base and installed configuration/features split APKs inside .gshare.zip.
2. Browser receiver for downloads without installing Geo AppShare first (split sets still require a compatible split installer).
3. Batch ZIP bundling for offline Bluetooth / backup.
4. In-app LAN receiver: paste link, inspect catalog, select packages, download to the vault.
5. SHA-256 catalog/checksum validation and file size validation on in-app downloads; manual checksum for vault files.
6. Cryptographically random 128-bit expiring share links (5, 15, 30 or 60 minutes); invalid paths denied.
7. Foreground Wi-Fi sender service, bounded CPU wake lock, stop notification action and auto expiry.
8. User-confirmed install via Android PackageInstaller sessions for both standalone and split APK sets.
9. Private APK vault with SAF import, external Android share intent support, export, deletion and cleanup.
10. Sender statistics (files, completed responses, bytes, remaining time), receiver progress, and local activity history.

## Legacy Wi-Fi file export (optional)
1. Connect both phones to the same Wi-Fi network or turn on a phone's built-in hotspot and connect the other phone.
2. In Wi-Fi tab set the expiry for the next session (default 15 minutes).
3. Open Apps tab, select apps, tap Legacy Wi-Fi export and choose the local Wi-Fi/hotspot IPv4 address.
4. Wait for the foreground service to calculate file digests and display its temporary URL.
5. Use Copy link or Share link to send the URL to the intended recipient. On the other phone open it in a browser, or paste it into Geo AppShare > Wi-Fi > Pair and choose app (a legacy link triggers an explicit download warning).
6. Browser: tap a package to save it. In-app: select packages and download; SHA-256 and length checked before vault save.
7. Tap Stop sharing to close the listener and connections immediately. Expiry also closes the server.

The network must allow client-to-client access. Wi-Fi/hotspot discovery uses Wi-Fi link properties and common hotspot interface names. AP isolation, enterprise networks, firewalls, OEM restrictions, IPv6-only networks, and Android local-network permission restrictions may prevent connections. Some phones cannot expose the hotspot IP to an unprivileged app. The app does not create or take over the OS hotspot, scan nearby peers, or implement a proprietary Wi-Fi Direct protocol. For best results on an offline hotspot, connect Wi-Fi first; if the recipient browser uses mobile data instead, temporarily disable mobile data or use the built-in receiver.

## Bluetooth send / receive
1. Enable Bluetooth in Android settings on both phones; pair them if the operating system requires it.
2. Select apps in Apps > Bluetooth. The app extracts the installation packages and packs them in AppShare_bundle.zip to improve file-type compatibility.
3. In the Android system sharing chooser, select **Bluetooth** if the device provides it. Pick the receiving device and approve the incoming transfer on the receiving phone.
4. Use Vault > Import on the recipient to select the downloaded ZIP (often in Downloads or Bluetooth), or share the file to Geo AppShare from the file manager.
5. Choose an imported package and tap Install.

The app delegates Bluetooth pairing, transfer, notification and file receipt to the OEM's Android Bluetooth/OPP share implementation. It does not have a custom Bluetooth radio protocol or silent send. If Bluetooth is absent from the system share chooser or the phone blocks ZIP transfer, use Wi-Fi or export the ZIP and send using a supported file-sharing method. Wait for the system Bluetooth transfer to complete before clearing the vault; the file provider supplies read-only temporary URI grants.

## Installing a received legacy file
- Tap Install in Vault.
- If Android blocks this install source, open settings and enable Install unknown apps for Geo AppShare. Return and tap Install again.
- Review the Android package installation prompt and confirm. Allow notifications for pending installer confirmation if the app is not open.
- Single APKs can also be saved and installed with the system installer.
- .gshare.zip is an app-specific split package container, not an APK. Import it into Geo AppShare before installation. Android's PackageInstaller validates the actual matching package/version/signatures. This format is not claimed to match proprietary APK bundle formats.

## Limits and security
- Only readable installation APK files are copied. The app never accesses another app's private data, accounts, credentials, database, cache, chat, licenses, protected storage, or OBB/extra asset packs.
- Some preloaded/protected/archived apps cannot be extracted. Apps from a work profile or another Android user may not be visible.
- Split APK sets reflect the **sender's** installed splits, not a universal APK. Recipient device compatibility (CPU architecture, Android version, display/density, signatures, licensing, Play delivery, device features) is not guaranteed.
- Extract/export and receive limits: 100 apps per sharing batch, 4 GiB uncompressed copy limit, 256 entries per archive. Device free space, OEM Bluetooth limits and Android storage behavior may impose smaller limits.
- Legacy Wi-Fi HTTP is intentionally local and cleartext; the 128-bit random URL acts as a bearer capability, **not encryption, identity authentication, or TLS**. Transfer only on a trusted network, share links privately, stop after transfer. SHA-256 catches corrupted/inconsistent bytes but cannot authenticate a malicious sender/network. Browser downloads do not automatically check SHA-256.
- Sender service helps continue when the screen locks, but Android battery optimization, user force-stop, Wi-Fi disconnects and data-sync foreground-service limits can interrupt it. Receiver and extraction jobs run within the Activity process; keep the receiver open during transfers. They are not guaranteed to survive process death. No automatic retry/resume.
- All installs require user permission/confirmation; no silent install, no root, no permission bypass. Only share apps you have the rights to distribute.
- QUERY_ALL_PACKAGES is needed for a comprehensive installed-app inventory on Android 11+. Google Play restricts this permission and REQUEST_INSTALL_PACKAGES; direct sideload/test install differs from approval for public Play distribution.
- Vault is the app's private internal files directory; uninstalling Geo AppShare removes its vault/history. Export important archives before cleanup.
- Bluetooth activity log records preparation/handoff only, not a confirmed transfer; LAN sender stats report finished HTTP responses or encrypted package streams, not guaranteed successful recipient installation.

## Validation performed in v2.0.0

- Java 17 syntax successfully parsed for all 15 Java files, including tests.
- Existing CoreChecks: 12 passed (private IP, SHA-256, path sanitization, bounded copy, ZIP and non-local bind restrictions).
- New DirectChecks: 13 passed (pairing code parsing, private IP/port validation, split catalog round trip, size limits, exact stream framing, truncated and corrupt package rejection, mismatched TLS certificate rejection and matching TLS certificate acceptance).
- Host TLS pin test used a temporary test certificate over loopback; the full private-LAN socket integration test was skipped because the host has no private IPv4 interface. No test keys are included in the ZIP.
- Android manifest and all four resource XML files parsed successfully.
- Android SDK and Android Gradle build environment are unavailable here. No full APK build, emulator, actual AndroidKeyStore handshake or two-phone PackageInstaller test was performed. Please build and test on your Samsung Galaxy A16 5G and another authorized test phone before general use.

## Manual QA checklist (two Android phones)
- [ ] Build debug APK successfully with JDK 17 and API 36.
- [ ] Install on both phones; verify inventory, search, filters, detail and select.
- [ ] Export one standalone app to Downloads, and select two apps to create batch ZIP.
- [ ] Direct pairing: choose same-network Wi-Fi, use code, inspect catalog and stream a standalone app without creating a Vault entry.
- [ ] Direct pairing: transfer a compatible split app and confirm installation; verify sender and receiver vault unchanged.
- [ ] Try incorrect fingerprint/token, expired code, network interruption and stop service; verify no partial install is committed.
- [ ] Verify final Android confirmation, successful/failed history events, permission denied and signature conflicts.
- [ ] Legacy export: send over same Wi-Fi; open browser link and verify file bytes.
- [ ] Receive in-app, verify digest and Vault entry; copy hash manually.
- [ ] Attempt invalid link and expired URL; ensure rejected.
- [ ] Lock sender screen while downloading; test foreground notification stop.
- [ ] Try sending over a phone hotspot with mobile data off.
- [ ] Pair phones and transfer Bluetooth ZIP; import on recipient.
- [ ] Extract a Play-installed split app and install on a compatible test phone.
- [ ] Test incompatible split set, revoked install permission, duplicate/import-invalid ZIP, full storage and cleanup.
- [ ] Verify no private app data appears in exported archives.

## Host-side helper tests
From project folder, with a full JDK 17+:
```bash
mkdir -p /tmp/geoappshare-test
javac -source 17 -target 17 -d /tmp/geoappshare-test app/src/main/java/com/geonavalta/appshare/FilesUtil.java app/src/main/java/com/geonavalta/appshare/TransferServer.java app/src/main/java/com/geonavalta/appshare/DirectWire.java app/src/main/java/com/geonavalta/appshare/DirectServer.java tests/CoreChecks.java tests/DirectChecks.java
java -cp /tmp/geoappshare-test com.geonavalta.appshare.CoreChecks
keytool -genkeypair -alias test -keyalg RSA -keysize 2048 -validity 1 -dname "CN=Geo Direct Test" -storetype PKCS12 -keystore /tmp/geoappshare-test/test.p12 -storepass testpass -keypass testpass -noprompt
java -cp /tmp/geoappshare-test com.geonavalta.appshare.DirectChecks /tmp/geoappshare-test/test.p12 testpass
```
On Windows use an existing or newly created directory instead of /tmp. To exercise the socket test explicitly, append the host's private IPv4 address as an argument (the test opens an ephemeral local TCP port).

## Official Android references
- AGP 8.10 compatibility: https://developer.android.com/build/releases/agp-8-10-0-release-notes
- PackageInstaller: https://developer.android.com/reference/android/content/pm/PackageInstaller
- PackageInstaller.Session: https://developer.android.com/reference/android/content/pm/PackageInstaller.Session
