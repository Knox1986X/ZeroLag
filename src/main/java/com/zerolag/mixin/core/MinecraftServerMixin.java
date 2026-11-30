package com.zerolag.mixin.core;

import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Core server tick instrumentation Mixin.
 *
 * <p>Uses a zero-allocation {@code @Unique} primitive timestamp field to measure exact
 * {@link MinecraftServer#tickServer(BooleanSupplier)} execution time for diagnostics and
 * {@code /zerolag status} / {@code /zerolag profile}.</p>
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Unique
    private long zerolag$tickStartNanos;

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void zerolag$onTickServerHead(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (ZeroLagMetrics.isServerTimingActive()) {
            this.zerolag$tickStartNanos = System.nanoTime();
        } else {
            this.zerolag$tickStartNanos = 0L;
        }
    }

    @Inject(method = "tickServer", at = @At("RETURN"))
    private void zerolag$onTickServerReturn(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        long start = this.zerolag$tickStartNanos;
        if (start != 0L) {
            this.zerolag$tickStartNanos = 0L;
            ZeroLagMetrics.recordServerTickNanos(System.nanoTime() - start);
        }
    }
}
