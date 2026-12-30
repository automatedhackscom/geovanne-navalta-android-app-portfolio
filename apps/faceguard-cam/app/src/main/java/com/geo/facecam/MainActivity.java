package com.geo.facecam;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.Image;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.MediaStoreOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    // Modern dark navy + mint design tokens (inspired by GeoCountdownPro)
    private static final int COLOR_BG = 0xFF0B1020;
    private static final int COLOR_SURFACE = 0xFF141C2E;
    private static final int COLOR_PANEL = 0xFF1C2740;
    private static final int COLOR_STROKE = 0xFF2B3A5A;
    private static final int COLOR_MINT = 0xFF54E6C1;
    private static final int COLOR_REC = 0xFFFF5A6E;
    private static final int COLOR_AMBER = 0xFFF59E0B;
    private static final int COLOR_TEXT = 0xFFE8EFFA;
    private static final int COLOR_MUTED = 0xFF9BAEC8;

    private static final int REQ_PERMISSIONS = 401;
    private static final long TICK_MS = 250L;

    private LinearLayout root;
    private FrameLayout contentHost;
    private LinearLayout tabBar;

    // Camera page views
    private PreviewView previewView;
    private FaceOverlayView faceOverlay;
    private View statusDot;
    private TextView statusPillText;
    private TextView faceBadgeText;
    private TextView timerText;
    private TextView helperCaption;
    private Button shutterInner;
    private Button autoChip;
    private Button torchChip;
    private Button lensChip;

    // CameraX & ML Kit
    private ProcessCameraProvider cameraProvider;
    private Camera activeCamera;
    private VideoCapture<Recorder> videoCapture;
    private Recording activeRecording;
    private FaceDetector faceDetector;
    private ExecutorService cameraExecutor;

    // State
    private RecordingStore store;
    private int currentTab = 0; // 0 = Camera, 1 = Recordings, 2 = Settings
    private boolean useFrontCamera = true;
    private boolean torchOn = false;
    private boolean isRecording = false;
    private boolean isManualRecording = false;
    private boolean isStartingRecording = false;
    private int currentFaceCount = 0;
    private int peakFaceCount = 0;
    private long recordingStartMs = 0L;
    private long recordingWallStartMs = 0L;
    private long lastFaceSeenMs = 0L;
    private long lastStopMs = 0L;
    private String pendingTriggerType = "AUTO";
    private String pendingLens = "FRONT";
    private boolean pendingStartSound = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable uiTicker = new Runnable() {
        @Override
        public void run() {
            tickState();
            mainHandler.postDelayed(this, TICK_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = RecordingStore.get(this);
        useFrontCamera = Prefs.useFrontCamera(this);
        cameraExecutor = Executors.newSingleThreadExecutor();

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("tab", 0);
        }

        if (Prefs.keepScreenOn(this)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        buildFaceDetector();
        buildShell();
        renderTab(currentTab);

        if (!hasCameraPermission()) {
            requestAppPermissions();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        mainHandler.post(uiTicker);
        if (currentTab == 0 && hasCameraPermission()) {
            startCamera();
        }
    }

    @Override
    protected void onPause() {
        mainHandler.removeCallbacks(uiTicker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopRecordingIfActive();
        if (faceDetector != null) {
            faceDetector.close();
        }
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        super.onDestroy();
    }

    // ---------- Helpers ----------

    private int dp(float n) {
        return (int) (n * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int fillColor, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable roundedStroke(int fillColor, int strokeColor, float radiusDp, float strokeDp) {
        GradientDrawable d = rounded(fillColor, radiusDp);
        d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    private TextView text(String content, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(content);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private Button pillButton(String label, int bgColor, int textColor, Runnable onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(13f);
        b.setTextColor(textColor);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setMinimumHeight(dp(40));
        b.setStateListAnimator(null);
        RippleDrawable ripple = new RippleDrawable(
            ColorStateList.valueOf(0x44FFFFFF),
            rounded(bgColor, 16),
            null
        );
        b.setBackground(ripple);
        b.setOnClickListener(v -> {
            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(75)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(110).start())
                .start();
            onClick.run();
        });
        return b;
    }

    private void addGap(LinearLayout parent, float heightDp) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)));
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // ---------- Shell & Navigation ----------

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);
        root.setPadding(dp(16), dp(16), dp(16), dp(14));
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                root.setPadding(dp(16), bars.top + dp(10), dp(16), bars.bottom + dp(10));
                return insets;
            });
        }

        // Modern compact header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        TextView brand = text("GEO / VISION STUDIO", 11.5f, COLOR_MINT, true);
        brand.setLetterSpacing(0.12f);
        TextView appTitle = text("FaceGuard Cam", 26f, COLOR_TEXT, true);
        header.addView(brand);
        header.addView(appTitle);
        root.addView(header);

        addGap(root, 10);

        // Segmented pill navigation bar
        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabBar.setBackground(roundedStroke(COLOR_SURFACE, COLOR_STROKE, 18, 1));
        root.addView(tabBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        addGap(root, 12);

        contentHost = new FrameLayout(this);
        root.addView(contentHost, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void renderTabBar() {
        tabBar.removeAllViews();
        String[] labels = {"Camera", "Recordings", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean active = (i == currentTab);
            Button b = pillButton(
                labels[i],
                active ? COLOR_MINT : 0x00000000,
                active ? COLOR_BG : COLOR_MUTED,
                () -> {
                    if (currentTab != idx) {
                        currentTab = idx;
                        renderTab(idx);
                    }
                }
            );
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            tabBar.addView(b, lp);
        }
    }

    private void renderTab(int tab) {
        renderTabBar();
        contentHost.removeAllViews();
        if (tab == 0) {
            renderCameraPage();
        } else if (tab == 1) {
            renderRecordingsPage();
        } else {
            renderSettingsPage();
        }
    }

    // ---------- Tab 0: Camera Viewfinder ----------

    private void renderCameraPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        contentHost.addView(page, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Rounded viewfinder card
        FrameLayout viewfinderCard = new FrameLayout(this);
        viewfinderCard.setBackground(roundedStroke(COLOR_SURFACE, COLOR_STROKE, 24, 1));
        viewfinderCard.setClipToOutline(true);
        LinearLayout.LayoutParams vfParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        page.addView(viewfinderCard, vfParams);

        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        viewfinderCard.addView(previewView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        faceOverlay = new FaceOverlayView(this);
        faceOverlay.setShowOverlay(Prefs.showOverlay(this));
        faceOverlay.setRecording(isRecording);
        viewfinderCard.addView(faceOverlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Top floating status bar inside viewfinder
        LinearLayout topHud = new LinearLayout(this);
        topHud.setOrientation(LinearLayout.HORIZONTAL);
        topHud.setGravity(Gravity.CENTER_VERTICAL);
        topHud.setPadding(dp(12), dp(12), dp(12), dp(8));

        LinearLayout statusPill = new LinearLayout(this);
        statusPill.setOrientation(LinearLayout.HORIZONTAL);
        statusPill.setGravity(Gravity.CENTER_VERTICAL);
        statusPill.setPadding(dp(12), dp(6), dp(12), dp(6));
        statusPill.setBackground(rounded(0xCC0B1020, 20));

        statusDot = new View(this);
        statusDot.setBackground(rounded(COLOR_MINT, 6));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.setMarginEnd(dp(7));
        statusPill.addView(statusDot, dotLp);

        statusPillText = text("ARMED", 11.5f, COLOR_TEXT, true);
        statusPillText.setLetterSpacing(0.06f);
        statusPill.addView(statusPillText);
        topHud.addView(statusPill);

        View spacer = new View(this);
        topHud.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        faceBadgeText = text("0 FACES", 11.5f, COLOR_MINT, true);
        faceBadgeText.setPadding(dp(11), dp(6), dp(11), dp(6));
        faceBadgeText.setBackground(rounded(0xCC0B1020, 20));
        topHud.addView(faceBadgeText);

        viewfinderCard.addView(topHud, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Permission fallback banner if camera not granted
        if (!hasCameraPermission()) {
            LinearLayout permOverlay = new LinearLayout(this);
            permOverlay.setOrientation(LinearLayout.VERTICAL);
            permOverlay.setGravity(Gravity.CENTER);
            permOverlay.setPadding(dp(24), dp(24), dp(24), dp(24));
            permOverlay.setBackgroundColor(0xE80B1020);
            TextView msg = text("Camera Access Needed", 19f, COLOR_TEXT, true);
            msg.setGravity(Gravity.CENTER);
            TextView sub = text(
                "Grant camera permission so FaceGuard Cam can detect faces and record video automatically.",
                13.5f, COLOR_MUTED, false);
            sub.setGravity(Gravity.CENTER);
            permOverlay.addView(msg);
            addGap(permOverlay, 8);
            permOverlay.addView(sub);
            addGap(permOverlay, 16);
            permOverlay.addView(pillButton("Grant Camera Permission", COLOR_MINT, COLOR_BG, this::requestAppPermissions));
            viewfinderCard.addView(permOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }

        addGap(page, 12);

        // Control deck card
        LinearLayout deck = new LinearLayout(this);
        deck.setOrientation(LinearLayout.VERTICAL);
        deck.setPadding(dp(14), dp(12), dp(14), dp(14));
        deck.setBackground(roundedStroke(COLOR_SURFACE, COLOR_STROKE, 22, 1));
        page.addView(deck);

        timerText = text("00:00", 22f, COLOR_TEXT, true);
        timerText.setGravity(Gravity.CENTER);
        deck.addView(timerText);

        helperCaption = text("Auto-record armed — waiting for face", 12.5f, COLOR_MUTED, false);
        helperCaption.setGravity(Gravity.CENTER);
        deck.addView(helperCaption);

        addGap(deck, 10);

        // Main shutter row
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        deck.addView(controls);

        boolean autoOn = Prefs.isAutoRecord(this);
        autoChip = pillButton(
            autoOn ? "AUTO: ON" : "AUTO: OFF",
            autoOn ? COLOR_PANEL : COLOR_BG,
            autoOn ? COLOR_MINT : COLOR_MUTED,
            () -> {
                boolean next = !Prefs.isAutoRecord(this);
                Prefs.of(this).edit().putBoolean(Prefs.KEY_AUTO_RECORD, next).apply();
                autoChip.setText(next ? "AUTO: ON" : "AUTO: OFF");
                autoChip.setTextColor(next ? COLOR_MINT : COLOR_MUTED);
                autoChip.setBackground(rounded(next ? COLOR_PANEL : COLOR_BG, 16));
                if (!next && isRecording && !isManualRecording) {
                    stopRecordingIfActive();
                }
                tickState();
            }
        );
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        leftLp.setMarginEnd(dp(10));
        controls.addView(autoChip, leftLp);

        // Circular modern shutter button
        FrameLayout shutterOuter = new FrameLayout(this);
        shutterOuter.setBackground(roundedStroke(0x00000000, COLOR_TEXT, 40, 3));
        shutterInner = new Button(this);
        shutterInner.setStateListAnimator(null);
        shutterInner.setBackground(rounded(isRecording ? COLOR_REC : COLOR_MINT, isRecording ? 10 : 30));
        shutterInner.setOnClickListener(v -> toggleManualRecording());
        FrameLayout.LayoutParams innerLp = new FrameLayout.LayoutParams(dp(50), dp(50), Gravity.CENTER);
        shutterOuter.addView(shutterInner, innerLp);
        controls.addView(shutterOuter, new LinearLayout.LayoutParams(dp(66), dp(66)));

        lensChip = pillButton(
            useFrontCamera ? "FRONT" : "BACK",
            COLOR_PANEL,
            COLOR_TEXT,
            () -> {
                if (isRecording) {
                    toast("Stop recording before switching camera.");
                    return;
                }
                useFrontCamera = !useFrontCamera;
                torchOn = false;
                Prefs.of(this).edit().putBoolean(Prefs.KEY_USE_FRONT_CAMERA, useFrontCamera).apply();
                lensChip.setText(useFrontCamera ? "FRONT" : "BACK");
                updateTorchButton();
                if (hasCameraPermission()) startCamera();
            }
        );
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        rightLp.setMarginStart(dp(10));
        controls.addView(lensChip, rightLp);

        addGap(deck, 8);

        // Torch toggle for rear camera
        torchChip = pillButton("Torch: Off", COLOR_PANEL, COLOR_MUTED, () -> {
            if (useFrontCamera || activeCamera == null || !activeCamera.getCameraInfo().hasFlashUnit()) {
                toast("Torch available on rear camera only.");
                return;
            }
            torchOn = !torchOn;
            activeCamera.getCameraControl().enableTorch(torchOn);
            updateTorchButton();
        });
        deck.addView(torchChip, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(36)));
        updateTorchButton();

        if (hasCameraPermission()) {
            startCamera();
        }
        tickState();
    }

    private void updateTorchButton() {
        if (torchChip == null) return;
        if (useFrontCamera) {
            torchChip.setText("Torch (Back Camera Only)");
            torchChip.setTextColor(COLOR_MUTED);
            torchChip.setAlpha(0.55f);
        } else {
            torchChip.setAlpha(1f);
            torchChip.setText(torchOn ? "Torch: ON" : "Torch: Off");
            torchChip.setTextColor(torchOn ? COLOR_AMBER : COLOR_TEXT);
        }
    }

    // ---------- Tab 1: Recordings History ----------

    private void renderRecordingsPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        contentHost.addView(scroll);

        List<RecordingStore.Clip> clips = store.listAll();
        int autoCount = 0;
        long totalMs = 0L;
        for (RecordingStore.Clip c : clips) {
            if ("AUTO".equalsIgnoreCase(c.triggerType)) autoCount++;
            totalMs += c.durationMs;
        }

        // Summary KPI strip
        LinearLayout summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.HORIZONTAL);
        summary.setPadding(dp(14), dp(14), dp(14), dp(14));
        summary.setBackground(roundedStroke(COLOR_SURFACE, COLOR_STROKE, 20, 1));
        list.addView(summary);

        summary.addView(kpiCell("CLIPS", String.valueOf(clips.size())));
        summary.addView(kpiCell("AUTO", String.valueOf(autoCount)));
        summary.addView(kpiCell("TOTAL", TriggerLogic.formatDuration(totalMs)));

        addGap(list, 12);

        if (clips.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(24), dp(40), dp(24), dp(40));
            empty.setBackground(roundedStroke(COLOR_SURFACE, COLOR_STROKE, 20, 1));
            empty.addView(text("No recordings yet", 18f, COLOR_TEXT, true));
            addGap(empty, 6);
            TextView hint = text(
                "Videos captured automatically when a face is detected (or manually) appear here and are saved in Movies/FaceGuardCam.",
                13.5f, COLOR_MUTED, false);
            hint.setGravity(Gravity.CENTER);
            empty.addView(hint);
            list.addView(empty);
            return;
        }

        DateFormat fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
        for (RecordingStore.Clip clip : clips) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(14), dp(14), dp(12));
            card.setBackground(roundedStroke(COLOR_SURFACE, COLOR_STROKE, 18, 1));

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = text(clip.title, 15.5f, COLOR_TEXT, true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setSingleLine(true);
            topRow.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            boolean isAuto = "AUTO".equalsIgnoreCase(clip.triggerType);
            TextView badge = text(TriggerLogic.labelForTrigger(clip.triggerType), 10.5f,
                isAuto ? COLOR_BG : COLOR_TEXT, true);
            badge.setPadding(dp(8), dp(3), dp(8), dp(3));
            badge.setBackground(rounded(isAuto ? COLOR_MINT : COLOR_PANEL, 10));
            topRow.addView(badge);
            card.addView(topRow);

            addGap(card, 5);
            card.addView(text(
                fmt.format(new Date(clip.createdAtMs)) + " • " + clip.lens + " • " +
                TriggerLogic.formatDuration(clip.durationMs) + " • Peak " + clip.maxFaces + " face(s)",
                12f, COLOR_MUTED, false
            ));

            addGap(card, 10);
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);

            Button playBtn = pillButton("Play", COLOR_MINT, COLOR_BG, () -> openClip(clip));
            Button shareBtn = pillButton("Share", COLOR_PANEL, COLOR_TEXT, () -> shareClip(clip));
            Button delBtn = pillButton("Delete", 0x33FF5A6E, COLOR_REC, () -> confirmDelete(clip));

            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, dp(36), 1f);
            ap.setMargins(dp(3), 0, dp(3), 0);
            actions.addView(playBtn, ap);
            actions.addView(shareBtn, ap);
            actions.addView(delBtn, ap);
            card.addView(actions);

            list.addView(card);
            addGap(list, 10);
        }
    }

    private LinearLayout kpiCell(String label, String value) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.addView(text(value, 21f, COLOR_MINT, true));
        box.addView(text(label, 10.5f, COLOR_MUTED, true));
        return box;
    }

    private void openClip(RecordingStore.Clip clip) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(Uri.parse(clip.uriString), "video/mp4");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            toast("Unable to open video player for this clip.");
        }
    }

    private void shareClip(RecordingStore.Clip clip) {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("video/mp4");
            intent.putExtra(Intent.EXTRA_STREAM, Uri.parse(clip.uriString));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Share video"));
        } catch (Exception e) {
            toast("Unable to share clip.");
        }
    }

    private void confirmDelete(RecordingStore.Clip clip) {
        new AlertDialog.Builder(this)
            .setTitle("Delete recording?")
            .setMessage("Remove \"" + clip.title + "\" from history and device storage?")
            .setPositiveButton("Delete", (d, w) -> {
                try {
                    getContentResolver().delete(Uri.parse(clip.uriString), null, null);
                } catch (Exception ignored) {}
                store.deleteClip(clip.id);
                renderRecordingsPage();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    // ---------- Tab 2: Settings ----------

    private void renderSettingsPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        contentHost.addView(scroll);

        // Auto-Trigger Card
        LinearLayout autoCard = settingsSection(list, "FACE AUTO-TRIGGER");

        addSwitchRow(autoCard, "Auto-record when face detected",
            Prefs.isAutoRecord(this),
            checked -> Prefs.of(this).edit().putBoolean(Prefs.KEY_AUTO_RECORD, checked).apply());

        addSpinnerRow(autoCard, "Recording duration after trigger",
            new String[]{"5 seconds", "10 seconds", "15 seconds", "30 seconds", "60 seconds", "Continuous (until face leaves)"},
            new int[]{5, 10, 15, 30, 60, 0},
            Prefs.clipSeconds(this),
            val -> Prefs.of(this).edit().putInt(Prefs.KEY_CLIP_SECONDS, val).apply());

        addSpinnerRow(autoCard, "Cooldown between auto-clips",
            new String[]{"3 seconds", "5 seconds", "10 seconds", "30 seconds"},
            new int[]{3, 5, 10, 30},
            Prefs.cooldownSeconds(this),
            val -> Prefs.of(this).edit().putInt(Prefs.KEY_COOLDOWN_SECONDS, val).apply());

        addSpinnerRow(autoCard, "Detection range (min face size)",
            new String[]{"Close (large face)", "Balanced (recommended)", "Wide (smaller/farther face)"},
            new int[]{22, 12, 8},
            Math.round(Prefs.minFaceRatio(this) * 100f),
            val -> {
                Prefs.of(this).edit().putFloat(Prefs.KEY_MIN_FACE_RATIO, val / 100f).apply();
                buildFaceDetector();
            });

        addGap(list, 12);

        // Video & Display Card
        LinearLayout videoCard = settingsSection(list, "VIDEO & DISPLAY");

        addSwitchRow(videoCard, "Record audio with video",
            Prefs.recordAudio(this),
            checked -> Prefs.of(this).edit().putBoolean(Prefs.KEY_RECORD_AUDIO, checked).apply());

        addSwitchRow(videoCard, "Full HD 1080p quality (off = HD 720p)",
            Prefs.videoQualityFhd(this),
            checked -> Prefs.of(this).edit().putBoolean(Prefs.KEY_VIDEO_QUALITY_FHD, checked).apply());

        addSwitchRow(videoCard, "Show face reticle overlay",
            Prefs.showOverlay(this),
            checked -> {
                Prefs.of(this).edit().putBoolean(Prefs.KEY_SHOW_OVERLAY, checked).apply();
                if (faceOverlay != null) faceOverlay.setShowOverlay(checked);
            });

        addSwitchRow(videoCard, "Keep screen awake while open",
            Prefs.keepScreenOn(this),
            checked -> {
                Prefs.of(this).edit().putBoolean(Prefs.KEY_KEEP_SCREEN_ON, checked).apply();
                if (checked) {
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } else {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            });

        addGap(list, 12);

        // Permissions & Privacy Card
        LinearLayout permCard = settingsSection(list, "PERMISSIONS & LOCAL STORAGE");
        permCard.addView(text(
            "Camera: " + (hasCameraPermission() ? "Granted" : "Not granted") +
            "  •  Microphone: " + (hasAudioPermission() ? "Granted" : "Optional / Denied"),
            13f, COLOR_TEXT, false));
        addGap(permCard, 6);
        permCard.addView(text(
            "All face detection runs locally on-device using Google ML Kit. Videos are saved directly to Movies/FaceGuardCam with no cloud upload or login required.",
            12.5f, COLOR_MUTED, false));
        addGap(permCard, 10);

        LinearLayout pRow = new LinearLayout(this);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        pRow.addView(pillButton("Request Permissions", COLOR_MINT, COLOR_BG, this::requestAppPermissions), lp);
        pRow.addView(pillButton("App Settings", COLOR_PANEL, COLOR_TEXT, () -> {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        }), lp);
        permCard.addView(pRow);

        addGap(list, 20);
    }

    private LinearLayout settingsSection(LinearLayout parent, String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(roundedStroke(COLOR_SURFACE, COLOR_STROKE, 20, 1));
        TextView heading = text(title, 11.5f, COLOR_MINT, true);
        heading.setLetterSpacing(0.1f);
        card.addView(heading);
        addGap(card, 8);
        parent.addView(card);
        return card;
    }

    private interface BoolCallback { void onChanged(boolean value); }
    private interface IntCallback { void onChanged(int value); }

    private void addSwitchRow(LinearLayout parent, String label, boolean initial, BoolCallback cb) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(COLOR_TEXT);
        sw.setTextSize(14f);
        sw.setChecked(initial);
        sw.setPadding(0, dp(8), 0, dp(8));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> cb.onChanged(isChecked));
        parent.addView(sw);
    }

    private void addSpinnerRow(LinearLayout parent, String label, String[] options, int[] values,
                               int currentVal, IntCallback cb) {
        addGap(parent, 6);
        parent.addView(text(label, 12.5f, COLOR_MUTED, false));
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_dropdown_item, options);
        sp.setAdapter(adapter);
        int selected = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == currentVal) {
                selected = i;
                break;
            }
        }
        sp.setSelection(selected);
        sp.setBackground(rounded(COLOR_PANEL, 12));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            boolean first = true;
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int position, long id) {
                if (first) {
                    first = false;
                    return;
                }
                cb.onChanged(values[position]);
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        spLp.topMargin = dp(4);
        parent.addView(sp, spLp);
    }

    // ---------- Permissions ----------

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasAudioPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAppPermissions() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_PERMISSIONS);
        } else {
            ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO
            }, REQ_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSIONS) {
            renderTab(currentTab);
        }
    }

    // ---------- CameraX + ML Kit Face Detection ----------

    private void buildFaceDetector() {
        if (faceDetector != null) {
            faceDetector.close();
        }
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(Prefs.minFaceRatio(this))
            .enableTracking()
            .build();
        faceDetector = FaceDetection.getClient(options);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                bindCameraUseCases();
            } catch (Exception e) {
                toast("Camera initialization failed: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases() {
        if (cameraProvider == null || previewView == null) return;

        cameraProvider.unbindAll();

        CameraSelector selector = useFrontCamera
            ? CameraSelector.DEFAULT_FRONT_CAMERA
            : CameraSelector.DEFAULT_BACK_CAMERA;

        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ImageAnalysis analysis = new ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build();
        analysis.setAnalyzer(cameraExecutor, this::analyzeFrame);

        Quality quality = Prefs.videoQualityFhd(this) ? Quality.FHD : Quality.HD;
        QualitySelector qualitySelector = QualitySelector.from(
            quality, FallbackStrategy.higherQualityOrLowerThan(Quality.SD));
        Recorder recorder = new Recorder.Builder()
            .setQualitySelector(qualitySelector)
            .build();
        videoCapture = VideoCapture.withOutput(recorder);

        try {
            activeCamera = cameraProvider.bindToLifecycle(this, selector, preview, analysis, videoCapture);
        } catch (Exception e) {
            toast("Unable to bind camera use cases.");
        }
    }

    @SuppressLint("UnsafeOptInUsageError")
    @ExperimentalGetImage
    private void analyzeFrame(@NonNull ImageProxy imageProxy) {
        Image mediaImage = imageProxy.getImage();
        if (mediaImage == null || faceDetector == null) {
            imageProxy.close();
            return;
        }
        int rotation = imageProxy.getImageInfo().getRotationDegrees();
        int width = imageProxy.getWidth();
        int height = imageProxy.getHeight();
        InputImage input = InputImage.fromMediaImage(mediaImage, rotation);

        faceDetector.process(input)
            .addOnSuccessListener(faces -> handleFaces(faces, width, height, rotation))
            .addOnCompleteListener(task -> imageProxy.close());
    }

    private void handleFaces(List<Face> faces, int width, int height, int rotation) {
        long now = SystemClock.elapsedRealtime();
        int count = faces == null ? 0 : faces.size();
        currentFaceCount = count;
        if (count > 0) {
            lastFaceSeenMs = now;
            if (isRecording && count > peakFaceCount) {
                peakFaceCount = count;
            }
        }

        mainHandler.post(() -> {
            if (faceOverlay != null) {
                faceOverlay.setRecording(isRecording);
                faceOverlay.updateFaces(faces, width, height, rotation, useFrontCamera);
            }
            if (faceBadgeText != null) {
                faceBadgeText.setText(count + (count == 1 ? " FACE" : " FACES"));
                faceBadgeText.setTextColor(count > 0 ? (isRecording ? COLOR_REC : COLOR_MINT) : COLOR_MUTED);
            }
            evaluateTrigger(now);
        });
    }

    // ---------- Auto-Record Trigger & VideoCapture ----------

    private void evaluateTrigger(long now) {
        TriggerLogic.Action action = TriggerLogic.evaluate(
            Prefs.isAutoRecord(this),
            isRecording || isStartingRecording,
            isManualRecording,
            currentFaceCount,
            now,
            recordingStartMs,
            lastFaceSeenMs,
            lastStopMs,
            Prefs.clipSeconds(this),
            Prefs.cooldownSeconds(this)
        );

        if (action == TriggerLogic.Action.START_AUTO) {
            startRecording(false);
        } else if (action == TriggerLogic.Action.STOP_AUTO) {
            stopRecordingIfActive();
        }
    }

    private void tickState() {
        long now = SystemClock.elapsedRealtime();
        if (currentTab == 0) {
            evaluateTrigger(now);
            updateCameraHud(now);
        }
    }

    private void updateCameraHud(long now) {
        if (statusPillText == null || statusDot == null || timerText == null || helperCaption == null) {
            return;
        }
        TriggerLogic.Mode mode = TriggerLogic.resolveMode(
            Prefs.isAutoRecord(this),
            isRecording,
            isManualRecording,
            now,
            lastStopMs,
            Prefs.cooldownSeconds(this)
        );

        switch (mode) {
            case RECORDING_AUTO:
                statusPillText.setText("REC • AUTO FACE");
                statusDot.setBackground(rounded(COLOR_REC, 6));
                timerText.setText(TriggerLogic.formatDuration(now - recordingStartMs));
                timerText.setTextColor(COLOR_REC);
                int clipSec = Prefs.clipSeconds(this);
                helperCaption.setText(clipSec > 0
                    ? "Auto-recording face clip (" + clipSec + "s target)"
                    : "Continuous auto-recording while face is visible");
                break;
            case RECORDING_MANUAL:
                statusPillText.setText("REC • MANUAL");
                statusDot.setBackground(rounded(COLOR_REC, 6));
                timerText.setText(TriggerLogic.formatDuration(now - recordingStartMs));
                timerText.setTextColor(COLOR_REC);
                helperCaption.setText("Tap shutter button to stop & save");
                break;
            case COOLDOWN:
                long rem = TriggerLogic.cooldownRemainingSec(now, lastStopMs, Prefs.cooldownSeconds(this));
                statusPillText.setText("COOLDOWN " + rem + "s");
                statusDot.setBackground(rounded(COLOR_AMBER, 6));
                timerText.setText("00:00");
                timerText.setTextColor(COLOR_TEXT);
                helperCaption.setText("Ready to detect again in " + rem + "s");
                break;
            case ARMED:
                statusPillText.setText(currentFaceCount > 0 ? "FACE LOCKED" : "ARMED");
                statusDot.setBackground(rounded(COLOR_MINT, 6));
                timerText.setText("00:00");
                timerText.setTextColor(COLOR_TEXT);
                helperCaption.setText("Auto-record armed — waiting for face");
                break;
            case DISARMED:
            default:
                statusPillText.setText("STANDBY");
                statusDot.setBackground(rounded(COLOR_MUTED, 6));
                timerText.setText("00:00");
                timerText.setTextColor(COLOR_TEXT);
                helperCaption.setText("Auto-record paused — use shutter to record manually");
                break;
        }

        if (shutterInner != null) {
            shutterInner.setBackground(rounded(isRecording ? COLOR_REC : COLOR_MINT, isRecording ? 10 : 30));
        }
    }

    private void toggleManualRecording() {
        if (isRecording) {
            stopRecordingIfActive();
        } else {
            startRecording(true);
        }
    }

    @SuppressLint("MissingPermission")
    private void startRecording(boolean manual) {
        if (videoCapture == null || isRecording || isStartingRecording) return;
        if (!hasCameraPermission()) {
            toast("Grant camera permission first.");
            return;
        }

        isStartingRecording = true;
        isManualRecording = manual;
        pendingTriggerType = manual ? "MANUAL" : "AUTO";
        pendingLens = useFrontCamera ? "FRONT" : "BACK";
        pendingStartSound = Prefs.recordAudio(this) && hasAudioPermission();
        peakFaceCount = Math.max(currentFaceCount, manual ? 0 : 1);

        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String displayName = (manual ? "FG_MANUAL_" : "FG_AUTO_") + stamp;

        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, displayName);
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/FaceGuardCam");
        }

        MediaStoreOutputOptions outputOptions = new MediaStoreOutputOptions.Builder(
            getContentResolver(),
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build();

        androidx.camera.video.PendingRecording pending = videoCapture.getOutput()
            .prepareRecording(this, outputOptions);
        if (pendingStartSound) {
            pending = pending.withAudioEnabled();
        }

        final String clipTitle = displayName;
        activeRecording = pending.start(ContextCompat.getMainExecutor(this), event -> {
            if (event instanceof VideoRecordEvent.Start) {
                isStartingRecording = false;
                isRecording = true;
                recordingStartMs = SystemClock.elapsedRealtime();
                recordingWallStartMs = System.currentTimeMillis();
                if (faceOverlay != null) faceOverlay.setRecording(true);
                updateCameraHud(recordingStartMs);
            } else if (event instanceof VideoRecordEvent.Finalize) {
                VideoRecordEvent.Finalize fin = (VideoRecordEvent.Finalize) event;
                long durMs = Math.max(0L, SystemClock.elapsedRealtime() - recordingStartMs);
                isStartingRecording = false;
                isRecording = false;
                isManualRecording = false;
                lastStopMs = SystemClock.elapsedRealtime();
                activeRecording = null;
                if (faceOverlay != null) faceOverlay.setRecording(false);

                if (!fin.hasError()) {
                    Uri savedUri = fin.getOutputResults().getOutputUri();
                    store.insertClip(
                        clipTitle,
                        savedUri.toString(),
                        pendingTriggerType,
                        pendingLens,
                        recordingWallStartMs > 0 ? recordingWallStartMs : System.currentTimeMillis(),
                        durMs,
                        peakFaceCount
                    );
                    toast((pendingTriggerType.equals("AUTO") ? "Auto-saved: " : "Saved: ") + clipTitle);
                } else {
                    toast("Recording stopped with error: " + fin.getError());
                }
                updateCameraHud(lastStopMs);
            }
        });
    }

    private void stopRecordingIfActive() {
        if (activeRecording != null) {
            activeRecording.stop();
        }
    }
}
