package com.zerolag.module.ai;

/**
 * Mixin access interface on {@link net.minecraft.world.level.PathNavigationRegion}
 * for thread-safe async pathfinding preparation.
 */
public interface PathNavigationRegionAccess {
    void zerolag$prepareForAsync();
}
