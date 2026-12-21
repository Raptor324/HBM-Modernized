package com.hbm_m.mixin.client;

import com.hbm_m.client.render.debug.NucleusFrameCapture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Diagnostic hook for NucleusFrameCapture: records GL state before and after
 * RenderTarget._blitToScreen and samples FBO=0 (GL_BACK) when F9 capture is active.
 */
@Mixin(RenderTarget.class)
public class RenderTargetBlitCaptureMixin {

    @Inject(require = 0, method = "_blitToScreen(IIZ)V", at = @At("HEAD"))
    private void hbm_m$onBlitToScreenPre(int width, int height, boolean disableBlend, CallbackInfo ci) {
        if (NucleusFrameCapture.isCapturing()) {
            NucleusFrameCapture.onBlitToScreen((RenderTarget) (Object) this, width, height, disableBlend, false);
        }
    }

    @Inject(require = 0, method = "_blitToScreen(IIZ)V", at = @At("RETURN"))
    private void hbm_m$onBlitToScreenPost(int width, int height, boolean disableBlend, CallbackInfo ci) {
        if (NucleusFrameCapture.isCapturing()) {
            NucleusFrameCapture.onBlitToScreen((RenderTarget) (Object) this, width, height, disableBlend, true);
        }
    }
}
