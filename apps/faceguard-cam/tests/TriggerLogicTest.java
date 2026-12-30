package com.geo.facecam;

/** Pure Java unit tests for TriggerLogic (no Android SDK needed). */
public class TriggerLogicTest {
    private static void eq(Object expected, Object actual, String msg) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(msg + ": expected=" + expected + " actual=" + actual);
        }
    }

    public static void main(String[] args) {
        // 1. Disarmed does nothing on face detection.
        eq(TriggerLogic.Action.NONE,
            TriggerLogic.evaluate(false, false, false, 1, 10_000L, 0L, 10_000L, 0L, 10, 5),
            "disarmed should not trigger");

        // 2. Armed + face detected + no prior stop => START_AUTO immediately.
        eq(TriggerLogic.Action.START_AUTO,
            TriggerLogic.evaluate(true, false, false, 1, 10_000L, 0L, 10_000L, 0L, 10, 5),
            "armed with face should start recording");

        // 3. Cooldown blocks immediate re-trigger.
        eq(TriggerLogic.Action.NONE,
            TriggerLogic.evaluate(true, false, false, 2, 13_000L, 0L, 13_000L, 10_000L, 10, 5),
            "cooldown should block restart");
        eq(2L, TriggerLogic.cooldownRemainingSec(13_000L, 10_000L, 5), "cooldown remaining");

        // 4. After cooldown elapsed => START_AUTO.
        eq(TriggerLogic.Action.START_AUTO,
            TriggerLogic.evaluate(true, false, false, 1, 15_000L, 0L, 15_000L, 10_000L, 10, 5),
            "post-cooldown face should start recording");

        // 5. Fixed clip duration stops auto-recording.
        eq(TriggerLogic.Action.NONE,
            TriggerLogic.evaluate(true, true, false, 1, 19_000L, 10_000L, 19_000L, 0L, 10, 5),
            "should continue before clip target");
        eq(TriggerLogic.Action.STOP_AUTO,
            TriggerLogic.evaluate(true, true, false, 1, 20_000L, 10_000L, 20_000L, 0L, 10, 5),
            "should stop at clip target");

        // 6. Continuous mode respects grace period when face disappears.
        eq(TriggerLogic.Action.NONE,
            TriggerLogic.evaluate(true, true, false, 0, 11_500L, 10_000L, 10_000L, 0L, 0, 5),
            "continuous grace period keeps recording");
        eq(TriggerLogic.Action.STOP_AUTO,
            TriggerLogic.evaluate(true, true, false, 0, 12_000L, 10_000L, 10_000L, 0L, 0, 5),
            "continuous stops after grace period");

        // 7. Manual recording is never auto-stopped.
        eq(TriggerLogic.Action.NONE,
            TriggerLogic.evaluate(true, true, true, 0, 99_000L, 10_000L, 10_000L, 0L, 5, 5),
            "manual recording ignores auto-stop");

        // 8. Duration formatting.
        eq("00:05", TriggerLogic.formatDuration(5_200L), "format seconds");
        eq("02:15", TriggerLogic.formatDuration(135_000L), "format minutes");
        eq("1:01:01", TriggerLogic.formatDuration(3_661_000L), "format hours");

        System.out.println("PASS TriggerLogicTest (all assertions passed)");
    }
}
