package com.zerolag.mixin.core;

import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Core client tick instrumentation Mixin.
 *
 * <p>Applied on physical client only (listed under {@code client} in {@code zerolag.mixins.json}).</p>
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
    @Unique
    private long zerolag$clientTickStartNanos;

    @Inject(method = "tick", at = @At("HEAD"))
    private void zerolag$onClientTickHead(CallbackInfo ci) {
        if (ZeroLagMetrics.isClientTimingActive()) {
            this.zerolag$clientTickStartNanos = System.nanoTime();
        } else {
            this.zerolag$clientTickStartNanos = 0L;
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void zerolag$onClientTickReturn(CallbackInfo ci) {
        long start = this.zerolag$clientTickStartNanos;
        if (start != 0L) {
            this.zerolag$clientTickStartNanos = 0L;
            ZeroLagMetrics.recordClientTickNanos(System.nanoTime() - start);
        }
    }
}
