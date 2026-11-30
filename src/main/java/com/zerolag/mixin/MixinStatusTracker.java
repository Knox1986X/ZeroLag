package com.zerolag.mixin;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure-JDK, thread-safe status holder populated by {@link ZeroLagMixinPlugin} during early bootstrap.
 *
 * <p>Must NEVER reference Minecraft or NeoForge Config classes so it remains completely safe to
 * touch inside {@code IMixinConfigPlugin}.</p>
 */
public final class MixinStatusTracker {
    private static volatile String mixinPackage = "com.zerolag.mixin";
    private static volatile boolean mixinPluginLoaded = false;
    private static volatile boolean mixinExtrasInitialized = false;
    private static volatile String mixinExtrasVersion = "unknown";

    private static final Set<String> APPLIED_MIXINS = ConcurrentHashMap.newKeySet();
    private static final Map<String, String> SKIPPED_MIXINS = new ConcurrentHashMap<>();
    private static final Set<String> DETECTED_MODS = ConcurrentHashMap.newKeySet();
    private static final Set<String> FORCE_DISABLED_MODULES = ConcurrentHashMap.newKeySet();

    private MixinStatusTracker() {}

    static void markPluginLoaded(String pkg) {
        mixinPackage = pkg;
        mixinPluginLoaded = true;
    }

    static void setMixinExtrasInfo(boolean initialized, String version) {
        mixinExtrasInitialized = initialized;
        mixinExtrasVersion = version;
    }

    static void recordDetectedMod(String modId) {
        DETECTED_MODS.add(modId);
    }

    static void recordForceDisabledModule(String moduleKey) {
        FORCE_DISABLED_MODULES.add(moduleKey);
    }

    static void recordApplied(String relativeMixinName) {
        APPLIED_MIXINS.add(relativeMixinName);
        SKIPPED_MIXINS.remove(relativeMixinName);
    }

    static void recordSkipped(String relativeMixinName, String reason) {
        APPLIED_MIXINS.remove(relativeMixinName);
        SKIPPED_MIXINS.put(relativeMixinName, reason);
    }

    public static String getMixinPackage() {
        return mixinPackage;
    }

    public static boolean isMixinPluginLoaded() {
        return mixinPluginLoaded;
    }

    public static boolean isMixinExtrasInitialized() {
        return mixinExtrasInitialized;
    }

    public static String getMixinExtrasVersion() {
        return mixinExtrasVersion;
    }

    public static Set<String> getAppliedMixins() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(APPLIED_MIXINS));
    }

    public static Map<String, String> getSkippedMixins() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(SKIPPED_MIXINS));
    }

    public static Set<String> getDetectedMods() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(DETECTED_MODS));
    }

    public static boolean isModuleForceDisabled(String moduleKey) {
        return FORCE_DISABLED_MODULES.contains(moduleKey);
    }
}
