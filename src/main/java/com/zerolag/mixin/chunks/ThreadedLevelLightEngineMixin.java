package com.zerolag.mixin.chunks;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.Supplier;

/**
 * Deduplicates redundant in-flight {@code checkBlock} tasks via a lock-free coalescing table,
 * eliminates debug string-concatenation wrappers, and raises light batch throughput under load.
 */
@Mixin(ThreadedLevelLightEngine.class)
public abstract class ThreadedLevelLightEngineMixin extends LevelLightEngine {
    @Unique
    private static final int COALESCING_TABLE_MASK = 511;

    @Unique
    private static final long EMPTY_SLOT = Long.MIN_VALUE;

    @Unique
    private static final ThreadLocal<long[]> ZEROLAG$PENDING_CONTEXT =
            ThreadLocal.withInitial(() -> new long[]{EMPTY_SLOT, -1L});

    @Unique
    private final AtomicLongArray zerolag$pendingBlockChecks = zerolag$createPendingTable();

    protected ThreadedLevelLightEngineMixin(LightChunkGetter chunkSource, boolean hasBlockLight, boolean hasSkyLight) {
        super(chunkSource, hasBlockLight, hasSkyLight);
    }

    @Unique
    private static AtomicLongArray zerolag$createPendingTable() {
        AtomicLongArray arr = new AtomicLongArray(COALESCING_TABLE_MASK + 1);
        for (int i = 0; i < arr.length(); i++) {
            arr.lazySet(i, EMPTY_SLOT);
        }
        return arr;
    }

    @Unique
    private static int zerolag$mixSlot(long key) {
        long mixed = key ^ (key >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        return (int) mixed & COALESCING_TABLE_MASK;
    }

    @Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true)
    private void zerolag$deduplicateCheckBlock(BlockPos pos, CallbackInfo ci) {
        long[] ctx = ZEROLAG$PENDING_CONTEXT.get();
        ctx[0] = EMPTY_SLOT;
        ctx[1] = -1L;

        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.chunksEnabled
                || !ZeroLagCommonConfig.Cache.chunksOptimizeLightingQueue) {
            return;
        }

        long posLong = pos.asLong();
        if (posLong == EMPTY_SLOT) {
            return;
        }
        int slot = zerolag$mixSlot(posLong);
        if (this.zerolag$pendingBlockChecks.get(slot) == posLong) {
            ZeroLagMetrics.recordLightUpdateOptimized();
            ci.cancel();
            return;
        }

        this.zerolag$pendingBlockChecks.set(slot, posLong);
        ctx[0] = posLong;
        ctx[1] = slot;
    }

    @Redirect(
            method = "checkBlock",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/Util;name(Ljava/lang/Runnable;Ljava/util/function/Supplier;)Ljava/lang/Runnable;"
            )
    )
    private Runnable zerolag$wrapCheckBlockTask(Runnable originalTask, Supplier<String> nameSupplier) {
        long[] ctx = ZEROLAG$PENDING_CONTEXT.get();
        long key = ctx[0];
        int slot = (int) ctx[1];
        ctx[0] = EMPTY_SLOT;
        ctx[1] = -1L;

        if (key == EMPTY_SLOT || slot < 0) {
            return originalTask;
        }

        AtomicLongArray table = this.zerolag$pendingBlockChecks;
        return () -> {
            table.compareAndSet(slot, key, EMPTY_SLOT);
            originalTask.run();
        };
    }

    @ModifyConstant(method = "runUpdate", constant = @Constant(intValue = 1000))
    private int zerolag$boostLightBatchSize(int original) {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.chunksEnabled
                && ZeroLagCommonConfig.Cache.chunksOptimizeLightingQueue) {
            return 2048;
        }
        return original;
    }

    @SuppressWarnings("unused")
    @Unique
    private static int zerolag$keepSectionImport(BlockPos pos) {
        return SectionPos.blockToSectionCoord(pos.getX());
    }
}
