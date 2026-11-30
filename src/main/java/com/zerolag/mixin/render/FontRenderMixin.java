package com.zerolag.mixin.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eliminates unnecessary {@link Matrix4f} defensive copies in {@link Font#drawInternal} when
 * {@code dropShadow == false}, since {@code StringRenderOutput} never mutates the passed pose matrix.
 */
@Mixin(Font.class)
public abstract class FontRenderMixin {
    @Shadow
    public abstract String bidirectionalShaping(String text);

    @Shadow
    private float renderText(
            String text,
            float x,
            float y,
            int color,
            boolean dropShadow,
            Matrix4f pose,
            MultiBufferSource bufferSource,
            Font.DisplayMode displayMode,
            int backgroundColor,
            int packedLightCoords
    ) {
        throw new AssertionError();
    }

    @Shadow
    private float renderText(
            FormattedCharSequence text,
            float x,
            float y,
            int color,
            boolean dropShadow,
            Matrix4f pose,
            MultiBufferSource bufferSource,
            Font.DisplayMode displayMode,
            int backgroundColor,
            int packedLightCoords
    ) {
        throw new AssertionError();
    }

    @Inject(
            method = "drawInternal(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private void zerolag$fastDrawStringNoShadow(
            String text,
            float x,
            float y,
            int color,
            boolean dropShadow,
            Matrix4f pose,
            MultiBufferSource bufferSource,
            Font.DisplayMode displayMode,
            int backgroundColor,
            int packedLightCoords,
            boolean bidirectional,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (dropShadow
                || !ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.renderEnabled
                || !ZeroLagClientConfig.Cache.optimizeFontAndHudRendering
                || !RenderSystem.isOnRenderThread()) {
            return;
        }
        if (bidirectional) {
            text = this.bidirectionalShaping(text);
        }
        int adjusted = (color & -67108864) == 0 ? color | 0xFF000000 : color;
        float nextX = this.renderText(text, x, y, adjusted, false, pose, bufferSource, displayMode, backgroundColor, packedLightCoords);
        ZeroLagMetrics.recordRenderCallSaved();
        cir.setReturnValue((int) nextX);
    }

    @Inject(
            method = "drawInternal(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private void zerolag$fastDrawFormattedNoShadow(
            FormattedCharSequence text,
            float x,
            float y,
            int color,
            boolean dropShadow,
            Matrix4f pose,
            MultiBufferSource bufferSource,
            Font.DisplayMode displayMode,
            int backgroundColor,
            int packedLightCoords,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (dropShadow
                || !ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.renderEnabled
                || !ZeroLagClientConfig.Cache.optimizeFontAndHudRendering
                || !RenderSystem.isOnRenderThread()) {
            return;
        }
        int adjusted = (color & -67108864) == 0 ? color | 0xFF000000 : color;
        float nextX = this.renderText(text, x, y, adjusted, false, pose, bufferSource, displayMode, backgroundColor, packedLightCoords);
        ZeroLagMetrics.recordRenderCallSaved();
        cir.setReturnValue((int) nextX);
    }
}
