package com.zerolag.config;

import com.zerolag.ZeroLag;
import com.zerolag.core.ZeroLagModuleRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Coordinates NeoForge configuration loading and hot-reloading events,
 * updating lock-free config caches and recalculating active module states.
 */
public final class ZeroLagConfigManager {
    private ZeroLagConfigManager() {}

    public static void onConfigLoading(ModConfigEvent.Loading event) {
        handleConfigEvent(event, false);
    }

    public static void onConfigReloading(ModConfigEvent.Reloading event) {
        handleConfigEvent(event, true);
    }

    private static void handleConfigEvent(ModConfigEvent event, boolean reload) {
        var config = event.getConfig();
        if (!ZeroLag.MOD_ID.equals(config.getModId())) {
            return;
        }

        if (config.getSpec() == ZeroLagCommonConfig.SPEC) {
            ZeroLagCommonConfig.bake();
            ZeroLagModuleRegistry.refreshAll();
            ZeroLag.LOGGER.info("[ZeroLag] {} common config ({})",
                    reload ? "Reloaded" : "Loaded", config.getFileName());
        } else if (FMLEnvironment.dist == Dist.CLIENT && config.getSpec() == ZeroLagClientConfig.SPEC) {
            ZeroLagClientConfig.bake();
            ZeroLagModuleRegistry.refreshAll();
            ZeroLag.LOGGER.info("[ZeroLag] {} client config ({})",
                    reload ? "Reloaded" : "Loaded", config.getFileName());
        }
    }
}
