package com.zerolag.mixin.hoppers;

import com.zerolag.module.hopper.HopperLevelAccess;
import com.zerolag.module.hopper.HopperLifecycleHook;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notifies watched sleeping hoppers immediately whenever a watched {@link BlockEntity}
 * (including both halves of a {@code CompoundContainer} double chest) changes or is removed.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityHopperMixin {
    @Shadow
    @Nullable
    protected Level level;

    @Shadow
    protected BlockPos worldPosition;

    @Inject(method = "setChanged()V", at = @At("HEAD"))
    private void zerolag$notifyContainerDirty(CallbackInfo ci) {
        if (this.level instanceof ServerLevel serverLevel
                && serverLevel instanceof HopperLevelAccess access
                && this.worldPosition != null) {
            access.zerolag$markPositionDirty(this.worldPosition.asLong(), serverLevel.getGameTime());
        }
        if ((Object) this instanceof HopperLifecycleHook hook) {
            hook.zerolag$onHopperRemovedOrChanged();
        }
    }

    @Inject(method = "setRemoved()V", at = @At("HEAD"))
    private void zerolag$notifyContainerRemoved(CallbackInfo ci) {
        if (this.level instanceof ServerLevel serverLevel
                && serverLevel instanceof HopperLevelAccess access
                && this.worldPosition != null) {
            access.zerolag$markPositionDirty(this.worldPosition.asLong(), serverLevel.getGameTime());
        }
        if ((Object) this instanceof HopperLifecycleHook hook) {
            hook.zerolag$onHopperRemovedOrChanged();
        }
    }
}
