package com.zerolag.mixin.network;

import com.google.common.collect.Sets;
import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Set;

/**
 * Replaces {@code IdentityHashMap}-backed {@code Sets.newIdentityHashSet()} per tracked entity
 * with FastUtil's compact {@link ReferenceOpenHashSet} to cut tracker memory &amp; iteration overhead.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity", remap = false)
public abstract class ChunkMapTrackedEntityMixin {
    @Redirect(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/google/common/collect/Sets;newIdentityHashSet()Ljava/util/Set;"
            ),
            require = 0
    )
    private <T> Set<T> zerolag$compactTrackedPlayerSet() {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.networkEnabled
                && ZeroLagCommonConfig.Cache.networkOptimizePacketSerialization) {
            ZeroLagMetrics.recordAllocationSaved();
            return new ReferenceOpenHashSet<>();
        }
        return Sets.newIdentityHashSet();
    }
}
