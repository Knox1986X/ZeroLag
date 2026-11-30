package com.zerolag;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagDiagnostics;
import com.zerolag.core.ZeroLagModuleRegistry;
import com.zerolag.module.culling.ZeroLagOcclusionCuller;
import com.zerolag.module.render.ZeroLagRenderHelper;
import com.zerolag.util.ZeroLagExecutors;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Client-only ZeroLag mod entrypoint.
 *
 * <p>Registers {@code zerolag-client.toml}, NeoForge's in-game configuration screen,
 * client cache lifecycle listeners, and client-side debug telemetry.</p>
 */
@Mod(value = ZeroLag.MOD_ID, dist = Dist.CLIENT)
public class ZeroLagClient {
    public ZeroLagClient(IEventBus modEventBus, ModContainer modContainer) {
        // Register client config (config/zerolag-client.toml)
        modContainer.registerConfig(ModConfig.Type.CLIENT, ZeroLagClientConfig.SPEC);

        // Expose Mods -> ZeroLag -> Config UI for both zerolag-common.toml and zerolag-client.toml
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modEventBus.addListener(this::onClientSetup);
        modEventBus.addListener(this::onRegisterClientReloadListeners);

        NeoForge.EVENT_BUS.addListener(this::onDebugOverlayText);
        NeoForge.EVENT_BUS.addListener(this::onClientLoggingOut);
        NeoForge.EVENT_BUS.addListener(this::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(this::onGameShuttingDown);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        ZeroLagModuleRegistry.refreshAll();
        ZeroLag.LOGGER.info("[ZeroLag] Client setup complete (compatibilityMode={}, showF3DebugInfo={})",
                ZeroLagClientConfig.Cache.compatibilityMode,
                ZeroLagClientConfig.Cache.showF3DebugInfo);
    }

    private void onRegisterClientReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> ZeroLagRenderHelper.resetCaches());
    }

    private void onDebugOverlayText(CustomizeGuiOverlayEvent.DebugText event) {
        if (!ZeroLagClientConfig.Cache.showF3DebugInfo) {
            return;
        }
        event.getLeft().add(ZeroLagDiagnostics.buildF3Line());
    }

    private void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ZeroLagOcclusionCuller.resetCache();
        ZeroLagRenderHelper.resetCaches();
    }

    private void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            ZeroLagOcclusionCuller.resetCache();
            ZeroLagRenderHelper.resetCaches();
        }
    }

    private void onGameShuttingDown(GameShuttingDownEvent event) {
        ZeroLagOcclusionCuller.shutdown();
        ZeroLagExecutors.shutdown();
    }
}
