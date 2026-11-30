package com.zerolag.mixin.memory;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.module.memory.CompactSineLUT;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Uses ZeroLag's cache-friendly {@link CompactSineLUT} for {@code Mth.sin} / {@code Mth.cos}
 * while leaving {@code Mth.SIN} untouched for full mod compatibility.
 */
@Mixin(Mth.class)
public abstract class MthMixin {
    @Inject(method = "sin", at = @At("HEAD"), cancellable = true)
    private static void zerolag$compactSin(float radians, CallbackInfoReturnable<Float> cir) {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.memoryEnabled
                && ZeroLagCommonConfig.Cache.memoryCacheRepeatedLookups) {
            cir.setReturnValue(CompactSineLUT.sin(radians));
        }
    }

    @Inject(method = "cos", at = @At("HEAD"), cancellable = true)
    private static void zerolag$compactCos(float radians, CallbackInfoReturnable<Float> cir) {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.memoryEnabled
                && ZeroLagCommonConfig.Cache.memoryCacheRepeatedLookups) {
            cir.setReturnValue(CompactSineLUT.cos(radians));
        }
    }
}
