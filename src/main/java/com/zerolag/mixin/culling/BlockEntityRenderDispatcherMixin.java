package com.zerolag.mixin.culling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.culling.ZeroLagOcclusionCuller;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Culls hidden BlockEntities (chests, signs, banners, skulls, spawners) occluded behind opaque geometry.
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Shadow
    @Nullable
    public abstract <E extends BlockEntity> BlockEntityRenderer<E> getRenderer(E blockEntity);

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private <E extends BlockEntity> void zerolag$cullOccludedBlockEntity(
            E blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            CallbackInfo ci
    ) {
        BlockEntityRenderer<E> renderer = this.getRenderer(blockEntity);
        if (renderer == null) {
            return;
        }
        if (!ZeroLagOcclusionCuller.isBlockEntityVisible(blockEntity, renderer)) {
            ZeroLagMetrics.recordBlockEntityCulled();
            ci.cancel();
        }
    }
}
