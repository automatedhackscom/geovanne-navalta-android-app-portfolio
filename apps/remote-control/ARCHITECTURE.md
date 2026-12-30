# v1.2.5 architecture
Host locally chooses network/mode/scope and grants Android capture.
Fresh memory-only EC/RSA identity -> up to four pinned TLS profile self-tests -> private listener
-> single-use GRC7 QR. The QR carries selected private IPv4, port,
SHA-256 certificate fingerprint, and high-entropy random temporary token.

Viewer scans QR via local camera or bounded Android document-picker image
decode. Only a valid GRC7 payload starts a TCP connection. The QR is NOT
automatic trust bypass: PinnedTransport verifies exact certificate fingerprint
and validity dates using TLS 1.2 ECDHE AEAD or TLS 1.3, then original
HELLO token check and owner approval precede screen capture and any input.
Incorrect pin/legacy GRC1/2/3/4/5/6 are rejected.

Camera scanning is local via JourneyApps ZXing. FileProvider is non-exported
and restricted to pairing-qr/ in app cache; the owner grants read access
via Android share sheet. Temporary files are deleted when the token is consumed,
session ends, or next app start finds expired images. Copies outside the host
remain independently controlled by the recipient. No external hosted service.

NetworkSetup identifies an accessible unambiguous active private VPN/Wi-Fi/
Ethernet IPv4 and preserves manual selection if uncertain. No VPN provisioning,
public forwarding or unattended access.

Original approval, selected app scope, notification, screen capture, command
validation, gesture safety checks, history, heartbeat and teardown remain.
ConnectionDiagnostics emits fixed codes and safe exception class names.
No raw handshake message, QR, certificate bytes or token logged.
The successful host profile configures its actual listener; an eligible viewer TLS failure can trigger one TLS 1.2 retry before HELLO. This never changes the pin or reuses approval.
The report lists only fixed profile outcomes and exception class names; the owner may explicitly share it.

Invitation lifetime starts only when the verified QR is generated (500,000 ms,
monotonic elapsed clock). Approval and active session deadlines remain separate.
Host approval may locally launch the first selected app. Single-app scope
replacement requires a visible host action; multi-app mode permits bounded
indexed launch requests only within the fixed host-authorized set.
Per-session foreground revision tags frames, status, and gesture/nav commands.
Host rechecks that revision, service/foreground, live approval, frame freshness,
lock, notification, geometry and heartbeat before dispatching input. The second
tap of a double tap checks scope again. Viewer never transmits zoom/pan gestures.
A host display rotation ends the current session rather than silently remapping.

SessionWindow enforces a monotonic deadline (max seven days total),
30-minute local renewals and a two-minute pause grace. Host watchdog and input
gates check deadlines, geometry and notification. Locked screen/renewal pauses
frame publication and input. Projection stop or disconnect destroys the
session; no persistence of consent across sessions.
APP_LIST contains bounded selected labels; APP_SWITCH carries an index and
scope revision, never an arbitrary component. TEXT_INPUT carries a bounded
UTF-8 insertion or one delete operation, also revision-bound. Host validates
optional API 33 Accessibility input-method binding and ordinary EditorInfo,
then dispatches a single operation on the main thread. No readback. Text
authorization is removed on pause and cleanup. SESSION_STATE reports the
remaining monotonic seconds and pause state. Viewer discards the paused image,
and fresh frame/revision checks are mandatory on resume.
