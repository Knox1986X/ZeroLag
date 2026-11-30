package com.zerolag.mixin.hoppers;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.hopper.HopperLevelAccess;
import com.zerolag.module.hopper.HopperLifecycleHook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Implements idle sleep mode and block-entity container caching for hoppers while preserving
 * exact cooldown timing, rail minecart responsiveness, {@code entityInside} pickup,
 * double chests, and NeoForge {@code IItemHandler} hooks.
 */
@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin extends RandomizableContainerBlockEntity implements HopperLifecycleHook {
    @Shadow
    private Direction facing;

    @Shadow
    private static boolean tryMoveItems(
            Level level,
            BlockPos pos,
            BlockState state,
            HopperBlockEntity blockEntity,
            BooleanSupplier validator
    ) {
        throw new AssertionError();
    }

    @Shadow
    @Nullable
    private static Container getAttachedContainer(Level level, BlockPos pos, HopperBlockEntity blockEntity) {
        throw new AssertionError();
    }

    @Shadow
    @Nullable
    private static Container getSourceContainer(Level level, Hopper hopper, BlockPos pos, BlockState state) {
        throw new AssertionError();
    }

    @Unique
    private boolean zerolag$sleeping = false;

    @Unique
    private long zerolag$sleepStartTick = 0L;

    @Unique
    private long zerolag$nextFallbackPollTick = 0L;

    @Unique
    private boolean zerolag$watchingRegistered = false;

    @Unique
    private long zerolag$watchPos1 = Long.MIN_VALUE;

    @Unique
    private long zerolag$watchPos2 = Long.MIN_VALUE;

    @Unique
    private long zerolag$watchPos3 = Long.MIN_VALUE;

    @Unique
    private long zerolag$watchPos4 = Long.MIN_VALUE;

    @Unique
    private long zerolag$watchSelf = Long.MIN_VALUE;

    // Container lookup cache (eject & suck block containers)
    @Unique
    @Nullable
    private BlockState zerolag$cachedPushState;

    @Unique
    @Nullable
    private Container zerolag$cachedPushContainer;

    @Unique
    @Nullable
    private BlockEntity zerolag$cachedPushBe;

    @Unique
    @Nullable
    private BlockEntity zerolag$cachedPushSiblingBe;

    @Unique
    private long zerolag$cachedPushTick = Long.MIN_VALUE;

    @Unique
    @Nullable
    private BlockState zerolag$cachedPullState;

    @Unique
    @Nullable
    private Container zerolag$cachedPullContainer;

    @Unique
    @Nullable
    private BlockEntity zerolag$cachedPullBe;

    @Unique
    @Nullable
    private BlockEntity zerolag$cachedPullSiblingBe;

    @Unique
    private long zerolag$cachedPullTick = Long.MIN_VALUE;

    protected HopperBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Inject(method = "setBlockState", at = @At("TAIL"))
    private void zerolag$onSetBlockState(BlockState state, CallbackInfo ci) {
        this.zerolag$wakeAndInvalidateCaches();
    }

    @Override
    public void zerolag$onHopperRemovedOrChanged() {
        this.zerolag$wakeAndInvalidateCaches();
        if (this.isRemoved()) {
            this.zerolag$unregisterWatches();
        }
    }

    @Redirect(
            method = "pushItemsTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;tryMoveItems(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/HopperBlockEntity;Ljava/util/function/BooleanSupplier;)Z"
            )
    )
    private static boolean zerolag$smartTickHopper(
            Level level,
            BlockPos pos,
            BlockState state,
            HopperBlockEntity hopper,
            BooleanSupplier suckSupplier
    ) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.hoppersEnabled
                || !ZeroLagCommonConfig.Cache.hoppersSleepMode
                || !(level instanceof ServerLevel serverLevel)
                || !(serverLevel instanceof HopperLevelAccess access)) {
            return tryMoveItems(level, pos, state, hopper, suckSupplier);
        }

        HopperBlockEntityMixin self = (HopperBlockEntityMixin) (Object) hopper;
        long gameTime = serverLevel.getGameTime();

        if (self.zerolag$sleeping) {
            boolean dirty = access.zerolag$isAnyDirtySince(
                    self.zerolag$sleepStartTick,
                    self.zerolag$watchPos1,
                    self.zerolag$watchPos2,
                    self.zerolag$watchPos3,
                    self.zerolag$watchPos4,
                    self.zerolag$watchSelf
            );
            if (!dirty && gameTime < self.zerolag$nextFallbackPollTick && state.getValue(HopperBlock.ENABLED)) {
                ZeroLagMetrics.recordHopperSleepTickSkipped();
                return false;
            }
            self.zerolag$sleeping = false;
        }

        boolean moved = tryMoveItems(level, pos, state, hopper, suckSupplier);
        if (moved) {
            self.zerolag$sleeping = false;
            return true;
        }

        if (self.zerolag$canSleep(serverLevel, pos, state, self.facing)) {
            self.zerolag$enterSleep(serverLevel, access, pos, self.facing, gameTime);
        }
        return false;
    }

    @Redirect(
            method = "ejectItems",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;getAttachedContainer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Lnet/minecraft/world/Container;"
            )
    )
    @Nullable
    private static Container zerolag$cachedAttachedContainer(Level level, BlockPos pos, HopperBlockEntity hopper) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.hoppersEnabled
                || !ZeroLagCommonConfig.Cache.hoppersCacheAdjacentInventories
                || !(level instanceof ServerLevel serverLevel)) {
            return getAttachedContainer(level, pos, hopper);
        }

        HopperBlockEntityMixin self = (HopperBlockEntityMixin) (Object) hopper;
        BlockPos targetPos = pos.relative(self.facing);
        BlockState currentState = serverLevel.getBlockState(targetPos);
        if (currentState == self.zerolag$cachedPushState
                && self.zerolag$cachedPushContainer != null
                && self.zerolag$cachedPushBe != null
                && !self.zerolag$cachedPushBe.isRemoved()
                && (self.zerolag$cachedPushSiblingBe == null || !self.zerolag$cachedPushSiblingBe.isRemoved())) {
            ZeroLagMetrics.recordHopperCacheHit();
            return self.zerolag$cachedPushContainer;
        }

        Container resolved = getAttachedContainer(level, pos, hopper);
        if (resolved != null && !(currentState.getBlock() instanceof WorldlyContainerHolder) && currentState.hasBlockEntity()) {
            BlockEntity be = serverLevel.getBlockEntity(targetPos);
            if (be != null && !be.isRemoved()) {
                BlockEntity siblingBe = null;
                if (currentState.getBlock() instanceof ChestBlock
                        && currentState.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                    siblingBe = serverLevel.getBlockEntity(
                            targetPos.relative(ChestBlock.getConnectedDirection(currentState))
                    );
                    if (siblingBe == null || siblingBe.isRemoved()) {
                        self.zerolag$cachedPushState = null;
                        self.zerolag$cachedPushContainer = null;
                        self.zerolag$cachedPushBe = null;
                        self.zerolag$cachedPushSiblingBe = null;
                        return resolved;
                    }
                }
                self.zerolag$cachedPushState = currentState;
                self.zerolag$cachedPushContainer = resolved;
                self.zerolag$cachedPushBe = be;
                self.zerolag$cachedPushSiblingBe = siblingBe;
                self.zerolag$cachedPushTick = serverLevel.getGameTime();
                return resolved;
            }
        }
        self.zerolag$cachedPushState = null;
        self.zerolag$cachedPushContainer = null;
        self.zerolag$cachedPushBe = null;
        self.zerolag$cachedPushSiblingBe = null;
        return resolved;
    }

    @Redirect(
            method = "suckInItems",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;getSourceContainer(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/Container;"
            )
    )
    @Nullable
    private static Container zerolag$cachedSourceContainer(Level level, Hopper hopper, BlockPos pos, BlockState state) {
        if (!(hopper instanceof HopperBlockEntity hbe)
                || !ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.hoppersEnabled
                || !ZeroLagCommonConfig.Cache.hoppersCacheAdjacentInventories
                || !(level instanceof ServerLevel serverLevel)) {
            return getSourceContainer(level, hopper, pos, state);
        }

        HopperBlockEntityMixin self = (HopperBlockEntityMixin) (Object) hbe;
        if (state == self.zerolag$cachedPullState
                && self.zerolag$cachedPullContainer != null
                && self.zerolag$cachedPullBe != null
                && !self.zerolag$cachedPullBe.isRemoved()
                && (self.zerolag$cachedPullSiblingBe == null || !self.zerolag$cachedPullSiblingBe.isRemoved())) {
            ZeroLagMetrics.recordHopperCacheHit();
            return self.zerolag$cachedPullContainer;
        }

        Container resolved = getSourceContainer(level, hopper, pos, state);
        if (resolved != null && !(state.getBlock() instanceof WorldlyContainerHolder) && state.hasBlockEntity()) {
            BlockEntity be = serverLevel.getBlockEntity(pos);
            if (be != null && !be.isRemoved()) {
                BlockEntity siblingBe = null;
                if (state.getBlock() instanceof ChestBlock
                        && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                    siblingBe = serverLevel.getBlockEntity(
                            pos.relative(ChestBlock.getConnectedDirection(state))
                    );
                    if (siblingBe == null || siblingBe.isRemoved()) {
                        self.zerolag$cachedPullState = null;
                        self.zerolag$cachedPullContainer = null;
                        self.zerolag$cachedPullBe = null;
                        self.zerolag$cachedPullSiblingBe = null;
                        return resolved;
                    }
                }
                self.zerolag$cachedPullState = state;
                self.zerolag$cachedPullContainer = resolved;
                self.zerolag$cachedPullBe = be;
                self.zerolag$cachedPullSiblingBe = siblingBe;
                self.zerolag$cachedPullTick = serverLevel.getGameTime();
                return resolved;
            }
        }
        self.zerolag$cachedPullState = null;
        self.zerolag$cachedPullContainer = null;
        self.zerolag$cachedPullBe = null;
        self.zerolag$cachedPullSiblingBe = null;
        return resolved;
    }

    @Unique
    private boolean zerolag$canSleep(ServerLevel level, BlockPos pos, BlockState state, Direction outDir) {
        if (!state.getValue(HopperBlock.ENABLED)) {
            return true;
        }
        BlockPos abovePos = pos.above();
        BlockState aboveState = level.getBlockState(abovePos);
        if (aboveState.getBlock() instanceof BaseRailBlock) {
            return false; // Never delay passing hopper/chest minecart unloading
        }
        BlockPos targetPos = pos.relative(outDir);
        BlockState targetState = level.getBlockState(targetPos);
        return !(targetState.getBlock() instanceof BaseRailBlock);
    }

    @Unique
    private void zerolag$enterSleep(
            ServerLevel level,
            HopperLevelAccess access,
            BlockPos pos,
            Direction outDir,
            long gameTime
    ) {
        long p1 = pos.relative(outDir).asLong();
        long p2 = pos.above().asLong();
        long p3 = zerolag$findDoubleChestSibling(level, pos.above());
        long p4 = zerolag$findDoubleChestSibling(level, pos.relative(outDir));
        long pSelf = pos.asLong();

        if (!this.zerolag$watchingRegistered
                || this.zerolag$watchPos1 != p1
                || this.zerolag$watchPos2 != p2
                || this.zerolag$watchPos3 != p3
                || this.zerolag$watchPos4 != p4
                || this.zerolag$watchSelf != pSelf) {
            this.zerolag$unregisterWatches();
            this.zerolag$watchPos1 = p1;
            this.zerolag$watchPos2 = p2;
            this.zerolag$watchPos3 = p3;
            this.zerolag$watchPos4 = p4;
            this.zerolag$watchSelf = pSelf;
            access.zerolag$watchPosition(p1);
            access.zerolag$watchPosition(p2);
            access.zerolag$watchPosition(p3);
            access.zerolag$watchPosition(p4);
            access.zerolag$watchPosition(pSelf);
            this.zerolag$watchingRegistered = true;
        }

        int fallbackInterval = Math.max(1, ZeroLagCommonConfig.Cache.hoppersSleepCheckInterval);
        this.zerolag$sleepStartTick = gameTime;
        this.zerolag$nextFallbackPollTick = gameTime + fallbackInterval;
        this.zerolag$sleeping = true;
    }

    @Unique
    private long zerolag$findDoubleChestSibling(ServerLevel level, BlockPos containerPos) {
        BlockState state = level.getBlockState(containerPos);
        if (state.getBlock() instanceof ChestBlock
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            return containerPos.relative(ChestBlock.getConnectedDirection(state)).asLong();
        }
        return Long.MIN_VALUE;
    }

    @Unique
    private void zerolag$wakeAndInvalidateCaches() {
        this.zerolag$sleeping = false;
        this.zerolag$cachedPushState = null;
        this.zerolag$cachedPushContainer = null;
        this.zerolag$cachedPushBe = null;
        this.zerolag$cachedPushSiblingBe = null;
        this.zerolag$cachedPullState = null;
        this.zerolag$cachedPullContainer = null;
        this.zerolag$cachedPullBe = null;
        this.zerolag$cachedPullSiblingBe = null;
    }

    @Unique
    private void zerolag$unregisterWatches() {
        if (this.zerolag$watchingRegistered && this.level instanceof ServerLevel serverLevel
                && serverLevel instanceof HopperLevelAccess access) {
            access.zerolag$unwatchPosition(this.zerolag$watchPos1);
            access.zerolag$unwatchPosition(this.zerolag$watchPos2);
            access.zerolag$unwatchPosition(this.zerolag$watchPos3);
            access.zerolag$unwatchPosition(this.zerolag$watchPos4);
            access.zerolag$unwatchPosition(this.zerolag$watchSelf);
        }
        this.zerolag$watchingRegistered = false;
        this.zerolag$watchPos1 = Long.MIN_VALUE;
        this.zerolag$watchPos2 = Long.MIN_VALUE;
        this.zerolag$watchPos3 = Long.MIN_VALUE;
        this.zerolag$watchPos4 = Long.MIN_VALUE;
        this.zerolag$watchSelf = Long.MIN_VALUE;
    }
}
