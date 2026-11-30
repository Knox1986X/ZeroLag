package com.zerolag.module.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.StringSplitter;

import java.util.Arrays;

/**
 * Render-thread helpers for ZeroLag's {@code render} module.
 *
 * <p>Provides a zero-allocation, fixed-size direct-mapped cache for {@link StringSplitter#stringWidth(String)}
 * keyed by both {@link StringSplitter} instance identity and {@link String} value so resource-pack
 * font reloads or distinct custom fonts never return stale widths.</p>
 */
public final class ZeroLagRenderHelper {
    private static final int CACHE_SIZE = 4096;
    private static final int CACHE_MASK = CACHE_SIZE - 1;
    private static final int MAX_CACHED_STRING_LEN = 160;

    // Render-thread-only open/direct-mapped arrays (guarded by RenderSystem.isOnRenderThread())
    private static final StringSplitter[] CACHED_SPLITTERS = new StringSplitter[CACHE_SIZE];
    private static final String[] CACHED_STRINGS = new String[CACHE_SIZE];
    private static final float[] CACHED_WIDTHS = new float[CACHE_SIZE];

    private ZeroLagRenderHelper() {}

    public static float getCachedStringWidth(StringSplitter splitter, String text) {
        if (!RenderSystem.isOnRenderThread() || text.length() > MAX_CACHED_STRING_LEN) {
            return Float.NaN;
        }
        int slot = slotFor(splitter, text);
        if (CACHED_SPLITTERS[slot] == splitter && text.equals(CACHED_STRINGS[slot])) {
            return CACHED_WIDTHS[slot];
        }
        return Float.NaN;
    }

    public static void putCachedStringWidth(StringSplitter splitter, String text, float width) {
        if (!RenderSystem.isOnRenderThread() || text.length() > MAX_CACHED_STRING_LEN) {
            return;
        }
        int slot = slotFor(splitter, text);
        CACHED_SPLITTERS[slot] = splitter;
        CACHED_STRINGS[slot] = text;
        CACHED_WIDTHS[slot] = width;
    }

    private static int slotFor(StringSplitter splitter, String text) {
        int h = System.identityHashCode(splitter) * 31 + text.hashCode();
        h ^= (h >>> 16);
        return h & CACHE_MASK;
    }

    public static void resetCaches() {
        if (RenderSystem.isOnRenderThread()) {
            Arrays.fill(CACHED_SPLITTERS, null);
            Arrays.fill(CACHED_STRINGS, null);
        } else {
            RenderSystem.recordRenderCall(() -> {
                Arrays.fill(CACHED_SPLITTERS, null);
                Arrays.fill(CACHED_STRINGS, null);
            });
        }
    }
}
