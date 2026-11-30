package com.zerolag.mixin.ai;

import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.ai.AiOptimizationHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Throttles {@code Mob#serverAiStep} for distant idle mobs while keeping {@code noActionTime},
 * physics ({@code LivingEntity#aiStep}), combat, named mobs, and bosses untouched.
 */
@Mixin(Mob.class)
public abstract class MobAiMixin extends LivingEntity {
    protected MobAiMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void zerolag$throttleDistantIdleAi(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (AiOptimizationHelper.shouldThrottleMobAi(self)) {
            this.noActionTime++;
            ZeroLagMetrics.recordAiTickThrottled();
            ci.cancel();
        }
    }
}
