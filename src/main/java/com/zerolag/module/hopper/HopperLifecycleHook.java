package com.zerolag.module.hopper;

/**
 * Callback hook implemented by {@link com.zerolag.mixin.hoppers.HopperBlockEntityMixin}
 * so {@link com.zerolag.mixin.hoppers.BlockEntityHopperMixin} can clean up watch references
 * when a hopper is removed or unloaded.
 */
public interface HopperLifecycleHook {
    void zerolag$onHopperRemovedOrChanged();
}
