package com.zerolag.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.zerolag.ZeroLag;
import com.zerolag.core.ModuleStatus;
import com.zerolag.core.ZeroLagCompat;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.core.ZeroLagModule;
import com.zerolag.core.ZeroLagModuleRegistry;
import com.zerolag.mixin.MixinStatusTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Locale;
import java.util.Map;

/**
 * Registers the {@code /zerolag} command tree ({@code status}, {@code modules}, {@code profile}).
 */
public final class ZeroLagCommands {
    private static final int DEFAULT_PROFILE_SECONDS = 10;

    private ZeroLagCommands() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("zerolag")
                        .executes(ZeroLagCommands::executeStatus)
                        .then(Commands.literal("status")
                                .executes(ZeroLagCommands::executeStatus))
                        .then(Commands.literal("modules")
                                .executes(ZeroLagCommands::executeModules))
                        .then(Commands.literal("profile")
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> executeProfileStart(ctx, DEFAULT_PROFILE_SECONDS))
                                .then(Commands.literal("stop")
                                        .executes(ZeroLagCommands::executeProfileStop))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 300))
                                        .executes(ctx -> executeProfileStart(
                                                ctx, IntegerArgumentType.getInteger(ctx, "seconds")))))
        );
    }

    private static int executeStatus(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ZeroLagModuleRegistry.refreshAll();

        int operational = ZeroLagModuleRegistry.countOperational();
        int total = ZeroLagModule.values().length;
        double emaMspt = ZeroLagMetrics.getEmaServerMspt();
        double peakMspt = ZeroLagMetrics.getPeakServerMspt();
        double tps = ZeroLagMetrics.getEstimatedServerTps();

        ChatFormatting tpsColor = tps >= 19.5 ? ChatFormatting.GREEN
                : (tps >= 17.0 ? ChatFormatting.YELLOW : ChatFormatting.RED);

        source.sendSuccess(() -> Component.literal("=== ZeroLag v" + ZeroLag.getVersion() + " ===")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);

        source.sendSuccess(() -> Component.literal("Performance: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(String.format(Locale.ROOT, "%.1f TPS", tps)).withStyle(tpsColor))
                .append(Component.literal(String.format(Locale.ROOT,
                        " | MSPT avg %.2f ms (peak %.2f ms) | Ticks: %d",
                        emaMspt, peakMspt, ZeroLagMetrics.getServerTickCount()))
                        .withStyle(ChatFormatting.WHITE)), false);

        int appliedCount = MixinStatusTracker.getAppliedMixins().size();
        int skippedCount = MixinStatusTracker.getSkippedMixins().size();
        String mixinExtrasStatus = MixinStatusTracker.isMixinExtrasInitialized()
                ? "MixinExtras " + MixinStatusTracker.getMixinExtrasVersion()
                : "MixinExtras unavailable";

        source.sendSuccess(() -> Component.literal("Mixin: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(MixinStatusTracker.isMixinPluginLoaded() ? "active" : "inactive")
                        .withStyle(MixinStatusTracker.isMixinPluginLoaded() ? ChatFormatting.GREEN : ChatFormatting.RED))
                .append(Component.literal(" (" + mixinExtrasStatus + ", applied=" + appliedCount
                        + ", skipped=" + skippedCount + ")").withStyle(ChatFormatting.WHITE)), false);

        Map<String, String> detectedMods = ZeroLagCompat.getDetectedMods();
        String compatSummary = detectedMods.isEmpty() ? "none" : String.join(", ", detectedMods.values());
        source.sendSuccess(() -> Component.literal("Compat Mods: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(compatSummary).withStyle(ChatFormatting.WHITE)), false);

        source.sendSuccess(() -> Component.literal("Modules: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(operational + "/" + total + " operational")
                        .withStyle(ChatFormatting.GREEN))
                .append(Component.literal(" (use /zerolag modules for details)").withStyle(ChatFormatting.DARK_GRAY)), false);

        ZeroLagMetrics.OptimizationSnapshot stats = ZeroLagMetrics.snapshotCounters();
        source.sendSuccess(() -> Component.literal(String.format(
                Locale.ROOT,
                "Saved work (common): redstone=%d/%d | hoppers=%d/%d | ai=%d/col=%d/path=%d | alloc=%d | light=%d/chunk=%d | net=%d",
                stats.neighborUpdatesDedup(),
                stats.wireUpdatesOptimized(),
                stats.hopperSleepTicksSkipped(),
                stats.hopperCacheHits(),
                stats.aiTicksThrottled(),
                stats.collisionsSkipped(),
                stats.pathsOptimized(),
                stats.allocationsSaved(),
                stats.lightUpdatesOptimized(),
                stats.chunkTasksOffloaded(),
                stats.trackerPacketsDedup()
        )).withStyle(ChatFormatting.GRAY), false);

        if (stats.totalCulled() > 0 || stats.renderCallsSaved() > 0 || stats.chunkMeshesOptimized() > 0
                || stats.modelsBakedCached() > 0 || stats.recipesFastLookup() > 0 || stats.resourceScansParallelized() > 0) {
            source.sendSuccess(() -> Component.literal(String.format(
                    Locale.ROOT,
                    "Saved work (client): culled=E:%d/BE:%d/P:%d | render=%d/mesh=%d | fastboot=res:%d/bake:%d/rec:%d",
                    stats.entitiesCulled(),
                    stats.blockEntitiesCulled(),
                    stats.particlesCulled(),
                    stats.renderCallsSaved(),
                    stats.chunkMeshesOptimized(),
                    stats.resourceScansParallelized(),
                    stats.modelsBakedCached(),
                    stats.recipesFastLookup()
            )).withStyle(ChatFormatting.GRAY), false);
        }

        return Command.SINGLE_SUCCESS;
    }

    private static int executeModules(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ZeroLagModuleRegistry.refreshAll();

        source.sendSuccess(() -> Component.literal("=== ZeroLag Modules ===")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);

        for (ZeroLagModuleRegistry.ModuleState state : ZeroLagModuleRegistry.getAllStates().values()) {
            ZeroLagModule module = state.module();
            ModuleStatus status = state.status();

            ChatFormatting statusColor = switch (status) {
                case ACTIVE -> ChatFormatting.GREEN;
                case PARTIAL -> ChatFormatting.YELLOW;
                case YIELDED -> ChatFormatting.GOLD;
                case DISABLED_CONFIG, DISABLED_EARLY -> ChatFormatting.RED;
                case CLIENT_ONLY -> ChatFormatting.DARK_GRAY;
            };

            MutableComponent line = Component.literal(" - ")
                    .withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(module.id()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" [" + module.side().name() + "]: ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(status.label()).withStyle(statusColor));

            if (state.detail() != null && !state.detail().isEmpty()) {
                line.append(Component.literal(" (" + state.detail() + ")").withStyle(ChatFormatting.GRAY));
            }

            source.sendSuccess(() -> line, false);
        }

        return Command.SINGLE_SUCCESS;
    }

    private static int executeProfileStart(CommandContext<CommandSourceStack> ctx, int seconds) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();

        boolean started = ZeroLagMetrics.startProfile(seconds, report ->
                server.execute(() -> sendProfileReport(source, report)));

        if (!started) {
            source.sendFailure(Component.literal("ZeroLag profiler is already running. Use /zerolag profile stop."));
            return 0;
        }

        source.sendSuccess(() -> Component.literal(
                "ZeroLag profiling started for " + seconds + "s...")
                .withStyle(ChatFormatting.AQUA), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int executeProfileStop(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ZeroLagMetrics.ProfileReport report = ZeroLagMetrics.stopProfile();
        if (report == null) {
            source.sendFailure(Component.literal("No active ZeroLag profiling session."));
            return 0;
        }
        sendProfileReport(source, report);
        return Command.SINGLE_SUCCESS;
    }

    private static void sendProfileReport(CommandSourceStack source, ZeroLagMetrics.ProfileReport report) {
        source.sendSuccess(() -> Component.literal("=== ZeroLag Profile Report ===")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);

        source.sendSuccess(() -> Component.literal(String.format(
                Locale.ROOT,
                "Window: %.2fs | Ticks: %d | Slow (>50ms): %d",
                report.durationMillis() / 1000.0,
                report.totalTicks(),
                report.slowTicksOver50ms()
        )).withStyle(ChatFormatting.WHITE), false);

        source.sendSuccess(() -> Component.literal(String.format(
                Locale.ROOT,
                "MSPT min/avg/p95/max: %.2f / %.2f / %.2f / %.2f ms | Est. TPS: %.1f",
                report.minMspt(),
                report.avgMspt(),
                report.p95Mspt(),
                report.maxMspt(),
                report.estimatedTps()
        )).withStyle(ChatFormatting.GREEN), false);

        ZeroLagMetrics.OptimizationSnapshot opt = report.optimizations();
        source.sendSuccess(() -> Component.literal(String.format(
                Locale.ROOT,
                "Window savings: redstone=%d dedup / %d wire | hoppers=%d sleep / %d cache | ai=%d mob / %d col / %d path",
                opt.neighborUpdatesDedup(),
                opt.wireUpdatesOptimized(),
                opt.hopperSleepTicksSkipped(),
                opt.hopperCacheHits(),
                opt.aiTicksThrottled(),
                opt.collisionsSkipped(),
                opt.pathsOptimized()
        )).withStyle(ChatFormatting.GRAY), false);

        source.sendSuccess(() -> Component.literal(String.format(
                Locale.ROOT,
                "Window savings (cont.): alloc=%d | light=%d | chunk=%d | net=%d",
                opt.allocationsSaved(),
                opt.lightUpdatesOptimized(),
                opt.chunkTasksOffloaded(),
                opt.trackerPacketsDedup()
        )).withStyle(ChatFormatting.GRAY), false);

        if (opt.totalCulled() > 0 || opt.renderCallsSaved() > 0 || opt.chunkMeshesOptimized() > 0
                || opt.recipesFastLookup() > 0) {
            source.sendSuccess(() -> Component.literal(String.format(
                    Locale.ROOT,
                    "Window savings (client): culled=E:%d/BE:%d/P:%d | render=%d/mesh=%d | recipes=%d",
                    opt.entitiesCulled(),
                    opt.blockEntitiesCulled(),
                    opt.particlesCulled(),
                    opt.renderCallsSaved(),
                    opt.chunkMeshesOptimized(),
                    opt.recipesFastLookup()
            )).withStyle(ChatFormatting.GRAY), false);
        }
    }
}
