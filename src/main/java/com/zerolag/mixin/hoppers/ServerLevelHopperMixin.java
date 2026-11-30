package com.zerolag.mixin.hoppers;

import com.zerolag.module.hopper.HopperLevelAccess;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Stores watched inventory/block dirty timestamps on each {@link ServerLevel} using
 * zero-boxing FastUtil primitive maps (server tick thread only).
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelHopperMixin implements HopperLevelAccess {
    @Unique
    private final Long2IntOpenHashMap zerolag$watchCounts = new Long2IntOpenHashMap(128);

    @Unique
    private final Long2LongOpenHashMap zerolag$dirtyTicks = new Long2LongOpenHashMap(128);

    {
        this.zerolag$dirtyTicks.defaultReturnValue(Long.MIN_VALUE);
    }

    @Override
    public void zerolag$watchPosition(long posLong) {
        if (posLong == Long.MIN_VALUE) {
            return;
        }
        this.zerolag$watchCounts.addTo(posLong, 1);
    }

    @Override
    public void zerolag$unwatchPosition(long posLong) {
        if (posLong == Long.MIN_VALUE) {
            return;
        }
        int prev = this.zerolag$watchCounts.get(posLong);
        if (prev <= 1) {
            if (prev == 1) {
                this.zerolag$watchCounts.remove(posLong);
                this.zerolag$dirtyTicks.remove(posLong);
            }
        } else {
            this.zerolag$watchCounts.put(posLong, prev - 1);
        }
    }

    @Override
    public void zerolag$markPositionDirty(long posLong, long gameTime) {
        if (posLong != Long.MIN_VALUE && this.zerolag$watchCounts.get(posLong) > 0) {
            this.zerolag$dirtyTicks.put(posLong, gameTime);
        }
    }

    @Override
    public long zerolag$getDirtyTick(long posLong) {
        return posLong == Long.MIN_VALUE ? Long.MIN_VALUE : this.zerolag$dirtyTicks.get(posLong);
    }

    @Override
    public boolean zerolag$isAnyDirtySince(long sinceTick, long pos1, long pos2, long pos3, long pos4, long pos5) {
        if (pos1 != Long.MIN_VALUE && this.zerolag$dirtyTicks.get(pos1) > sinceTick) {
            return true;
        }
        if (pos2 != Long.MIN_VALUE && this.zerolag$dirtyTicks.get(pos2) > sinceTick) {
            return true;
        }
        if (pos3 != Long.MIN_VALUE && this.zerolag$dirtyTicks.get(pos3) > sinceTick) {
            return true;
        }
        if (pos4 != Long.MIN_VALUE && this.zerolag$dirtyTicks.get(pos4) > sinceTick) {
            return true;
        }
        return pos5 != Long.MIN_VALUE && this.zerolag$dirtyTicks.get(pos5) > sinceTick;
    }
}
