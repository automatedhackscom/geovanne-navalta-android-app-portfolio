# 2.0.4 — Messenger Reply Compatibility & Diagnostics (2026-12-19)

- Fixed overly restrictive notification parsing: missing group/local-person metadata no longer automatically blocks otherwise identifiable one-to-one MessagingStyle notifications; distinct sender IDs outrank display-name equality.
- Accept unique Messenger-owned free-form actions with missing semantic/title hints; prioritize explicit reply semantics. Diagnose immutable, ambiguous, absent or canceled actions.
- Dispatch from the fresh posted callback rather than requiring an immediate active-list requery that can race updates. Snapshot visible messages on Apply to avoid replying to pre-existing events.
- Added conservative opt-in Basic notification compatibility for missing MessagingStyle metadata, with group/outgoing limitations disclosed before enable.
- Added live listener/session/event counters, timestamped reason, read-only active scan/copy report, reconnect request, and privacy-safe Logcat reasons.
- Retained original package, AGP/Gradle, Videos/Gallery/routines, TXT rotation, session timing, cooldown, duplicate and no-retry policy. No confirmation of actual Messenger delivery from PendingIntent acceptance alone.

# 2.0.3 — Messenger Auto-Reply (2026-12-19)

- Adjustable automatic reply cooldown per conversation, starting at 1 minute. Indefinite opt-in session or optional timed duration starting at 1 minute without the previous 60-minute cap.
- UTF-8 TXT file picker, validation, named list, preview, remove, private local storage and round-robin message rotation. Settings and templates take effect only after explicit Enable / Apply.
- Retain incoming-only direct-reply and stale/outgoing/group/duplicate protections, no automatic retry or queued follow-up, and a global minimum of 1 minute between automated attempts. Stop notification retained; no auto-restart.
- Existing video/swipe, gallery and general automation behavior retained. Version code 6; same application ID, SDK, Gradle and dependencies.
- 48 local pure Java unit tests passed; 16 mocked service checks passed; no real Android build or device test.

# 2.0.2 — Swipe and feed recovery (2026-12-19)

- Investigated user-provided Logcat: overlay attached 13:42:42.446 and removed 13:43:27.508; attached again 13:45:36.380 and removed 13:46:21.656. Both approximately 45 seconds. SocialSession.end subsequently tried to show a Toast; NotificationService suppressed it. No FATAL EXCEPTION was present in the supplied excerpt. The timings strongly match the existing navigation timeout, though the exact reason text was absent.
- Keep overlay available after automatic feed validation times out; allow supervised user-confirmed swipe-only mode via Swipe here (explicitly skips configured playback automation, no blind tap).
- Improve selector hints, focused-target-window fallback while the GeoFlow overlay is active, safe window-relative swipe path, bounded grace and one retry for rejected gesture. Cancelled gesture requires user confirmation.
- Preserve the original automatic feed-confirmed Play/Pause path, target/lock guards, timer pause and 30-minute absolute maximum. No cross-app or background swipes.
- Persist last video session result in Videos and history; add GeoFlowSocial Logcat diagnostics without chat/video contents.
- 22 simulated Java regression assertions passed; actual Samsung device and APK build still pending.

# 2.0.1 — Compile fix (2026-12-19)

- Fixed gallery share Intent construction: Android Intent.setClipData(ClipData) returns void and is now called as a separate statement. URI read permission and target app remain unchanged.
- No automation logic, dependencies, AGP, SDK, or application ID changes.
- Full Android build not available in the preparation environment; verify in Android Studio.

# 2.0.0 — Social Automation (2026-12-19)

- Upgraded the actual GeoFlow 1.1.0 project; retained application ID, routine format, original editor, templates, picker, controls, backup and wrapper.
- Added native Videos/Gallery/Messenger dashboard, validated watch/pause/resume settings, bounded Reels/Shorts sessions, guarded navigation, timer overlay and existing history integration.
- New gallery video picker with URI read grants and target app composer handoff (user reviews and publishes).
- Added opt-in, time-bounded Messenger notification direct-reply on Android 11+, manual reply, text composer handoff, duplicate/cooldown/hourly limits and visible Stop notification.
- Added local unit tests for video plan and reply policy, accessibility/notification permission descriptions, release ProGuard rules.
- Android SDK 35 / AGP 8.7.3 / Gradle 8.9 retained for upgrade compatibility. Actual build and device compatibility remain pending.

# GeoFlow changelog

## 1.1.0 — 2026-12-17

- Pinanatili ang Java 17, Android project structure, application ID at v1 preferences.
- Double tap, repeat ng bawat gesture, adjustable repeat interval at round delay.
- Swipe direction presets at manual Pause checkpoint.
- Supervised step-by-step playback at duration estimate.
- Batch coordinate picker na may numbered markers, record duration, Undo at review dialog.
- Animated local diagram preview ng bawat hakbang.
- Text insertion sa suportadong naka-focus na field at password field rejection.
- Practice samples para sa gesture repetitions at text.
- Routine search, favorites, insert after at 25-level editor Undo/Redo.
- JSON backup para sa lahat o iisang routine at validated import bilang bagong copies.
- Kasaysayan ng huling 50 runs na may progress, resulta at duration.
- Mas eksaktong timing scheduling na hiwalay sa safety heartbeat. Rotation check at mas maayos na cleanup.
- Backward-compatible JSON defaults at bagong tests.
