package com.zerolag.mixin.render;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Tightens chunk section-layer frustum filtering beyond the immediate camera cube.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererRenderMixin {
    private static final double NEAR_SECTION_BYPASS_DIST_SQ = 1024.0; // 32 blocks

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private Frustum cullingFrustum;

    @Shadow
    @Nullable
    private Frustum capturedFrustum;

    @Redirect(
            method = "renderSectionLayer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;getCompiled()Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$CompiledSection;"
            )
    )
    private SectionRenderDispatcher.CompiledSection zerolag$tightenSectionFrustum(
            SectionRenderDispatcher.RenderSection section
    ) {
        SectionRenderDispatcher.CompiledSection compiled = section.getCompiled();
        if (compiled == SectionRenderDispatcher.CompiledSection.EMPTY
                || compiled == SectionRenderDispatcher.CompiledSection.UNCOMPILED) {
            return compiled;
        }
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.renderEnabled
                || !ZeroLagClientConfig.Cache.aggressiveFrustumCulling) {
            return compiled;
        }

        Frustum frustum = this.capturedFrustum != null ? this.capturedFrustum : this.cullingFrustum;
        if (frustum == null) {
            return compiled;
        }

        // Only apply exact un-expanded frustum culling beyond 32 blocks so camera-cube edges never clip
        Vec3 camPos = this.minecraft.gameRenderer.getMainCamera().getPosition();
        BlockPos origin = section.getOrigin();
        double dx = (origin.getX() + 8.0) - camPos.x;
        double dy = (origin.getY() + 8.0) - camPos.y;
        double dz = (origin.getZ() + 8.0) - camPos.z;
        if ((dx * dx + dy * dy + dz * dz) > NEAR_SECTION_BYPASS_DIST_SQ
                && !frustum.isVisible(section.getBoundingBox())) {
            ZeroLagMetrics.recordRenderCallSaved();
            return SectionRenderDispatcher.CompiledSection.EMPTY;
        }
        return compiled;
    }
}
