package com.zerolag.mixin.chunks;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fast-exits empty {@link LightEngine#runLightUpdates()} passes without scanning section maps.
 */
@Mixin(LightEngine.class)
public abstract class LightEngineMixin {
    @Shadow
    @Final
    private LongOpenHashSet blockNodesToCheck;

    @Shadow
    public abstract boolean hasLightWork();

    @Inject(method = "runLightUpdates", at = @At("HEAD"), cancellable = true)
    private void zerolag$skipEmptyLightPass(CallbackInfoReturnable<Integer> cir) {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.chunksEnabled
                && ZeroLagCommonConfig.Cache.chunksOptimizeLightingQueue
                && this.blockNodesToCheck.isEmpty()
                && !this.hasLightWork()) {
            ZeroLagMetrics.recordLightUpdateOptimized();
            cir.setReturnValue(0);
        }
    }
}
