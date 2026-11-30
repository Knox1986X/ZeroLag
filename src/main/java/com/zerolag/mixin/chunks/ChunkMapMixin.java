package com.zerolag.mixin.chunks;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;

/**
 * Staggers non-flush periodic autosave chunk serialization smoothly across ticks to prevent
 * 5-minute autosave TPS spikes, while keeping {@code saveAllChunks(true)} synchronous and complete.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Unique
    private static final int IMMEDIATE_AUTOSAVE_QUOTA = 16;

    @Unique
    private static final int PER_TICK_SAVE_DRAIN = 16;

    @Shadow
    private volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;

    @Shadow
    private boolean saveChunkIfNeeded(ChunkHolder holder) {
        throw new AssertionError();
    }

    @Unique
    private final ArrayDeque<ChunkHolder> zerolag$deferredSaveQueue = new ArrayDeque<>();

    @Unique
    private final LongOpenHashSet zerolag$deferredSaveKeys = new LongOpenHashSet();

    @Inject(method = "saveAllChunks", at = @At("HEAD"), cancellable = true)
    private void zerolag$staggerAutosave(boolean flush, CallbackInfo ci) {
        if (flush) {
            this.zerolag$deferredSaveQueue.clear();
            this.zerolag$deferredSaveKeys.clear();
            return;
        }
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.chunksEnabled
                || !ZeroLagCommonConfig.Cache.chunksAsyncDataPrep) {
            return;
        }

        int savedNow = 0;
        for (ChunkHolder holder : this.visibleChunkMap.values()) {
            if (!holder.wasAccessibleSinceLastSave() || !holder.isReadyForSaving()) {
                continue;
            }
            if (savedNow < IMMEDIATE_AUTOSAVE_QUOTA || this.zerolag$deferredSaveQueue.size() >= 4096) {
                if (this.saveChunkIfNeeded(holder)) {
                    savedNow++;
                }
            } else {
                long posKey = holder.getPos().toLong();
                if (this.zerolag$deferredSaveKeys.add(posKey)) {
                    this.zerolag$deferredSaveQueue.addLast(holder);
                }
            }
        }
        ci.cancel();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void zerolag$drainDeferredSaves(BooleanSupplier hasMoreTime, CallbackInfo ci) {
        if (this.zerolag$deferredSaveQueue.isEmpty()) {
            return;
        }
        int budget = this.zerolag$deferredSaveQueue.size() > 256 ? PER_TICK_SAVE_DRAIN * 2 : PER_TICK_SAVE_DRAIN;
        int processed = 0;
        while (!this.zerolag$deferredSaveQueue.isEmpty() && processed < budget) {
            if (processed >= 8 && !hasMoreTime.getAsBoolean()) {
                break;
            }
            ChunkHolder holder = this.zerolag$deferredSaveQueue.pollFirst();
            if (holder != null) {
                long posKey = holder.getPos().toLong();
                this.zerolag$deferredSaveKeys.remove(posKey);
                if (this.visibleChunkMap.get(posKey) == holder) {
                    this.saveChunkIfNeeded(holder);
                    ZeroLagMetrics.recordChunkTaskOffloaded();
                    processed++;
                }
            }
        }
    }
}
