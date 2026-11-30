package com.zerolag.module.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Mixin-implemented bridge on {@link net.minecraft.world.level.block.RedStoneWireBlock}
 * for safely sampling external redstone power with {@code shouldSignal = false}.
 */
public interface RedstoneWireAccess {
    int zerolag$sampleExternalSignal(Level level, BlockPos pos);
}
