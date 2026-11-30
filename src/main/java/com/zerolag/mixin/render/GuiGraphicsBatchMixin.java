package com.zerolag.mixin.render;

import com.zerolag.module.render.GuiGraphicsAccess;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Exposes managed batching scope control on {@link GuiGraphics}.
 */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsBatchMixin implements GuiGraphicsAccess {
    @Shadow
    private boolean managed;

    @Shadow
    public abstract void flush();

    @Override
    public boolean zerolag$beginBatch() {
        if (!this.managed) {
            this.managed = true;
            return true;
        }
        return false;
    }

    @Override
    public void zerolag$endBatch(boolean owned) {
        if (owned) {
            this.managed = false;
            this.flush();
        }
    }
}
