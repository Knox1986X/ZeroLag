package com.zerolag.mixin.redstone;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.module.redstone.RedstoneWireAccess;
import com.zerolag.module.redstone.RedstoneWireOptimizer;
import com.zerolag.util.ZeroLagConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Redstone dust traversal optimization and {@code Direction.values()} allocation elimination.
 */
@Mixin(RedStoneWireBlock.class)
public abstract class RedStoneWireBlockMixin implements RedstoneWireAccess {
    @Shadow
    private boolean shouldSignal;

    @Override
    public int zerolag$sampleExternalSignal(Level level, BlockPos pos) {
        this.shouldSignal = false;
        try {
            return level.getBestNeighborSignal(pos);
        } finally {
            this.shouldSignal = true;
        }
    }

    @Inject(method = "updatePowerStrength", at = @At("HEAD"), cancellable = true)
    private void zerolag$optimizeWireUpdate(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.redstoneEnabled
                || !ZeroLagCommonConfig.Cache.redstoneOptimizeWireOrder) {
            return;
        }
        if (level instanceof ServerLevel serverLevel
                && RedstoneWireOptimizer.updatePowerStrength(
                        (RedStoneWireBlock) (Object) this, this, serverLevel, pos, state)) {
            ci.cancel();
        }
    }

    @Redirect(
            method = {
                    "updatePowerStrength(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
                    "checkCornerChangeAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V",
                    "onRemove(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"
            },
            require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Direction;values()[Lnet/minecraft/core/Direction;")
    )
    private Direction[] zerolag$cachedDirections() {
        return ZeroLagConstants.DIRECTIONS;
    }
}
