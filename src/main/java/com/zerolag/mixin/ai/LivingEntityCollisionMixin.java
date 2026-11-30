package com.zerolag.mixin.ai;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Optimizes {@code O(N^2)} entity pushing in dense mob clusters while preserving exact
 * {@code maxEntityCramming} damage and full player pushing responsiveness.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityCollisionMixin extends Entity {
    @Unique
    private static final int DENSE_CLUSTER_PUSH_BUDGET = 8;

    protected LivingEntityCollisionMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Shadow
    protected abstract void doPush(Entity entity);

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void zerolag$optimizeDenseEntityPush(CallbackInfo ci) {
        if (this.level().isClientSide()
                || !ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.aiEnabled
                || !ZeroLagCommonConfig.Cache.aiOptimizeEntityCollisions
                || ((Object) this instanceof Player)) {
            return;
        }

        List<Entity> list = this.level().getEntities(this, this.getBoundingBox(), EntitySelector.pushableBy(this));
        if (list.isEmpty()) {
            ci.cancel();
            return;
        }

        int maxCramming = this.level().getGameRules().getInt(GameRules.RULE_MAX_ENTITY_CRAMMING);
        if (maxCramming > 0 && list.size() > maxCramming - 1 && this.random.nextInt(4) == 0) {
            int nonPassengers = 0;
            for (int i = 0, len = list.size(); i < len; i++) {
                if (!list.get(i).isPassenger()) {
                    nonPassengers++;
                }
            }
            if (nonPassengers > maxCramming - 1) {
                this.hurt(this.damageSources().cramming(), 6.0F);
            }
        }

        int size = list.size();
        if (size <= DENSE_CLUSTER_PUSH_BUDGET) {
            for (int i = 0; i < size; i++) {
                this.doPush(list.get(i));
            }
        } else {
            int pushed = 0;
            // Always push players immediately
            for (int i = 0; i < size; i++) {
                Entity candidate = list.get(i);
                if (candidate instanceof Player) {
                    this.doPush(candidate);
                    pushed++;
                }
            }

            // Rotating stride window across dense non-player cluster
            int offset = Math.floorMod(this.tickCount + this.getId(), size);
            int budget = DENSE_CLUSTER_PUSH_BUDGET;
            for (int k = 0; k < size && budget > 0; k++) {
                Entity candidate = list.get((offset + k) % size);
                if (!(candidate instanceof Player)) {
                    this.doPush(candidate);
                    pushed++;
                    budget--;
                }
            }

            int skipped = size - pushed;
            if (skipped > 0) {
                ZeroLagMetrics.recordCollisionsSkipped(skipped);
            }
        }

        ci.cancel();
    }
}
