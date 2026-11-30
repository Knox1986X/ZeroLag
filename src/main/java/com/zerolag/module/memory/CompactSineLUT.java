package com.zerolag.module.memory;

/**
 * Compact quadrant-folded sine lookup table ({@code 16,385} floats = ~64 KB vs vanilla's 256 KB
 * {@code Mth.SIN}) that fits comfortably in L1/L2 CPU caches while keeping vanilla's
 * {@code Mth.SIN} array intact for external mod compatibility.
 */
public final class CompactSineLUT {
    private static final int QUADRANT_SIZE = 16384;
    private static final float[] QUADRANT_TABLE = buildTable();

    private CompactSineLUT() {}

    private static float[] buildTable() {
        float[] table = new float[QUADRANT_SIZE + 1];
        for (int i = 0; i <= QUADRANT_SIZE; i++) {
            table[i] = (float) Math.sin((double) i * Math.PI * 2.0 / 65536.0);
        }
        return table;
    }

    public static float sin(float radians) {
        return lookup((int) (radians * 10430.378F) & 65535);
    }

    public static float cos(float radians) {
        return lookup((int) (radians * 10430.378F + 16384.0F) & 65535);
    }

    private static float lookup(int index) {
        int negBit = index & 32768;
        int quad = index & 32767;
        if (quad > QUADRANT_SIZE) {
            quad = 32768 - quad;
        }
        float value = QUADRANT_TABLE[quad];
        return negBit != 0 ? -value : value;
    }
}
