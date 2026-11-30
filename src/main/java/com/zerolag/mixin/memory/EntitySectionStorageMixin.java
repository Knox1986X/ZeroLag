package com.zerolag.mixin.memory;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSortedSet;
import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.LongStream;

/**
 * Eliminates empty-storage subset/iterator allocations and replaces boxed stream chains inside
 * {@link EntitySectionStorage} with primitive FastUtil iteration.
 */
@Mixin(EntitySectionStorage.class)
public abstract class EntitySectionStorageMixin<T extends EntityAccess> {
    @Shadow
    @Final
    private Long2ObjectMap<EntitySection<T>> sections;

    @Shadow
    private LongSortedSet getChunkSections(int x, int z) {
        throw new AssertionError();
    }

    @Inject(method = "forEachAccessibleNonEmptySection", at = @At("HEAD"), cancellable = true)
    private void zerolag$fastExitWhenEmpty(AABB aabb, AbortableIterationConsumer<EntitySection<T>> consumer, CallbackInfo ci) {
        if (this.sections.isEmpty()
                && ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.memoryEnabled
                && ZeroLagCommonConfig.Cache.memoryOptimizeCollectionsAndStreams) {
            ZeroLagMetrics.recordAllocationSaved();
            ci.cancel();
        }
    }

    @Inject(method = "getExistingSectionPositionsInChunk", at = @At("HEAD"), cancellable = true)
    private void zerolag$fastSingleOrEmptySectionStream(long chunkPosLong, CallbackInfoReturnable<LongStream> cir) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.memoryEnabled
                || !ZeroLagCommonConfig.Cache.memoryOptimizeCollectionsAndStreams) {
            return;
        }
        int cx = ChunkPos.getX(chunkPosLong);
        int cz = ChunkPos.getZ(chunkPosLong);
        LongSortedSet set = this.getChunkSections(cx, cz);
        int size = set.size();
        if (size == 0) {
            ZeroLagMetrics.recordAllocationSaved();
            cir.setReturnValue(LongStream.empty());
        } else if (size == 1) {
            ZeroLagMetrics.recordAllocationSaved();
            cir.setReturnValue(LongStream.of(set.firstLong()));
        }
    }

    @Inject(method = "getAllChunksWithExistingSections", at = @At("HEAD"), cancellable = true)
    private void zerolag$primitiveAllChunkSet(CallbackInfoReturnable<LongSet> cir) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.memoryEnabled
                || !ZeroLagCommonConfig.Cache.memoryOptimizeCollectionsAndStreams) {
            return;
        }
        int totalSections = this.sections.size();
        if (totalSections == 0) {
            ZeroLagMetrics.recordAllocationSaved();
            cir.setReturnValue(new LongOpenHashSet(4));
            return;
        }
        LongOpenHashSet result = new LongOpenHashSet(Math.max(16, totalSections >>> 1));
        LongIterator it = this.sections.keySet().iterator();
        while (it.hasNext()) {
            long secLong = it.nextLong();
            result.add(ChunkPos.asLong(SectionPos.x(secLong), SectionPos.z(secLong)));
        }
        ZeroLagMetrics.recordAllocationSaved();
        cir.setReturnValue(result);
    }
}
