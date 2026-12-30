package com.geo.facecam;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import com.google.mlkit.vision.face.Face;
import java.util.ArrayList;
import java.util.List;

/**
 * Modern glowing corner-bracket overlay rendered above CameraX PreviewView.
 * Supports front-camera mirroring and shifts from mint to crimson while recording.
 */
public class FaceOverlayView extends View {
    private static final int COLOR_MINT = 0xFF54E6C1;
    private static final int COLOR_REC = 0xFFFF5A6E;
    private static final int COLOR_BADGE_BG = 0xCC0B1020;

    private final List<RectF> boxes = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();

    private final Paint bracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scanPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private boolean isRecording = false;
    private boolean showOverlay = true;
    private float density;

    public FaceOverlayView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;

        bracketPaint.setStyle(Paint.Style.STROKE);
        bracketPaint.setStrokeWidth(3.2f * density);
        bracketPaint.setStrokeCap(Paint.Cap.ROUND);
        bracketPaint.setStrokeJoin(Paint.Join.ROUND);

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(8f * density);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);

        badgeBgPaint.setStyle(Paint.Style.FILL);
        badgeBgPaint.setColor(COLOR_BADGE_BG);

        badgeTextPaint.setColor(0xFFFFFFFF);
        badgeTextPaint.setTextSize(11.5f * density);
        badgeTextPaint.setFakeBoldText(true);

        scanPaint.setStyle(Paint.Style.FILL);
    }

    public void setShowOverlay(boolean show) {
        this.showOverlay = show;
        if (!show) {
            boxes.clear();
            labels.clear();
        }
        invalidate();
    }

    public void setRecording(boolean recording) {
        if (this.isRecording != recording) {
            this.isRecording = recording;
            invalidate();
        }
    }

    public void clearFaces() {
        if (!boxes.isEmpty()) {
            boxes.clear();
            labels.clear();
            invalidate();
        }
    }

    public void updateFaces(List<Face> faces, int imageWidth, int imageHeight,
                            int rotationDegrees, boolean mirrorX) {
        boxes.clear();
        labels.clear();
        if (!showOverlay || faces == null || faces.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            invalidate();
            return;
        }

        boolean rotated = (rotationDegrees == 90 || rotationDegrees == 270);
        float srcW = rotated ? imageHeight : imageWidth;
        float srcH = rotated ? imageWidth : imageHeight;
        if (srcW <= 0f || srcH <= 0f) {
            invalidate();
            return;
        }

        // Match PreviewView FILL_CENTER scaling.
        float viewW = getWidth();
        float viewH = getHeight();
        float scale = Math.max(viewW / srcW, viewH / srcH);
        float offsetX = (viewW - srcW * scale) / 2f;
        float offsetY = (viewH - srcH * scale) / 2f;

        for (int i = 0; i < faces.size(); i++) {
            Face face = faces.get(i);
            Rect b = face.getBoundingBox();
            float left = b.left * scale + offsetX;
            float top = b.top * scale + offsetY;
            float right = b.right * scale + offsetX;
            float bottom = b.bottom * scale + offsetY;

            if (mirrorX) {
                float ml = viewW - right;
                float mr = viewW - left;
                left = ml;
                right = mr;
            }

            boxes.add(new RectF(left, top, right, bottom));
            Integer id = face.getTrackingId();
            String label = isRecording
                ? "REC • FACE " + (id != null ? "#" + id : (i + 1))
                : "FACE " + (id != null ? "#" + id : (i + 1));
            labels.add(label);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!showOverlay || boxes.isEmpty()) return;

        int accent = isRecording ? COLOR_REC : COLOR_MINT;
        int glow = isRecording ? 0x44FF5A6E : 0x4454E6C1;
        bracketPaint.setColor(accent);
        glowPaint.setColor(glow);
        scanPaint.setColor(isRecording ? 0x16FF5A6E : 0x1454E6C1);

        for (int i = 0; i < boxes.size(); i++) {
            RectF r = boxes.get(i);
            float corner = Math.max(18f * density, Math.min(r.width(), r.height()) * 0.24f);

            // Soft interior tint
            canvas.drawRoundRect(r, 14f * density, 14f * density, scanPaint);

            path.reset();
            // Top-left
            path.moveTo(r.left, r.top + corner);
            path.lineTo(r.left, r.top);
            path.lineTo(r.left + corner, r.top);
            // Top-right
            path.moveTo(r.right - corner, r.top);
            path.lineTo(r.right, r.top);
            path.lineTo(r.right, r.top + corner);
            // Bottom-right
            path.moveTo(r.right, r.bottom - corner);
            path.lineTo(r.right, r.bottom);
            path.lineTo(r.right - corner, r.bottom);
            // Bottom-left
            path.moveTo(r.left + corner, r.bottom);
            path.lineTo(r.left, r.bottom);
            path.lineTo(r.left, r.bottom - corner);

            canvas.drawPath(path, glowPaint);
            canvas.drawPath(path, bracketPaint);

            // Floating label pill above face box
            String label = labels.get(i);
            float textW = badgeTextPaint.measureText(label);
            float padH = 9f * density;
            float pillH = 22f * density;
            float pillTop = Math.max(8f * density, r.top - pillH - 6f * density);
            RectF pill = new RectF(r.left, pillTop, r.left + textW + padH * 2f, pillTop + pillH);
            canvas.drawRoundRect(pill, 11f * density, 11f * density, badgeBgPaint);
            badgeTextPaint.setColor(accent);
            canvas.drawText(label, pill.left + padH, pill.bottom - 7f * density, badgeTextPaint);
        }
    }
}
