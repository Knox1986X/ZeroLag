package com.zerolag.core;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.config.ZeroLagCommonConfig;

import java.util.Arrays;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;

/**
 * Lightweight, low-overhead runtime performance telemetry for ZeroLag.
 *
 * <p>Server tick metrics are written only by the server thread and published via {@code volatile}
 * fields, while per-module optimization counters use lock-free {@link LongAdder} instances.</p>
 */
public final class ZeroLagMetrics {
    private static final double NANOS_PER_MS = 1_000_000.0;

    // Server tick telemetry (written on server thread)
    private static volatile long serverTickCount = 0L;
    private static volatile long lastServerTickNanos = 0L;
    private static volatile double emaServerMspt = 0.0;
    private static volatile double peakServerMspt = 0.0;

    // Client tick telemetry (written on client thread)
    private static volatile long clientTickCount = 0L;
    private static volatile long lastClientTickNanos = 0L;
    private static volatile double emaClientMspt = 0.0;

    // Common / server subsystem optimization counters
    private static final LongAdder NEIGHBOR_UPDATES_DEDUP = new LongAdder();
    private static final LongAdder WIRE_UPDATES_OPTIMIZED = new LongAdder();
    private static final LongAdder HOPPER_SLEEP_TICKS_SKIPPED = new LongAdder();
    private static final LongAdder HOPPER_CACHE_HITS = new LongAdder();
    private static final LongAdder AI_TICKS_THROTTLED = new LongAdder();
    private static final LongAdder COLLISIONS_SKIPPED = new LongAdder();
    private static final LongAdder PATHS_OPTIMIZED = new LongAdder();
    private static final LongAdder ALLOCATIONS_SAVED = new LongAdder();
    private static final LongAdder LIGHT_UPDATES_OPTIMIZED = new LongAdder();
    private static final LongAdder CHUNK_TASKS_OFFLOADED = new LongAdder();
    private static final LongAdder TRACKER_PACKETS_DEDUP = new LongAdder();

    // Client optimization counters (written on client/render/boot threads)
    private static final LongAdder ENTITIES_CULLED = new LongAdder();
    private static final LongAdder BLOCK_ENTITIES_CULLED = new LongAdder();
    private static final LongAdder PARTICLES_CULLED = new LongAdder();
    private static final LongAdder RENDER_CALLS_SAVED = new LongAdder();
    private static final LongAdder CHUNK_MESHES_OPTIMIZED = new LongAdder();
    private static final LongAdder MODELS_BAKED_CACHED = new LongAdder();
    private static final LongAdder RECIPES_FAST_LOOKUP = new LongAdder();
    private static final LongAdder RESOURCE_SCANS_PARALLELIZED = new LongAdder();

    // Timed profiler session state (guarded by PROFILE_LOCK only during session start/stop/complete)
    private static final Object PROFILE_LOCK = new Object();
    private static volatile boolean profilingActive = false;
    private static long profileStartMillis = 0L;
    private static long profileEndMillis = 0L;
    private static long[] profileSamplesNanos = new long[0];
    private static int profileSampleCount = 0;
    private static int profileSlowTicks = 0;
    private static OptimizationSnapshot profileStartSnapshot = OptimizationSnapshot.ZERO;
    private static Consumer<ProfileReport> profileCompletionCallback = null;

    private ZeroLagMetrics() {}

    public static boolean isServerTimingActive() {
        return ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive;
    }

    public static boolean isClientTimingActive() {
        return ZeroLagClientConfig.Cache.showF3DebugInfo || ZeroLagCommonConfig.Cache.enableDiagnostics;
    }

    private static boolean isClientDiagnosticsActive() {
        return ZeroLagClientConfig.Cache.showF3DebugInfo
                || ZeroLagCommonConfig.Cache.enableDiagnostics
                || profilingActive;
    }

    public static void recordNeighborUpdateDeduplicated() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            NEIGHBOR_UPDATES_DEDUP.increment();
        }
    }

    public static void recordWireUpdateOptimized() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            WIRE_UPDATES_OPTIMIZED.increment();
        }
    }

    public static void recordHopperSleepTickSkipped() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            HOPPER_SLEEP_TICKS_SKIPPED.increment();
        }
    }

    public static void recordHopperCacheHit() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            HOPPER_CACHE_HITS.increment();
        }
    }

    public static void recordAiTickThrottled() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            AI_TICKS_THROTTLED.increment();
        }
    }

    public static void recordCollisionsSkipped(int skipped) {
        if (skipped > 0 && (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive)) {
            COLLISIONS_SKIPPED.add(skipped);
        }
    }

    public static void recordPathOptimized() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            PATHS_OPTIMIZED.increment();
        }
    }

    public static void recordAllocationSaved() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            ALLOCATIONS_SAVED.increment();
        }
    }

    public static void recordLightUpdateOptimized() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            LIGHT_UPDATES_OPTIMIZED.increment();
        }
    }

    public static void recordChunkTaskOffloaded() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            CHUNK_TASKS_OFFLOADED.increment();
        }
    }

    public static void recordTrackerPacketDeduplicated() {
        if (ZeroLagCommonConfig.Cache.enableDiagnostics || profilingActive) {
            TRACKER_PACKETS_DEDUP.increment();
        }
    }

    public static void recordEntityCulled() {
        if (isClientDiagnosticsActive()) {
            ENTITIES_CULLED.increment();
        }
    }

    public static void recordBlockEntityCulled() {
        if (isClientDiagnosticsActive()) {
            BLOCK_ENTITIES_CULLED.increment();
        }
    }

    public static void recordParticleCulled() {
        if (isClientDiagnosticsActive()) {
            PARTICLES_CULLED.increment();
        }
    }

    public static void recordRenderCallSaved() {
        if (isClientDiagnosticsActive()) {
            RENDER_CALLS_SAVED.increment();
        }
    }

    public static void recordChunkMeshOptimized() {
        if (isClientDiagnosticsActive()) {
            CHUNK_MESHES_OPTIMIZED.increment();
        }
    }

    public static void recordModelsBakedCached() {
        if (isClientDiagnosticsActive()) {
            MODELS_BAKED_CACHED.increment();
        }
    }

    public static void recordRecipeFastLookup() {
        if (isClientDiagnosticsActive()) {
            RECIPES_FAST_LOOKUP.increment();
        }
    }

    public static void recordResourceScanParallelized() {
        if (isClientDiagnosticsActive()) {
            RESOURCE_SCANS_PARALLELIZED.increment();
        }
    }

    public static OptimizationSnapshot snapshotCounters() {
        return new OptimizationSnapshot(
                NEIGHBOR_UPDATES_DEDUP.sum(),
                WIRE_UPDATES_OPTIMIZED.sum(),
                HOPPER_SLEEP_TICKS_SKIPPED.sum(),
                HOPPER_CACHE_HITS.sum(),
                AI_TICKS_THROTTLED.sum(),
                COLLISIONS_SKIPPED.sum(),
                PATHS_OPTIMIZED.sum(),
                ALLOCATIONS_SAVED.sum(),
                LIGHT_UPDATES_OPTIMIZED.sum(),
                CHUNK_TASKS_OFFLOADED.sum(),
                TRACKER_PACKETS_DEDUP.sum(),
                ENTITIES_CULLED.sum(),
                BLOCK_ENTITIES_CULLED.sum(),
                PARTICLES_CULLED.sum(),
                RENDER_CALLS_SAVED.sum(),
                CHUNK_MESHES_OPTIMIZED.sum(),
                MODELS_BAKED_CACHED.sum(),
                RECIPES_FAST_LOOKUP.sum(),
                RESOURCE_SCANS_PARALLELIZED.sum()
        );
    }

    public static void recordServerTickNanos(long elapsedNanos) {
        if (elapsedNanos < 0L) {
            return;
        }
        long count = serverTickCount + 1L;
        serverTickCount = count;
        lastServerTickNanos = elapsedNanos;

        double mspt = elapsedNanos / NANOS_PER_MS;
        double prevEma = emaServerMspt;
        emaServerMspt = count == 1L ? mspt : (prevEma * 0.8 + mspt * 0.2);

        if (mspt > peakServerMspt) {
            peakServerMspt = mspt;
        }

        if (profilingActive) {
            recordProfileSample(elapsedNanos, mspt);
        }
    }

    public static void recordClientTickNanos(long elapsedNanos) {
        if (elapsedNanos < 0L) {
            return;
        }
        long count = clientTickCount + 1L;
        clientTickCount = count;
        lastClientTickNanos = elapsedNanos;

        double mspt = elapsedNanos / NANOS_PER_MS;
        double prevEma = emaClientMspt;
        emaClientMspt = count == 1L ? mspt : (prevEma * 0.8 + mspt * 0.2);
    }

    private static void recordProfileSample(long elapsedNanos, double mspt) {
        ProfileReport finishedReport = null;
        Consumer<ProfileReport> callback = null;

        synchronized (PROFILE_LOCK) {
            if (!profilingActive) {
                return;
            }
            if (profileSampleCount < profileSamplesNanos.length) {
                profileSamplesNanos[profileSampleCount++] = elapsedNanos;
            }
            if (mspt > 50.0) {
                profileSlowTicks++;
            }
            if (System.currentTimeMillis() >= profileEndMillis) {
                finishedReport = finishProfileLocked();
                callback = profileCompletionCallback;
                profileCompletionCallback = null;
            }
        }

        if (finishedReport != null && callback != null) {
            callback.accept(finishedReport);
        }
    }

    public static boolean startProfile(int durationSeconds, Consumer<ProfileReport> onComplete) {
        int clampedSeconds = Math.max(1, Math.min(300, durationSeconds));
        synchronized (PROFILE_LOCK) {
            if (profilingActive) {
                return false;
            }
            // Allocate once up-front for the session (at 20 TPS + headroom)
            int maxCapacity = clampedSeconds * 40 + 64;
            profileSamplesNanos = new long[maxCapacity];
            profileSampleCount = 0;
            profileSlowTicks = 0;
            profileStartMillis = System.currentTimeMillis();
            profileEndMillis = profileStartMillis + (clampedSeconds * 1000L);
            profileStartSnapshot = snapshotCounters();
            profileCompletionCallback = onComplete;
            profilingActive = true;
            return true;
        }
    }

    public static ProfileReport stopProfile() {
        synchronized (PROFILE_LOCK) {
            if (!profilingActive) {
                return null;
            }
            profileCompletionCallback = null;
            return finishProfileLocked();
        }
    }

    private static ProfileReport finishProfileLocked() {
        profilingActive = false;
        long elapsedMillis = Math.max(1L, System.currentTimeMillis() - profileStartMillis);
        int count = profileSampleCount;
        OptimizationSnapshot delta = snapshotCounters().minus(profileStartSnapshot);

        if (count == 0) {
            profileSamplesNanos = new long[0];
            return new ProfileReport(elapsedMillis, 0, 0, 0.0, 0.0, 0.0, 0.0, 20.0, delta);
        }

        long[] copy = Arrays.copyOf(profileSamplesNanos, count);
        profileSamplesNanos = new long[0];
        Arrays.sort(copy);

        long sumNanos = 0L;
        for (long sample : copy) {
            sumNanos += sample;
        }

        double avgMspt = (sumNanos / (double) count) / NANOS_PER_MS;
        double minMspt = copy[0] / NANOS_PER_MS;
        double maxMspt = copy[count - 1] / NANOS_PER_MS;
        int p95Index = Math.min(count - 1, (int) Math.floor(count * 0.95));
        double p95Mspt = copy[p95Index] / NANOS_PER_MS;
        double estimatedTps = Math.min(20.0, 1000.0 / Math.max(50.0, avgMspt));

        return new ProfileReport(
                elapsedMillis,
                count,
                profileSlowTicks,
                minMspt,
                avgMspt,
                p95Mspt,
                maxMspt,
                estimatedTps,
                delta
        );
    }

    public static boolean isProfilingActive() {
        return profilingActive;
    }

    public static long getServerTickCount() {
        return serverTickCount;
    }

    public static double getLastServerMspt() {
        return lastServerTickNanos / NANOS_PER_MS;
    }

    public static double getEmaServerMspt() {
        return emaServerMspt;
    }

    public static double getPeakServerMspt() {
        return peakServerMspt;
    }

    public static void resetPeakServerMspt() {
        peakServerMspt = emaServerMspt;
    }

    public static double getEstimatedServerTps() {
        double mspt = emaServerMspt;
        if (mspt <= 0.0) {
            return 20.0;
        }
        return Math.min(20.0, 1000.0 / Math.max(50.0, mspt));
    }

    public static long getClientTickCount() {
        return clientTickCount;
    }

    public static double getEmaClientMspt() {
        return emaClientMspt;
    }

    public record OptimizationSnapshot(
            long neighborUpdatesDedup,
            long wireUpdatesOptimized,
            long hopperSleepTicksSkipped,
            long hopperCacheHits,
            long aiTicksThrottled,
            long collisionsSkipped,
            long pathsOptimized,
            long allocationsSaved,
            long lightUpdatesOptimized,
            long chunkTasksOffloaded,
            long trackerPacketsDedup,
            long entitiesCulled,
            long blockEntitiesCulled,
            long particlesCulled,
            long renderCallsSaved,
            long chunkMeshesOptimized,
            long modelsBakedCached,
            long recipesFastLookup,
            long resourceScansParallelized
    ) {
        public static final OptimizationSnapshot ZERO = new OptimizationSnapshot(
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0
        );

        public long totalCulled() {
            return entitiesCulled + blockEntitiesCulled + particlesCulled;
        }

        public OptimizationSnapshot minus(OptimizationSnapshot earlier) {
            return new OptimizationSnapshot(
                    Math.max(0L, neighborUpdatesDedup - earlier.neighborUpdatesDedup),
                    Math.max(0L, wireUpdatesOptimized - earlier.wireUpdatesOptimized),
                    Math.max(0L, hopperSleepTicksSkipped - earlier.hopperSleepTicksSkipped),
                    Math.max(0L, hopperCacheHits - earlier.hopperCacheHits),
                    Math.max(0L, aiTicksThrottled - earlier.aiTicksThrottled),
                    Math.max(0L, collisionsSkipped - earlier.collisionsSkipped),
                    Math.max(0L, pathsOptimized - earlier.pathsOptimized),
                    Math.max(0L, allocationsSaved - earlier.allocationsSaved),
                    Math.max(0L, lightUpdatesOptimized - earlier.lightUpdatesOptimized),
                    Math.max(0L, chunkTasksOffloaded - earlier.chunkTasksOffloaded),
                    Math.max(0L, trackerPacketsDedup - earlier.trackerPacketsDedup),
                    Math.max(0L, entitiesCulled - earlier.entitiesCulled),
                    Math.max(0L, blockEntitiesCulled - earlier.blockEntitiesCulled),
                    Math.max(0L, particlesCulled - earlier.particlesCulled),
                    Math.max(0L, renderCallsSaved - earlier.renderCallsSaved),
                    Math.max(0L, chunkMeshesOptimized - earlier.chunkMeshesOptimized),
                    Math.max(0L, modelsBakedCached - earlier.modelsBakedCached),
                    Math.max(0L, recipesFastLookup - earlier.recipesFastLookup),
                    Math.max(0L, resourceScansParallelized - earlier.resourceScansParallelized)
            );
        }
    }

    public record ProfileReport(
            long durationMillis,
            int totalTicks,
            int slowTicksOver50ms,
            double minMspt,
            double avgMspt,
            double p95Mspt,
            double maxMspt,
            double estimatedTps,
            OptimizationSnapshot optimizations
    ) {}
}
