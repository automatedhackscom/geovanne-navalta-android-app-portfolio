package com.geo.facecam;

/**
 * Pure-Java auto-recording decision engine (no Android dependencies).
 * Determines when to start and stop automatic video recording on face detection.
 */
public final class TriggerLogic {

    public enum Action {
        NONE,
        START_AUTO,
        STOP_AUTO
    }

    public enum Mode {
        DISARMED,
        ARMED,
        RECORDING_AUTO,
        RECORDING_MANUAL,
        COOLDOWN
    }

    /** Grace period after a face briefly disappears in continuous mode. */
    public static final long FACE_LOST_GRACE_MS = 2_000L;

    private TriggerLogic() {}

    /**
     * Evaluates the next state transition given current timestamps and face detection state.
     *
     * @param autoEnabled       Whether automatic face-triggered recording is enabled.
     * @param isRecording       Whether VideoCapture is actively recording.
     * @param isManualRecording Whether the current recording was started manually by the user.
     * @param faceCount         Number of faces detected in the latest frame.
     * @param nowMs             Current monotonic timestamp (ms).
     * @param recordingStartMs  Timestamp when the current recording began (ms).
     * @param lastFaceSeenMs    Timestamp when a face was most recently detected (ms).
     * @param lastStopMs        Timestamp when the previous recording stopped (ms).
     * @param clipDurationSec   Target clip duration in seconds (0 = continuous while face visible).
     * @param cooldownSec       Minimum wait time after stopping before next auto-trigger (seconds).
     */
    public static Action evaluate(
            boolean autoEnabled,
            boolean isRecording,
            boolean isManualRecording,
            int faceCount,
            long nowMs,
            long recordingStartMs,
            long lastFaceSeenMs,
            long lastStopMs,
            int clipDurationSec,
            int cooldownSec
    ) {
        if (!autoEnabled && !isRecording) {
            return Action.NONE;
        }

        if (isRecording) {
            if (isManualRecording) {
                return Action.NONE;
            }
            if (clipDurationSec > 0) {
                long targetMs = clipDurationSec * 1_000L;
                if (nowMs - recordingStartMs >= targetMs) {
                    return Action.STOP_AUTO;
                }
            } else {
                // Continuous mode: stop only after face is gone past grace period.
                if (faceCount == 0 && (nowMs - lastFaceSeenMs) >= FACE_LOST_GRACE_MS) {
                    return Action.STOP_AUTO;
                }
            }
            return Action.NONE;
        }

        // Not recording: start immediately if a face is detected and cooldown elapsed.
        if (autoEnabled && faceCount > 0) {
            long cooldownMs = Math.max(0, cooldownSec) * 1_000L;
            if (lastStopMs <= 0L || (nowMs - lastStopMs) >= cooldownMs) {
                return Action.START_AUTO;
            }
        }
        return Action.NONE;
    }

    public static Mode resolveMode(
            boolean autoEnabled,
            boolean isRecording,
            boolean isManualRecording,
            long nowMs,
            long lastStopMs,
            int cooldownSec
    ) {
        if (isRecording) {
            return isManualRecording ? Mode.RECORDING_MANUAL : Mode.RECORDING_AUTO;
        }
        if (!autoEnabled) {
            return Mode.DISARMED;
        }
        long cooldownMs = Math.max(0, cooldownSec) * 1_000L;
        if (lastStopMs > 0L && (nowMs - lastStopMs) < cooldownMs) {
            return Mode.COOLDOWN;
        }
        return Mode.ARMED;
    }

    public static long cooldownRemainingSec(long nowMs, long lastStopMs, int cooldownSec) {
        if (lastStopMs <= 0L || cooldownSec <= 0) return 0L;
        long remainingMs = (cooldownSec * 1_000L) - (nowMs - lastStopMs);
        if (remainingMs <= 0L) return 0L;
        return (remainingMs + 999L) / 1_000L;
    }

    public static String formatDuration(long durationMs) {
        long totalSec = Math.max(0L, durationMs / 1_000L);
        long hours = totalSec / 3_600L;
        long minutes = (totalSec % 3_600L) / 60L;
        long seconds = totalSec % 60L;
        if (hours > 0) {
            return String.format("%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }

    public static String labelForTrigger(String trigger) {
        return "AUTO".equalsIgnoreCase(trigger) ? "AUTO FACE" : "MANUAL";
    }
}
