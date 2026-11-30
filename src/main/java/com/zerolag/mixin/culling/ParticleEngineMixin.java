package com.zerolag.mixin.culling;

import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.culling.ZeroLagOcclusionCuller;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Extends NeoForge's per-particle frustum test with distance and solid-block occlusion checks.
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    @Redirect(
            method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z"
            )
    )
    private boolean zerolag$cullOccludedParticle(Frustum frustum, AABB renderBox) {
        if (!frustum.isVisible(renderBox)) {
            ZeroLagMetrics.recordParticleCulled();
            return false;
        }
        if (!ZeroLagOcclusionCuller.isParticleBoxVisible(renderBox)) {
            ZeroLagMetrics.recordParticleCulled();
            return false;
        }
        return true;
    }
}
