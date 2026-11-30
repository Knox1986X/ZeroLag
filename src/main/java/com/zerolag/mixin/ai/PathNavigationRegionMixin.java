package com.zerolag.mixin.ai;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.module.ai.PathNavigationRegionAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Supplier;

/**
 * Eliminates repeated {@link EmptyLevelChunk} allocations during out-of-region pathfinding lookups
 * and protects {@code LevelChunk.blockEntities} from off-thread reads during async pathfinding.
 */
@Mixin(PathNavigationRegion.class)
public abstract class PathNavigationRegionMixin implements PathNavigationRegionAccess {
    @Shadow
    @Final
    private Supplier<Holder<Biome>> plains;

    @Unique
    private final Thread zerolag$ownerThread = Thread.currentThread();

    @Unique
    private EmptyLevelChunk zerolag$cachedEmptyChunk;

    @Override
    public void zerolag$prepareForAsync() {
        this.plains.get();
    }

    @Redirect(
            method = "getChunk(II)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At(
                    value = "NEW",
                    target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/core/Holder;)Lnet/minecraft/world/level/chunk/EmptyLevelChunk;"
            )
    )
    private EmptyLevelChunk zerolag$reuseEmptyChunk(Level level, ChunkPos pos, Holder<Biome> plainsBiome) {
        if (!ZeroLagCommonConfig.Cache.enabled
                || !ZeroLagCommonConfig.Cache.aiEnabled) {
            return new EmptyLevelChunk(level, pos, plainsBiome);
        }
        EmptyLevelChunk cached = this.zerolag$cachedEmptyChunk;
        if (cached == null) {
            cached = new EmptyLevelChunk(level, ChunkPos.ZERO, plainsBiome);
            this.zerolag$cachedEmptyChunk = cached;
        }
        return cached;
    }

    @Inject(method = "getBlockEntity", at = @At("HEAD"), cancellable = true)
    private void zerolag$guardAsyncBlockEntityRead(BlockPos pos, CallbackInfoReturnable<?> cir) {
        if (Thread.currentThread() != this.zerolag$ownerThread) {
            // LevelChunk#blockEntities is a non-thread-safe HashMap; skip off-thread reads safely.
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "getProfiler", at = @At("HEAD"), cancellable = true)
    private void zerolag$guardAsyncProfiler(CallbackInfoReturnable<ProfilerFiller> cir) {
        if (Thread.currentThread() != this.zerolag$ownerThread) {
            // Server/client active profilers are single-threaded; return InactiveProfiler on worker threads.
            cir.setReturnValue(InactiveProfiler.INSTANCE);
        }
    }
}
