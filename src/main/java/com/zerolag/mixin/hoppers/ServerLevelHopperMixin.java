package com.zerolag.mixin.hoppers;

import com.zerolag.module.hopper.HopperLevelAccess;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Stores watched inventory/block dirty timestamps on each {@link ServerLevel} using
 * zero-boxing FastUtil primitive maps (server tick thread only), initialized lazily
 * so dimensions without active hoppers allocate nothing and mixin constructor merging
 * is never required.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelHopperMixin implements HopperLevelAccess {
    @Unique
    @Nullable
    private Long2IntOpenHashMap zerolag$watchCounts;

    @Unique
    @Nullable
    private Long2LongOpenHashMap zerolag$dirtyTicks;

    @Unique
    private Long2IntOpenHashMap zerolag$watchMap() {
        Long2IntOpenHashMap map = this.zerolag$watchCounts;
        if (map == null) {
            map = new Long2IntOpenHashMap(128);
            this.zerolag$watchCounts = map;
        }
        return map;
    }

    @Unique
    private Long2LongOpenHashMap zerolag$dirtyMap() {
        Long2LongOpenHashMap map = this.zerolag$dirtyTicks;
        if (map == null) {
            map = new Long2LongOpenHashMap(128);
            map.defaultReturnValue(Long.MIN_VALUE);
            this.zerolag$dirtyTicks = map;
        }
        return map;
    }

    @Override
    public void zerolag$watchPosition(long posLong) {
        if (posLong == Long.MIN_VALUE) {
            return;
        }
        this.zerolag$watchMap().addTo(posLong, 1);
    }

    @Override
    public void zerolag$unwatchPosition(long posLong) {
        if (posLong == Long.MIN_VALUE || this.zerolag$watchCounts == null) {
            return;
        }
        int prev = this.zerolag$watchCounts.get(posLong);
        if (prev <= 1) {
            if (prev == 1) {
                this.zerolag$watchCounts.remove(posLong);
                if (this.zerolag$dirtyTicks != null) {
                    this.zerolag$dirtyTicks.remove(posLong);
                }
            }
        } else {
            this.zerolag$watchCounts.put(posLong, prev - 1);
        }
    }

    @Override
    public void zerolag$markPositionDirty(long posLong, long gameTime) {
        if (posLong != Long.MIN_VALUE
                && this.zerolag$watchCounts != null
                && this.zerolag$watchCounts.get(posLong) > 0) {
            this.zerolag$dirtyMap().put(posLong, gameTime);
        }
    }

    @Override
    public long zerolag$getDirtyTick(long posLong) {
        if (posLong == Long.MIN_VALUE || this.zerolag$dirtyTicks == null) {
            return Long.MIN_VALUE;
        }
        return this.zerolag$dirtyTicks.get(posLong);
    }

    @Override
    public boolean zerolag$isAnyDirtySince(long sinceTick, long pos1, long pos2, long pos3, long pos4, long pos5) {
        Long2LongOpenHashMap dirty = this.zerolag$dirtyTicks;
        if (dirty == null) {
            return false;
        }
        if (pos1 != Long.MIN_VALUE && dirty.get(pos1) > sinceTick) {
            return true;
        }
        if (pos2 != Long.MIN_VALUE && dirty.get(pos2) > sinceTick) {
            return true;
        }
        if (pos3 != Long.MIN_VALUE && dirty.get(pos3) > sinceTick) {
            return true;
        }
        if (pos4 != Long.MIN_VALUE && dirty.get(pos4) > sinceTick) {
            return true;
        }
        return pos5 != Long.MIN_VALUE && dirty.get(pos5) > sinceTick;
    }
}
