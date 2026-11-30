package com.zerolag.core;

import com.zerolag.mixin.MixinStatusTracker;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tracks installed optimization/rendering mods so ZeroLag can preserve 100% compatibility
 * and avoid redundant or conflicting hooks.
 */
public final class ZeroLagCompat {
    private static final Map<String, String> TRACKED_MOD_NAMES = createTrackedModMap();

    private ZeroLagCompat() {}

    private static Map<String, String> createTrackedModMap() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("sodium", "Sodium");
        map.put("embeddium", "Embeddium");
        map.put("iris", "Iris");
        map.put("oculus", "Oculus");
        map.put("lithium", "Lithium");
        map.put("radium", "Radium");
        map.put("canary", "Canary");
        map.put("ferritecore", "FerriteCore");
        map.put("modernfix", "ModernFix");
        map.put("immediatelyfast", "ImmediatelyFast");
        map.put("entityculling", "EntityCulling");
        map.put("moreculling", "MoreCulling");
        map.put("scalablelux", "ScalableLux");
        map.put("starlight", "Starlight");
        map.put("alternate_current", "Alternate Current");
        map.put("alternatecurrent", "Alternate Current");
        map.put("noisium", "Noisium");
        map.put("c2me", "C2ME");
        return Collections.unmodifiableMap(map);
    }

    public static boolean isModLoaded(String modId) {
        if (MixinStatusTracker.getDetectedMods().contains(modId)) {
            return true;
        }
        ModList modList = ModList.get();
        return modList != null && modList.isLoaded(modId);
    }

    /**
     * Returns all detected companion/optimization mods keyed by modId -> display name.
     */
    public static Map<String, String> getDetectedMods() {
        Map<String, String> detected = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : TRACKED_MOD_NAMES.entrySet()) {
            if (isModLoaded(entry.getKey())) {
                detected.put(entry.getKey(), entry.getValue());
            }
        }
        return Collections.unmodifiableMap(detected);
    }

    /**
     * Checks if a module overlaps with an installed mod when compatibility mode is enabled.
     *
     * @return the conflicting/overlapping mod display name, or {@code null} if none
     */
    @Nullable
    public static String findOverlappingMod(ZeroLagModule module) {
        return switch (module) {
            case RENDER -> {
                if (isModLoaded("sodium")) yield "Sodium";
                if (isModLoaded("embeddium")) yield "Embeddium";
                if (isModLoaded("immediatelyfast")) yield "ImmediatelyFast";
                yield null;
            }
            case CULLING -> {
                if (isModLoaded("entityculling")) yield "EntityCulling";
                if (isModLoaded("moreculling")) yield "MoreCulling";
                yield null;
            }
            case REDSTONE -> {
                if (isModLoaded("alternate_current") || isModLoaded("alternatecurrent")) {
                    yield "Alternate Current";
                }
                if (isModLoaded("lithium")) yield "Lithium";
                if (isModLoaded("radium")) yield "Radium";
                yield null;
            }
            case CHUNKS -> {
                if (isModLoaded("scalablelux")) yield "ScalableLux";
                if (isModLoaded("starlight")) yield "Starlight";
                if (isModLoaded("c2me")) yield "C2ME";
                yield null;
            }
            case AI -> {
                if (isModLoaded("lithium")) yield "Lithium";
                if (isModLoaded("radium")) yield "Radium";
                if (isModLoaded("canary")) yield "Canary";
                yield null;
            }
            case HOPPERS -> {
                if (isModLoaded("lithium")) yield "Lithium";
                if (isModLoaded("radium")) yield "Radium";
                if (isModLoaded("canary")) yield "Canary";
                yield null;
            }
            case FASTBOOT -> {
                if (isModLoaded("modernfix")) yield "ModernFix";
                yield null;
            }
            case MEMORY, NETWORK -> null;
        };
    }

    /**
     * Returns whether an overlap triggers full yielding vs partial coexistence.
     */
    public static boolean isFullYield(ZeroLagModule module, String modDisplayName) {
        if (module == ZeroLagModule.RENDER && ("Sodium".equals(modDisplayName) || "Embeddium".equals(modDisplayName))) {
            return true;
        }
        if (module == ZeroLagModule.CULLING && "MoreCulling".equals(modDisplayName)) {
            return true;
        }
        return false;
    }
}
