# v1.2.5 device acceptance checklist
Use two consented Android test devices, including Geo's Samsung if possible,
and a harmless calculator app. Keep Play Protect and OS protections enabled.

| Test | Expected |
|---|---|
| Gradle sync and clean debug build | AGP 8.10/SDK 36 and Maven dependencies resolve |
| Manifest/signature inspection | Camera + network state legitimate; no unrestricted storage/exported scanner |
| Same signed APK on both | version 1.2.5 code 8 |
| Auto network on trusted Wi-Fi | Correct actual active IPv4 or explicit fallback |
| Auto network on compatible VPN | Exact VPN address or manual fallback |
| Local TLS preflight | Host QR only after real pinned local handshake |
| Failed first preflight | Next secure profile attempted with a fresh identity |
| All profiles fail | Redacted per-profile report; no QR, Retry requires fresh approval |
| TLS 1.2/1.3 interoperability | Pinned secure negotiation across actual devices |
| Wrong certificate pin / QR from older version | Connection denied |
| Wrong system clock | Certificate validity diagnostic |
| Scan QR camera permission deny | No camera use; image import remains possible |
| Scan malformed/unrelated QR | Rejected, no socket connection |
| Scan host valid QR | Connection initiated, host sees approval request |
| PNG import via document picker | Valid QR decoded; no paste |
| Oversized or invalid image | Rejected safely |
| Generate/share fresh PNG | Explicit share confirmation + narrow URI access |
| 500 seconds from QR shown | Countdown, expiration and no new connection |
| QR regenerated after expiration | New host approval, key, token; old QR rejected |
| Established session past QR expiry | No invitation-timer termination |
| Host approve & open app | Host-local approved app opens after capture ready |
| Local app scope change | Prior scope disabled; fresh selected app authorized |
| Old input revision after app change | Rejected; never replayed |
| Remote gestures | Tap, double tap, hold, swipes; readiness/ack feedback |
| Fullscreen with viewer rotation | Exit/Tools/Stop visible; correct image mapping |
| Fit/fill/pinch/pan | Accurate normalized touch; two-finger input stays local |
| Host rotates | Session ends with explicit restart requirement |
| Multi-app picker | Only host-approved labels; selecting eligible index launches within scope if OS permits |
| Single app / Recents requests | Explicit host local action |
| Text opt-in disabled | No remote editing |
| API 33+ approved normal focused field | Type, Backspace/Delete; verify real text in a harmless note |
| Password/PIN/sensitive or unrecognized editor | Denied |
| Focus change while keyboard dialog open | Stale epoch rejected |
| Duration 5 Days | Initial 432,000 second countdown; QR separate |
| Remaining duration changed locally | Deadline recomputed within 7 day total cap |
| 1-minute session | Ends when maximum duration expires |
| 30-minute attendance checkpoint | Pauses and waits for local confirmation; no image or input |
| Two-minute untouched pause | Ends; new QR required |
| Host background unlocked | Visible service; approved app can share and receive input |
| Host screen off / lock | No new frames/input; local resume if projection remains; otherwise fresh QR |
| QR invalid after expiration/consumption | No new connection |
| Host declines | No shared screen/input |
| View only / guided | Existing scope remains; no input |
| Remote control | Local grant, own selected non-sensitive app and second approval |
| Exit scope, lock, disconnect, disable service | No further input, stop/teardown |
| Host/receiver on different networks | Authorized external private VPN actual test |
| History and diagnostics | No tokens or raw exceptions retained; Share TLS report excludes IP/QR/pin |
| OS scanner image processing | No video recording or broad storage permission |

No build, device, OEM, QR runtime, or WAN compatibility claim until tested
on physical phones. Match signing certificate of existing app for update.
