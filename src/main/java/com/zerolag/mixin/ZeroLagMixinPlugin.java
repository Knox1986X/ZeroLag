package com.zerolag.mixin;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import com.llamalad7.mixinextras.service.MixinExtrasVersion;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

/**
 * Mixin configuration plugin for ZeroLag.
 *
 * <p>IMPORTANT: Must NEVER import or touch {@code net.minecraft.*} classes or {@code ModConfigSpec}
 * to avoid premature classloading during early transformation.</p>
 */
public final class ZeroLagMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("ZeroLag/Mixin");
    private static final String OVERRIDES_FILE_NAME = "zerolag-mixins.properties";

    private static final List<String> KNOWN_COMPAT_MODS = List.of(
            "sodium",
            "embeddium",
            "iris",
            "oculus",
            "lithium",
            "radium",
            "canary",
            "ferritecore",
            "modernfix",
            "immediatelyfast",
            "entityculling",
            "moreculling",
            "scalablelux",
            "starlight",
            "alternate_current",
            "alternatecurrent",
            "noisium",
            "c2me"
    );

    private final Properties earlyOverrides = new Properties();
    private String mixinPackagePrefix = "com.zerolag.mixin.";
    private boolean autoYieldCompat = true;

    @Override
    public void onLoad(String mixinPackage) {
        this.mixinPackagePrefix = mixinPackage.endsWith(".") ? mixinPackage : mixinPackage + ".";
        MixinStatusTracker.markPluginLoaded(mixinPackage);

        try {
            MixinExtrasBootstrap.init();
            MixinStatusTracker.setMixinExtrasInfo(true, MixinExtrasVersion.LATEST.toString());
            LOGGER.info("[ZeroLag/Mixin] Mixin plugin loaded (package={}, MixinExtras={})",
                    mixinPackage, MixinExtrasVersion.LATEST);
        } catch (Throwable t) {
            MixinStatusTracker.setMixinExtrasInfo(false, "unavailable");
            LOGGER.warn("[ZeroLag/Mixin] Failed to initialize MixinExtras", t);
        }

        loadEarlyOverrides();
        scanEarlyMods();
    }

    @Override
    public String getRefMapperConfig() {
        // NeoForge 1.21.1 runs Mojang-mapped in both dev and production; no refmap is used.
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String relativeName = mixinClassName.startsWith(mixinPackagePrefix)
                ? mixinClassName.substring(mixinPackagePrefix.length())
                : mixinClassName;
        String moduleKey = extractModuleKey(relativeName);

        // 1. Explicit JVM system property override: -Dzerolag.mixin.<relativeName>=false or -Dzerolag.module.<module>=false
        String sysMixinFlag = System.getProperty("zerolag.mixin." + relativeName);
        if ("false".equalsIgnoreCase(sysMixinFlag)) {
            MixinStatusTracker.recordSkipped(relativeName, "disabled via -Dzerolag.mixin." + relativeName);
            LOGGER.info("[ZeroLag/Mixin] Skipping {} (disabled by JVM property)", relativeName);
            return false;
        }
        String sysModuleFlag = System.getProperty("zerolag.module." + moduleKey);
        if ("false".equalsIgnoreCase(sysModuleFlag)) {
            MixinStatusTracker.recordForceDisabledModule(moduleKey);
            MixinStatusTracker.recordSkipped(relativeName, "module disabled via -Dzerolag.module." + moduleKey);
            LOGGER.info("[ZeroLag/Mixin] Skipping {} (module '{}' disabled by JVM property)", relativeName, moduleKey);
            return false;
        }

        // 2. Optional config/zerolag-mixins.properties override
        if (isDisabledInProperties("mixin." + relativeName) || isDisabledInProperties(relativeName)) {
            MixinStatusTracker.recordSkipped(relativeName, "disabled via " + OVERRIDES_FILE_NAME);
            LOGGER.info("[ZeroLag/Mixin] Skipping {} (disabled in {})", relativeName, OVERRIDES_FILE_NAME);
            return false;
        }
        if (isDisabledInProperties("module." + moduleKey)) {
            MixinStatusTracker.recordForceDisabledModule(moduleKey);
            MixinStatusTracker.recordSkipped(relativeName, "module disabled via " + OVERRIDES_FILE_NAME);
            LOGGER.info("[ZeroLag/Mixin] Skipping {} (module '{}' disabled in {})", relativeName, moduleKey, OVERRIDES_FILE_NAME);
            return false;
        }

        // 3. Automatic compatibility yielding for overlapping optimization mods
        if (autoYieldCompat) {
            String conflictReason = checkCompatibilityConflict(moduleKey, relativeName);
            if (conflictReason != null) {
                MixinStatusTracker.recordSkipped(relativeName, conflictReason);
                LOGGER.info("[ZeroLag/Mixin] Skipping {} ({})", relativeName, conflictReason);
                return false;
            }
        }

        MixinStatusTracker.recordApplied(relativeName);
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    private void loadEarlyOverrides() {
        try {
            Path configDir = FMLPaths.CONFIGDIR.get();
            if (configDir == null) {
                Path gamePath = FMLLoader.getGamePath();
                if (gamePath != null) {
                    configDir = gamePath.resolve("config");
                }
            }
            if (configDir != null) {
                Path overridesFile = configDir.resolve(OVERRIDES_FILE_NAME);
                if (Files.isRegularFile(overridesFile)) {
                    try (InputStream in = Files.newInputStream(overridesFile)) {
                        earlyOverrides.load(in);
                    }
                    LOGGER.info("[ZeroLag/Mixin] Loaded {} early mixin override(s) from {}",
                            earlyOverrides.size(), overridesFile.getFileName());
                }
            }
        } catch (Throwable t) {
            LOGGER.debug("[ZeroLag/Mixin] Could not read optional {} (ignoring)", OVERRIDES_FILE_NAME, t);
        }

        String sysYield = System.getProperty("zerolag.compat.autoYield");
        if (sysYield != null) {
            this.autoYieldCompat = Boolean.parseBoolean(sysYield);
        } else if (earlyOverrides.containsKey("compat.auto_yield")) {
            this.autoYieldCompat = Boolean.parseBoolean(earlyOverrides.getProperty("compat.auto_yield", "true").trim());
        }
    }

    private void scanEarlyMods() {
        try {
            LoadingModList modList = FMLLoader.getLoadingModList();
            if (modList == null) {
                modList = LoadingModList.get();
            }
            if (modList == null) {
                return;
            }
            for (String modId : KNOWN_COMPAT_MODS) {
                if (modList.getModFileById(modId) != null) {
                    MixinStatusTracker.recordDetectedMod(modId);
                }
            }
            if (!MixinStatusTracker.getDetectedMods().isEmpty()) {
                LOGGER.info("[ZeroLag/Mixin] Detected companion/optimization mods: {}",
                        MixinStatusTracker.getDetectedMods());
            }
        } catch (Throwable t) {
            LOGGER.debug("[ZeroLag/Mixin] Early mod scan skipped", t);
        }
    }

    private String checkCompatibilityConflict(String moduleKey, String relativeName) {
        Set<String> mods = MixinStatusTracker.getDetectedMods();
        if (mods.isEmpty()) {
            return null;
        }
        return switch (moduleKey) {
            case "render" -> {
                if (mods.contains("sodium")) yield "yielded to Sodium";
                if (mods.contains("embeddium")) yield "yielded to Embeddium";
                if (relativeName.contains("Font")
                        || relativeName.contains("Hud")
                        || relativeName.contains("Batch")
                        || relativeName.contains("StringSplitter")) {
                    if (mods.contains("immediatelyfast")) yield "yielded to ImmediatelyFast";
                }
                yield null;
            }
            case "fastboot" -> {
                if (mods.contains("modernfix") && relativeName.contains("ModelBake")) {
                    yield "yielded to ModernFix";
                }
                yield null;
            }
            case "culling" -> {
                if (mods.contains("entityculling") && relativeName.contains("Entity")) {
                    yield "yielded to EntityCulling";
                }
                if (mods.contains("moreculling")) {
                    yield "yielded to MoreCulling";
                }
                yield null;
            }
            case "redstone" -> {
                if ((mods.contains("alternate_current") || mods.contains("alternatecurrent"))
                        && relativeName.contains("RedStoneWire")) {
                    yield "yielded to Alternate Current";
                }
                if ((mods.contains("lithium") || mods.contains("radium"))
                        && relativeName.contains("RedStoneWire")) {
                    yield mods.contains("lithium") ? "yielded to Lithium" : "yielded to Radium";
                }
                yield null;
            }
            case "hoppers" -> {
                if (mods.contains("lithium") || mods.contains("radium") || mods.contains("canary")) {
                    yield mods.contains("lithium") ? "yielded to Lithium"
                            : (mods.contains("radium") ? "yielded to Radium" : "yielded to Canary");
                }
                yield null;
            }
            case "ai" -> {
                if ((mods.contains("lithium") || mods.contains("radium") || mods.contains("canary"))
                        && (relativeName.contains("Collision") || relativeName.contains("PathNavigationRegion"))) {
                    yield mods.contains("lithium") ? "yielded to Lithium"
                            : (mods.contains("radium") ? "yielded to Radium" : "yielded to Canary");
                }
                yield null;
            }
            case "memory" -> {
                if ((mods.contains("lithium") || mods.contains("radium") || mods.contains("canary"))
                        && (relativeName.contains("Mth") || relativeName.contains("Equipment"))) {
                    yield mods.contains("lithium") ? "yielded to Lithium"
                            : (mods.contains("radium") ? "yielded to Radium" : "yielded to Canary");
                }
                yield null;
            }
            case "chunks" -> {
                if ((mods.contains("scalablelux") || mods.contains("starlight"))
                        && relativeName.contains("Light")) {
                    yield mods.contains("scalablelux") ? "yielded to ScalableLux" : "yielded to Starlight";
                }
                if (mods.contains("c2me") && relativeName.contains("ChunkMap")) {
                    yield "yielded to C2ME";
                }
                yield null;
            }
            case "network" -> {
                if ((mods.contains("lithium") || mods.contains("radium"))
                        && relativeName.contains("TrackedEntity")) {
                    yield mods.contains("lithium") ? "yielded to Lithium" : "yielded to Radium";
                }
                yield null;
            }
            default -> null;
        };
    }

    private boolean isDisabledInProperties(String key) {
        String value = earlyOverrides.getProperty(key);
        return value != null && "false".equalsIgnoreCase(value.trim());
    }

    private static String extractModuleKey(String relativeName) {
        int dot = relativeName.indexOf('.');
        if (dot <= 0) {
            return "core";
        }
        return relativeName.substring(0, dot).toLowerCase(Locale.ROOT);
    }
}
