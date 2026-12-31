package com.hbm_m.client.render;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;

/**
 * Per-render-frame lightmap update guard. {@link net.minecraft.client.renderer.LightTexture#updateLightTexture}
 * is expensive when invoked from every {@link SingleMeshVboRenderer#prepareBlockLitSamplers} /
 * instanced draw; call {@link #ensureLightTextureUpdated()} at most once per client render frame.
 */

@OnlyIn(Dist.CLIENT)

public final class RenderFrameLight {

    private static int frameSerial;
    private static int lastUpdatedFrame = -1;
    private static boolean updatedBeforeFrameStart;

    private RenderFrameLight() {}

    /**
     * Called from {@code LightTextureMixin} when {@code LightTexture.updateLightTexture}
     * runs (normally at the start of vanilla {@code GameRenderer.renderLevel}).
     */
    public static void markUpdated() {
        updatedBeforeFrameStart = true;
        lastUpdatedFrame = frameSerial;
    }

    /** Start of a new client render frame (before block-entity BER pass). */
    public static void onFrameStart() {
        frameSerial++;
        if (updatedBeforeFrameStart) {
            lastUpdatedFrame = frameSerial;
            updatedBeforeFrameStart = false;
        }
    }

    /** Updates the dynamic lightmap texture once per {@link #onFrameStart} frame if not already updated. */
    public static void ensureLightTextureUpdated() {
        if (lastUpdatedFrame == frameSerial) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer != null) {
            mc.gameRenderer.lightTexture().updateLightTexture(com.hbm_m.platform.RenderHooks.getPartialTickRaw());
        }
        lastUpdatedFrame = frameSerial;
        updatedBeforeFrameStart = false;
    }
}
