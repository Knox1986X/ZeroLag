package com.zerolag.module.memory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CompactSineLUTTest {

    private static final float[] VANILLA_SIN_TABLE = new float[65536];

    static {
        for (int i = 0; i < VANILLA_SIN_TABLE.length; i++) {
            VANILLA_SIN_TABLE[i] = (float) Math.sin((double) i * Math.PI * 2.0 / 65536.0);
        }
    }

    private static float vanillaSin(float value) {
        return VANILLA_SIN_TABLE[(int) (value * 10430.378F) & 65535];
    }

    private static float vanillaCos(float value) {
        return VANILLA_SIN_TABLE[(int) (value * 10430.378F + 16384.0F) & 65535];
    }

    @Test
    void sinAndCosMatchVanillaLookupPrecision() {
        float[] specialAngles = {
                0.0f,
                (float) (Math.PI / 2.0),
                (float) Math.PI,
                (float) (3.0 * Math.PI / 2.0),
                (float) (2.0 * Math.PI),
                (float) (-Math.PI / 2.0),
                (float) -Math.PI,
                100.0f,
                -100.0f
        };
        for (float angle : specialAngles) {
            assertEquals(vanillaSin(angle), CompactSineLUT.sin(angle), 1e-6f, "sin mismatch at " + angle);
            assertEquals(vanillaCos(angle), CompactSineLUT.cos(angle), 1e-6f, "cos mismatch at " + angle);
        }

        for (int i = -1000; i <= 1000; i++) {
            float angle = i * 0.03125f;
            assertEquals(vanillaSin(angle), CompactSineLUT.sin(angle), 1e-6f, "sin mismatch at step " + i);
            assertEquals(vanillaCos(angle), CompactSineLUT.cos(angle), 1e-6f, "cos mismatch at step " + i);
        }
    }
}
