package com.zerolag.mixin.fastboot;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.module.fastboot.ZeroLagFastBootHelper;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * Opens and cleans up the per-reload shared {@link UnbakedModel} memoization cache around
 * {@link ModelBakery#bakeModels}.
 */
@Mixin(ModelBakery.class)
public abstract class ModelBakeryMixin {
    @Shadow
    @Final
    private Map<ModelResourceLocation, UnbakedModel> topLevelModels;

    @Inject(method = "bakeModels", at = @At("HEAD"))
    private void zerolag$beginBakeSession(ModelBakery.TextureGetter textureGetter, CallbackInfo ci) {
        ZeroLagFastBootHelper.endModelBakeSession();
        if (ZeroLagClientConfig.Cache.enabled
                && ZeroLagClientConfig.Cache.fastbootEnabled
                && ZeroLagClientConfig.Cache.lazyModelBakingCache) {
            ZeroLagFastBootHelper.beginModelBakeSession(this.topLevelModels.size());
        }
    }

    @Inject(method = "bakeModels", at = @At("RETURN"))
    private void zerolag$endBakeSession(ModelBakery.TextureGetter textureGetter, CallbackInfo ci) {
        ZeroLagFastBootHelper.endModelBakeSession();
    }
}
