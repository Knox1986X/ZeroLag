package com.zerolag.mixin.memory;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.util.ZeroLagConstants;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Eliminates per-entity per-tick {@code EquipmentSlot.values()} defensive array clones inside
 * {@code LivingEntity#collectEquipmentChanges()}.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityEquipmentMixin {
    @Redirect(
            method = "collectEquipmentChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/EquipmentSlot;values()[Lnet/minecraft/world/entity/EquipmentSlot;"
            )
    )
    private EquipmentSlot[] zerolag$cachedEquipmentSlots() {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.memoryEnabled
                && ZeroLagCommonConfig.Cache.memoryOptimizeCollectionsAndStreams) {
            ZeroLagMetrics.recordAllocationSaved();
            return ZeroLagConstants.EQUIPMENT_SLOTS;
        }
        return EquipmentSlot.values();
    }
}
