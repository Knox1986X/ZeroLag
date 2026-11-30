package com.zerolag.core;

import com.zerolag.ZeroLag;
import com.zerolag.mixin.MixinStatusTracker;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Diagnostic formatting helpers for crash reports, startup logs, and debug overlays.
 */
public final class ZeroLagDiagnostics {
    private ZeroLagDiagnostics() {}

    public static String buildCrashReportSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n\t\tVersion: ").append(ZeroLag.getVersion());
        sb.append("\n\t\tMixin Plugin Loaded: ").append(MixinStatusTracker.isMixinPluginLoaded());
        sb.append("\n\t\tMixinExtras: ").append(MixinStatusTracker.isMixinExtrasInitialized()
                ? MixinStatusTracker.getMixinExtrasVersion()
                : "unavailable");

        Set<String> applied = MixinStatusTracker.getAppliedMixins();
        sb.append("\n\t\tApplied Mixins (").append(applied.size()).append("): ")
                .append(applied.isEmpty() ? "none" : String.join(", ", applied));

        Map<String, String> skipped = MixinStatusTracker.getSkippedMixins();
        if (!skipped.isEmpty()) {
            String skippedList = skipped.entrySet().stream()
                    .map(e -> e.getKey() + " [" + e.getValue() + "]")
                    .collect(Collectors.joining(", "));
            sb.append("\n\t\tSkipped Mixins: ").append(skippedList);
        }

        String modules = ZeroLagModuleRegistry.getAllStates().values().stream()
                .map(s -> s.module().id() + "=" + s.status().label())
                .collect(Collectors.joining(", "));
        sb.append("\n\t\tModules: ").append(modules);

        Map<String, String> compatMods = ZeroLagCompat.getDetectedMods();
        sb.append("\n\t\tCompat Mods: ")
                .append(compatMods.isEmpty() ? "none" : String.join(", ", compatMods.values()));

        return sb.toString();
    }

    public static String buildF3Line() {
        int active = ZeroLagModuleRegistry.countOperational();
        int total = ZeroLagModule.values().length;
        int mixins = MixinStatusTracker.getAppliedMixins().size();
        ZeroLagMetrics.OptimizationSnapshot stats = ZeroLagMetrics.snapshotCounters();

        if (ZeroLagMetrics.getServerTickCount() > 0) {
            return String.format(
                    Locale.ROOT,
                    "ZeroLag v%s | Modules: %d/%d | Mixins: %d | Server: %.2f mspt (%.1f TPS) | Culled: %d (E:%d BE:%d P:%d) | RenderSaved: %d",
                    ZeroLag.getVersion(),
                    active,
                    total,
                    mixins,
                    ZeroLagMetrics.getEmaServerMspt(),
                    ZeroLagMetrics.getEstimatedServerTps(),
                    stats.totalCulled(),
                    stats.entitiesCulled(),
                    stats.blockEntitiesCulled(),
                    stats.particlesCulled(),
                    stats.renderCallsSaved()
            );
        }

        return String.format(
                Locale.ROOT,
                "ZeroLag v%s | Modules: %d/%d | Mixins: %d | Client tick: %.2f ms | Culled: %d (E:%d BE:%d P:%d) | RenderSaved: %d",
                ZeroLag.getVersion(),
                active,
                total,
                mixins,
                ZeroLagMetrics.getEmaClientMspt(),
                stats.totalCulled(),
                stats.entitiesCulled(),
                stats.blockEntitiesCulled(),
                stats.particlesCulled(),
                stats.renderCallsSaved()
        );
    }
}
