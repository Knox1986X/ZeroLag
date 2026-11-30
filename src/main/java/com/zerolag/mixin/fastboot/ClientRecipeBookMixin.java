package com.zerolag.mixin.fastboot;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.RecipeBookCategories;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Replaces multi-stage stream pipelines in {@link ClientRecipeBook#setupCollections} with direct
 * indexed loops and {@link IdentityHashMap} assembly.
 */
@Mixin(ClientRecipeBook.class)
public abstract class ClientRecipeBookMixin {
    @Shadow
    private Map<RecipeBookCategories, List<RecipeCollection>> collectionsByTab;

    @Shadow
    private List<RecipeCollection> allCollections;

    @Shadow
    private static Map<RecipeBookCategories, List<List<RecipeHolder<?>>>> categorizeAndGroupRecipes(
            Iterable<RecipeHolder<?>> recipes
    ) {
        throw new AssertionError();
    }

    @Inject(method = "setupCollections", at = @At("HEAD"), cancellable = true)
    private void zerolag$fastSetupCollections(
            Iterable<RecipeHolder<?>> recipes,
            RegistryAccess registryAccess,
            CallbackInfo ci
    ) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.fastbootEnabled
                || !ZeroLagClientConfig.Cache.fastRecipeLookup) {
            return;
        }

        Map<RecipeBookCategories, List<List<RecipeHolder<?>>>> grouped = categorizeAndGroupRecipes(recipes);
        Map<RecipeBookCategories, List<RecipeCollection>> byTab = new IdentityHashMap<>(Math.max(16, grouped.size() + 8));
        ImmutableList.Builder<RecipeCollection> allBuilder = ImmutableList.builder();

        for (Map.Entry<RecipeBookCategories, List<List<RecipeHolder<?>>>> entry : grouped.entrySet()) {
            List<List<RecipeHolder<?>>> rawGroups = entry.getValue();
            ImmutableList.Builder<RecipeCollection> tabBuilder = ImmutableList.builderWithExpectedSize(rawGroups.size());
            for (int i = 0, size = rawGroups.size(); i < size; i++) {
                RecipeCollection collection = new RecipeCollection(registryAccess, rawGroups.get(i));
                tabBuilder.add(collection);
                allBuilder.add(collection);
            }
            byTab.put(entry.getKey(), tabBuilder.build());
        }

        for (Map.Entry<RecipeBookCategories, List<RecipeBookCategories>> agg : RecipeBookCategories.AGGREGATE_CATEGORIES.entrySet()) {
            List<RecipeBookCategories> sources = agg.getValue();
            ImmutableList.Builder<RecipeCollection> aggBuilder = ImmutableList.builder();
            for (int i = 0, size = sources.size(); i < size; i++) {
                List<RecipeCollection> part = byTab.get(sources.get(i));
                if (part != null && !part.isEmpty()) {
                    aggBuilder.addAll(part);
                }
            }
            byTab.put(agg.getKey(), aggBuilder.build());
        }

        this.collectionsByTab = ImmutableMap.copyOf(byTab);
        this.allCollections = allBuilder.build();
        ZeroLagMetrics.recordRecipeFastLookup();
        ci.cancel();
    }
}
