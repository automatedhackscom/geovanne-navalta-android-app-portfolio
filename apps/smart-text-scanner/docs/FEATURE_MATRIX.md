# Feature matrix — v1.1.0
All 40 requested features have source implementations. “Host tested” indicates pure algorithms exercised on the JVM, not Android runtime verification. Android-dependent integrations remain pending a real Gradle build/device test.

| # | Feature | Implementation / behavior | Verification |
|---:|---|---|---|
| 1 | Adaptive scanning interval | Latency- and stability-based interval, configurable base | Host tested |
| 2 | Live text bounding boxes | ML Kit line bounds mapped through CameraX output transform, green overlay | Device pending |
| 3 | Recognition confidence filtering | Configurable line confidence percentage; zero or unavailable scores treated as unknown | Device pending |
| 4 | Advanced duplicate detection | Original fuzzy overlap preserved; fast exact path, bounded long-frame processing; optional scroll mode | Host tested |
| 5 | Intelligent paragraph reconstruction | Optional line joining, hyphen repair and list heuristic; explicit editor action | Host tested |
| 6 | Continuous scrolling capture | Suffix/prefix stitching preserves repeated passages farther back in history; scroll slowly and retain overlap | Host tested |
| 7 | Multilingual recognition | Selectable Latin, Chinese, Japanese, Korean, Devanagari bundled ML Kit models | Build/device pending |
| 8 | Selective area scanning | Drag a view-space ROI, filter line centers using CameraX transform; full frame restored by Clear area | Device pending |
| 9 | Pinch-to-zoom | CameraControl zoom ratio bounded by device supported range | Device pending |
| 10 | Tap-to-focus | CameraX metering point and auto-cancel | Device pending |
| 11 | Exposure adjustment | Seekbar across hardware exposure compensation index range; unsupported notice | Device pending |
| 12 | Front/rear switching | Camera selectors, rebind, flash and ROI reset | Device pending |
| 13 | Automatic document detection | Largest bright connected component + convexity, contrast and coverage checks | Synthetic host tested; camera pending |
| 14 | Perspective correction | Four-point matrix warp, automatic live/batch, adjustable single import | Geometry host tested; Android warp pending |
| 15 | Gallery image import | Android document picker, sampled bitmap and EXIF orientation | Device pending |
| 16 | Batch OCR | Sequential maximum 100 images, cancel and completion/failure counts | Device pending |
| 17 | Advanced editor | Editable document; editing pauses camera; bounded editor size | Device pending |
| 18 | Find and replace | Literal find-next, select, replace-all | Literal replacement host tested; UI pending |
| 19 | Undo and redo | Bounded 40 states / 2M chars per stack | Host tested |
| 20 | Word/character counter | Whitespace word and Unicode code-point count | Host tested |
| 21 | Automatic punctuation cleanup | Optional punctuation spacing and whitespace heuristic | Host tested |
| 22 | Text-to-speech | Android engine, selected text or all, chunked and stoppable | Device pending |
| 23 | Offline translation | ML Kit on-device translation; initial language model download required | Build/device pending |
| 24 | Clipboard integration | Android copy selection/all and paste | Device pending |
| 25 | Searchable scan history | Search file names, folder labels and document contents on disk executor | Device pending |
| 26 | Session management | Original private storage, open/new/delete with confirmation, last active session restore | Device pending |
| 27 | Folder organization | Logical metadata labels; search by folder | Device pending |
| 28 | Automatic backup | Per-session local rolling snapshot and backup ZIP export; restore with undo | Device pending |
| 29 | TXT export | Original UTF-8 export through Storage Access Framework | Device pending |
| 30 | PDF export | Android PdfDocument and StaticLayout text pagination | Device pending |
| 31 | DOCX export | OOXML ZIP with editable paragraphs | Host package/XML tested; office open pending |
| 32 | CSV/JSON export | CSV escaping/formula neutralization; JSON Unicode/control escaping | Host tested + Python parse |
| 33 | Modern Material Design | Material 3 DayNight, camera/editor split, scannable toolbar, system insets | Build/device pending |
| 34 | Light/dark themes | AppCompat system/light/dark preference | Device pending |
| 35 | Adaptive CPU utilization | KEEP_ONLY_LATEST, single-flight OCR, measured latency cadence, skip paused/background frames | Host cadence tested; performance pending |
| 36 | Battery optimization | Android power-save-aware longer interval and no new live OCR while paused/stopped | Host cadence tested; measurement pending |
| 37 | Memory management | Sampled images, bounded edit history, one in-flight OCR, recycle, lazy recognizers/close inactive | Host history tested; profiling pending |
| 38 | Error recovery | Task failures release image/proxy ownership; camera retry on Capture/Flip; atomic writes; clear status | Device pending |
| 39 | Diagnostic logging | Bounded logs and copyable device/API/cadence info without scanned text | Device pending |
| 40 | Custom settings | SharedPreferences persistence for theme, recognition, performance, corrections and backups | Device pending |

## Intentional constraints and tradeoffs

- OCR confidence is ML Kit line-level, not a guarantee of correctness. Models are selected by script, not automatically identified per frame. Latin supports English and Filipino text; recognition quality depends on script and image.
- ROI is line-center filtering, not sensor cropping or character-level masking. Document detection is a conservative bright-page heuristic, not a trained semantic detector; dark, shadowed, cluttered or curved documents may require manual correction. Camera perspective correction should be disabled for flat text/screens if detection is unreliable.
- Reconstruction, punctuation cleanup and merging are heuristics, not semantic AI; default cleanup/reconstruction/scroll modes are off to preserve original line structure and duplicate behavior. Explicit edits or reopening reconstruct the matching history from the visible editor text, so previously reconstructed paragraphs need not stitch identically.
- Original 0.9 similarity logic is intact on ordinary OCR sizes; if normalized nonidentical frames exceed 4,096 characters they are treated conservatively as different to bound edit-distance CPU. Manual Capture remains available.
- Editor cap: 1M UTF-16 units. Undo history is bounded. Single image decode is sampled; batch cap 100. TTS max 30k chars at once; translation max 15k chars. Large shares are redirected to file export.
- Local backup uses one rolling snapshot per session (minimum ~60 s refresh); it is not a complete version timeline or remote backup. ZIP backup is export-only; use individual TXT contents for manual recovery from ZIP. In-app restore uses local snapshot. CSV formula-like text is prefixed with an apostrophe for spreadsheet safety. DOCX and PDF are text-only, not original image layout.
- First translation download needs a suitable network; exact language/TTS availability depends on ML Kit and device engine. No cloud OCR, online AI correction, remote analytics, automatic permissions bypass, or device-specific hardware benchmark is claimed.
- English app UI is retained from the original; implementation guide and release notes are in English for developer portability.
