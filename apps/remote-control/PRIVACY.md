# Geo Remote Control 1.2.5 — privacy notice draft
Not a published privacy policy. The app is an experimental owner-approved,
attended assistance app. Android capture and local host approval precede screen
sharing and any optional restricted input. A visible Stop action remains.

QR camera scanning occurs locally only when the viewer chooses that action.
Camera frames are not recorded or transmitted by Geo. QR import uses a
user-selected image via Android document picker; no broad storage access.
A QR includes temporary pairing metadata (private address/port, random token,
certificate pin). The host may explicitly share a temporary PNG by choosing an
external private sharing app. A non-exported FileProvider grants that selected
app limited read access. Cache files are deleted on use, session stop, or
later launch if expired. A recipient's copy in another app may persist.
Never publish or share a QR except with the intended trusted viewer.

Network state access reads active local Wi-Fi/VPN/Ethernet properties to
recommend the host address. External VPN or sharing providers apply their own
policies. Geo has no hosted public relay, analytics, ads, account system, or
server-side storage. Data is encrypted in transport using pinned TLS.

Optional Accessibility receives foreground package identity locally and can
perform individual owner-approved scoped gestures; no UI tree, text/password
collection, automatic or hidden operations. The owner selects one app or a set of 2–24 eligible apps, approves the
session and can revoke at any time. Do not show sensitive screens.

Each attempted host profile creates a new software identity in process memory.
No private key is written to disk or transmitted. Prior KeyStore identities
are unused. Redacted TLS outcomes may be shared only by owner action.
Only local session outcomes/diagnostic class names are retained in clearable
history; raw pairing secret, certificate bytes, screenshots, or coordinates
are not logged. No unattended sessions or automatic reconnection.

In single-app mode the host may locally replace the approved application.
In multi-app mode, selected app display labels (not the full installed-app
inventory) are sent to the authorized viewer. The viewer may request launch
only within that fixed group. Recents remains a local host action.
Optional text entry uses Android 13+ Accessibility editor binding only for
ordinary host-approved focused fields. The viewer-provided text is transported
over the encrypted session and used for the single editing operation, not
logged or saved. No host input contents are retrieved by the app. Screen
sharing itself may reveal visible text; do not expose private information.
Long sessions require local attendance confirmation every 30 minutes.
Screen lock pauses screen publication and editing or ends projection.
No remote unlock or automatic reauthorization.
Input readiness and gesture-result codes are sent only within the encrypted
session. Fullscreen/zoom are viewer-local and do not change host permissions.
