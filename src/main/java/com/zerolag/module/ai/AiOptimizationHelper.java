package com.zerolag.module.ai;

import com.zerolag.config.ZeroLagCommonConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.common.Tags;

import java.util.List;

/**
 * Safe distance/activity heuristics for throttling distant idle mob AI without breaking
 * bosses, named mobs, combat, falling/swimming physics, or player interactions.
 */
public final class AiOptimizationHelper {
    private AiOptimizationHelper() {}

    /**
     * Determines whether {@code mob} should skip its heavy {@code serverAiStep} logic on this tick.
     * Caller must still increment {@code mob.noActionTime++} when returning {@code true}.
     */
    public static boolean shouldThrottleMobAi(Mob mob) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.aiEnabled
                || !ZeroLagCommonConfig.Cache.aiThrottlingEnabled) {
            return false;
        }
        if (!(mob.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (mob.tickCount < 20) {
            return false; // Allow full initialization/spawning goals during first second
        }
        if (ZeroLagCommonConfig.Cache.aiSkipBossesAndNamed
                && (mob.hasCustomName()
                        || mob.getTarget() != null
                        || mob.getLastHurtByMob() != null
                        || mob.getType().is(Tags.EntityTypes.BOSSES))) {
            return false;
        }
        if (mob.isLeashed()
                || mob.isPassenger()
                || mob.isVehicle()
                || mob.isInWaterOrBubble()
                || mob.isInLava()
                || mob.hurtTime > 0) {
            return false;
        }
        if (!mob.onGround() && mob.getDeltaMovement().y < -0.05) {
            return false;
        }
        if (mob.getNavigation().isInProgress()) {
            return false; // Keep active path followers responsive
        }

        double nearestDistSqr = findNearestPlayerDistanceSqr(serverLevel, mob);
        double threshold = Math.max(8, ZeroLagCommonConfig.Cache.aiThrottleDistance);
        double thresholdSqr = threshold * threshold;
        if (nearestDistSqr <= thresholdSqr) {
            return false;
        }

        int baseInterval = Math.max(1, ZeroLagCommonConfig.Cache.aiThrottleInterval);
        if (baseInterval <= 1) {
            return false;
        }
        // Double the throttle interval beyond 2x threshold distance (capped at 8 ticks)
        int interval = nearestDistSqr > (thresholdSqr * 4.0)
                ? Math.min(8, baseInterval * 2)
                : baseInterval;

        return ((mob.tickCount + mob.getId()) % interval) != 0;
    }

    private static double findNearestPlayerDistanceSqr(ServerLevel level, Mob mob) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return Double.MAX_VALUE;
        }
        double mx = mob.getX();
        double my = mob.getY();
        double mz = mob.getZ();
        double minDistSqr = Double.MAX_VALUE;
        for (int i = 0, len = players.size(); i < len; i++) {
            ServerPlayer player = players.get(i);
            double dx = player.getX() - mx;
            double dy = player.getY() - my;
            double dz = player.getZ() - mz;
            double d2 = (dx * dx) + (dy * dy) + (dz * dz);
            if (d2 < minDistSqr) {
                minDistSqr = d2;
            }
        }
        return minDistSqr;
    }
}
