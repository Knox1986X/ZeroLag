package com.zerolag.mixin.culling;

import com.zerolag.module.culling.ZeroLagOcclusionCuller;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Publishes per-frame camera and frustum state to {@link ZeroLagOcclusionCuller}.
 *
 * <p>Kept in the {@code culling} mixin package so occlusion culling remains operational even when
 * {@code render} yields to Sodium or Embeddium.</p>
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererCullingMixin {
    @Shadow
    private Frustum cullingFrustum;

    @Shadow
    @Nullable
    private Frustum capturedFrustum;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void zerolag$beginFrameCulling(
            DeltaTracker deltaTracker,
            boolean renderBlockOutline,
            Camera camera,
            GameRenderer gameRenderer,
            LightTexture lightTexture,
            Matrix4f frustumMatrix,
            Matrix4f projectionMatrix,
            CallbackInfo ci
    ) {
        ZeroLagOcclusionCuller.beginFrame(camera, this.cullingFrustum, this.capturedFrustum);
    }

    @Inject(method = "setupRender", at = @At("HEAD"), require = 0)
    private void zerolag$syncFrameFrustum(
            Camera camera,
            Frustum frustum,
            boolean hasCapturedFrustum,
            boolean isSpectator,
            CallbackInfo ci
    ) {
        ZeroLagOcclusionCuller.updateFrustum(frustum);
    }
}
