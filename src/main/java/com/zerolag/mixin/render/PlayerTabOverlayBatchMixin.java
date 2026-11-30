package com.zerolag.mixin.render;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.render.GuiGraphicsAccess;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Batches player tab-list fills, faces, ping icons, and player-name draws cleanly.
 */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayBatchMixin {
    @Unique
    private boolean zerolag$batchOwned;

    @Inject(method = "render", at = @At("HEAD"))
    private void zerolag$beginTabBatch(
            GuiGraphics guiGraphics, int width, Scoreboard scoreboard, @Nullable Objective objective, CallbackInfo ci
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
    private void zerolag$endTabBatch(
            GuiGraphics guiGraphics, int width, Scoreboard scoreboard, @Nullable Objective objective, CallbackInfo ci
    ) {
        if (this.zerolag$batchOwned && (Object) guiGraphics instanceof GuiGraphicsAccess access) {
            this.zerolag$batchOwned = false;
            access.zerolag$endBatch(true);
            ZeroLagMetrics.recordRenderCallSaved();
        }
    }
}
