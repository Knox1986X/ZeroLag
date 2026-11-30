package com.zerolag.mixin.fastboot;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.fastboot.ZeroLagFastBootHelper;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.IdentityHashMap;
import java.util.function.Function;

/**
 * Memoizes repeated identical {@link BlockModel} / {@link MultiVariant} top-level bakes during
 * {@code ModelBakery#bakeModels}.
 */
@Mixin(targets = "net.minecraft.client.resources.model.ModelBakery$ModelBakerImpl")
public abstract class ModelBakerImplMixin {
    @Shadow
    @Final
    private Function<Material, TextureAtlasSprite> modelTextureGetter;

    @Inject(
            method = "bakeUncached(Lnet/minecraft/client/resources/model/UnbakedModel;Lnet/minecraft/client/resources/model/ModelState;Ljava/util/function/Function;)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void zerolag$lookupSharedBakedModel(
            UnbakedModel model,
            ModelState state,
            Function<Material, TextureAtlasSprite> sprites,
            CallbackInfoReturnable<@Nullable BakedModel> cir
    ) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.fastbootEnabled
                || !ZeroLagClientConfig.Cache.lazyModelBakingCache) {
            return;
        }
        IdentityHashMap<UnbakedModel, BakedModel> cache = ZeroLagFastBootHelper.getActiveModelBakeCache();
        if (cache == null
                || state != BlockModelRotation.X0_Y0
                || sprites != this.modelTextureGetter
                || !(model instanceof BlockModel || model instanceof MultiVariant)) {
            return;
        }
        BakedModel cached = cache.get(model);
        if (cached != null) {
            ZeroLagMetrics.recordModelsBakedCached();
            cir.setReturnValue(cached);
        }
    }

    @Inject(
            method = "bakeUncached(Lnet/minecraft/client/resources/model/UnbakedModel;Lnet/minecraft/client/resources/model/ModelState;Ljava/util/function/Function;)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At("RETURN")
    )
    private void zerolag$storeSharedBakedModel(
            UnbakedModel model,
            ModelState state,
            Function<Material, TextureAtlasSprite> sprites,
            CallbackInfoReturnable<@Nullable BakedModel> cir
    ) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.fastbootEnabled
                || !ZeroLagClientConfig.Cache.lazyModelBakingCache) {
            return;
        }
        IdentityHashMap<UnbakedModel, BakedModel> cache = ZeroLagFastBootHelper.getActiveModelBakeCache();
        BakedModel result = cir.getReturnValue();
        if (cache != null
                && result != null
                && state == BlockModelRotation.X0_Y0
                && sprites == this.modelTextureGetter
                && (model instanceof BlockModel || model instanceof MultiVariant)) {
            cache.putIfAbsent(model, result);
        }
    }
}
