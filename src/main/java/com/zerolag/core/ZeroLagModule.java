package com.zerolag.core;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.config.ZeroLagCommonConfig;

import java.util.function.BooleanSupplier;

/**
 * Catalog of all optimization modules in ZeroLag.
 */
public enum ZeroLagModule {
    REDSTONE(
            "redstone",
            "Redstone",
            ModuleSide.COMMON,
            () -> ZeroLagCommonConfig.Cache.enabled,
            () -> ZeroLagCommonConfig.Cache.redstoneEnabled,
            () -> ZeroLagCommonConfig.Cache.compatibilityMode
    ),
    AI(
            "ai",
            "AI & Entities",
            ModuleSide.COMMON,
            () -> ZeroLagCommonConfig.Cache.enabled,
            () -> ZeroLagCommonConfig.Cache.aiEnabled,
            () -> ZeroLagCommonConfig.Cache.compatibilityMode
    ),
    HOPPERS(
            "hoppers",
            "Hoppers",
            ModuleSide.COMMON,
            () -> ZeroLagCommonConfig.Cache.enabled,
            () -> ZeroLagCommonConfig.Cache.hoppersEnabled,
            () -> ZeroLagCommonConfig.Cache.compatibilityMode
    ),
    MEMORY(
            "memory",
            "Memory & GC",
            ModuleSide.COMMON,
            () -> ZeroLagCommonConfig.Cache.enabled,
            () -> ZeroLagCommonConfig.Cache.memoryEnabled,
            () -> ZeroLagCommonConfig.Cache.compatibilityMode
    ),
    CHUNKS(
            "chunks",
            "Chunks & Lighting",
            ModuleSide.COMMON,
            () -> ZeroLagCommonConfig.Cache.enabled,
            () -> ZeroLagCommonConfig.Cache.chunksEnabled,
            () -> ZeroLagCommonConfig.Cache.compatibilityMode
    ),
    NETWORK(
            "network",
            "Network",
            ModuleSide.COMMON,
            () -> ZeroLagCommonConfig.Cache.enabled,
            () -> ZeroLagCommonConfig.Cache.networkEnabled,
            () -> ZeroLagCommonConfig.Cache.compatibilityMode
    ),
    CULLING(
            "culling",
            "Occlusion Culling",
            ModuleSide.CLIENT,
            () -> ZeroLagClientConfig.Cache.enabled,
            () -> ZeroLagClientConfig.Cache.cullingEnabled,
            () -> ZeroLagClientConfig.Cache.compatibilityMode
    ),
    RENDER(
            "render",
            "Render Pipeline",
            ModuleSide.CLIENT,
            () -> ZeroLagClientConfig.Cache.enabled,
            () -> ZeroLagClientConfig.Cache.renderEnabled,
            () -> ZeroLagClientConfig.Cache.compatibilityMode
    ),
    FASTBOOT(
            "fastboot",
            "FastBoot",
            ModuleSide.CLIENT,
            () -> ZeroLagClientConfig.Cache.enabled,
            () -> ZeroLagClientConfig.Cache.fastbootEnabled,
            () -> ZeroLagClientConfig.Cache.compatibilityMode
    );

    public enum ModuleSide {
        COMMON,
        CLIENT
    }

    private final String id;
    private final String displayName;
    private final ModuleSide side;
    private final BooleanSupplier masterSwitch;
    private final BooleanSupplier moduleSwitch;
    private final BooleanSupplier compatSwitch;

    ZeroLagModule(
            String id,
            String displayName,
            ModuleSide side,
            BooleanSupplier masterSwitch,
            BooleanSupplier moduleSwitch,
            BooleanSupplier compatSwitch
    ) {
        this.id = id;
        this.displayName = displayName;
        this.side = side;
        this.masterSwitch = masterSwitch;
        this.moduleSwitch = moduleSwitch;
        this.compatSwitch = compatSwitch;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public ModuleSide side() {
        return side;
    }

    public boolean isMasterEnabled() {
        return masterSwitch.getAsBoolean();
    }

    public boolean isModuleConfigEnabled() {
        return moduleSwitch.getAsBoolean();
    }

    public boolean isCompatibilityModeEnabled() {
        return compatSwitch.getAsBoolean();
    }
}
