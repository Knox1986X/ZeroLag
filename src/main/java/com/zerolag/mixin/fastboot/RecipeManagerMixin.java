package com.zerolag.mixin.fastboot;

import com.google.common.collect.Multimap;
import com.google.gson.JsonElement;
import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Eliminates repeated {@code List.copyOf} allocations and stream-pipeline overhead in
 * {@link RecipeManager#getAllRecipesFor} and {@link RecipeManager#getRecipeFor}.
 */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {
    @Shadow
    private Multimap<RecipeType<?>, RecipeHolder<?>> byType;

    @Unique
    @Nullable
    private volatile Map<RecipeType<?>, List<RecipeHolder<?>>> zerolag$cachedByType;

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
    private void zerolag$invalidateOnApply(
            Map<ResourceLocation, JsonElement> objects,
            ResourceManager resourceManager,
            ProfilerFiller profiler,
            CallbackInfo ci
    ) {
        this.zerolag$cachedByType = null;
    }

    @Inject(method = "replaceRecipes", at = @At("RETURN"))
    private void zerolag$invalidateOnReplace(Iterable<RecipeHolder<?>> recipes, CallbackInfo ci) {
        this.zerolag$cachedByType = null;
    }

    @Inject(method = "getAllRecipesFor", at = @At("HEAD"), cancellable = true)
    private <I extends RecipeInput, T extends Recipe<I>> void zerolag$fastGetAllRecipesFor(
            RecipeType<T> recipeType,
            CallbackInfoReturnable<List<RecipeHolder<T>>> cir
    ) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.fastbootEnabled
                || !ZeroLagClientConfig.Cache.fastRecipeLookup) {
            return;
        }
        ZeroLagMetrics.recordRecipeFastLookup();
        cir.setReturnValue(this.zerolag$getTypedList(recipeType));
    }

    @Inject(
            method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            at = @At("HEAD"),
            cancellable = true
    )
    private <I extends RecipeInput, T extends Recipe<I>> void zerolag$fastGetRecipeFor(
            RecipeType<T> recipeType,
            I input,
            Level level,
            @Nullable RecipeHolder<T> lastMatch,
            CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir
    ) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.fastbootEnabled
                || !ZeroLagClientConfig.Cache.fastRecipeLookup) {
            return;
        }
        if (input.isEmpty()) {
            cir.setReturnValue(Optional.empty());
            return;
        }
        if (lastMatch != null && lastMatch.value().matches(input, level)) {
            ZeroLagMetrics.recordRecipeFastLookup();
            cir.setReturnValue(Optional.of(lastMatch));
            return;
        }
        List<RecipeHolder<T>> list = this.zerolag$getTypedList(recipeType);
        for (int i = 0, size = list.size(); i < size; i++) {
            RecipeHolder<T> holder = list.get(i);
            if (holder.value().matches(input, level)) {
                ZeroLagMetrics.recordRecipeFastLookup();
                cir.setReturnValue(Optional.of(holder));
                return;
            }
        }
        ZeroLagMetrics.recordRecipeFastLookup();
        cir.setReturnValue(Optional.empty());
    }

    @Unique
    @SuppressWarnings({"unchecked", "rawtypes"})
    private <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> zerolag$getTypedList(RecipeType<T> recipeType) {
        Map<RecipeType<?>, List<RecipeHolder<?>>> cache = this.zerolag$cachedByType;
        if (cache == null) {
            cache = this.zerolag$buildTypeCache();
        }
        List<RecipeHolder<?>> list = cache.get(recipeType);
        return list != null ? (List) list : List.of();
    }

    @Unique
    private synchronized Map<RecipeType<?>, List<RecipeHolder<?>>> zerolag$buildTypeCache() {
        Map<RecipeType<?>, List<RecipeHolder<?>>> existing = this.zerolag$cachedByType;
        if (existing != null) {
            return existing;
        }
        Multimap<RecipeType<?>, RecipeHolder<?>> current = this.byType;
        Map<RecipeType<?>, Collection<RecipeHolder<?>>> asMap = current.asMap();
        IdentityHashMap<RecipeType<?>, List<RecipeHolder<?>>> built = new IdentityHashMap<>(Math.max(8, asMap.size()));
        for (Map.Entry<RecipeType<?>, Collection<RecipeHolder<?>>> entry : asMap.entrySet()) {
            built.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.zerolag$cachedByType = built;
        return built;
    }
}
