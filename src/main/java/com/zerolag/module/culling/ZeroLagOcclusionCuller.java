package com.zerolag.module.culling;

import com.zerolag.config.ZeroLagClientConfig;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Multi-threaded 3D DDA voxel occlusion and aggressive frustum/distance culler
 * for entities, block entities, and particles.
 *
 * <p>Uses conservative defaults on cache misses (visible until verified occluded)
 * and only treats full opaque non-dynamic cubes ({@code canOcclude && isSolidRender})
 * as occluders so transparent blocks (glass, leaves, slabs, water) never cause pop-in.</p>
 */
public final class ZeroLagOcclusionCuller {
    private static final double MIN_CULL_DIST_SQ = 64.0; // Always render within 8 blocks
    private static final int VISIBILITY_TTL_FRAMES = 3;
    private static final int MAX_CACHE_ENTRIES = 16384;
    private static final int MAX_PENDING_TASKS = 512;

    private static final Object ENTITY_CACHE_LOCK = new Object();
    private static final Int2LongOpenHashMap ENTITY_CACHE = new Int2LongOpenHashMap(2048);
    private static final IntOpenHashSet ENTITY_IN_FLIGHT = new IntOpenHashSet(512);

    private static final Object BLOCK_ENTITY_CACHE_LOCK = new Object();
    private static final Long2LongOpenHashMap BLOCK_ENTITY_CACHE = new Long2LongOpenHashMap(2048);
    private static final LongOpenHashSet BLOCK_ENTITY_IN_FLIGHT = new LongOpenHashSet(512);

    private static final Object POOL_LOCK = new Object();
    private static volatile ExecutorService raytracePool;
    private static volatile int configuredThreads = -1;

    // Frame state updated on render thread in LevelRenderer#renderLevel
    private static volatile long currentFrame = 0L;
    private static volatile double camX = 0.0;
    private static volatile double camY = 0.0;
    private static volatile double camZ = 0.0;
    private static volatile double lastInvalidationCamX = 0.0;
    private static volatile double lastInvalidationCamY = 0.0;
    private static volatile double lastInvalidationCamZ = 0.0;
    private static volatile int effectiveTtlFrames = VISIBILITY_TTL_FRAMES;
    private static volatile boolean cameraInsideSolidBlock = false;
    @Nullable
    private static volatile Frustum activeFrustum = null;
    @Nullable
    private static volatile ClientLevel activeLevel = null;

    static {
        ENTITY_CACHE.defaultReturnValue(-1L);
        BLOCK_ENTITY_CACHE.defaultReturnValue(-1L);
    }

    private ZeroLagOcclusionCuller() {}

    public static void beginFrame(Camera camera, @Nullable Frustum cullingFrustum, @Nullable Frustum capturedFrustum) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || camera == null) {
            activeLevel = null;
            activeFrustum = null;
            return;
        }

        Vec3 pos = camera.getPosition();
        camX = pos.x;
        camY = pos.y;
        camZ = pos.z;
        activeLevel = level;
        activeFrustum = capturedFrustum != null ? capturedFrustum : cullingFrustum;

        long frame = currentFrame + 1L;
        currentFrame = frame;

        double dx = camX - lastInvalidationCamX;
        double dy = camY - lastInvalidationCamY;
        double dz = camZ - lastInvalidationCamZ;
        if ((dx * dx + dy * dy + dz * dz) > 0.1225) { // > 0.35 blocks
            lastInvalidationCamX = camX;
            lastInvalidationCamY = camY;
            lastInvalidationCamZ = camZ;
            effectiveTtlFrames = 1;
        } else {
            effectiveTtlFrames = VISIBILITY_TTL_FRAMES;
        }

        // Disable occlusion culling when the camera itself clips inside an opaque block
        cameraInsideSolidBlock = isSolidOccluder(level, Mth.floor(camX), Mth.floor(camY), Mth.floor(camZ));

        // Periodically trim unbounded cache growth if a player travels long distances
        if ((frame & 255L) == 0L) {
            synchronized (ENTITY_CACHE_LOCK) {
                if (ENTITY_CACHE.size() > MAX_CACHE_ENTRIES) {
                    ENTITY_CACHE.clear();
                }
            }
            synchronized (BLOCK_ENTITY_CACHE_LOCK) {
                if (BLOCK_ENTITY_CACHE.size() > MAX_CACHE_ENTRIES) {
                    BLOCK_ENTITY_CACHE.clear();
                }
            }
        }
    }

    public static void updateFrustum(@Nullable Frustum frustum) {
        if (frustum != null) {
            activeFrustum = frustum;
        }
    }

    @Nullable
    public static Frustum getActiveFrustum() {
        return activeFrustum;
    }

    public static boolean isEntityVisible(Entity entity, @Nullable Frustum frustum) {
        if (!ZeroLagClientConfig.Cache.enabled) {
            return true;
        }

        boolean doOcclusion = ZeroLagClientConfig.Cache.cullingEnabled
                && ZeroLagClientConfig.Cache.entityOcclusionCulling;
        boolean doAggressiveFrustum = ZeroLagClientConfig.Cache.renderEnabled
                && ZeroLagClientConfig.Cache.aggressiveFrustumCulling;

        if (!doOcclusion && !doAggressiveFrustum) {
            return true;
        }
        if (entity.noCulling || entity instanceof Player) {
            return true;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && (entity == mc.player || entity.hasIndirectPassenger(mc.player))) {
            return true;
        }
        if (mc.shouldEntityAppearGlowing(entity)) {
            return true;
        }
        if (entity.getType().is(Tags.EntityTypes.BOSSES)) {
            return true;
        }

        AABB box = entity.getBoundingBox();
        if (!isFiniteBoundedBox(box, 6.0)) {
            return true;
        }

        double dx = entity.getX() - camX;
        double dy = entity.getY() - camY;
        double dz = entity.getZ() - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq <= MIN_CULL_DIST_SQ) {
            return true;
        }

        if (doAggressiveFrustum && frustum != null && !frustum.isVisible(box)) {
            return false;
        }

        if (!doOcclusion || cameraInsideSolidBlock) {
            return true;
        }

        int maxDist = ZeroLagClientConfig.Cache.cullingMaxDistance;
        if (distSq > (double) maxDist * (double) maxDist) {
            return false;
        }

        ClientLevel level = activeLevel;
        if (level == null) {
            return true;
        }

        long frame = currentFrame;
        int entityId = entity.getId();
        long packed;
        boolean needTrace = false;

        synchronized (ENTITY_CACHE_LOCK) {
            packed = ENTITY_CACHE.get(entityId);
            if (packed == -1L || (frame - (packed >>> 1)) >= effectiveTtlFrames) {
                needTrace = ENTITY_IN_FLIGHT.add(entityId);
            }
        }

        if (needTrace) {
            final double minX = box.minX;
            final double minY = box.minY;
            final double minZ = box.minZ;
            final double maxX = box.maxX;
            final double maxY = box.maxY;
            final double maxZ = box.maxZ;
            final double cX = camX;
            final double cY = camY;
            final double cZ = camZ;

            boolean submitted = submitRaytrace(() -> {
                try {
                    boolean visible = traceBoxVisibility(level, cX, cY, cZ, minX, minY, minZ, maxX, maxY, maxZ);
                    long result = (frame << 1) | (visible ? 1L : 0L);
                    synchronized (ENTITY_CACHE_LOCK) {
                        ENTITY_CACHE.put(entityId, result);
                    }
                } finally {
                    synchronized (ENTITY_CACHE_LOCK) {
                        ENTITY_IN_FLIGHT.remove(entityId);
                    }
                }
            });
            if (!submitted) {
                synchronized (ENTITY_CACHE_LOCK) {
                    ENTITY_IN_FLIGHT.remove(entityId);
                }
            }
        }

        if (packed == -1L) {
            return true; // Conservative until first raytrace completes
        }
        return (packed & 1L) != 0L;
    }

    public static boolean isBlockEntityVisible(BlockEntity blockEntity, @Nullable BlockEntityRenderer<?> renderer) {
        if (!ZeroLagClientConfig.Cache.enabled || blockEntity.isRemoved()) {
            return true;
        }

        boolean doOcclusion = ZeroLagClientConfig.Cache.cullingEnabled
                && ZeroLagClientConfig.Cache.blockEntityOcclusionCulling;
        boolean doAggressiveFrustum = ZeroLagClientConfig.Cache.renderEnabled
                && ZeroLagClientConfig.Cache.aggressiveFrustumCulling;

        if (!doOcclusion && !doAggressiveFrustum) {
            return true;
        }
        if (blockEntity instanceof BeaconBlockEntity
                || blockEntity instanceof TheEndGatewayBlockEntity
                || blockEntity instanceof TheEndPortalBlockEntity) {
            return true;
        }
        if (renderer != null) {
            @SuppressWarnings("unchecked")
            BlockEntityRenderer<BlockEntity> typed = (BlockEntityRenderer<BlockEntity>) renderer;
            if (typed.shouldRenderOffScreen(blockEntity)) {
                return true;
            }
        }

        BlockPos pos = blockEntity.getBlockPos();
        double bx = pos.getX() + 0.5;
        double by = pos.getY() + 0.5;
        double bz = pos.getZ() + 0.5;
        double dx = bx - camX;
        double dy = by - camY;
        double dz = bz - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq <= MIN_CULL_DIST_SQ) {
            return true;
        }

        AABB box;
        if (renderer != null) {
            @SuppressWarnings("unchecked")
            BlockEntityRenderer<BlockEntity> typed = (BlockEntityRenderer<BlockEntity>) renderer;
            box = typed.getRenderBoundingBox(blockEntity);
        } else {
            box = new AABB(pos);
        }

        if (!isFiniteBoundedBox(box, 8.0)) {
            return true;
        }

        Frustum frustum = activeFrustum;
        if (doAggressiveFrustum && frustum != null && !frustum.isVisible(box)) {
            return false;
        }

        if (!doOcclusion || cameraInsideSolidBlock) {
            return true;
        }

        int maxDist = ZeroLagClientConfig.Cache.cullingMaxDistance;
        if (distSq > (double) maxDist * (double) maxDist) {
            return false;
        }

        ClientLevel level = activeLevel;
        if (level == null) {
            return true;
        }

        long frame = currentFrame;
        long key = pos.asLong();
        long packed;
        boolean needTrace = false;

        synchronized (BLOCK_ENTITY_CACHE_LOCK) {
            packed = BLOCK_ENTITY_CACHE.get(key);
            if (packed == -1L || (frame - (packed >>> 1)) >= effectiveTtlFrames) {
                needTrace = BLOCK_ENTITY_IN_FLIGHT.add(key);
            }
        }

        if (needTrace) {
            final double minX = box.minX;
            final double minY = box.minY;
            final double minZ = box.minZ;
            final double maxX = box.maxX;
            final double maxY = box.maxY;
            final double maxZ = box.maxZ;
            final double cX = camX;
            final double cY = camY;
            final double cZ = camZ;
            final int selfX = pos.getX();
            final int selfY = pos.getY();
            final int selfZ = pos.getZ();

            boolean submitted = submitRaytrace(() -> {
                try {
                    boolean visible = traceBoxVisibilityIgnoreBlock(
                            level, cX, cY, cZ, minX, minY, minZ, maxX, maxY, maxZ, selfX, selfY, selfZ
                    );
                    long result = (frame << 1) | (visible ? 1L : 0L);
                    synchronized (BLOCK_ENTITY_CACHE_LOCK) {
                        BLOCK_ENTITY_CACHE.put(key, result);
                    }
                } finally {
                    synchronized (BLOCK_ENTITY_CACHE_LOCK) {
                        BLOCK_ENTITY_IN_FLIGHT.remove(key);
                    }
                }
            });
            if (!submitted) {
                synchronized (BLOCK_ENTITY_CACHE_LOCK) {
                    BLOCK_ENTITY_IN_FLIGHT.remove(key);
                }
            }
        }

        if (packed == -1L) {
            return true;
        }
        return (packed & 1L) != 0L;
    }

    public static boolean isParticleBoxVisible(AABB box) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.cullingEnabled
                || !ZeroLagClientConfig.Cache.particleCulling
                || cameraInsideSolidBlock) {
            return true;
        }
        if (!isFiniteBoundedBox(box, 4.0)) {
            return true;
        }

        double tx = (box.minX + box.maxX) * 0.5;
        double ty = (box.minY + box.maxY) * 0.5;
        double tz = (box.minZ + box.maxZ) * 0.5;
        double dx = tx - camX;
        double dy = ty - camY;
        double dz = tz - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq <= MIN_CULL_DIST_SQ) {
            return true;
        }

        int maxDist = Math.min(96, ZeroLagClientConfig.Cache.cullingMaxDistance);
        if (distSq > (double) maxDist * (double) maxDist) {
            return false;
        }

        ClientLevel level = activeLevel;
        if (level == null) {
            return true;
        }

        return isRayUnoccluded(level, camX, camY, camZ, tx, ty, tz, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
    }

    private static boolean isFiniteBoundedBox(AABB box, double maxExtent) {
        if (!Double.isFinite(box.minX) || !Double.isFinite(box.maxX)
                || !Double.isFinite(box.minY) || !Double.isFinite(box.maxY)
                || !Double.isFinite(box.minZ) || !Double.isFinite(box.maxZ)) {
            return false;
        }
        return (box.maxX - box.minX) <= maxExtent
                && (box.maxY - box.minY) <= maxExtent
                && (box.maxZ - box.minZ) <= maxExtent;
    }

    private static boolean traceBoxVisibility(
            ClientLevel level,
            double camX, double camY, double camZ,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ
    ) {
        return traceBoxVisibilityIgnoreBlock(
                level, camX, camY, camZ, minX, minY, minZ, maxX, maxY, maxZ,
                Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE
        );
    }

    private static boolean traceBoxVisibilityIgnoreBlock(
            ClientLevel level,
            double camX, double camY, double camZ,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            int ignoreX, int ignoreY, int ignoreZ
    ) {
        double cx = (minX + maxX) * 0.5;
        double cy = (minY + maxY) * 0.5;
        double cz = (minZ + maxZ) * 0.5;
        if (isRayUnoccluded(level, camX, camY, camZ, cx, cy, cz, ignoreX, ignoreY, ignoreZ)) {
            return true;
        }

        // Inset slightly so bounding-box faces touching adjacent blocks don't clip falsely
        double x0 = Mth.lerp(0.1, minX, maxX);
        double x1 = Mth.lerp(0.9, minX, maxX);
        double y0 = Mth.lerp(0.1, minY, maxY);
        double y1 = Mth.lerp(0.9, minY, maxY);
        double z0 = Mth.lerp(0.1, minZ, maxZ);
        double z1 = Mth.lerp(0.9, minZ, maxZ);

        if (isRayUnoccluded(level, camX, camY, camZ, x0, y1, z0, ignoreX, ignoreY, ignoreZ)) return true;
        if (isRayUnoccluded(level, camX, camY, camZ, x1, y1, z0, ignoreX, ignoreY, ignoreZ)) return true;
        if (isRayUnoccluded(level, camX, camY, camZ, x0, y1, z1, ignoreX, ignoreY, ignoreZ)) return true;
        if (isRayUnoccluded(level, camX, camY, camZ, x1, y1, z1, ignoreX, ignoreY, ignoreZ)) return true;
        if (isRayUnoccluded(level, camX, camY, camZ, x0, y0, z0, ignoreX, ignoreY, ignoreZ)) return true;
        if (isRayUnoccluded(level, camX, camY, camZ, x1, y0, z0, ignoreX, ignoreY, ignoreZ)) return true;
        if (isRayUnoccluded(level, camX, camY, camZ, x0, y0, z1, ignoreX, ignoreY, ignoreZ)) return true;
        return isRayUnoccluded(level, camX, camY, camZ, x1, y0, z1, ignoreX, ignoreY, ignoreZ);
    }

    /**
     * Zero-allocation Amanatides-Woo 3D DDA traversal across loaded {@link ClientChunkCache} chunks.
     */
    private static boolean isRayUnoccluded(
            ClientLevel level,
            double startX, double startY, double startZ,
            double endX, double endY, double endZ,
            int ignoreX, int ignoreY, int ignoreZ
    ) {
        double dx = endX - startX;
        double dy = endY - startY;
        double dz = endZ - startZ;

        int x = Mth.floor(startX);
        int y = Mth.floor(startY);
        int z = Mth.floor(startZ);

        int endBlockX = Mth.floor(endX);
        int endBlockY = Mth.floor(endY);
        int endBlockZ = Mth.floor(endZ);

        if (x == endBlockX && y == endBlockY && z == endBlockZ) {
            return true;
        }

        int stepX = dx > 0.0 ? 1 : (dx < 0.0 ? -1 : 0);
        int stepY = dy > 0.0 ? 1 : (dy < 0.0 ? -1 : 0);
        int stepZ = dz > 0.0 ? 1 : (dz < 0.0 ? -1 : 0);

        double tDeltaX = stepX != 0 ? Math.abs(1.0 / dx) : Double.POSITIVE_INFINITY;
        double tDeltaY = stepY != 0 ? Math.abs(1.0 / dy) : Double.POSITIVE_INFINITY;
        double tDeltaZ = stepZ != 0 ? Math.abs(1.0 / dz) : Double.POSITIVE_INFINITY;

        double tMaxX = stepX > 0 ? ((x + 1.0 - startX) * tDeltaX) : (stepX < 0 ? ((startX - x) * tDeltaX) : Double.POSITIVE_INFINITY);
        double tMaxY = stepY > 0 ? ((y + 1.0 - startY) * tDeltaY) : (stepY < 0 ? ((startY - y) * tDeltaY) : Double.POSITIVE_INFINITY);
        double tMaxZ = stepZ > 0 ? ((z + 1.0 - startZ) * tDeltaZ) : (stepZ < 0 ? ((startZ - z) * tDeltaZ) : Double.POSITIVE_INFINITY);

        ClientChunkCache chunkSource = level.getChunkSource();
        int cachedChunkX = Integer.MIN_VALUE;
        int cachedChunkZ = Integer.MIN_VALUE;
        LevelChunk cachedChunk = null;
        int minBuildHeight = level.getMinBuildHeight();
        int maxBuildHeight = level.getMaxBuildHeight();

        int maxSteps = Math.min(512, Math.abs(endBlockX - x) + Math.abs(endBlockY - y) + Math.abs(endBlockZ - z) + 4);
        for (int step = 0; step < maxSteps; step++) {
            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    x += stepX;
                    tMaxX += tDeltaX;
                } else {
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else if (tMaxY < tMaxZ) {
                y += stepY;
                tMaxY += tDeltaY;
            } else {
                z += stepZ;
                tMaxZ += tDeltaZ;
            }

            if (x == endBlockX && y == endBlockY && z == endBlockZ) {
                return true;
            }
            if (y < minBuildHeight || y >= maxBuildHeight) {
                continue;
            }
            if (x == ignoreX && y == ignoreY && z == ignoreZ) {
                continue;
            }

            int cx = x >> 4;
            int cz = z >> 4;
            if (cx != cachedChunkX || cz != cachedChunkZ) {
                cachedChunkX = cx;
                cachedChunkZ = cz;
                cachedChunk = chunkSource.getChunkNow(cx, cz);
                if (cachedChunk == null) {
                    return true; // Unloaded chunk boundary: treat as visible
                }
            }

            if (isSolidOccluderInChunk(cachedChunk, x, y, z)) {
                return false;
            }
        }

        return true;
    }

    private static boolean isSolidOccluder(ClientLevel level, int x, int y, int z) {
        if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
            return false;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        return chunk != null && isSolidOccluderInChunk(chunk, x, y, z);
    }

    private static boolean isSolidOccluderInChunk(LevelChunk chunk, int x, int y, int z) {
        int sectionIdx = chunk.getSectionIndex(y);
        LevelChunkSection[] sections = chunk.getSections();
        if (sectionIdx < 0 || sectionIdx >= sections.length) {
            return false;
        }
        LevelChunkSection section = sections[sectionIdx];
        if (section == null || section.hasOnlyAir()) {
            return false;
        }
        BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
        return !state.isAir()
                && state.canOcclude()
                && !state.getBlock().hasDynamicShape()
                && state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static boolean submitRaytrace(Runnable task) {
        ExecutorService pool = getOrCreatePool();
        try {
            pool.execute(task);
            return true;
        } catch (Throwable rejected) {
            // Queue full under extreme mob density: caller clears IN_FLIGHT and leaves target visible
            return false;
        }
    }

    private static ExecutorService getOrCreatePool() {
        int desired = Math.max(1, Math.min(8, ZeroLagClientConfig.Cache.cullingRaytraceThreads));
        ExecutorService pool = raytracePool;
        if (pool != null && !pool.isShutdown() && configuredThreads == desired) {
            return pool;
        }
        synchronized (POOL_LOCK) {
            pool = raytracePool;
            if (pool != null && !pool.isShutdown() && configuredThreads == desired) {
                return pool;
            }
            if (pool != null) {
                pool.shutdown();
            }
            AtomicInteger id = new AtomicInteger(1);
            ThreadFactory factory = r -> {
                Thread thread = new Thread(r, "ZeroLag-Culler-" + id.getAndIncrement());
                thread.setDaemon(true);
                thread.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
                return thread;
            };
            ThreadPoolExecutor created = new ThreadPoolExecutor(
                    desired,
                    desired,
                    30L,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(MAX_PENDING_TASKS),
                    factory,
                    new ThreadPoolExecutor.AbortPolicy()
            );
            created.allowCoreThreadTimeOut(true);
            configuredThreads = desired;
            raytracePool = created;
            return created;
        }
    }

    public static void resetCache() {
        activeLevel = null;
        activeFrustum = null;
        currentFrame = 0L;
        synchronized (ENTITY_CACHE_LOCK) {
            ENTITY_CACHE.clear();
            ENTITY_IN_FLIGHT.clear();
        }
        synchronized (BLOCK_ENTITY_CACHE_LOCK) {
            BLOCK_ENTITY_CACHE.clear();
            BLOCK_ENTITY_IN_FLIGHT.clear();
        }
    }

    public static void shutdown() {
        resetCache();
        synchronized (POOL_LOCK) {
            ExecutorService pool = raytracePool;
            raytracePool = null;
            configuredThreads = -1;
            if (pool != null) {
                pool.shutdownNow();
            }
        }
    }
}
