# Android acceptance checklist (not yet executed)

Use a real Android 14/15 phone, such as Samsung Galaxy A16 5G. Verify permissions
and only use your own device or informed consenting participants.

| Test | Expected |
|---|---|
| Gradle sync and assembleDebug with SDK 35 / JDK 17 | No Android compilation or packaging errors |
| Install over v2.0.2 using same key with paused/running/saved rows | Existing records and countdown preserved; seconds only |
| 50000 input; 10,000,000 input; huge decimal digits | Exact seconds, no hour/min conversion, full value available |
| 0, negative, fractional and empty input | Rejected |
| Start, pause, resume, reset, stop | Correct seconds and history; no duplicate rows on resume |
| 3-second countdown | Displays zero, alarm + vibration; stops after configured duration |
| Exit app, screen off, reboot with running timer | Countdown recovery by deadline; capture not automatically armed |
| Overlay deny/allow | Timer still works; overlay only appears after grant |
| Drag, snap, lock, compact, resize, opacity, rotation | Overlay stays reachable; correct seconds, only touches inside widget |
| Overlay pause/resume/stop | Same SQLite session transitions as app |
| Camera denied, screen denied, notifications denied | No unauthorized image; timer unaffected |
| Screen only / front camera only / both | START, PAUSE, RESUME, COMPLETED event outcomes and actual images |
| Rear camera; PNG; JPEG; watermark; image limit | Correct selected output; camera photo correctly oriented |
| Rapid Start/Pause/Resume or 1-second countdown | Event rows remain distinct; delayed/error statuses visible |
| Stop capture via notification; revoke screen sharing | No further capture; countdown continues |
| App-sharing vs entire-screen selection; rotate | Existing projection resizes; no reused token |
| Lock device / protected app / camera busy | No bypass; image unavailable/blank or captured outcome recorded |
| Stop/reset optional enabled/disabled | Correct event and capture behavior; stop disarms |
| Gallery / combined preview and history search | Relevant images/metadata visible; no previous task-name UI |
| Export ZIP / CSV / JSON / HTML | Files open; ZIP HTML refers to included images |
| Settings export/restore | Preferences restored, capture consent never restored |
| Retention 7/30/90 days / delete all | Only requested images removed; timeline kept |
| Low storage, process termination during an event | Countdown unaffected; pending captures recover as interrupted |
| Alarm precision, notification denial, Samsung battery restrictions | Document device-specific results; no unsupported guarantee |

Avoid taking screenshots of passwords, banking, private chats, or other
sensitive information. Test exact alarm permissions and notification controls
independently. A successful build and this on-device checklist are required
before publishing the app or relying on it for important documentation.
