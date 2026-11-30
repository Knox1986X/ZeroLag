package com.zerolag;

import com.mojang.logging.LogUtils;
import com.zerolag.command.ZeroLagCommands;
import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.config.ZeroLagConfigManager;
import com.zerolag.core.ZeroLagCompat;
import com.zerolag.core.ZeroLagDiagnostics;
import com.zerolag.core.ZeroLagModuleRegistry;
import com.zerolag.mixin.MixinStatusTracker;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.CrashReportCallables;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Main ZeroLag mod entrypoint (common / server + client).
 */
@Mod(ZeroLag.MOD_ID)
public class ZeroLag {
    public static final String MOD_ID = "zerolag";
    public static final String MOD_NAME = "ZeroLag";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static volatile String modVersion = "0.1.0";

    public ZeroLag(IEventBus modEventBus, ModContainer modContainer) {
        modVersion = modContainer.getModInfo().getVersion().toString();

        // Register common config (config/zerolag-common.toml)
        modContainer.registerConfig(ModConfig.Type.COMMON, ZeroLagCommonConfig.SPEC);

        // Mod lifecycle & config listeners
        modEventBus.addListener(ZeroLagConfigManager::onConfigLoading);
        modEventBus.addListener(ZeroLagConfigManager::onConfigReloading);
        modEventBus.addListener(this::onCommonSetup);

        // Game bus listeners (/zerolag commands & lifecycle shutdown)
        NeoForge.EVENT_BUS.addListener(ZeroLagCommands::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(ZeroLag::onServerStopping);

        // Include ZeroLag module/mixin diagnostics in crash reports
        CrashReportCallables.registerCrashCallable("ZeroLag", ZeroLagDiagnostics::buildCrashReportSummary);
    }

    private static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        com.zerolag.util.ZeroLagExecutors.shutdown();
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        ZeroLagModuleRegistry.refreshAll();

        LOGGER.info("[ZeroLag] v{} initialized (MixinPlugin={}, MixinExtras={}, appliedMixins={}, operationalModules={})",
                modVersion,
                MixinStatusTracker.isMixinPluginLoaded(),
                MixinStatusTracker.getMixinExtrasVersion(),
                MixinStatusTracker.getAppliedMixins().size(),
                ZeroLagModuleRegistry.countOperational());

        var detectedMods = ZeroLagCompat.getDetectedMods();
        if (!detectedMods.isEmpty()) {
            LOGGER.info("[ZeroLag] Compatibility mode={} | Detected mods: {}",
                    ZeroLagCommonConfig.Cache.compatibilityMode,
                    String.join(", ", detectedMods.values()));
        }
    }

    public static String getVersion() {
        return modVersion;
    }
}
