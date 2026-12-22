package org.example.cap.strength.domain;

public final class RestTiming {
    private RestTiming() {}

    public static long remaining(String mode,long duration,long elapsedEnd,long wallEnd,
                                 int savedBoot,int currentBoot,long elapsedNow,long wallNow) {
        if ("PAUSED".equals(mode)) return duration;
        if (!"RUNNING".equals(mode)) return 0;
        long difference = savedBoot >= 0 && savedBoot == currentBoot ? elapsedEnd - elapsedNow : wallEnd - wallNow;
        return Math.max(0, Math.min(duration, difference));
    }
}
