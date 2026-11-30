package com.zerolag.mixin.render;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.render.ZeroLagRenderHelper;
import net.minecraft.client.StringSplitter;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caches repeated {@link StringSplitter#stringWidth(String)} computations on the render thread.
 */
@Mixin(StringSplitter.class)
public abstract class StringSplitterMixin {
    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("HEAD"), cancellable = true)
    private void zerolag$lookupCachedWidth(@Nullable String text, CallbackInfoReturnable<Float> cir) {
        if (text == null
                || !ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.renderEnabled
                || !ZeroLagClientConfig.Cache.optimizeFontAndHudRendering) {
            return;
        }
        float cached = ZeroLagRenderHelper.getCachedStringWidth((StringSplitter) (Object) this, text);
        if (!Float.isNaN(cached)) {
            ZeroLagMetrics.recordRenderCallSaved();
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("RETURN"))
    private void zerolag$storeCachedWidth(@Nullable String text, CallbackInfoReturnable<Float> cir) {
        if (text == null
                || !ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.renderEnabled
                || !ZeroLagClientConfig.Cache.optimizeFontAndHudRendering) {
            return;
        }
        ZeroLagRenderHelper.putCachedStringWidth((StringSplitter) (Object) this, text, cir.getReturnValueF());
    }
}
