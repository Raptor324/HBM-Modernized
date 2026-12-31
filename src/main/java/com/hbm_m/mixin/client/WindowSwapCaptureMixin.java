package com.hbm_m.mixin.client;

import com.hbm_m.client.render.debug.NucleusFrameCapture;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Diagnostic hook for NucleusFrameCapture: samples FBO=0 (GL_BACK) right before
 * glfwSwapBuffers and finalizes the active F9 frame capture report.
 */
@Mixin(Window.class)
public class WindowSwapCaptureMixin {

    @Inject(require = 0, method = "updateDisplay()V", at = @At("HEAD"))
    private void hbm_m$onSwapBuffersPre(CallbackInfo ci) {
        if (NucleusFrameCapture.isCapturing()) {
            NucleusFrameCapture.onSwapBuffersPre();
        }
    }
}
