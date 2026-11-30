package com.zerolag.core;

import com.zerolag.mixin.MixinStatusTracker;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Central runtime state registry for all ZeroLag modules.
 */
public final class ZeroLagModuleRegistry {
    public record ModuleState(
            ZeroLagModule module,
            ModuleStatus status,
            @Nullable String detail
    ) {}

    private static volatile Map<ZeroLagModule, ModuleState> states = buildInitialStates();

    private ZeroLagModuleRegistry() {}

    private static Map<ZeroLagModule, ModuleState> buildInitialStates() {
        EnumMap<ZeroLagModule, ModuleState> map = new EnumMap<>(ZeroLagModule.class);
        for (ZeroLagModule module : ZeroLagModule.values()) {
            map.put(module, evaluate(module));
        }
        return Collections.unmodifiableMap(map);
    }

    public static synchronized void refreshAll() {
        EnumMap<ZeroLagModule, ModuleState> updated = new EnumMap<>(ZeroLagModule.class);
        for (ZeroLagModule module : ZeroLagModule.values()) {
            updated.put(module, evaluate(module));
        }
        states = Collections.unmodifiableMap(updated);
    }

    private static ModuleState evaluate(ZeroLagModule module) {
        if (module.side() == ZeroLagModule.ModuleSide.CLIENT && FMLEnvironment.dist != Dist.CLIENT) {
            return new ModuleState(module, ModuleStatus.CLIENT_ONLY, "Client-side module");
        }

        if (MixinStatusTracker.isModuleForceDisabled(module.id())) {
            return new ModuleState(module, ModuleStatus.DISABLED_EARLY, "Disabled via zerolag-mixins.properties or JVM flag");
        }

        if (!module.isMasterEnabled()) {
            return new ModuleState(module, ModuleStatus.DISABLED_CONFIG, "Master switch disabled");
        }

        if (!module.isModuleConfigEnabled()) {
            return new ModuleState(module, ModuleStatus.DISABLED_CONFIG, "Disabled in config");
        }

        if (module.isCompatibilityModeEnabled()) {
            String overlapMod = ZeroLagCompat.findOverlappingMod(module);
            if (overlapMod != null) {
                if (ZeroLagCompat.isFullYield(module, overlapMod)) {
                    return new ModuleState(module, ModuleStatus.YIELDED, "Yielded to " + overlapMod);
                }
                return new ModuleState(module, ModuleStatus.PARTIAL, "Cooperating with " + overlapMod);
            }
        }

        return new ModuleState(module, ModuleStatus.ACTIVE, null);
    }

    public static ModuleState getState(ZeroLagModule module) {
        ModuleState state = states.get(module);
        return state != null ? state : evaluate(module);
    }

    public static Map<ZeroLagModule, ModuleState> getAllStates() {
        return states;
    }

    public static boolean isOperational(ZeroLagModule module) {
        return getState(module).status().isOperational();
    }

    public static int countOperational() {
        int count = 0;
        for (ModuleState state : states.values()) {
            if (state.status().isOperational()) {
                count++;
            }
        }
        return count;
    }
}
