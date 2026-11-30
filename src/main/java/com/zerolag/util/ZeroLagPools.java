package com.zerolag.util;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;

/**
 * Bounded per-thread scratch object pools for hot-path zero-allocation optimizations.
 *
 * <p>Uses {@link ThreadLocal} storage so tick threads never contend on locks and pooled
 * scratch buffers are safely isolated across server, light, IO, and render threads.</p>
 */
public final class ZeroLagPools {
    private static final int MAX_LIST_RETAIN_CAPACITY = 8192;

    private static final ThreadLocal<BlockPos.MutableBlockPos[]> MUTABLE_POS_STACK =
            ThreadLocal.withInitial(() -> new BlockPos.MutableBlockPos[8]);
    private static final ThreadLocal<int[]> MUTABLE_POS_TOP =
            ThreadLocal.withInitial(() -> new int[]{0});

    private static final ThreadLocal<int[]> SECTION_INT_4096 =
            ThreadLocal.withInitial(() -> new int[4096]);
    private static final ThreadLocal<int[]> BIOME_INT_64 =
            ThreadLocal.withInitial(() -> new int[64]);

    private static final ThreadLocal<LongArrayList> SCRATCH_LONG_LIST =
            ThreadLocal.withInitial(() -> new LongArrayList(256));

    private ZeroLagPools() {}

    public static BlockPos.MutableBlockPos borrowMutablePos() {
        if (!ZeroLagCommonConfig.Cache.memoryEnabled || !ZeroLagCommonConfig.Cache.memoryObjectPooling) {
            return new BlockPos.MutableBlockPos();
        }
        BlockPos.MutableBlockPos[] stack = MUTABLE_POS_STACK.get();
        int[] top = MUTABLE_POS_TOP.get();
        int idx = top[0];
        if (idx > 0) {
            BlockPos.MutableBlockPos pos = stack[--idx];
            stack[idx] = null;
            top[0] = idx;
            ZeroLagMetrics.recordAllocationSaved();
            return pos != null ? pos : new BlockPos.MutableBlockPos();
        }
        return new BlockPos.MutableBlockPos();
    }

    public static void returnMutablePos(BlockPos.MutableBlockPos pos) {
        if (pos == null || !ZeroLagCommonConfig.Cache.memoryEnabled || !ZeroLagCommonConfig.Cache.memoryObjectPooling) {
            return;
        }
        BlockPos.MutableBlockPos[] stack = MUTABLE_POS_STACK.get();
        int[] top = MUTABLE_POS_TOP.get();
        int idx = top[0];
        if (idx < stack.length) {
            stack[idx] = pos;
            top[0] = idx + 1;
        }
    }

    /**
     * Returns a thread-local {@code int[]} buffer for PalettedContainer packing when object pooling
     * is enabled, avoiding 16 KB allocations per chunk section save.
     *
     * <p>Caller must NOT retain a reference to the returned array after the method finishes.</p>
     */
    public static int[] borrowIntArray(int exactSize) {
        if (ZeroLagCommonConfig.Cache.memoryEnabled && ZeroLagCommonConfig.Cache.memoryObjectPooling) {
            if (exactSize == 4096) {
                ZeroLagMetrics.recordAllocationSaved();
                return SECTION_INT_4096.get();
            }
            if (exactSize == 64) {
                ZeroLagMetrics.recordAllocationSaved();
                return BIOME_INT_64.get();
            }
        }
        return new int[exactSize];
    }

    public static LongArrayList borrowLongList() {
        LongArrayList list = SCRATCH_LONG_LIST.get();
        list.clear();
        if (ZeroLagCommonConfig.Cache.memoryEnabled && ZeroLagCommonConfig.Cache.memoryObjectPooling) {
            ZeroLagMetrics.recordAllocationSaved();
        }
        return list;
    }

    public static void releaseLongList(LongArrayList list) {
        if (list == null) {
            return;
        }
        list.clear();
        if (list.elements().length > MAX_LIST_RETAIN_CAPACITY) {
            list.trim(256);
        }
    }
}
