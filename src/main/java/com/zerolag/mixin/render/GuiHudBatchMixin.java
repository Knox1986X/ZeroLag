package com.zerolag.mixin.render;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.render.GuiGraphicsAccess;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Batches the 5 outline/fill text draws of {@link Gui#renderExperienceLevel} into a single GPU flush.
 */
@Mixin(Gui.class)
public abstract class GuiHudBatchMixin {
    @Unique
    private boolean zerolag$expBatchOwned;

    @Inject(method = "renderExperienceLevel", at = @At("HEAD"))
    private void zerolag$beginExpBatch(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        this.zerolag$expBatchOwned = false;
        if (ZeroLagClientConfig.Cache.enabled
                && ZeroLagClientConfig.Cache.renderEnabled
                && ZeroLagClientConfig.Cache.batchDrawCalls
                && (Object) guiGraphics instanceof GuiGraphicsAccess access) {
            this.zerolag$expBatchOwned = access.zerolag$beginBatch();
        }
    }

    @Inject(method = "renderExperienceLevel", at = @At("RETURN"))
    private void zerolag$endExpBatch(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (this.zerolag$expBatchOwned && (Object) guiGraphics instanceof GuiGraphicsAccess access) {
            this.zerolag$expBatchOwned = false;
            access.zerolag$endBatch(true);
            ZeroLagMetrics.recordRenderCallSaved();
        }
    }
}
