package com.zerolag.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZeroLagMetricsTest {

    @AfterEach
    void cleanupProfile() {
        ZeroLagMetrics.stopProfile();
    }

    @Test
    void snapshotCountersAndDeltaTrackOptimizations() {
        ZeroLagMetrics.OptimizationSnapshot before = ZeroLagMetrics.snapshotCounters();

        ZeroLagMetrics.recordNeighborUpdateDeduplicated();
        ZeroLagMetrics.recordWireUpdateOptimized();
        ZeroLagMetrics.recordHopperSleepTickSkipped();
        ZeroLagMetrics.recordHopperCacheHit();
        ZeroLagMetrics.recordAiTickThrottled();
        ZeroLagMetrics.recordCollisionsSkipped(5);
        ZeroLagMetrics.recordPathOptimized();
        ZeroLagMetrics.recordAllocationSaved();
        ZeroLagMetrics.recordLightUpdateOptimized();
        ZeroLagMetrics.recordChunkTaskOffloaded();
        ZeroLagMetrics.recordTrackerPacketDeduplicated();
        ZeroLagMetrics.recordEntityCulled();
        ZeroLagMetrics.recordBlockEntityCulled();
        ZeroLagMetrics.recordParticleCulled();
        ZeroLagMetrics.recordRenderCallSaved();
        ZeroLagMetrics.recordChunkMeshOptimized();
        ZeroLagMetrics.recordModelsBakedCached();
        ZeroLagMetrics.recordRecipeFastLookup();
        ZeroLagMetrics.recordResourceScanParallelized();

        ZeroLagMetrics.OptimizationSnapshot delta = ZeroLagMetrics.snapshotCounters().minus(before);
        assertEquals(1L, delta.neighborUpdatesDedup());
        assertEquals(1L, delta.wireUpdatesOptimized());
        assertEquals(1L, delta.hopperSleepTicksSkipped());
        assertEquals(1L, delta.hopperCacheHits());
        assertEquals(1L, delta.aiTicksThrottled());
        assertEquals(5L, delta.collisionsSkipped());
        assertEquals(1L, delta.pathsOptimized());
        assertEquals(1L, delta.allocationsSaved());
        assertEquals(1L, delta.lightUpdatesOptimized());
        assertEquals(1L, delta.chunkTasksOffloaded());
        assertEquals(1L, delta.trackerPacketsDedup());
        assertEquals(3L, delta.totalCulled());
        assertEquals(1L, delta.renderCallsSaved());
        assertEquals(1L, delta.chunkMeshesOptimized());
        assertEquals(1L, delta.modelsBakedCached());
        assertEquals(1L, delta.recipesFastLookup());
        assertEquals(1L, delta.resourceScansParallelized());
    }

    @Test
    void profileSessionRecordsTicksAndPreventsConcurrentSessions() {
        assertTrue(ZeroLagMetrics.startProfile(10, report -> {}));
        assertTrue(ZeroLagMetrics.isProfilingActive());
        assertFalse(ZeroLagMetrics.startProfile(10, report -> {}));

        ZeroLagMetrics.recordServerTickNanos(5_000_000L);
        ZeroLagMetrics.recordServerTickNanos(60_000_000L);

        ZeroLagMetrics.ProfileReport report = ZeroLagMetrics.stopProfile();
        assertNotNull(report);
        assertFalse(ZeroLagMetrics.isProfilingActive());
        assertEquals(2, report.totalTicks());
        assertEquals(1, report.slowTicksOver50ms());
        assertEquals(5.0, report.minMspt(), 0.01);
        assertEquals(60.0, report.maxMspt(), 0.01);
        assertEquals(32.5, report.avgMspt(), 0.01);
        assertEquals(20.0, report.estimatedTps(), 0.01);
    }
}
