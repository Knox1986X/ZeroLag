package com.zerolag.mixin.ai;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.ai.PathNavigationRegionAccess;
import com.zerolag.util.ZeroLagExecutors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Adds short-cooldown unreachable-target caching and safe background path recomputation for idle mobs.
 */
@Mixin(PathNavigation.class)
public abstract class PathNavigationMixin {
    @Shadow
    @Final
    protected Mob mob;

    @Shadow
    @Final
    protected Level level;

    @Shadow
    @Nullable
    protected Path path;

    @Shadow
    protected double speedModifier;

    @Shadow
    protected boolean hasDelayedRecomputation;

    @Shadow
    protected long timeLastRecompute;

    @Shadow
    @Nullable
    private BlockPos targetPos;

    @Shadow
    private int reachRange;

    @Shadow
    private float maxVisitedNodesMultiplier;

    @Shadow
    @Final
    private PathFinder pathFinder;

    @Shadow
    public abstract boolean moveTo(@Nullable Path path, double speed);

    @Shadow
    protected abstract boolean canUpdatePath();

    @Shadow
    private void resetStuckTimeout() {
        throw new AssertionError();
    }

    // Unreachable target short-cooldown cache
    @Unique
    private long zerolag$failedTargetLong = Long.MIN_VALUE;

    @Unique
    private long zerolag$failedMobPosLong = Long.MIN_VALUE;

    @Unique
    private long zerolag$failedAtTick = Long.MIN_VALUE;

    @Unique
    private int zerolag$consecutiveFails = 0;

    @Unique
    private long zerolag$activeSingleTarget = Long.MIN_VALUE;

    // Async recomputation state
    @Unique
    private final AtomicBoolean zerolag$asyncInFlight = new AtomicBoolean(false);

    @Unique
    @Nullable
    private CompletableFuture<@Nullable Path> zerolag$pendingAsyncPath;

    @Unique
    @Nullable
    private BlockPos zerolag$pendingTargetPos;

    @Unique
    private int zerolag$pendingReachRange;

    @Unique
    private volatile boolean zerolag$asyncCancelled = false;

    @Inject(method = "stop", at = @At("HEAD"))
    private void zerolag$markAsyncCancelledOnStop(CallbackInfo ci) {
        this.zerolag$asyncCancelled = true;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void zerolag$applyCompletedAsyncPath(CallbackInfo ci) {
        CompletableFuture<@Nullable Path> future = this.zerolag$pendingAsyncPath;
        if (future != null && future.isDone()) {
            this.zerolag$pendingAsyncPath = null;
            this.zerolag$asyncInFlight.set(false);
            BlockPos target = this.zerolag$pendingTargetPos;
            int reach = this.zerolag$pendingReachRange;
            this.zerolag$pendingTargetPos = null;
            boolean cancelled = this.zerolag$asyncCancelled;
            this.zerolag$asyncCancelled = false;

            if (!cancelled && this.mob.isAlive() && !this.mob.isRemoved()) {
                try {
                    Path computed = future.join();
                    if (computed != null && computed.getTarget() != null) {
                        this.targetPos = computed.getTarget();
                        this.reachRange = reach;
                        this.resetStuckTimeout();
                        this.moveTo(computed, this.speedModifier);
                        this.zerolag$consecutiveFails = 0;
                    } else if (target != null) {
                        this.zerolag$recordFailedPath(target.asLong());
                    }
                } catch (Throwable ignored) {
                    // Fallback gracefully; next tick or delayed recompute can retry cleanly
                }
            }
        }
    }

    @Inject(method = "recomputePath", at = @At("HEAD"), cancellable = true)
    private void zerolag$asyncRecomputePath(CallbackInfo ci) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.aiEnabled
                || !ZeroLagCommonConfig.Cache.aiAsyncPathfinding
                || !(this.level instanceof ServerLevel)) {
            return;
        }
        if (this.mob.getTarget() != null || !this.mob.getClass().getPackageName().startsWith("net.minecraft.")) {
            return;
        }

        long gameTime = this.level.getGameTime();
        if (gameTime - this.timeLastRecompute <= 20L || this.targetPos == null || this.path == null) {
            return;
        }
        if (!this.canUpdatePath() || this.mob.getY() < this.level.getMinBuildHeight()) {
            return;
        }
        if (!this.zerolag$asyncInFlight.compareAndSet(false, true)) {
            this.hasDelayedRecomputation = true;
            ci.cancel();
            return;
        }

        BlockPos target = this.targetPos.immutable();
        int reach = this.reachRange;
        float followRange = (float) this.mob.getAttributeValue(Attributes.FOLLOW_RANGE);
        float visitedMult = this.maxVisitedNodesMultiplier;
        int range = (int) (followRange + 8.0F);
        BlockPos origin = this.mob.blockPosition();
        PathNavigationRegion region = new PathNavigationRegion(
                this.level,
                origin.offset(-range, -range, -range),
                origin.offset(range, range, range)
        );
        if ((Object) region instanceof PathNavigationRegionAccess access) {
            access.zerolag$prepareForAsync();
        }

        Set<BlockPos> targetSet = Set.of(target);
        this.timeLastRecompute = gameTime;
        this.hasDelayedRecomputation = false;
        this.zerolag$asyncCancelled = false;
        this.zerolag$pendingTargetPos = target;
        this.zerolag$pendingReachRange = reach;

        this.zerolag$pendingAsyncPath = CompletableFuture.supplyAsync(() -> {
            try {
                return this.pathFinder.findPath(region, this.mob, targetSet, followRange, reach, visitedMult);
            } catch (Throwable ignored) {
                return null;
            }
        }, ZeroLagExecutors.getWorkerPool());

        ZeroLagMetrics.recordPathOptimized();
        ci.cancel();
    }

    @Inject(
            method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void zerolag$checkPathCacheAndSyncBarrier(
            Set<BlockPos> targets,
            int regionOffset,
            boolean offsetUp,
            int accuracy,
            float followRange,
            CallbackInfoReturnable<@Nullable Path> cir
    ) {
        // Ensure no worker thread is still touching this mob's PathFinder before synchronous use
        CompletableFuture<@Nullable Path> pending = this.zerolag$pendingAsyncPath;
        if (pending != null) {
            this.zerolag$pendingAsyncPath = null;
            this.zerolag$pendingTargetPos = null;
            try {
                pending.join();
            } catch (Throwable ignored) {
            } finally {
                this.zerolag$asyncInFlight.set(false);
            }
        }
        this.zerolag$asyncCancelled = false;

        this.zerolag$activeSingleTarget = Long.MIN_VALUE;
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.aiEnabled
                || !ZeroLagCommonConfig.Cache.aiAsyncPathfinding
                || !(this.level instanceof ServerLevel)
                || targets.size() != 1) {
            return;
        }

        BlockPos single = targets.iterator().next();
        long targetLong = single.asLong();
        this.zerolag$activeSingleTarget = targetLong;

        long gameTime = this.level.getGameTime();
        long mobPosLong = this.mob.blockPosition().asLong();
        if (targetLong == this.zerolag$failedTargetLong && mobPosLong == this.zerolag$failedMobPosLong) {
            long cooldown = Math.min(20L, 4L + (this.zerolag$consecutiveFails * 4L));
            if (gameTime - this.zerolag$failedAtTick < cooldown) {
                ZeroLagMetrics.recordPathOptimized();
                cir.setReturnValue(null);
            }
        }
    }

    @Inject(
            method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;",
            at = @At("RETURN")
    )
    private void zerolag$recordPathResult(
            Set<BlockPos> targets,
            int regionOffset,
            boolean offsetUp,
            int accuracy,
            float followRange,
            CallbackInfoReturnable<@Nullable Path> cir
    ) {
        long targetLong = this.zerolag$activeSingleTarget;
        this.zerolag$activeSingleTarget = Long.MIN_VALUE;
        if (targetLong == Long.MIN_VALUE) {
            return;
        }
        if (cir.getReturnValue() == null) {
            this.zerolag$recordFailedPath(targetLong);
        } else {
            this.zerolag$consecutiveFails = 0;
            this.zerolag$failedTargetLong = Long.MIN_VALUE;
        }
    }

    @Unique
    private void zerolag$recordFailedPath(long targetLong) {
        this.zerolag$failedTargetLong = targetLong;
        this.zerolag$failedMobPosLong = this.mob.blockPosition().asLong();
        this.zerolag$failedAtTick = this.level.getGameTime();
        if (this.zerolag$consecutiveFails < 4) {
            this.zerolag$consecutiveFails++;
        }
    }
}
