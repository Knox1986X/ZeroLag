package com.zerolag.module.hopper;

/**
 * Per-{@code ServerLevel} primitive watch &amp; dirty-tick registry used by idle-sleeping hoppers
 * and cached container lookups to react immediately (0-tick latency) to inventory or block changes.
 */
public interface HopperLevelAccess {
    void zerolag$watchPosition(long posLong);

    void zerolag$unwatchPosition(long posLong);

    void zerolag$markPositionDirty(long posLong, long gameTime);

    long zerolag$getDirtyTick(long posLong);

    boolean zerolag$isAnyDirtySince(long sinceTick, long pos1, long pos2, long pos3, long pos4, long pos5);
}
