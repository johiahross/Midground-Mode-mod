package com.midground.midgroundmode.blueprint;

public final class ScannerAnimation {
    // Round the supplied 0.551 s and 2.209 s clips to the nearest 20 Hz game tick.
    public static final int OPEN_TICKS = 11;
    public static final int DISCOVERY_TICK = OPEN_TICKS + 44;
    public static final int TOTAL_TICKS = DISCOVERY_TICK + 5;

    private ScannerAnimation() {
    }

    public static int frame(float age) {
        if (age < 0.0F || age >= TOTAL_TICKS) {
            return 0;
        }
        if (age < OPEN_TICKS) {
            return 1 + (int) (age * 7 / OPEN_TICKS);
        }
        if (age < DISCOVERY_TICK) {
            return 8;
        }
        return 7 - (int) ((age - DISCOVERY_TICK) * 8 / (TOTAL_TICKS - DISCOVERY_TICK));
    }
}
