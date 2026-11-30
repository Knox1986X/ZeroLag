package com.zerolag.module.redstone;

import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.util.ZeroLagConstants;
import com.zerolag.util.ZeroLagPools;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Linear-time {@code O(W)} breadth-first &amp; bucketed-wavefront redstone dust solver.
 *
 * <p>Replaces vanilla's recursive {@code O(W^2)} intermediate power-bouncing cascade while
 * preserving exact 0..15 power levels, one-way non-conductor step-up/down diode asymmetry,
 * {@code shouldSignal} isolation, NeoForge neighbor notify events, and quasi-connectivity.</p>
 */
public final class RedstoneWireOptimizer {
    private static final int MAX_COMPONENT_WIRES = 2048;

    private RedstoneWireOptimizer() {}

    /**
     * Attempts an optimized component solve starting at {@code rootPos}.
     *
     * @return {@code true} if handled cleanly (caller should cancel vanilla method),
     *         {@code false} to fall back to vanilla.
     */
    public static boolean updatePowerStrength(
            RedStoneWireBlock wireBlock,
            RedstoneWireAccess access,
            ServerLevel level,
            BlockPos rootPos,
            BlockState rootState
    ) {
        if (wireBlock != Blocks.REDSTONE_WIRE || !rootState.is(wireBlock)) {
            return false;
        }

        // Fast-path: check if root wire's target signal already matches its current POWER
        int rootOldPower = rootState.getValue(RedStoneWireBlock.POWER);
        int rootExternal = access.zerolag$sampleExternalSignal(level, rootPos);
        int rootMaxNeighbor = sampleMaxIncomingWireSignal(level, wireBlock, rootPos);
        int rootTarget = Math.max(rootExternal, rootMaxNeighbor - 1);
        if (rootTarget == rootOldPower) {
            return true;
        }

        BlockPos.MutableBlockPos mpos = ZeroLagPools.borrowMutablePos();
        try {
            return solveComponent(wireBlock, access, level, rootPos, rootOldPower, rootExternal, mpos);
        } finally {
            ZeroLagPools.returnMutablePos(mpos);
        }
    }

    private static boolean solveComponent(
            RedStoneWireBlock wireBlock,
            RedstoneWireAccess access,
            ServerLevel level,
            BlockPos rootPos,
            int rootOldPower,
            int rootExternal,
            BlockPos.MutableBlockPos mpos
    ) {
        long rootKey = rootPos.asLong();

        LongArrayList bfsOrder = new LongArrayList(64);
        Long2IntOpenHashMap oldPowerMap = new Long2IntOpenHashMap(64);
        oldPowerMap.defaultReturnValue(-1);
        Long2IntOpenHashMap externalSignalMap = new Long2IntOpenHashMap(64);
        externalSignalMap.defaultReturnValue(0);
        Long2IntOpenHashMap depthMap = new Long2IntOpenHashMap(64);
        depthMap.defaultReturnValue(Integer.MAX_VALUE);

        bfsOrder.add(rootKey);
        oldPowerMap.put(rootKey, rootOldPower);
        externalSignalMap.put(rootKey, rootExternal);
        depthMap.put(rootKey, 0);

        // Phase 1: Discover affected connected wire subgraph
        for (int idx = 0; idx < bfsOrder.size(); idx++) {
            long posLong = bfsOrder.getLong(idx);
            int curOld = oldPowerMap.get(posLong);
            int curDepth = depthMap.get(posLong);

            mpos.set(posLong);
            int curX = mpos.getX();
            int curY = mpos.getY();
            int curZ = mpos.getZ();

            // Explore neighbors if this wire could either lose power (old > 0) or transmit new power (depth < 15)
            boolean canPropagateMore = curOld > 0 || curDepth < 15;
            if (!canPropagateMore) {
                continue;
            }

            mpos.set(curX, curY + 1, curZ);
            boolean curAboveNonConductor = !level.getBlockState(mpos).isRedstoneConductor(level, mpos);

            for (Direction dir : ZeroLagConstants.HORIZONTAL_DIRECTIONS) {
                int nx = curX + dir.getStepX();
                int nz = curZ + dir.getStepZ();

                // 1) Same Y level
                if (!tryDiscoverWire(wireBlock, access, level, nx, curY, nz, curDepth + 1,
                        bfsOrder, oldPowerMap, externalSignalMap, depthMap, mpos)) {
                    return false;
                }

                mpos.set(nx, curY, nz);
                BlockState sideState = level.getBlockState(mpos);
                boolean sideConductor = sideState.isRedstoneConductor(level, mpos);

                // 2) Step UP (nx, curY + 1, nz) — upper wire can pull from cur even across non-conductor blocks (e.g. glass/slabs)
                if (curAboveNonConductor) {
                    if (!tryDiscoverWire(wireBlock, access, level, nx, curY + 1, nz, curDepth + 1,
                            bfsOrder, oldPowerMap, externalSignalMap, depthMap, mpos)) {
                        return false;
                    }
                }

                // 3) Step DOWN (nx, curY - 1, nz)
                if (!sideConductor) {
                    if (!tryDiscoverWire(wireBlock, access, level, nx, curY - 1, nz, curDepth + 1,
                            bfsOrder, oldPowerMap, externalSignalMap, depthMap, mpos)) {
                        return false;
                    }
                }
            }
        }

        // Phase 2: Bucketed wavefront solve (power 15 down to 2)
        int wireCount = bfsOrder.size();
        Long2IntOpenHashMap newPowerMap = new Long2IntOpenHashMap(wireCount);
        newPowerMap.defaultReturnValue(0);

        @SuppressWarnings("unchecked")
        LongArrayList[] buckets = new LongArrayList[16];
        for (int i = 0; i < wireCount; i++) {
            long posLong = bfsOrder.getLong(i);
            int seed = externalSignalMap.get(posLong);

            // Also respect any undiscovered boundary wire feeding into this boundary node
            mpos.set(posLong);
            int maxUndiscoveredInput = sampleUndiscoveredWireInput(level, wireBlock, mpos, oldPowerMap);
            if (maxUndiscoveredInput - 1 > seed) {
                seed = maxUndiscoveredInput - 1;
            }

            newPowerMap.put(posLong, seed);
            if (seed >= 2) {
                LongArrayList bucket = buckets[seed];
                if (bucket == null) {
                    bucket = new LongArrayList(8);
                    buckets[seed] = bucket;
                }
                bucket.add(posLong);
            }
        }

        for (int p = 15; p >= 2; p--) {
            LongArrayList bucket = buckets[p];
            if (bucket == null || bucket.isEmpty()) {
                continue;
            }
            int nextP = p - 1;
            for (int i = 0; i < bucket.size(); i++) {
                long posLong = bucket.getLong(i);
                if (newPowerMap.get(posLong) != p) {
                    continue; // Already superseded by a stronger signal path
                }
                mpos.set(posLong);
                int cx = mpos.getX();
                int cy = mpos.getY();
                int cz = mpos.getZ();

                mpos.set(cx, cy + 1, cz);
                boolean aboveNonConductor = !level.getBlockState(mpos).isRedstoneConductor(level, mpos);

                mpos.set(cx, cy - 1, cz);
                boolean belowConductor = level.getBlockState(mpos).isRedstoneConductor(level, mpos);

                for (Direction dir : ZeroLagConstants.HORIZONTAL_DIRECTIONS) {
                    int nx = cx + dir.getStepX();
                    int nz = cz + dir.getStepZ();

                    // Same Y neighbor always pulls from (cx, cy, cz) if wire
                    propagateIntoIfDiscovered(nx, cy, nz, nextP, newPowerMap, oldPowerMap, buckets);

                    mpos.set(nx, cy, nz);
                    BlockState sideState = level.getBlockState(mpos);
                    boolean sideConductor = sideState.isRedstoneConductor(level, mpos);

                    // Upper neighbor (nx, cy + 1, nz) pulls from (cx, cy, cz) ONLY if
                    // (cx, cy + 1, cz) is NOT a redstone conductor (matching upper wire's side check!)
                    if (aboveNonConductor) {
                        propagateIntoIfDiscovered(nx, cy + 1, nz, nextP, newPowerMap, oldPowerMap, buckets);
                    }

                    // Lower neighbor (nx, cy - 1, nz) pulls from (cx, cy, cz) ONLY if
                    // (cx, cy - 1, cz)'s horizontal neighbor (cx, cy, cz) isn't blocked?
                    // From lower wire L=(nx, cy-1, nz) looking toward opp dir to (cx, cy-1, cz):
                    // L pulls from (cx, cy, cz) iff (cx, cy-1, cz) IS a conductor AND L.above()=(nx, cy, nz) is NOT a conductor!
                    if (belowConductor && !sideConductor) {
                        propagateIntoIfDiscovered(nx, cy - 1, nz, nextP, newPowerMap, oldPowerMap, buckets);
                    }
                }
            }
        }

        // Phase 3: Apply block updates (flags=2, no cascade) & collect deduplicated neighbor notify positions
        LongLinkedOpenHashSet notifyPositions = new LongLinkedOpenHashSet(wireCount * 4);
        for (int i = 0; i < wireCount; i++) {
            long posLong = bfsOrder.getLong(i);
            int oldP = oldPowerMap.get(posLong);
            int newP = newPowerMap.get(posLong);
            if (oldP == newP) {
                continue;
            }
            mpos.set(posLong);
            BlockState current = level.getBlockState(mpos);
            if (current.is(wireBlock) && current.getValue(RedStoneWireBlock.POWER) != newP) {
                BlockPos immutablePos = mpos.immutable();
                level.setBlock(immutablePos, current.setValue(RedStoneWireBlock.POWER, newP), Block.UPDATE_CLIENTS);

                notifyPositions.add(posLong);
                for (Direction dir : ZeroLagConstants.DIRECTIONS) {
                    notifyPositions.add(BlockPos.asLong(
                            immutablePos.getX() + dir.getStepX(),
                            immutablePos.getY() + dir.getStepY(),
                            immutablePos.getZ() + dir.getStepZ()
                    ));
                }
            }
        }

        // Phase 4: Fire deduplicated neighbor updates (preserving QC and NeoForge onNeighborNotify)
        var it = notifyPositions.iterator();
        while (it.hasNext()) {
            long notifyLong = it.nextLong();
            mpos.set(notifyLong);
            level.updateNeighborsAt(mpos.immutable(), wireBlock);
        }

        ZeroLagMetrics.recordWireUpdateOptimized();
        return true;
    }

    private static boolean tryDiscoverWire(
            RedStoneWireBlock wireBlock,
            RedstoneWireAccess access,
            ServerLevel level,
            int x,
            int y,
            int z,
            int depth,
            LongArrayList bfsOrder,
            Long2IntOpenHashMap oldPowerMap,
            Long2IntOpenHashMap externalSignalMap,
            Long2IntOpenHashMap depthMap,
            BlockPos.MutableBlockPos mpos
    ) {
        long key = BlockPos.asLong(x, y, z);
        if (oldPowerMap.containsKey(key)) {
            int existingDepth = depthMap.get(key);
            if (depth < existingDepth) {
                depthMap.put(key, depth);
            }
            return true;
        }
        mpos.set(x, y, z);
        BlockState state = level.getBlockState(mpos);
        if (!state.is(wireBlock)) {
            return true;
        }
        if (bfsOrder.size() >= MAX_COMPONENT_WIRES) {
            return false;
        }
        int oldP = state.getValue(RedStoneWireBlock.POWER);
        int ext = access.zerolag$sampleExternalSignal(level, mpos.immutable());
        bfsOrder.add(key);
        oldPowerMap.put(key, oldP);
        externalSignalMap.put(key, ext);
        depthMap.put(key, depth);
        return true;
    }

    private static void propagateIntoIfDiscovered(
            int x,
            int y,
            int z,
            int newPower,
            Long2IntOpenHashMap newPowerMap,
            Long2IntOpenHashMap oldPowerMap,
            LongArrayList[] buckets
    ) {
        long key = BlockPos.asLong(x, y, z);
        if (!oldPowerMap.containsKey(key)) {
            return;
        }
        if (newPower > newPowerMap.get(key)) {
            newPowerMap.put(key, newPower);
            if (newPower >= 2) {
                LongArrayList bucket = buckets[newPower];
                if (bucket == null) {
                    bucket = new LongArrayList(8);
                    buckets[newPower] = bucket;
                }
                bucket.add(key);
            }
        }
    }

    private static int sampleMaxIncomingWireSignal(ServerLevel level, RedStoneWireBlock wireBlock, BlockPos pos) {
        int max = 0;
        BlockPos.MutableBlockPos mpos = ZeroLagPools.borrowMutablePos();
        try {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();
            mpos.set(x, y + 1, z);
            boolean aboveNonConductor = !level.getBlockState(mpos).isRedstoneConductor(level, mpos);

            for (Direction dir : ZeroLagConstants.HORIZONTAL_DIRECTIONS) {
                int nx = x + dir.getStepX();
                int nz = z + dir.getStepZ();
                mpos.set(nx, y, nz);
                BlockState sideState = level.getBlockState(mpos);
                if (sideState.is(wireBlock)) {
                    max = Math.max(max, sideState.getValue(RedStoneWireBlock.POWER));
                }
                boolean sideConductor = sideState.isRedstoneConductor(level, mpos);
                if (sideConductor && aboveNonConductor) {
                    mpos.set(nx, y + 1, nz);
                    BlockState upState = level.getBlockState(mpos);
                    if (upState.is(wireBlock)) {
                        max = Math.max(max, upState.getValue(RedStoneWireBlock.POWER));
                    }
                } else if (!sideConductor) {
                    mpos.set(nx, y - 1, nz);
                    BlockState downState = level.getBlockState(mpos);
                    if (downState.is(wireBlock)) {
                        max = Math.max(max, downState.getValue(RedStoneWireBlock.POWER));
                    }
                }
            }
            return max;
        } finally {
            ZeroLagPools.returnMutablePos(mpos);
        }
    }

    private static int sampleUndiscoveredWireInput(
            ServerLevel level,
            RedStoneWireBlock wireBlock,
            BlockPos pos,
            Long2IntOpenHashMap discovered
    ) {
        int max = 0;
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        BlockPos.MutableBlockPos mpos = ZeroLagPools.borrowMutablePos();
        try {
            mpos.set(x, y + 1, z);
            boolean aboveNonConductor = !level.getBlockState(mpos).isRedstoneConductor(level, mpos);

            for (Direction dir : ZeroLagConstants.HORIZONTAL_DIRECTIONS) {
                int nx = x + dir.getStepX();
                int nz = z + dir.getStepZ();

                long sameKey = BlockPos.asLong(nx, y, nz);
                if (!discovered.containsKey(sameKey)) {
                    mpos.set(nx, y, nz);
                    BlockState s = level.getBlockState(mpos);
                    if (s.is(wireBlock)) {
                        max = Math.max(max, s.getValue(RedStoneWireBlock.POWER));
                    }
                }

                mpos.set(nx, y, nz);
                boolean sideConductor = level.getBlockState(mpos).isRedstoneConductor(level, mpos);
                if (sideConductor && aboveNonConductor) {
                    long upKey = BlockPos.asLong(nx, y + 1, nz);
                    if (!discovered.containsKey(upKey)) {
                        mpos.set(nx, y + 1, nz);
                        BlockState s = level.getBlockState(mpos);
                        if (s.is(wireBlock)) {
                            max = Math.max(max, s.getValue(RedStoneWireBlock.POWER));
                        }
                    }
                } else if (!sideConductor) {
                    long downKey = BlockPos.asLong(nx, y - 1, nz);
                    if (!discovered.containsKey(downKey)) {
                        mpos.set(nx, y - 1, nz);
                        BlockState s = level.getBlockState(mpos);
                        if (s.is(wireBlock)) {
                            max = Math.max(max, s.getValue(RedStoneWireBlock.POWER));
                        }
                    }
                }
            }
            return max;
        } finally {
            ZeroLagPools.returnMutablePos(mpos);
        }
    }
}
