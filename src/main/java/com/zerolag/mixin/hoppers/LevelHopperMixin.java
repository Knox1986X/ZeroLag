package com.zerolag.mixin.hoppers;

import com.zerolag.module.hopper.HopperLevelAccess;
import com.zerolag.util.ZeroLagConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notifies watched sleeping hoppers and container caches whenever a watched block changes state.
 */
@Mixin(Level.class)
public abstract class LevelHopperMixin {
    @Inject(method = "markAndNotifyBlock", at = @At("HEAD"))
    private void zerolag$notifyBlockChanged(
            BlockPos pos,
            LevelChunk chunk,
            BlockState oldState,
            BlockState newState,
            int flags,
            int recursionLeft,
            CallbackInfo ci
    ) {
        if (oldState == newState) {
            return;
        }
        if ((Object) this instanceof ServerLevel serverLevel && serverLevel instanceof HopperLevelAccess access) {
            long gameTime = serverLevel.getGameTime();
            access.zerolag$markPositionDirty(pos.asLong(), gameTime);
            if (oldState.getBlock() instanceof ChestBlock || newState.getBlock() instanceof ChestBlock) {
                int x = pos.getX();
                int y = pos.getY();
                int z = pos.getZ();
                for (Direction dir : ZeroLagConstants.HORIZONTAL_DIRECTIONS) {
                    access.zerolag$markPositionDirty(
                            BlockPos.asLong(x + dir.getStepX(), y, z + dir.getStepZ()),
                            gameTime
                    );
                }
            }
        }
    }
}
