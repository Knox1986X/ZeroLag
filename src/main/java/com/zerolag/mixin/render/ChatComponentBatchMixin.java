package com.zerolag.mixin.render;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.render.GuiGraphicsAccess;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Batches multi-line chat background fills and glyph draws into a single managed flush.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentBatchMixin {
    @Unique
    private boolean zerolag$batchOwned;

    @Inject(method = "render", at = @At("HEAD"))
    private void zerolag$beginChatBatch(
            GuiGraphics guiGraphics, int tickCount, int mouseX, int mouseY, boolean focused, CallbackInfo ci
    ) {
        this.zerolag$batchOwned = false;
        if (ZeroLagClientConfig.Cache.enabled
                && ZeroLagClientConfig.Cache.renderEnabled
                && ZeroLagClientConfig.Cache.batchDrawCalls
                && (Object) guiGraphics instanceof GuiGraphicsAccess access) {
            this.zerolag$batchOwned = access.zerolag$beginBatch();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void zerolag$endChatBatch(
            GuiGraphics guiGraphics, int tickCount, int mouseX, int mouseY, boolean focused, CallbackInfo ci
    ) {
        if (this.zerolag$batchOwned && (Object) guiGraphics instanceof GuiGraphicsAccess access) {
            this.zerolag$batchOwned = false;
            access.zerolag$endBatch(true);
            ZeroLagMetrics.recordRenderCallSaved();
        }
    }
}
