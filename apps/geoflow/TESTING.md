# Testing — GeoFlow 2.0.4

## Host verification (this release)
- 26 pure Java test methods passed (ReplyPolicy, ReplySchedule, ReplyTemplates, ReplyNotificationRules) using a local assertion shim; Java 17 source/target.
- 17 scenario assertions passed against the actual revised MessengerReplies class, compiled with temporary Android API-shaped mocks. Covered enable, old event, incomplete sender/group metadata and localized Reply with callback absent from active-list snapshot, duplicates, global cooldown, no delayed retry, same-name distinct IDs, known group/self, immutable action, Basic opt-in, Basic outgoing history, canceled action and explicit Stop.
- All 30 Java sources parsed at Java 17 source level; all 8 XML files parsed. ZIP archive integrity and original file diff checked.
- No Android SDK or Gradle distribution/dependency cache in the build environment: a full Android Studio Gradle build, signed APK install and actual Samsung A16 5G/Messenger test were not performed. Mock tests do not prove actual notification format or delivery.

## Samsung A16 5G test
1. Extract into a new directory, open GeoFlow in Android Studio and build/run on the existing phone with the same signing key. Do not uninstall or clear data just to upgrade.
2. Social Automation → Messenger. Confirm Notification listener: Connected. Choose Single message with a short test response, 1 minute cooldown, Until I turn it off, Basic compatibility OFF, then Enable / Apply and confirm.
3. Return to home screen. Ask a known contact to send a new personal message. Verify delivery in sender's chat; GeoFlow action accepted alone is not proof. View diagnostics. Check that duplicate callbacks/cooldowns don't produce multiple replies.
4. If Last check says Basic notification, optionally enable Basic compatibility, read the warning, Apply and send a NEW message. If no Reply action or immutable action, expand Messenger notification and check native Reply affordance; GeoFlow cannot create a missing/malformed action.
5. If still failing, press Scan active notifications (no send) and Copy report; send report to developer. Logcat: `tag:GeoFlowMessenger`. Do not share unfiltered notification content.
6. Repeat with a new message after 60 seconds, TXT rotation, timed expiration, Stop, notification access/connection recovery, and locked screen. Basic mode may not reliably identify group/outgoing messages when metadata is incomplete; test only in a controlled conversation. Re-enable explicitly after listener disconnect or process death.

## Previous release results

# Testing — GeoFlow 2.0.3

## Local verification

- 48 pure Java test methods passed, 0 failed, using a temporary JUnit-style runner (Java 17 language level). Includes ReplyPolicy, ReplySchedule, ReplyTemplates, SocialPlan, Routine and Playback tests. BackupTest still requires the unavailable org.json/JUnit dependencies.
- 16 simulated assertions passed against actual MessengerReplies, ReplyPolicy, ReplySchedule and ReplyTemplates with temporary Android API-shaped mocks (notification metadata, direct reply action, main thread, monotonic clock, channel manager). Covered session enable, duplicate rejection, global cooldown, 1-minute rotation, wrap, indefinite day, ignored group/outgoing events, explicit Stop, timed expiry, failed action/no retry/no rotation, notifications disabled, and listener disconnect. Not actual Android runtime behavior.
- Java syntax parsing: all 28 Java sources; XML syntax parsing: all 8 XML files. Full APK build not performed because Android SDK and Gradle dependencies were unavailable. No Samsung A16 or Messenger device test.
- Preserve unchanged project files, application ID, original user data stores and 2.0.2 swipe recovery. ZIP structure/integrity checked.

## Device acceptance checklist

1. Install with the same signing key over 2.0.2; no uninstall or clear data. Confirm existing Videos and Gallery workflows remain available.
2. Allow Notification access and status notifications. Set cooldown to 1 minute; check Until I turn it off; Apply and confirm.
3. From a known contact, send a new one-to-one incoming message; verify the notification direct reply. Another incoming message during the first 60 seconds must not auto-reply or be queued. After 60 seconds, send a genuinely new incoming message and verify one new reply. Repeat from a second chat; global minimum interval still applies.
4. Import examples/messenger-auto-replies.txt, check filename/count and Preview, choose rotation, Apply, and test successive new incoming messages separated by the cooldown. Verify correct order and wrap. Remove or import another file; Apply to replace the active snapshot. Invalid UTF-8, oversized or empty files must not replace the existing list.
5. Test finite duration = 1 minute, then Until I turn it off. Verify ongoing notification, expiry, Turn off, listener disconnection and no unexpected restart after reboot/app process death. Confirm group, outgoing, old/ambiguous and unsupported notifications do not receive auto-replies.
6. Confirm actual delivery within Messenger independently: action sent means Android accepted the notification action only.

## Previous release results

# Testing — GeoFlow 2.0.2

## Reported regression
The supplied Logcat shows two overlay attach/remove pairs separated by 45.062 and 45.276 seconds, followed by SocialSession.end and suppressed Toast. This matches the 45 s feed/target verification timeout; the suppressed reason is not recoverable from this excerpt alone.

## Verified in this release
- Java 17 source syntax parse of all 24 Java files; XML syntax validation of all 8 Android XML files.
- 22 simulated regression assertions passed executing actual SocialSession.java, SocialNodes.java, SocialPlan.java and Routine.java against local, temporary Android API-shaped mocks for window hierarchy, clock, gesture callbacks and control bar. This is not a real-device or full Android SDK compile.
- Covered: 45 s timeout retains overlay, manual swipe on unrecognized feed, automatic feed/timing, auto tab navigation, pause/resume, overlay focused-window fallback, foreign/ambiguous target rejection, comment and overlapping window rejection, changed window reconfirmation, temporary selector loss and recovery, target loss, screen lock, manual pause and resume, a rejected gesture retry, cancelled gesture confirmation, Stop, bounded timeout, and missing playback control recovery.
- ZIP structure verified; unrelated project files preserved. Original 2.0.1 compile fix retained.
- Full APK build / real Samsung A16 test still not available here.

## Device acceptance
Use Android Studio's existing Gradle setup, install the updated build without uninstalling or clearing data. Open the Videos dashboard, choose target, 3 intervals, 5 sec Watch, Pause 0. If the feed is not automatically detected, manually open Reels/Shorts and press Swipe here. Verify two timed swipes (three video intervals), Pause, Resume and Stop. Repeat with playback pause configured only if labelled play/pause controls are exposed. Confirm target-loss lock/rotation safety. Review last video result and filter Logcat by GeoFlowSocial.

## Previous release notes
# Testing — GeoFlow 2.0.1

- Fixed the reported Javac error in SocialActivity.java by separating the void-returning Intent.setClipData call from the fluent Intent construction.
- Retained the original share MIME type, destination package, EXTRA_STREAM and FLAG_GRANT_READ_URI_PERMISSION.
- Targeted Java 17 source/target compile regression check: original snippet reproduced `void cannot be dereferenced`; corrected snippet compiled and executed against a temporary Intent API-signature mock with void setClipData. MIME, package, URI, ClipData and read-grant flag assertions passed. This is not a full Android SDK compile.
- ZIP entry integrity and byte-for-byte preservation of unrelated files verified. Full APK compilation remains pending in Android Studio. Prior test results below are from v2.0.0.

# Testing — GeoFlow 2.0.0

## Locally verified in this release

- Java source parser, source/target language version 17: **24 Java files parsed successfully** (OpenJDK 21 compiler module).
- Android resource/manifest XML syntax: **8 XML files parsed successfully**.
- **31 pure-Java test methods passed, 0 failed**: 20 existing RoutineTest/PlaybackTest tests and 11 new SocialPlanTest/ReplyPolicyTest tests. Executed with a small temporary JUnit-style assertion/annotation runner using Java 17 source/target language options. The original test code remains standard JUnit 4 for Android Studio. This does not establish Android SDK type checking.
- Nine additional behavioral checks passed against a temporary mocked Android service/clock/controls/gesture environment: auto navigation, 3 intervals/2 swipes, timed pause/resume, missing Pause action, lock, target loss, manual Pause/Resume, Stop, rejected gesture. The simulation executes the actual SocialSession.java and SocialPlan.java, but mocks the Accessibility tree and platform dispatch; it is not an Android runtime test.
- Gradle build attempted: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --no-daemon`. Blocked at Gradle 8.9 distribution download (network unreachable). Android SDK is not installed in the preparation environment. BackupTest remains in the project but its org.json/JUnit dependencies were unavailable for this release run.
- No actual APK, physical Samsung A16 5G, emulator or third-party Facebook/YouTube/Messenger runtime test was performed. Accessibility selector recognition, Notification format and send/publish behavior require device validation.

## Device test checklist (Samsung Galaxy A16 5G / Android 11+)

After Android Studio Gradle sync and build, install the debug APK using the same signing key if upgrading. Export existing routines as a backup first.

| Scenario | Expected |
|---|---|
| Install/update over 1.1.0 | Existing routines retained; Social Automation tile shown |
| Original demo, recording, import/export, text | Same functionality as 1.1.0 |
| Video config outside range / >30 min | Clear validation message, no session started |
| Missing target app; Accessibility off | No automation, instructions to enable or install |
| Facebook / Lite / YouTube supported tab | Opens target, clicks recognized tab, waits for supported feed |
| Tab unsupported / altered layout | Manual positioning allowed for 45 s; timeout if feed not recognized |
| Watch-only, 3 videos, 5 s | Up to 2 upward swipes after timers, finish on last interval |
| Pause 3 s, resume 5 s | Actual pause and play when controls available; wait configured resume time then swipe |
| Hidden Pause/Play | Stops with understandable message, no blind tap |
| Lock, rotation, switch app, overlay obstruction | Stops safely |
| Pause/Resume / Stop from overlay | Timer pauses/resumes; Stop blocks subsequent actions |
| Pick gallery video → Facebook/YouTube | Selected video passed to available composer; no automatic publish |
| Cancel picker / unavailable file | No unintended upload; clear validation |
| Deny Notification access or status notifications | No auto-reply starts |
| New supported one-to-one message | Reply action attempted once if within session limits |
| Group, outgoing, old, ambiguous notification | No automatic reply |
| Notification update / repeat message | Duplicate/cooldown checked; no extra reply |
| Notification action canceled | No retry; clear status |
| Tap notification Turn off / expiry | Session disabled; no further auto-reply |
| Manual reply | Explicit selected fresh reply notification, user message confirmation |
| New outbound draft | Messenger composer opens only if supported; user chooses recipient and sends |

## Original 1.1.0 testing notes (historical, not a new device result)

# Testing — GeoFlow 1.1.0

## Verification bago ang ZIP release

- Java 17 syntax parsing at source-level type check gamit ang pansamantalang compatibility stubs.
- 25 test cases sa RoutineTest, PlaybackTest at BackupTest. Pumasa gamit ang local Java test harness at pansamantalang JSON compatibility shim. Hindi kasama ang stubs at shim sa app project.
- Service simulation gamit ang mocked Android lifecycle, screen, gesture callbacks, clock at local storage. Pumasa ang normal demo, double tap timing, manual checkpoint, step-by-step mode, pause sa countdown, pause habang may gesture, target loss, Stop, text/password guard, batch picker draft/undo, time limit at history check.
- Hindi na-verify ang aktuwal na APK build o Android device runtime sa environment ng paghahanda. Walang Android SDK at hindi umabot sa Gradle distribution server ang Gradle Wrapper.
- Ang mga source unit test ay naka-include sa project. Gamitin ang tunay na JUnit at org.json dependency sa Gradle.

## Android Studio verification

Patakbuhin sa project root.

```bat
gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Gamitin ang JDK 17 at SDK 35. Pagkatapos ng matagumpay na build, ikonekta ang iyong phone o emulator. Sa Android Studio, piliin ang **app → Run**. I-enable ang GeoFlow Controls sa Accessibility. Subukan ang nasa ibaba sa isang non-production device.

| Test | Inaasahang resulta |
| --- | --- |
| Fresh install | Buksan ang home, app picker, settings at practice demo |
| V1 migration | I-update ang v1.0.0 gamit ang parehong signing key; dapat nandoon pa ang mga lumang routine |
| Demo | Tap 1, Swipe 1 sa practice screen |
| Pagsasanay | Dalawang tap, maghihintay sa Resume, dalawang swipe |
| Teksto sample | I-tap ang practice input at Resume; magiging Kumusta, GeoFlow! ang value |
| Gesture timing | Ulit 3, maikling interval; tatlong action callbacks lamang |
| Step-by-step | Maghintay sa Resume bago ang kasunod na hakbang |
| Pause countdown at Pause habang tumatakbo | Walang susunod na hakbang hanggang Resume |
| Stop | Wala nang ipapadalang bagong gesture; maaaring matapos ang nauna nang ipinadala |
| Single picker | Piliin ang coordinate, bumalik, i-save at i-run sa Practice |
| Batch picker | Magmarka ng tap at swipe, Undo, Tapos, review, Idagdag lahat |
| Coordinate preview | Galawin ang slider; animated na direksiyon sa diagram nang walang external gesture |
| Pag-edit | Insert after, duplicate, move, Undo, Redo at rename |
| Rotation at lock | Kapag nag-rotate o pinatay ang screen, titigil ang aktibong run |
| Lumipat sa ibang app | Hihinto ang run kapag nawala ang aktibong target |
| App switch step | Makakapunta sa ibang piniling launcher app sa tamang pagkakasunod |
| Text unsupported o password | Tatanggi at hihinto kung unsupported o password type ang field |
| Valid backup | Export, import, review; mananatili ang original at may bagong copies |
| Invalid backup | Maputol ang import nang walang bagong routine |
| Search/favorite | Makikita ang mga tugma at nakauna ang paborito |
| Kasaysayan | May resulta at timestamp; Clear history ay walang buburahing routine |
| Facebook/Lite | Manu-manong buksan at ihanda ang feed; dalawang controlled na swipe |
| Walang Facebook/Lite | Run dialog magpapakita ng Palitan ang app |

Ulitin ang screen tests sa mga Android version at phone na balak mong suportahan. Ang successful callback ng gesture ay hindi garantiya na pareho ang magiging reaksyon ng iba't ibang app.
