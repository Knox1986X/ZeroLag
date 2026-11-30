package com.zerolag.mixin.redstone;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Deduplicates identical pending neighbor updates within the active propagation layer.
 *
 * <p>Only inspects {@link Record}-backed updates ({@code SimpleNeighborUpdate},
 * {@code FullNeighborUpdate}, {@code ShapeUpdate}) whose target {@link BlockPos} is immutable,
 * preserving update ordering, timing delays, and quasi-connectivity.</p>
 */
@Mixin(CollectingNeighborUpdater.class)
public abstract class CollectingNeighborUpdaterMixin {
    @Shadow
    @Final
    private List<Object> addedThisLayer;

    @Shadow
    private int count;

    @Inject(method = "addAndRun", at = @At("HEAD"), cancellable = true)
    private void zerolag$deduplicateLayerUpdate(BlockPos pos, @Coerce Object update, CallbackInfo ci) {
        if (this.count <= 0
                || !ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.redstoneEnabled
                || !ZeroLagCommonConfig.Cache.redstoneDeduplicateNeighborUpdates) {
            return;
        }
        if (!(update instanceof Record) || (pos instanceof BlockPos.MutableBlockPos)) {
            return;
        }

        List<Object> layer = this.addedThisLayer;
        int size = layer.size();
        int scanFloor = Math.max(0, size - 24);
        for (int i = size - 1; i >= scanFloor; i--) {
            if (update.equals(layer.get(i))) {
                ZeroLagMetrics.recordNeighborUpdateDeduplicated();
                ci.cancel();
                return;
            }
        }
    }
}
