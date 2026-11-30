package com.zerolag.mixin.culling;

import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.culling.ZeroLagOcclusionCuller;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Culls entities occluded behind solid opaque blocks or outside tightened frustum bounds.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private <E extends Entity> void zerolag$cullOccludedEntity(
            E entity,
            Frustum frustum,
            double camX,
            double camY,
            double camZ,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!cir.getReturnValueZ()) {
            return;
        }
        if (!ZeroLagOcclusionCuller.isEntityVisible(entity, frustum)) {
            ZeroLagMetrics.recordEntityCulled();
            cir.setReturnValue(false);
        }
    }
}
