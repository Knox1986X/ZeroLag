package com.zerolag.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Client-only configuration for ZeroLag (config/zerolag-client.toml).
 *
 * <p>Intentionally avoids referencing {@code net.minecraft.client.*} classes directly so it stays
 * decoupled from client-only bytecode while exposing fast primitive caches in {@link Cache}.</p>
 */
public final class ZeroLagClientConfig {
    public static final ZeroLagClientConfig CONFIG;
    public static final ModConfigSpec SPEC;

    static {
        Pair<ZeroLagClientConfig, ModConfigSpec> pair =
                new ModConfigSpec.Builder().configure(ZeroLagClientConfig::new);
        CONFIG = pair.getLeft();
        SPEC = pair.getRight();
    }

    // Client General
    public final ModConfigSpec.BooleanValue enabled;
    public final ModConfigSpec.BooleanValue compatibilityMode;
    public final ModConfigSpec.BooleanValue showF3DebugInfo;

    // Culling
    public final ModConfigSpec.BooleanValue cullingEnabled;
    public final ModConfigSpec.BooleanValue entityOcclusionCulling;
    public final ModConfigSpec.BooleanValue blockEntityOcclusionCulling;
    public final ModConfigSpec.BooleanValue particleCulling;
    public final ModConfigSpec.IntValue cullingRaytraceThreads;
    public final ModConfigSpec.IntValue cullingMaxDistance;

    // Render
    public final ModConfigSpec.BooleanValue renderEnabled;
    public final ModConfigSpec.BooleanValue batchDrawCalls;
    public final ModConfigSpec.BooleanValue asyncChunkMeshing;
    public final ModConfigSpec.BooleanValue aggressiveFrustumCulling;
    public final ModConfigSpec.BooleanValue optimizeFontAndHudRendering;

    // FastBoot
    public final ModConfigSpec.BooleanValue fastbootEnabled;
    public final ModConfigSpec.BooleanValue parallelResourceScanning;
    public final ModConfigSpec.BooleanValue lazyModelBakingCache;
    public final ModConfigSpec.BooleanValue fastRecipeLookup;

    private ZeroLagClientConfig(ModConfigSpec.Builder builder) {
        builder.comment("Global ZeroLag client settings.")
                .translation("zerolag.configuration.section.client_general")
                .push("general");
        enabled = builder
                .comment("Master switch for all client-side ZeroLag modules.")
                .translation("zerolag.configuration.client_general.enabled")
                .define("enabled", true);
        compatibilityMode = builder
                .comment("Automatically yield overlapping client rendering/culling modules when Sodium, Embeddium, EntityCulling, or ImmediatelyFast are installed.")
                .translation("zerolag.configuration.client_general.compatibility_mode")
                .define("compatibilityMode", true);
        showF3DebugInfo = builder
                .comment("Display a concise ZeroLag status and active-module summary on the F3 debug overlay.")
                .translation("zerolag.configuration.client_general.show_f3_debug_info")
                .define("showF3DebugInfo", true);
        builder.pop();

        builder.comment("Occlusion and frustum culling for entities, block entities, and particles.")
                .translation("zerolag.configuration.section.culling")
                .push("culling");
        cullingEnabled = builder
                .comment("Enable the client Occlusion Culling module.")
                .translation("zerolag.configuration.culling.enabled")
                .define("enabled", true);
        entityOcclusionCulling = builder
                .comment("Skip rendering entities completely occluded behind solid blocks.")
                .translation("zerolag.configuration.culling.entity_occlusion_culling")
                .define("entityOcclusionCulling", true);
        blockEntityOcclusionCulling = builder
                .comment("Skip rendering hidden BlockEntities (chests, signs, banners, item frames, skulls).")
                .translation("zerolag.configuration.culling.block_entity_occlusion_culling")
                .define("blockEntityOcclusionCulling", true);
        particleCulling = builder
                .comment("Skip rendering particles outside the camera frustum or hidden behind solid geometry.")
                .translation("zerolag.configuration.culling.particle_culling")
                .define("particleCulling", true);
        cullingRaytraceThreads = builder
                .comment("Number of background visibility raytracing threads for occlusion culling.")
                .translation("zerolag.configuration.culling.culling_raytrace_threads")
                .defineInRange("cullingRaytraceThreads", 2, 1, 8);
        cullingMaxDistance = builder
                .comment("Maximum block distance for entity/block-entity occlusion tracing.")
                .translation("zerolag.configuration.culling.culling_max_distance")
                .defineInRange("cullingMaxDistance", 128, 16, 512);
        builder.pop();

        builder.comment("FPS and rendering pipeline optimizations (batching, async chunk meshing, frustum culling, HUD/font cache).")
                .translation("zerolag.configuration.section.render")
                .push("render");
        renderEnabled = builder
                .comment("Enable the Render optimization module.")
                .translation("zerolag.configuration.render.enabled")
                .define("enabled", true);
        batchDrawCalls = builder
                .comment("Batch compatible geometry and minimize GPU draw calls.")
                .translation("zerolag.configuration.render.batch_draw_calls")
                .define("batchDrawCalls", true);
        asyncChunkMeshing = builder
                .comment("Schedule chunk section mesh rebuilds asynchronously off the render thread.")
                .translation("zerolag.configuration.render.async_chunk_meshing")
                .define("asyncChunkMeshing", true);
        aggressiveFrustumCulling = builder
                .comment("Tighten frustum culling checks for chunk sections, entities, and block entities.")
                .translation("zerolag.configuration.render.aggressive_frustum_culling")
                .define("aggressiveFrustumCulling", true);
        optimizeFontAndHudRendering = builder
                .comment("Cache text glyph vertices and reduce redundant HUD/inventory redraw work.")
                .translation("zerolag.configuration.render.optimize_font_and_hud_rendering")
                .define("optimizeFontAndHudRendering", true);
        builder.pop();

        builder.comment("Client startup speedups for resource scanning, model baking, and recipe indexing.")
                .translation("zerolag.configuration.section.fastboot")
                .push("fastboot");
        fastbootEnabled = builder
                .comment("Enable the FastBoot client startup optimization module.")
                .translation("zerolag.configuration.fastboot.enabled")
                .define("enabled", true);
        parallelResourceScanning = builder
                .comment("Parallelize resource pack and asset index scanning during client boot.")
                .translation("zerolag.configuration.fastboot.parallel_resource_scanning")
                .define("parallelResourceScanning", true);
        lazyModelBakingCache = builder
                .comment("Reduce redundant baked-model and quad allocations during resource reload.")
                .translation("zerolag.configuration.fastboot.lazy_model_baking_cache")
                .define("lazyModelBakingCache", true);
        fastRecipeLookup = builder
                .comment("Optimize client recipe book and tag indexing overhead.")
                .translation("zerolag.configuration.fastboot.fast_recipe_lookup")
                .define("fastRecipeLookup", true);
        builder.pop();
    }

    /**
     * Copies values from {@link #CONFIG} into volatile primitive fields in {@link Cache}.
     */
    public static void bake() {
        Cache.enabled = CONFIG.enabled.getAsBoolean();
        Cache.compatibilityMode = CONFIG.compatibilityMode.getAsBoolean();
        Cache.showF3DebugInfo = CONFIG.showF3DebugInfo.getAsBoolean();

        Cache.cullingEnabled = CONFIG.cullingEnabled.getAsBoolean();
        Cache.entityOcclusionCulling = CONFIG.entityOcclusionCulling.getAsBoolean();
        Cache.blockEntityOcclusionCulling = CONFIG.blockEntityOcclusionCulling.getAsBoolean();
        Cache.particleCulling = CONFIG.particleCulling.getAsBoolean();
        Cache.cullingRaytraceThreads = CONFIG.cullingRaytraceThreads.getAsInt();
        Cache.cullingMaxDistance = CONFIG.cullingMaxDistance.getAsInt();

        Cache.renderEnabled = CONFIG.renderEnabled.getAsBoolean();
        Cache.batchDrawCalls = CONFIG.batchDrawCalls.getAsBoolean();
        Cache.asyncChunkMeshing = CONFIG.asyncChunkMeshing.getAsBoolean();
        Cache.aggressiveFrustumCulling = CONFIG.aggressiveFrustumCulling.getAsBoolean();
        Cache.optimizeFontAndHudRendering = CONFIG.optimizeFontAndHudRendering.getAsBoolean();

        Cache.fastbootEnabled = CONFIG.fastbootEnabled.getAsBoolean();
        Cache.parallelResourceScanning = CONFIG.parallelResourceScanning.getAsBoolean();
        Cache.lazyModelBakingCache = CONFIG.lazyModelBakingCache.getAsBoolean();
        Cache.fastRecipeLookup = CONFIG.fastRecipeLookup.getAsBoolean();

        Cache.loaded = true;
    }

    /**
     * Fast lock-free primitive cache of {@link ZeroLagClientConfig}.
     */
    public static final class Cache {
        private Cache() {}

        public static volatile boolean loaded = false;

        public static volatile boolean enabled = true;
        public static volatile boolean compatibilityMode = true;
        public static volatile boolean showF3DebugInfo = true;

        public static volatile boolean cullingEnabled = true;
        public static volatile boolean entityOcclusionCulling = true;
        public static volatile boolean blockEntityOcclusionCulling = true;
        public static volatile boolean particleCulling = true;
        public static volatile int cullingRaytraceThreads = 2;
        public static volatile int cullingMaxDistance = 128;

        public static volatile boolean renderEnabled = true;
        public static volatile boolean batchDrawCalls = true;
        public static volatile boolean asyncChunkMeshing = true;
        public static volatile boolean aggressiveFrustumCulling = true;
        public static volatile boolean optimizeFontAndHudRendering = true;

        public static volatile boolean fastbootEnabled = true;
        public static volatile boolean parallelResourceScanning = true;
        public static volatile boolean lazyModelBakingCache = true;
        public static volatile boolean fastRecipeLookup = true;
    }
}
