package com.zerolag.mixin.fastboot;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import com.zerolag.module.fastboot.ZeroLagFastBootHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Parallelizes per-namespace pack directory/zip scanning during resource reload and client startup.
 */
@Mixin(MultiPackResourceManager.class)
public abstract class MultiPackResourceManagerMixin {
    @Shadow
    @Final
    private Map<String, FallbackResourceManager> namespacedManagers;

    @Inject(method = "listResources", at = @At("HEAD"), cancellable = true)
    private void zerolag$parallelListResources(
            String path,
            Predicate<ResourceLocation> filter,
            CallbackInfoReturnable<Map<ResourceLocation, Resource>> cir
    ) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.fastbootEnabled
                || !ZeroLagClientConfig.Cache.parallelResourceScanning
                || this.namespacedManagers.size() <= 1) {
            return;
        }
        if (path.endsWith("/")) {
            throw new IllegalArgumentException("Trailing slash in path " + path);
        }
        ZeroLagMetrics.recordResourceScanParallelized();
        cir.setReturnValue(ZeroLagFastBootHelper.parallelCollectResources(
                this.namespacedManagers.values(),
                path,
                filter,
                FallbackResourceManager::listResources
        ));
    }

    @Inject(method = "listResourceStacks", at = @At("HEAD"), cancellable = true)
    private void zerolag$parallelListResourceStacks(
            String path,
            Predicate<ResourceLocation> filter,
            CallbackInfoReturnable<Map<ResourceLocation, List<Resource>>> cir
    ) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.fastbootEnabled
                || !ZeroLagClientConfig.Cache.parallelResourceScanning
                || this.namespacedManagers.size() <= 1) {
            return;
        }
        if (path.endsWith("/")) {
            throw new IllegalArgumentException("Trailing slash in path " + path);
        }
        ZeroLagMetrics.recordResourceScanParallelized();
        cir.setReturnValue(ZeroLagFastBootHelper.parallelCollectResources(
                this.namespacedManagers.values(),
                path,
                filter,
                FallbackResourceManager::listResourceStacks
        ));
    }
}
