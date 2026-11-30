package com.zerolag.module.render;

/**
 * Duck interface implemented on {@code net.minecraft.client.gui.GuiGraphics} to safely scope
 * managed HUD draw-call batching around unmanaged overlays.
 */
public interface GuiGraphicsAccess {
    boolean zerolag$beginBatch();

    void zerolag$endBatch(boolean owned);
}
