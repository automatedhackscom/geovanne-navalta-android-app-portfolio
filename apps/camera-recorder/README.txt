GEO CAMERA RECORDER 1.2.2 — ANDROID STUDIO PROJECT
Version code: 5 | Application ID: com.geo.camerarecorder

BUILD HOTFIX 1.2.2
- RecorderService: pass RecorderService.this to RecordingControls instead of the enclosing anonymous StateCallback. Retain the earlier qualified pause callback and VideoEditor imports.

BUILD HOTFIX 1.2.1
- RecorderService: explicitly reference the enclosing service from CameraCaptureSession.StateCallback (RecorderService.this::togglePause).
- VideoEditor: explicit Android dialog imports and Media3 Presentation import resolve the four ambiguous references.
- No feature removals or dependency changes. Full Android SDK build and device tests still required.

UPGRADE (Windows / Android Studio)
1. Stop all recordings and back up your current project and important videos.
2. Close the project in Android Studio. Extract this ZIP to a temporary folder.
3. Copy the contents of GeoCameraRecorder into your current project folder; overwrite supplied files. No old source files need to be deleted. Keep local.properties, .idea, .gradle, signing keys, and the existing gradle/wrapper/gradle-wrapper.jar. The binary wrapper JAR is not included. Use your existing trusted Gradle 8.9 wrapper JAR.
4. Open the same project, File > Sync Project with Gradle Files. The first sync of this update requires Internet access to resolve Media3 Transformer and Effect 1.5.1 and their transitive dependencies. Android Gradle Plugin 8.7.3, Gradle 8.9, compile SDK 35, target SDK 34, min SDK 24, Java 17 are unchanged. This target is intended for local testing, not a promise of Play Store compliance.
5. Select your physical Android phone and Run. For an APK use Build > Generate APKs. Install using the same signing key as the installed v1.1.0 to retain app data. The app does not require network access at runtime.

RECORDING BASICS (PRESERVED)
- Select front/rear camera and HD quality in the main screen. Optional microphone, auto zoom, direction duration (2–120 seconds), maximum zoom and auto stop (1–120 minutes). Start while app is visible. Android camera foreground service and notification remain visible during capture. Background/screen-off camera capture depends on OS and hardware restrictions. Stop from app/notification to finalize MP4.
- Show/hide camera preview during recording when the camera supports a second preview stream. A camera-only fallback is used if not supported. Preview resolution/FPS differ from video output.
- Screen recording requests Android MediaProjection consent every session. Protected content remains protected. Android can end projection at screen lock; do not expect screen recording to continue with the display off.

PRO RECORDING SETTINGS (new)
Open Pro recording settings, set options, then Save settings. Changes apply to the next recording unless a control is explicitly available live. Defaults preserve earlier behavior except safety protection is enabled by default (may be disabled in settings).
1. FACE CAM: enable visible facecam overlay, choose size and circular/rectangular frame, choose front/rear on main screen. Tap Grant overlay permission, allow it in system settings, then start screen recording and choose the ENTIRE screen. Drag the visible overlay using the REC timer; it contains the preview and controls. This is an overlay captured by the display, not an independent camera stream mixed in an offscreen compositor. Device policies/app-window capture may omit overlays. No separate camera MP4 in this mode. Hide removes the preview and toolbar for that session; use notification to stop. No camera/recording indicator is suppressed.
2. AUDIO: choose main microphone switch, none, mic, internal playback, or mixed mic+playback. Internal and mixed modes require Android 10+, RECORD_AUDIO and screen-sharing consent. Only eligible media/game/unknown audio whose app permits capture can be recorded. PCM sources are mixed with independent gains then encoded to AAC and muxed into the video after stop. The original video is retained if audio processing fails; after successful publish the intermediate silent video is removed. Synchronization is approximate and requires real-device testing. Internal/mixed mode disables segmentation and pause; Android may silence a source when simultaneous capture is unsupported. Mic-only mode uses MediaRecorder, not the custom gain mixer.
3. QUALITY: 480p to 4K cap, 24/30/60 fps, H.264 or preferred H.265, custom video/audio bitrates, camera orientation. Encoders and camera stream capabilities vary; unsupported requests may fall back or produce an explicit recording error. Standard HD options remain. Actual FPS/bitrate may differ. Screen orientation/aspect is determined at session start; rotation can letterbox or crop. H.265 requires a compatible player.
4. SEGMENTS: set 1/3/5/10 minutes approximate on Android 8+. Rollover uses MediaRecorder's max-filesize + next-output-file API, so durations depend on actual bitrate. Prior outputs are published once rollover is reported. Previously finalized segments are protected from a later interruption, not the active unfinished segment. If a rollover fails, recorder stops and attempts safe finalization. Internal/mixed audio disables rollover. Android 7 saves one file.
5. CAMERA CONTROLS: continuous autofocus when supported, exposure compensation, ISO (fixed 1/100 s in manual mode), white balance, stabilization, torch, night scene. Options depend on camera metadata. Live slider overrides auto zoom; Resume configured auto zoom restores configured behavior. Tap the live preview to request focus (approximate coordinate mapping on cropped/rotated preview). Snapshot captures a low-resolution preview JPEG; not a full-resolution still. ISO, torch, exposure, scene and white balance are configured before recording.
6. ZOOM: choose smooth cosine, linear, peak hold, quadratic, or custom keyframes. Select endpoint hold or min zoom; main screen sets max zoom and duration. Custom keyframes format 0:1,25:2,50:3,75:2,100:1 (normalized percentages across 2 x direction duration). Must start 0, finish 100, increasing times and matching endpoint zoom values. Keyframes use linear interpolation and the main maximum/hardware zoom cap; endpoint hold is represented by extra keyframes, not the separate hold setting. Built-in cinematic/inspection presets and one saved custom keyframe profile.
7. GALLERY: Video gallery & editor lists app-created completed videos from Movies/GeoCameraRecorder, with search, categories, sorting, thumbnails (Android 10+), playback, metadata, share, rename, confirmed deletion and storage summary. Shows up to 200 matching rows. Use system picker for other files. Android 7–9 needs storage permission. Android may restrict modifying files not owned by this installation; originals are never deleted by editor.
8. EDITOR: select one or multiple clips in desired sequence, Edit / merge selected clips. Set trim seconds (applied to every clip), rotate, crop/aspect 16:9/9:16/1:1/4:5, output resolution/bitrate, mute, text watermark and 0.5x/2x speed. Speed changes mute audio in this version. Exported video is H.264/AAC MP4. Bitrate is a request; if codec constraints or transmuxing apply exact filesize is not guaranteed. Keep the editor open during export. Source format combinations can fail on some devices. New file is saved under Edited; source videos remain intact. System picker can select multiple videos. Merging follows selection order.
9. FLOATING CONTROLS: enable and grant overlay permission. Visible movable timer, Stop, Pause/Resume (not internal/mixed audio), manual zoom+ and preview JPEG snapshot for camera recording, Hide. Hide removes overlay controls; ongoing notification remains available. Timers show elapsed wall time including pauses. The camera preview may be unavailable if hardware does not support its stream.
10. HEALTH: main screen displays battery, available storage, thermal status (Android 10+), and approximate recorded data during recording. If protection enabled, poll every 5 sec and safely stop for <=5% battery, <150 MiB free, or severe/critical thermal status >=4. This is not a guarantee against unexpected device shutdown, force-stop, encoder or storage failure. Temporary audio remux/edit requires additional free disk space.

OUTPUTS
Movies/GeoCameraRecorder/               Camera MP4
Movies/GeoCameraRecorder/ScreenRecordings/  Screen and eligible facecam MP4
Movies/GeoCameraRecorder/Edited/        Edited MP4
Pictures/GeoCameraRecorder/            Preview snapshots
Android 10+ uses MediaStore pending rows, publishes completed files. Android 7–9 uses public folders + media scanning.

TESTING CHECKLIST (physical Android phone required)
- Build and install, check Logcat on failure. Run 720p camera recording, toggle preview, lock screen for 20 seconds, stop; play output and check zoom and duration. Repeat with sound.
- Test manual zoom, tap focus, snapshot and custom preset. Try higher quality only after 720p works.
- Record screen with no audio then mic; verify permission dialog and output. Try internal then mixed audio with your own permitted media; verify video/audio sync and levels.
- Enable facecam and entire-screen capture; ensure preview is visible and recorded. Test drag, hide, stop, pause where supported.
- Enable 1-minute approximate segments; record long enough for rollover, verify multiple playable completed clips and notification Stop.
- Open gallery, try play/details and export a short 720p test with trim, watermark, crop and compression. Test merge on two clips. Check original remains.
- Check health dashboard. Do not deliberately overheat or fully drain the phone.

VALIDATION: source Java syntax parsing, XML parsing, ZIP integrity and standalone zoom/screen math tests. Full Android/Media3 dependency resolution, Android compile, APK install, live camera/overlay/audio/codec tests were not possible in the artifact-generation environment. This is an experimental feature-complete-category update, not a verified production release. If Gradle/build fails, send the complete Build Output or Logcat error (remove any sensitive data).

REFERENCES
https://developer.android.com/media/grow/media-projection
https://developer.android.com/media/platform/av-capture
https://developer.android.com/reference/android/media/MediaRecorder
https://developer.android.com/media/implement/editing-app
