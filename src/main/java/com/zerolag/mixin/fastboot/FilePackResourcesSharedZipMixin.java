package com.zerolag.mixin.fastboot;

import com.zerolag.ZeroLag;
import org.apache.commons.io.IOUtils;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.io.IOException;
import java.util.zip.ZipFile;

/**
 * Ensures lazy {@link ZipFile} initialization and closing inside
 * {@code FilePackResources$SharedZipFileAccess} are thread-safe when resource scanning runs in parallel.
 */
@Mixin(targets = "net.minecraft.server.packs.FilePackResources$SharedZipFileAccess")
public abstract class FilePackResourcesSharedZipMixin {
    @Shadow
    @Final
    File file;

    @Shadow
    @Nullable
    private ZipFile zipFile;

    @Shadow
    private boolean failedToLoad;

    @Inject(method = "getOrCreateZipFile", at = @At("HEAD"), cancellable = true)
    private void zerolag$synchronizedGetOrCreateZipFile(CallbackInfoReturnable<@Nullable ZipFile> cir) {
        synchronized (this) {
            if (this.failedToLoad) {
                cir.setReturnValue(null);
                return;
            }
            ZipFile existing = this.zipFile;
            if (existing != null) {
                cir.setReturnValue(existing);
                return;
            }
            try {
                ZipFile created = new ZipFile(this.file);
                this.zipFile = created;
                cir.setReturnValue(created);
            } catch (IOException ioexception) {
                ZeroLag.LOGGER.error("Failed to open pack {}", this.file, ioexception);
                this.failedToLoad = true;
                cir.setReturnValue(null);
            }
        }
    }

    @Inject(method = "close", at = @At("HEAD"), cancellable = true)
    private void zerolag$synchronizedClose(CallbackInfo ci) {
        synchronized (this) {
            if (this.zipFile != null) {
                IOUtils.closeQuietly(this.zipFile);
                this.zipFile = null;
            }
        }
        ci.cancel();
    }
}
