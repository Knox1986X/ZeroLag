package com.zerolag.mixin.network;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.module.network.VarIntOptimizer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optimizes {@link VarInt#getByteSize(int)} and {@link VarInt#write(ByteBuf, int)} via
 * O(1) leading-zero table lookup and packed multi-byte Netty writes.
 */
@Mixin(VarInt.class)
public abstract class VarIntMixin {
    @Inject(method = "getByteSize", at = @At("HEAD"), cancellable = true)
    private static void zerolag$fastGetByteSize(int value, CallbackInfoReturnable<Integer> cir) {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.networkEnabled
                && ZeroLagCommonConfig.Cache.networkOptimizePacketSerialization) {
            cir.setReturnValue(VarIntOptimizer.getByteSize(value));
        }
    }

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private static void zerolag$fastWrite(ByteBuf buf, int value, CallbackInfoReturnable<ByteBuf> cir) {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.networkEnabled
                && ZeroLagCommonConfig.Cache.networkOptimizePacketSerialization) {
            cir.setReturnValue(VarIntOptimizer.write(buf, value));
        }
    }
}
