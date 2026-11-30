package com.zerolag.mixin.network;

import com.google.common.collect.Lists;
import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;

/**
 * Avoids allocating a 10-element backing array for chunks with zero block entities in
 * {@link ClientboundLevelChunkPacketData}.
 */
@Mixin(ClientboundLevelChunkPacketData.class)
public abstract class ClientboundLevelChunkPacketDataMixin {
    @Redirect(
            method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/google/common/collect/Lists;newArrayList()Ljava/util/ArrayList;",
                    remap = false
            )
    )
    private <E> ArrayList<E> zerolag$compactBlockEntityList() {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.networkEnabled
                && (ZeroLagCommonConfig.Cache.networkOptimizePacketSerialization
                        || ZeroLagCommonConfig.Cache.networkCompressChunkPacketsEfficiently)) {
            ZeroLagMetrics.recordAllocationSaved();
            return new ArrayList<>(0);
        }
        return Lists.newArrayList();
    }
}
