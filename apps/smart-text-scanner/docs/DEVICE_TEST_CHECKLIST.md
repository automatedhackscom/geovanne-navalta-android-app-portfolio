# Android acceptance checklist — run after successful Gradle sync/build

Test target: user's Samsung Galaxy A16 5G, plus API 24–28 device/emulator if available. All items below are **PENDING** until observed on a device; check off only after testing. Record Android version, app version, camera lens, issue, screenshot and diagnostic log if failing.

## Build and migration
- [ ] Run `gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`; record success or first error.
- [ ] Install over v1.0.0 signed with same key; verify last session and old files accessible. If signatures differ, export first, then use separately installed test build.
- [ ] Grant and deny camera permission; image import works even when camera unavailable.
- [ ] Open app with light, dark, system themes; rotate and open keyboard; editor and buttons remain visible.

## Camera and OCR
- [ ] Rear camera live preview; hold on known Latin text for 3 stable frames; confirm one capture, no repeated duplicates.
- [ ] Manually capture exact same frame; text should append again.
- [ ] Pause stops new OCR work; manual Capture during pause succeeds; Resume automatic.
- [ ] Scroll through overlapping lines; scroll mode adds only new suffix and allows distant repetitions.
- [ ] Test low light, small text, low contrast, multilingual scripts individually; confidence threshold filters only available scores.
- [ ] Green bounding boxes align with text in portrait, landscape, both lenses and different zoom levels; draw ROI and confirm outside lines not included.
- [ ] Pinch zoom, tap focus, exposure endpoints, torch with rear lens, Flip to front and back; unsupported features report clearly.
- [ ] Enable document detection and correction: bright angled page on dark background, noisy background, shadow, and no detectable page. Verify yellow corners and sensible fallback.
- [ ] Import one JPEG with EXIF rotation; inspect four editable corners, adjust and correct, then test Original and Cancel.
- [ ] Batch 10 images plus one corrupt file; verify order, partial failure count, cancellation, no stale append after New or rotation/backgrounding.

## Text and storage
- [ ] Tap editor, confirm capture pause; type, paste, undo/redo, find-next, replace all, paragraph/cleanup, Unicode counter.
- [ ] Read selected text aloud, stop; missing voice handled. Translate English↔Filipino, wait for initial model download, then enable airplane mode and verify downloaded pair still translates.
- [ ] Create multiple sessions; assign folders, search by content and folder, open older session; kill/reopen and verify last active session.
- [ ] Verify autosave after edit and leaving screen; backup exists after writes; edit after 60 s, then restore local snapshot with undo. Confirm deleting a session requires authorization and removes corresponding snapshot.
- [ ] Export TXT and JSON UTF-8; open CSV in a spreadsheet; open DOCX in Word/LibreOffice; inspect PDF multiple pages including long lines and non-Latin text; verify ZIP session/folder/snapshot entries.
- [ ] Export using unavailable destination/cancel; no crash. Share text to a trusted app; test larger document export.

## Stability/performance
- [ ] Run 10 min live OCR, 10 min paused, and 100-image batch. Inspect memory, battery and app responsiveness via Android Studio Profiler (no numeric performance target asserted).
- [ ] Activate system battery saver; inspect Diagnostics effective interval, then turn off.
- [ ] Background app, return, switch cameras repeatedly, deny/revoke permission, interrupt model download and retry.
- [ ] Verify diagnostics contain useful operational messages but not OCR document text.
- [ ] Report any issue with steps, Android/API, screenshot, and diagnostic log.
