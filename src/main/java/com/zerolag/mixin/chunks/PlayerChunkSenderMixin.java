package com.zerolag.mixin.chunks;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Replaces boxed {@code LongSet.stream()} + {@code Comparators.least()} pipelines in
 * {@link PlayerChunkSender#collectChunksToSend} with primitive iteration and minimal allocations.
 */
@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
    @Shadow
    @Final
    private LongSet pendingChunks;

    @Shadow
    @Final
    private boolean memoryConnection;

    @Shadow
    private float batchQuota;

    @Inject(method = "collectChunksToSend", at = @At("HEAD"), cancellable = true)
    private void zerolag$collectChunksZeroStream(
            ChunkMap chunkMap,
            ChunkPos playerPos,
            CallbackInfoReturnable<List<LevelChunk>> cir
    ) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.chunksEnabled
                || !ZeroLagCommonConfig.Cache.chunksAsyncDataPrep) {
            return;
        }

        int maxBatch = Math.max(0, Mth.floor(this.batchQuota));
        int pendingCount = this.pendingChunks.size();
        if (pendingCount == 0 || (!this.memoryConnection && maxBatch == 0)) {
            cir.setReturnValue(List.of());
            return;
        }

        List<LevelChunk> selected;
        if (!this.memoryConnection && pendingCount > maxBatch) {
            // Collect top-K nearest chunks without boxing Long keys or building a Comparator stream
            LevelChunk[] bestChunks = new LevelChunk[maxBatch];
            int[] bestDist = new int[maxBatch];
            int filled = 0;
            int worstIdx = 0;
            int worstDist = Integer.MIN_VALUE;

            LongIterator it = this.pendingChunks.iterator();
            while (it.hasNext()) {
                long posLong = it.nextLong();
                LevelChunk chunk = chunkMap.getChunkToSend(posLong);
                if (chunk == null) {
                    continue;
                }
                int dist = playerPos.distanceSquared(chunk.getPos());
                if (filled < maxBatch) {
                    bestChunks[filled] = chunk;
                    bestDist[filled] = dist;
                    if (dist > worstDist) {
                        worstDist = dist;
                        worstIdx = filled;
                    }
                    filled++;
                } else if (dist < worstDist) {
                    bestChunks[worstIdx] = chunk;
                    bestDist[worstIdx] = dist;
                    // Recompute worst slot
                    worstDist = bestDist[0];
                    worstIdx = 0;
                    for (int k = 1; k < maxBatch; k++) {
                        if (bestDist[k] > worstDist) {
                            worstDist = bestDist[k];
                            worstIdx = k;
                        }
                    }
                }
            }

            selected = new ArrayList<>(filled);
            for (int i = 0; i < filled; i++) {
                selected.add(bestChunks[i]);
            }
            // Sort the small selected batch nearest-first
            selected.sort(Comparator.comparingInt(c -> playerPos.distanceSquared(c.getPos())));
        } else {
            selected = new ArrayList<>(pendingCount);
            LongIterator it = this.pendingChunks.iterator();
            while (it.hasNext()) {
                LevelChunk chunk = chunkMap.getChunkToSend(it.nextLong());
                if (chunk != null) {
                    selected.add(chunk);
                }
            }
            if (selected.size() > 1) {
                selected.sort(Comparator.comparingInt(c -> playerPos.distanceSquared(c.getPos())));
            }
        }

        for (int i = 0, len = selected.size(); i < len; i++) {
            this.pendingChunks.remove(selected.get(i).getPos().toLong());
        }

        ZeroLagMetrics.recordAllocationSaved();
        cir.setReturnValue(selected);
    }
}
