package com.zerolag.module.fastboot;

import com.zerolag.util.ZeroLagExecutors;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Predicate;

/**
 * Shared client fast-boot utilities for parallel resource scanning and per-reload model-baking memoization.
 */
public final class ZeroLagFastBootHelper {
    private static final ThreadLocal<@Nullable IdentityHashMap<UnbakedModel, BakedModel>> ACTIVE_MODEL_BAKE_CACHE =
            new ThreadLocal<>();

    private ZeroLagFastBootHelper() {}

    public static <V> Map<ResourceLocation, V> parallelCollectResources(
            Collection<FallbackResourceManager> managers,
            String path,
            Predicate<ResourceLocation> filter,
            ResourceQuery<V> query
    ) {
        int count = managers.size();
        if (count <= 1) {
            Map<ResourceLocation, V> single = new TreeMap<>();
            for (FallbackResourceManager manager : managers) {
                single.putAll(query.scan(manager, path, filter));
            }
            return single;
        }

        List<FallbackResourceManager> list = new ArrayList<>(managers);
        ExecutorService pool = ZeroLagExecutors.getWorkerPool();

        List<CompletableFuture<Map<ResourceLocation, V>>> futures = new ArrayList<>(count - 1);
        for (int i = 1; i < count; i++) {
            final FallbackResourceManager mgr = list.get(i);
            futures.add(CompletableFuture.supplyAsync(() -> query.scan(mgr, path, filter), pool));
        }

        // Scan the first namespace directly on the calling thread to prevent worker-starvation deadlock
        Map<ResourceLocation, V> merged = new TreeMap<>(query.scan(list.get(0), path, filter));
        for (CompletableFuture<Map<ResourceLocation, V>> future : futures) {
            merged.putAll(future.join());
        }
        return merged;
    }

    public static void beginModelBakeSession(int expectedModels) {
        ACTIVE_MODEL_BAKE_CACHE.set(new IdentityHashMap<>(Math.max(256, expectedModels / 4)));
    }

    @Nullable
    public static IdentityHashMap<UnbakedModel, BakedModel> getActiveModelBakeCache() {
        return ACTIVE_MODEL_BAKE_CACHE.get();
    }

    public static void endModelBakeSession() {
        ACTIVE_MODEL_BAKE_CACHE.remove();
    }

    @FunctionalInterface
    public interface ResourceQuery<V> {
        Map<ResourceLocation, V> scan(FallbackResourceManager manager, String path, Predicate<ResourceLocation> filter);
    }
}
