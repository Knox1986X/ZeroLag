package com.zerolag.mixin.network;

import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.core.ZeroLagMetrics;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Eliminates redundant zero-delta keepalive {@link ClientboundMoveEntityPacket.Pos} broadcasts
 * on stationary entities and avoids empty passenger stream allocations.
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {
    @Shadow
    private boolean wasOnGround;

    @SuppressWarnings("unchecked")
    @Redirect(
            method = "sendChanges",
            at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V")
    )
    private void zerolag$skipZeroDeltaPositionKeepalive(Consumer<Object> consumer, Object packet) {
        if (ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.networkEnabled
                && ZeroLagCommonConfig.Cache.networkDeduplicateEntityTrackers
                && packet instanceof ClientboundMoveEntityPacket.Pos movePos
                && movePos.getXa() == 0
                && movePos.getYa() == 0
                && movePos.getZa() == 0
                && movePos.isOnGround() == this.wasOnGround) {
            ZeroLagMetrics.recordTrackerPacketDeduplicated();
            return;
        }
        consumer.accept(packet);
    }

    @Inject(method = "removedPassengers", at = @At("HEAD"), cancellable = true)
    private static void zerolag$emptyRemovedPassengers(
            List<Entity> current,
            List<Entity> previous,
            CallbackInfoReturnable<Stream<Entity>> cir
    ) {
        if (previous.isEmpty()
                && ZeroLagCommonConfig.Cache.enabled
                && ZeroLagCommonConfig.Cache.networkEnabled) {
            ZeroLagMetrics.recordAllocationSaved();
            cir.setReturnValue(Stream.empty());
        }
    }
}
