package com.geo.camerarecorder;
import android.graphics.Rect;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.MediaRecorder;
import android.util.Range;
import android.util.Size;
import java.util.Arrays;

final class CameraUtil {
    static String select(CameraManager manager, boolean front) throws CameraAccessException {
        int desired = front ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        for (String id : manager.getCameraIdList()) {
            Integer lens = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (lens != null && lens == desired) return id;
        }
        throw new IllegalStateException(front ? "Front camera unavailable" : "Rear camera unavailable");
    }
    static Size videoSize(CameraCharacteristics c, boolean hd) {
        return videoSize(c, hd ? 1920 : 1280, 30);
    }
    static Size videoSize(CameraCharacteristics c,int limit,int fps) {
        StreamConfigurationMap map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map == null) throw new IllegalStateException("No camera stream configuration");
        Size[] sizes = map.getOutputSizes(MediaRecorder.class);
        if (sizes == null || sizes.length == 0) throw new IllegalStateException("No recording sizes");

        Size best = null;
        for (Size s : sizes) {
            if (Math.max(s.getWidth(),s.getHeight()) > limit || Math.min(s.getWidth(),s.getHeight()) > (int)Math.ceil(limit*9.0/16)) continue;
            if (!ProSettings.supports("video/avc",s,fps) && !ProSettings.supports("video/hevc",s,fps)) continue;
            if (s.getWidth() % 2 != 0 || s.getHeight() % 2 != 0) continue;
            if (best == null || score(s) > score(best)) best = s;
        }
        if (best != null) return best;
        return Arrays.stream(sizes).min((a,b)->Long.compare((long)a.getWidth()*a.getHeight(),(long)b.getWidth()*b.getHeight())).orElseThrow(IllegalStateException::new);
    }
    private static long score(Size s) { return (long)s.getWidth()*s.getHeight() + (Math.abs(s.getWidth()/(double)s.getHeight()-16.0/9)<0.08 ? 10000000 : 0); }
    static float maxZoom(CameraCharacteristics c) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            Range<Float> range = c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
            if (range != null) return Math.max(1f, range.getUpper());
        }
        Float max = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
        return max == null ? 1f : Math.max(1f,max);
    }
    static void applyZoom(CaptureRequest.Builder req, CameraCharacteristics c, float zoom) {
        zoom = ZoomMath.clamp(zoom, maxZoom(c));
        if (android.os.Build.VERSION.SDK_INT >= 30 && c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) != null) {
            req.set(CaptureRequest.CONTROL_ZOOM_RATIO, zoom); return;
        }
        Rect active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if (active != null) {
            int w = Math.max(2, Math.round(active.width()/zoom));
            int h = Math.max(2, Math.round(active.height()/zoom));
            int l = active.left+(active.width()-w)/2, t=active.top+(active.height()-h)/2;
            req.set(CaptureRequest.SCALER_CROP_REGION,new Rect(l,t,l+w,t+h));
        }
    }
    static int orientation(CameraCharacteristics c, int rotation) {
        Integer s = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
        Integer l = c.get(CameraCharacteristics.LENS_FACING);
        int sensor = s == null ? 90 : s;
        return (sensor + (l != null && l == CameraCharacteristics.LENS_FACING_FRONT ? rotation : -rotation) + 360) % 360;
    }
    static int fps(CameraCharacteristics c) {
        Range<Integer>[] ranges = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges != null) {
            for (Range<Integer> r : ranges) if(r.contains(30)) return 30;
            for (Range<Integer> r : ranges) if(r.contains(24)) return 24;
            int best=0; for(Range<Integer> r:ranges) if(r.getUpper()<=30) best=Math.max(best,r.getUpper());
            if(best>0) return best;
        }
        return 30;
    }
}
