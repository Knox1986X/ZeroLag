package com.zerolag.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Common (server + singleplayer) configuration for ZeroLag (config/zerolag-common.toml).
 *
 * <p>All runtime hot-paths should read from {@link Cache} primitives instead of calling
 * {@link ModConfigSpec.ConfigValue#get()} directly. Cached fields are refreshed automatically
 * on {@code ModConfigEvent.Loading} and {@code ModConfigEvent.Reloading}.</p>
 */
public final class ZeroLagCommonConfig {
    public static final ZeroLagCommonConfig CONFIG;
    public static final ModConfigSpec SPEC;

    static {
        Pair<ZeroLagCommonConfig, ModConfigSpec> pair =
                new ModConfigSpec.Builder().configure(ZeroLagCommonConfig::new);
        CONFIG = pair.getLeft();
        SPEC = pair.getRight();
    }

    // General
    public final ModConfigSpec.BooleanValue enabled;
    public final ModConfigSpec.BooleanValue compatibilityMode;
    public final ModConfigSpec.BooleanValue enableDiagnostics;

    // Redstone
    public final ModConfigSpec.BooleanValue redstoneEnabled;
    public final ModConfigSpec.BooleanValue redstoneDeduplicateNeighborUpdates;
    public final ModConfigSpec.BooleanValue redstoneOptimizeWireOrder;
    public final ModConfigSpec.BooleanValue redstonePreserveQuasiConnectivity;

    // AI & Entities
    public final ModConfigSpec.BooleanValue aiEnabled;
    public final ModConfigSpec.BooleanValue aiThrottlingEnabled;
    public final ModConfigSpec.IntValue aiThrottleDistance;
    public final ModConfigSpec.IntValue aiThrottleInterval;
    public final ModConfigSpec.BooleanValue aiSkipBossesAndNamed;
    public final ModConfigSpec.BooleanValue aiOptimizeEntityCollisions;
    public final ModConfigSpec.BooleanValue aiAsyncPathfinding;

    // Hoppers
    public final ModConfigSpec.BooleanValue hoppersEnabled;
    public final ModConfigSpec.BooleanValue hoppersSleepMode;
    public final ModConfigSpec.BooleanValue hoppersCacheAdjacentInventories;
    public final ModConfigSpec.IntValue hoppersSleepCheckInterval;

    // Memory
    public final ModConfigSpec.BooleanValue memoryEnabled;
    public final ModConfigSpec.BooleanValue memoryObjectPooling;
    public final ModConfigSpec.BooleanValue memoryOptimizeCollectionsAndStreams;
    public final ModConfigSpec.BooleanValue memoryCacheRepeatedLookups;

    // Chunks & Lighting
    public final ModConfigSpec.BooleanValue chunksEnabled;
    public final ModConfigSpec.BooleanValue chunksOptimizeLightingQueue;
    public final ModConfigSpec.BooleanValue chunksAsyncDataPrep;
    public final ModConfigSpec.IntValue chunksAsyncWorkerThreads;

    // Network
    public final ModConfigSpec.BooleanValue networkEnabled;
    public final ModConfigSpec.BooleanValue networkOptimizePacketSerialization;
    public final ModConfigSpec.BooleanValue networkDeduplicateEntityTrackers;
    public final ModConfigSpec.BooleanValue networkCompressChunkPacketsEfficiently;

    private ZeroLagCommonConfig(ModConfigSpec.Builder builder) {
        builder.comment("Global ZeroLag common/server settings.")
                .translation("zerolag.configuration.section.general")
                .push("general");
        enabled = builder
                .comment("Master switch for all common/server-side ZeroLag modules.")
                .translation("zerolag.configuration.general.enabled")
                .define("enabled", true);
        compatibilityMode = builder
                .comment("Automatically yield overlapping optimizations when dedicated mods (e.g. Alternate Current, Lithium, ScalableLux) are installed.")
                .translation("zerolag.configuration.general.compatibility_mode")
                .define("compatibilityMode", true);
        enableDiagnostics = builder
                .comment("Collect lightweight tick timing and module diagnostics for /zerolag status and /zerolag profile.")
                .translation("zerolag.configuration.general.enable_diagnostics")
                .define("enableDiagnostics", true);
        builder.pop();

        builder.comment("Redstone optimizations that preserve vanilla delays, update semantics, and quasi-connectivity.")
                .translation("zerolag.configuration.section.redstone")
                .push("redstone");
        redstoneEnabled = builder
                .comment("Enable the Redstone optimization module.")
                .translation("zerolag.configuration.redstone.enabled")
                .define("enabled", true);
        redstoneDeduplicateNeighborUpdates = builder
                .comment("Deduplicate redundant neighbor updates queued for identical positions in the same tick.")
                .translation("zerolag.configuration.redstone.deduplicate_neighbor_updates")
                .define("deduplicateNeighborUpdates", true);
        redstoneOptimizeWireOrder = builder
                .comment("Use optimized redstone wire power-propagation traversal without changing vanilla behavior.")
                .translation("zerolag.configuration.redstone.optimize_redstone_wire_order")
                .define("optimizeRedstoneWireOrder", true);
        redstonePreserveQuasiConnectivity = builder
                .comment("Strictly preserve vanilla quasi-connectivity for pistons, dispensers, and droppers.")
                .translation("zerolag.configuration.redstone.preserve_quasi_connectivity")
                .define("preserveQuasiConnectivity", true);
        builder.pop();

        builder.comment("Mob AI throttling and dense entity collision optimizations.")
                .translation("zerolag.configuration.section.ai")
                .push("ai");
        aiEnabled = builder
                .comment("Enable the AI & Entities optimization module.")
                .translation("zerolag.configuration.ai.enabled")
                .define("enabled", true);
        aiThrottlingEnabled = builder
                .comment("Reduce AI brain/goal evaluation frequency for distant or idle mobs without altering physics or gravity.")
                .translation("zerolag.configuration.ai.ai_throttling_enabled")
                .define("aiThrottlingEnabled", true);
        aiThrottleDistance = builder
                .comment("Distance in blocks from the nearest player beyond which mob AI throttling applies.")
                .translation("zerolag.configuration.ai.ai_throttle_distance")
                .defineInRange("aiThrottleDistance", 48, 16, 256);
        aiThrottleInterval = builder
                .comment("Tick interval for throttled mob AI (e.g. 4 means AI runs every 4th tick; 1 disables skipping).")
                .translation("zerolag.configuration.ai.ai_throttle_interval")
                .defineInRange("aiThrottleInterval", 4, 1, 20);
        aiSkipBossesAndNamed = builder
                .comment("Never throttle bosses, name-tagged mobs, or mobs actively targeting/fighting a player.")
                .translation("zerolag.configuration.ai.skip_bosses_and_named")
                .define("skipThrottlingForBossesAndNamed", true);
        aiOptimizeEntityCollisions = builder
                .comment("Optimize entity push/collision checks in dense clusters while keeping vanilla cramming rules intact.")
                .translation("zerolag.configuration.ai.optimize_entity_collisions")
                .define("optimizeEntityCollisions", true);
        aiAsyncPathfinding = builder
                .comment("Offload idle mob path recomputation to background workers and cache unreachable targets.")
                .translation("zerolag.configuration.ai.async_pathfinding")
                .define("asyncPathfinding", true);
        builder.pop();

        builder.comment("Hopper sleep-mode and adjacent inventory caching optimizations.")
                .translation("zerolag.configuration.section.hoppers")
                .push("hoppers");
        hoppersEnabled = builder
                .comment("Enable the Hoppers optimization module.")
                .translation("zerolag.configuration.hoppers.enabled")
                .define("enabled", true);
        hoppersSleepMode = builder
                .comment("Put idle hoppers to sleep when no items or container changes are detected, waking immediately on change.")
                .translation("zerolag.configuration.hoppers.hopper_sleep_mode")
                .define("hopperSleepMode", true);
        hoppersCacheAdjacentInventories = builder
                .comment("Cache top/bottom container lookups and state checks for hoppers.")
                .translation("zerolag.configuration.hoppers.cache_adjacent_inventories")
                .define("cacheAdjacentInventories", true);
        hoppersSleepCheckInterval = builder
                .comment("Fallback wake-up probe interval (in ticks) for external mod inventories that bypass standard callbacks.")
                .translation("zerolag.configuration.hoppers.sleep_check_interval")
                .defineInRange("sleepCheckInterval", 8, 1, 40);
        builder.pop();

        builder.comment("Memory allocation reduction, object pooling, and hot-path lookup caching.")
                .translation("zerolag.configuration.section.memory")
                .push("memory");
        memoryEnabled = builder
                .comment("Enable the Memory & GC pressure reduction module.")
                .translation("zerolag.configuration.memory.enabled")
                .define("enabled", true);
        memoryObjectPooling = builder
                .comment("Reuse temporary scratch objects (e.g. MutableBlockPos, math vectors) safely on tick threads.")
                .translation("zerolag.configuration.memory.object_pooling")
                .define("objectPooling", true);
        memoryOptimizeCollectionsAndStreams = builder
                .comment("Replace unnecessary Stream pipelines and temporary collections in hot tick paths.")
                .translation("zerolag.configuration.memory.optimize_collections_and_streams")
                .define("optimizeCollectionsAndStreams", true);
        memoryCacheRepeatedLookups = builder
                .comment("Cache repeated immutable block/shape/biome lookups in hot simulation paths.")
                .translation("zerolag.configuration.memory.cache_repeated_lookups")
                .define("cacheRepeatedLookups", true);
        builder.pop();

        builder.comment("Chunk lighting queue and background chunk data preparation optimizations.")
                .translation("zerolag.configuration.section.chunks")
                .push("chunks");
        chunksEnabled = builder
                .comment("Enable the Chunks & Lighting optimization module.")
                .translation("zerolag.configuration.chunks.enabled")
                .define("enabled", true);
        chunksOptimizeLightingQueue = builder
                .comment("Batch and deduplicate sky/block light updates to reduce tick spikes.")
                .translation("zerolag.configuration.chunks.optimize_lighting_queue")
                .define("optimizeLightingQueue", true);
        chunksAsyncDataPrep = builder
                .comment("Prepare chunk heightmaps, palettes, and packet snapshots asynchronously where safe.")
                .translation("zerolag.configuration.chunks.async_chunk_data_prep")
                .define("asyncChunkDataPrep", true);
        chunksAsyncWorkerThreads = builder
                .comment("Background worker threads for chunk prep (0 = automatic based on CPU cores).")
                .translation("zerolag.configuration.chunks.async_worker_threads")
                .defineInRange("asyncWorkerThreads", 0, 0, 16);
        builder.pop();

        builder.comment("Packet serialization and network traffic deduplication optimizations.")
                .translation("zerolag.configuration.section.network")
                .push("network");
        networkEnabled = builder
                .comment("Enable the Network optimization module.")
                .translation("zerolag.configuration.network.enabled")
                .define("enabled", true);
        networkOptimizePacketSerialization = builder
                .comment("Reduce temporary buffer allocations during packet serialization and VarInt encoding.")
                .translation("zerolag.configuration.network.optimize_packet_serialization")
                .define("optimizePacketSerialization", true);
        networkDeduplicateEntityTrackers = builder
                .comment("Avoid sending redundant no-op entity sync updates when tracked state is unchanged.")
                .translation("zerolag.configuration.network.deduplicate_entity_trackers")
                .define("deduplicateEntityTrackers", true);
        networkCompressChunkPacketsEfficiently = builder
                .comment("Optimize buffer reuse when preparing chunk data packets for transmission.")
                .translation("zerolag.configuration.network.compress_chunk_packets_efficiently")
                .define("compressChunkPacketsEfficiently", true);
        builder.pop();
    }

    /**
     * Copies values from {@link #CONFIG} into volatile primitive fields in {@link Cache}.
     */
    public static void bake() {
        Cache.enabled = CONFIG.enabled.getAsBoolean();
        Cache.compatibilityMode = CONFIG.compatibilityMode.getAsBoolean();
        Cache.enableDiagnostics = CONFIG.enableDiagnostics.getAsBoolean();

        Cache.redstoneEnabled = CONFIG.redstoneEnabled.getAsBoolean();
        Cache.redstoneDeduplicateNeighborUpdates = CONFIG.redstoneDeduplicateNeighborUpdates.getAsBoolean();
        Cache.redstoneOptimizeWireOrder = CONFIG.redstoneOptimizeWireOrder.getAsBoolean();
        Cache.redstonePreserveQuasiConnectivity = CONFIG.redstonePreserveQuasiConnectivity.getAsBoolean();

        Cache.aiEnabled = CONFIG.aiEnabled.getAsBoolean();
        Cache.aiThrottlingEnabled = CONFIG.aiThrottlingEnabled.getAsBoolean();
        Cache.aiThrottleDistance = CONFIG.aiThrottleDistance.getAsInt();
        Cache.aiThrottleInterval = CONFIG.aiThrottleInterval.getAsInt();
        Cache.aiSkipBossesAndNamed = CONFIG.aiSkipBossesAndNamed.getAsBoolean();
        Cache.aiOptimizeEntityCollisions = CONFIG.aiOptimizeEntityCollisions.getAsBoolean();
        Cache.aiAsyncPathfinding = CONFIG.aiAsyncPathfinding.getAsBoolean();

        Cache.hoppersEnabled = CONFIG.hoppersEnabled.getAsBoolean();
        Cache.hoppersSleepMode = CONFIG.hoppersSleepMode.getAsBoolean();
        Cache.hoppersCacheAdjacentInventories = CONFIG.hoppersCacheAdjacentInventories.getAsBoolean();
        Cache.hoppersSleepCheckInterval = CONFIG.hoppersSleepCheckInterval.getAsInt();

        Cache.memoryEnabled = CONFIG.memoryEnabled.getAsBoolean();
        Cache.memoryObjectPooling = CONFIG.memoryObjectPooling.getAsBoolean();
        Cache.memoryOptimizeCollectionsAndStreams = CONFIG.memoryOptimizeCollectionsAndStreams.getAsBoolean();
        Cache.memoryCacheRepeatedLookups = CONFIG.memoryCacheRepeatedLookups.getAsBoolean();

        Cache.chunksEnabled = CONFIG.chunksEnabled.getAsBoolean();
        Cache.chunksOptimizeLightingQueue = CONFIG.chunksOptimizeLightingQueue.getAsBoolean();
        Cache.chunksAsyncDataPrep = CONFIG.chunksAsyncDataPrep.getAsBoolean();
        Cache.chunksAsyncWorkerThreads = CONFIG.chunksAsyncWorkerThreads.getAsInt();

        Cache.networkEnabled = CONFIG.networkEnabled.getAsBoolean();
        Cache.networkOptimizePacketSerialization = CONFIG.networkOptimizePacketSerialization.getAsBoolean();
        Cache.networkDeduplicateEntityTrackers = CONFIG.networkDeduplicateEntityTrackers.getAsBoolean();
        Cache.networkCompressChunkPacketsEfficiently = CONFIG.networkCompressChunkPacketsEfficiently.getAsBoolean();

        Cache.loaded = true;
    }

    /**
     * Fast lock-free primitive cache of {@link ZeroLagCommonConfig}.
     */
    public static final class Cache {
        private Cache() {}

        public static volatile boolean loaded = false;

        public static volatile boolean enabled = true;
        public static volatile boolean compatibilityMode = true;
        public static volatile boolean enableDiagnostics = true;

        public static volatile boolean redstoneEnabled = true;
        public static volatile boolean redstoneDeduplicateNeighborUpdates = true;
        public static volatile boolean redstoneOptimizeWireOrder = true;
        public static volatile boolean redstonePreserveQuasiConnectivity = true;

        public static volatile boolean aiEnabled = true;
        public static volatile boolean aiThrottlingEnabled = true;
        public static volatile int aiThrottleDistance = 48;
        public static volatile int aiThrottleInterval = 4;
        public static volatile boolean aiSkipBossesAndNamed = true;
        public static volatile boolean aiOptimizeEntityCollisions = true;
        public static volatile boolean aiAsyncPathfinding = true;

        public static volatile boolean hoppersEnabled = true;
        public static volatile boolean hoppersSleepMode = true;
        public static volatile boolean hoppersCacheAdjacentInventories = true;
        public static volatile int hoppersSleepCheckInterval = 8;

        public static volatile boolean memoryEnabled = true;
        public static volatile boolean memoryObjectPooling = true;
        public static volatile boolean memoryOptimizeCollectionsAndStreams = true;
        public static volatile boolean memoryCacheRepeatedLookups = true;

        public static volatile boolean chunksEnabled = true;
        public static volatile boolean chunksOptimizeLightingQueue = true;
        public static volatile boolean chunksAsyncDataPrep = true;
        public static volatile int chunksAsyncWorkerThreads = 0;

        public static volatile boolean networkEnabled = true;
        public static volatile boolean networkOptimizePacketSerialization = true;
        public static volatile boolean networkDeduplicateEntityTrackers = true;
        public static volatile boolean networkCompressChunkPacketsEfficiently = true;

        public static int resolvedAsyncWorkerThreads() {
            int configured = chunksAsyncWorkerThreads;
            if (configured > 0) {
                return configured;
            }
            return Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        }
    }
}
