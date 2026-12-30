# Geo Remote Control v1.2.5 — Multi-App Control, Remote Keyboard & Session Duration
Native Android Java project for Geo Navalta, updated from v1.2.4, retaining the working v1.2.3 TLS recovery.

## New in v1.2.5
- Host chooses a duration in minutes, hours or days: 1 minute through 7 days,
  default 30 minutes. Select 5 Days to request exactly 120 hours. While live,
  the host can change the remaining time, capped at 7 days since first approval.
  Both devices show the remaining duration. Each 30 minutes the session pauses
  for local attendance confirmation; a pause has a two-minute grace period
  or the remaining session time if shorter. A duration is a maximum, not a
  promise of uninterrupted access.
- **Multi-App Control**: host selects 2–24 eligible apps once during session
  setup. Viewer chooses from that approved group without separate per-switch
  approval. Only selected display names are sent; no device-wide inventory,
  unrestricted launcher, or hidden/unattended access. A fresh frame and an
  already-approved foreground app are required to dispatch a launch. Android
  can deny launches; host can open the app manually. Single App mode is retained.
- **Remote keyboard**: optional explicit host authorization on Android 13+
  (API 33). Focus an ordinary supported text field on the host, open Remote
  keyboard on the viewer, type and select Send text. Backspace and Delete
  forward are provided. Each insertion is limited to 512 UTF-8 bytes. The
  native host editor must be bound to the selected app. Password, numeric/PIN,
  sensitive or unrecognized editor variants are denied. No surrounding-text
  reads, clipboard reads, arbitrary key commands or form submission. Android
  and the target app may reject input; an ACK means dispatched, not verified.
- Host can go to an approved app while Geo is in the background. An ongoing
  media-projection foreground service and visible Stop notification remain.
  On screen off/lock no new screen frames are encoded/sent and remote input
  stops. Unlock locally, open Geo and tap Resume / confirm attendance within
  the grace period if the projection is still alive, then reopen the approved
  app. On newer Android versions the OS stops projection when locked; in that
  case start a new QR session and grant new local approval. No remote unlock,
  boot startup, invisible service, or unattended reconnection.
- Invitation still lasts 500 seconds, separate from the live session. One-time
  QR, pinned TLS identity and automatic secure TLS recovery are preserved.
- Fullscreen, Fit/Fill screen, 1–4x local pinch zoom, two-finger local pan, single
  and double tap, hold, swipe/drag, Back/Home within scope and input readiness
  feedback remain. Fullscreen Tools includes Approved apps and Remote keyboard.
  Home/Back may leave the approved scope; host must reopen a permitted app
  before input returns. System Recents stays a host-local action. Host display
  rotation still ends the session rather than risk incorrect touch mapping.
- Install v1.2.5 on both phones. GRC7 adds app-list, text and session-state
  packets; prior QR versions are rejected.

## Features retained from v1.2.3
- No text invitation input or clipboard pairing in the UI. The host displays
  a GRC7 QR. Viewer scans using the camera, or selects a QR PNG sent privately.
  Scanning/importing a syntactically valid QR initiates the normal pinned TLS
  handshake; no silent authorization, automatic unlock, or unattended access.
- Automatic local address recommendation from the active Wi-Fi, Ethernet or
  VPN route if one unambiguous private IPv4 can be detected. Manual address
  choice is retained when ambiguous or unsupported. External VPN setup is not
  automatic; Android VPN and network security must remain under user control.
- Optional Accessibility setup resumes the app-selection dialog when returning
  to Geo after enabling the service, if Android actually grants it.
- Fresh per-invitation software EC P-256 or RSA-2048 identity, created and
  held in memory by standard JCA/KeyManagerFactory. No reliance on the OEM
  hardware AndroidKeyStore signing path and no saved private key. Old aliases
  are unused and untouched. New GRC7 QR; update BOTH phones to 1.2.5.
- Host automatically attempts EC TLS 1.2/1.3, RSA TLS 1.2/1.3,
  RSA TLS 1.2-only, then EC TLS 1.2-only, stopping at the first passing real
  pinned loopback exchange. TLS 1.3 is used only when supported; secure
  ECDHE AEAD suites for TLS 1.2. Viewer retries TLS 1.2 once only for eligible
  handshake failures before sending the one-time token. The original pin is
  still mandatory; no older TLS, static RSA key exchange, trust-all or public
  relay. Host approval remains mandatory.
- Status displays each recovery step. TLS diagnostics lists per-profile
  outcome, fixed code and exception classes. Owner can share a redacted
  text report or tap Retry sharing, which requires new local approval.
  QR, pin, keys, raw exception messages and network fields are excluded
  from exported TLS report. History stores fixed outcomes.
- The v1.2.1 resource-string build hotfix is retained. Screen capture, local
  consent, scope, gesture dispatch, session expiry, history and Stop controls
  are retained. The new ControlService and RemoteCanvas improve interactive input.

## Build
| Setting | Value |
|---|---|
| Package ID | com.geo.remotecontrol |
| Version | 1.2.5 / code 8 |
| AGP | 8.10.0 |
| Gradle wrapper | 8.11.1 |
| Java source | 17 |
| Min SDK | 26 |
| Compile / target SDK | 36 |
| Dependencies | ZXing Android Embedded 4.3.0, AndroidX Core 1.13.1 |
| Artifact | Android Studio source ZIP; not a built APK |

Extract the ZIP to a NEW directory, open the GeoRemoteControl folder containing
settings.gradle. Set Gradle JDK 17, install SDK 36, use normal Gradle sync
(google() and mavenCentral() need internet to download the scanner/core).
Build on Windows:
```bat
gradlew.bat clean :app:assembleDebug
```
APK: app/build/outputs/apk/debug/app-debug.apk
Linux/macOS: ./gradlew clean :app:assembleDebug

Install the same v1.2.5 build on both phones, signed with your existing signing
key for an in-place update. Do not evade Play Protect, signature, OS or
Accessibility restrictions. The optional PowerShell APK manifest/signature
inspection remains in tools/verify-apk.ps1. It is not Google approval.

## Quick setup: same Wi-Fi
1. Put both phones on the same trusted Wi-Fi (not an isolated guest network).
2. Host: open Geo, tap **Start sharing (auto network)**. If the automatically
   recommended address is not appropriate, use **Choose network manually**.
3. Choose View only, Guided assistance, Single App Control or Multi-App Control.
   For control, enable optional Accessibility locally and choose one or 2–24
   non-sensitive apps. Set the duration (e.g. 5 Days) and optionally enable
   ordinary-text editing. Approve the disclosure, notifications and Android
   screen-capture permission.
4. Wait for **QR ready • security check passed**. Geo tests up to four secure profiles locally before exposing the one-use QR.
   Watch Secure TLS check 1/4, etc. If all fail, no QR appears. Tap TLS diagnostics
   to see the result or Retry sharing (new approval).
5. Viewer: tap **Scan pairing QR**. Allow camera access only if you choose
   scanning. Point the camera at the host QR. No manual copy/paste required.
6. Scan automatically initiates the pinned connection. Host: confirm the
   expected viewer and tap **Approve connection**. Remote control requires
   the additional local approval. For input, tap **Approve & open app** on the host.
   Wait for **Remote input ready** on the viewer.
7. Viewer: tap/swipe on the approved app image or use Remote Back/Home.
   Tap Fullscreen for more space; Exit or Stop is always available. Toggle Fit
   screen / Fill screen and pinch locally to zoom. System edges are excluded.
   A black frame while host is on Geo may be normal (Geo protects pairing UI).
8. In Multi-App Control, tap Approved apps and choose a listed app, while a
   permitted app is in front. In Single App mode the button requests a local
   host switch. If Android blocks launching, host opens the app manually.
9. For text input, tap a supported normal text field in the host image, wait
   for Keyboard: Ready and tap Remote keyboard. Enter text, then Send text.
   If the host is not in a supported focused field, the keyboard stays denied.
10. For long sessions the host taps Resume / confirm attendance when paused.
    Host can select Change remaining duration from the notification's session
    page. Unlock and resume locally if Android preserves the projection.
11. Tap Disconnect or STOP SHARING at any time.

## Magkalayong devices
- Both phones require internet and an already authorized compatible private
  mesh VPN (e.g. Tailscale). Install using its official instructions:
  https://tailscale.com/docs/install/android
- Connect both to the private tailnet. Confirm the host's VPN IPv4 and that the
  trusted viewer is permitted to reach it. Start the host's auto network mode;
  choose the host VPN address manually if needed, not its underlying LAN IP.
- Host taps **Share QR image privately**, confirms the disclosure and chooses
  a trusted private sharing channel. Viewer saves the original QR PNG image
  and opens **Open QR image** in Geo; Android's system document picker grants
  temporary access to that file. A valid QR automatically begins connection.
- The QR contains a high-entropy temporary bearer token, IP, port and pin.
  Never post it publicly, share it in a group, or reuse it. It expires after
  500 seconds (8 minutes 20 seconds) after QR publication; a successful token consumes it. Copies outside Geo may remain
  in your message/file app; delete them when finished.
- A VPN that cannot deliver incoming connections to the selected local IPv4
  will not work with this listener configuration. No public fallback or
  automatic router port-forwarding is implemented. Actual Android WAN testing
  remains pending. Reconnect the VPN and generate a new QR after network changes.

## Troubleshooting
- Input says **Paused: host must open the approved app**: return to Geo on the
  host and tap Open / change approved app, then reopen an authorized app.
- **Waiting for a fresh visible host frame**: keep the display awake; if
  static/protected-looking or no new frames arrive, ask the host to interact
  with the approved app. A stale frame is not treated as live input.
- Touch outside permitted area: choose Fit screen and tap inside the app body,
  not system bars/edges. Pinching/zooming is local, not a remote gesture.
- Accessibility unavailable: enable Geo locally in Android Settings and start
  a new session; never bypass OS security restrictions.
- If QR scan fails: use original PNG (not heavily compressed screenshot), good
  lighting or Open QR image; do not scan any QR except the intended Geo host.
- If CERT_DATE: set automatic time/date on both phones and create a fresh QR.
- CERT_PIN: wrong or stale host QR; never bypass certificate pinning.
- TLS_RECOVERY_FAILED: all four profiles failed before QR creation. Tap
  TLS diagnostics and Share TLS report; send only that report when asking
  for help. Tap Retry sharing to start a new consented invitation.
- TLS_AUTH, TLS_CERT, KEYSTORE or TLS_COMPAT: inspect the per-profile
  results; update Android and use v1.2.5 on both devices. Do not disable TLS.
- BIND, ROUTE, CONNECT, TIMEOUT: check actual host IPv4, trusted Wi-Fi/VPN,
  host session timer and network access policy. Try same Wi-Fi first.
- Connection diagnostics under Privacy & history or the host page shows
  current clock and network separately from the redacted TLS report.
  Session history records fixed outcomes. No invitation/token is logged.
- The original OEM TLS error was generic; the new cryptographic flow was
  tested on JVM, not on a Samsung device. If still failing, send the report.
  The app cannot repair an incorrect phone clock or broken system provider.

## Permissions and safety
INTERNET, ACCESS_NETWORK_STATE (read active network), CAMERA (only chosen
live QR scanning), FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROJECTION,
POST_NOTIFICATIONS. System document picker requires no broad media/storage
permission. The AndroidX library may also add an app-specific signature
permission for its dynamic receiver. File provider is non-exported with a
narrow private cache path and URI grants only when the user chooses Share QR.

Accessibility is an optional locally enabled system-bound service, not a
disability-support tool designation; the owner chooses the permitted foreground
app(s) and explicitly approves each session. No UI-tree retrieval, passwords,
automatic commands, unapproved access, remote unlocking, background viewer,
boot startup, screen recording or public access. Do not control banking,
payments, authentication, credentials, settings, install/permission or other
sensitive screens, even in a host-approved app. Host can stop at any time.
Permission disclosure and Play Console review remain required for applicable
distribution. Respect the platform's security decision.

## Verification
Run tests/run-tests.sh on Linux/macOS with JDK 17+ and Python 3.
It tests GRC7, original packet validation, real generated EC/RSA certificates,
TLS 1.2 and 1.3 pinned JVM handshakes, wrong pins, invalid certificate dates,
automatic recovery ordering/cancellation, fail-closed behavior, diagnostics,
fit/fill/zoom/pan mapping, generation-bound packet validation, invite lifetime,
Java syntax and manifest/XML checks. See TEST_PLAN.md and tests/TEST_RESULTS.txt.
Android Gradle build, camera, Android TLS provider, actual gesture/keyboard dispatch,
app launches, background lifecycle, fullscreen behavior and VPN routing still need verification on physical devices.

Dependency documentation: https://github.com/journeyapps/zxing-android-embedded
