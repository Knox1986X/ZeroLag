package com.zerolag.mixin.render;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.client.renderer.SectionBufferBuilderPool;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.util.thread.ProcessorMailbox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Queue;
import java.util.concurrent.PriorityBlockingQueue;

/**
 * Improves asynchronous chunk section meshing throughput and prioritizes near-camera rebuilds.
 */
@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherMixin {
    private static final int BOOSTED_HIGH_PRIORITY_QUOTA = 6;

    @Shadow
    @Final
    private PriorityBlockingQueue<?> toBatchHighPriority;

    @Shadow
    @Final
    private Queue<?> toBatchLowPriority;

    @Shadow
    private int highPriorityQuota;

    @Shadow
    @Final
    private SectionBufferBuilderPool bufferPool;

    @Shadow
    private volatile boolean closed;

    @Shadow
    @Final
    private ProcessorMailbox<Runnable> mailbox;

    @Shadow
    private void runTask() {
        throw new AssertionError();
    }

    @Inject(method = "runTask", at = @At("TAIL"))
    private void zerolag$saturateAsyncWorkers(CallbackInfo ci) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.renderEnabled
                || !ZeroLagClientConfig.Cache.asyncChunkMeshing) {
            return;
        }
        if (!this.closed
                && !this.bufferPool.isEmpty()
                && (!this.toBatchHighPriority.isEmpty() || !this.toBatchLowPriority.isEmpty())) {
            ZeroLagMetrics.recordChunkMeshOptimized();
            this.mailbox.tell(this::runTask);
        }
    }

    @Inject(method = "pollTask", at = @At("RETURN"))
    private void zerolag$boostHighPriorityQuota(CallbackInfoReturnable<?> cir) {
        if (!ZeroLagClientConfig.Cache.enabled
                || !ZeroLagClientConfig.Cache.renderEnabled
                || !ZeroLagClientConfig.Cache.asyncChunkMeshing) {
            return;
        }
        if (this.highPriorityQuota == 2 && !this.toBatchHighPriority.isEmpty()) {
            this.highPriorityQuota = BOOSTED_HIGH_PRIORITY_QUOTA;
            ZeroLagMetrics.recordChunkMeshOptimized();
        }
    }
}
