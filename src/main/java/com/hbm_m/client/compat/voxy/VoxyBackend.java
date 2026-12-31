package com.hbm_m.client.compat.voxy;

import com.hbm_m.client.render.far.DhDepthScope;
import com.hbm_m.client.render.far.FarTerrainBackend;
import com.hbm_m.client.render.far.LongRangeContext;
import com.hbm_m.client.render.far.LongRangeSpace;
import com.hbm_m.compat.voxy.VoxyCompat;
import com.hbm_m.config.ModClothConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector4fc;

/**
 * {@link FarTerrainBackend} adapter for Voxy (reflection-only, zero compile-time dependency).
 * Disabled by default on 1.20.1 Forge (see {@link com.hbm_m.compat.voxy.VoxyCompat}).
 */
@OnlyIn(Dist.CLIENT)
public final class VoxyBackend implements FarTerrainBackend {

    @Override
    public String id() {
        return "voxy";
    }

    @Override
    public boolean isActive() {
        return VoxyCompat.isModPresent()
                && ModClothConfig.get().enableDhRenderBridge
                && VoxyClientState.refreshAndCheckActive();
    }

    @Override
    public float splitDistanceBlocks() {
        return LongRangeSpace.vanillaFarPlane();
    }

    @Override
    public int depthTextureId() {
        return VoxyClientState.depthTextureId();
    }

    @Override
    public Vector4fc depthRow() {
        return VoxyClientState.depthRow();
    }

    @Override
    public float nearPlane() {
        return VoxyClientState.nearPlane();
    }

    @Override
    public float farPlane() {
        return VoxyClientState.farPlane();
    }

    @Override
    public boolean reverseZ() {
        return VoxyClientState.reverseZ();
    }

    @Override
    public boolean zeroToOne() {
        return VoxyClientState.zeroToOne();
    }

    @Override
    public float fadeMaskDist() {
        return 0.0F;
    }

    @Override
    public int detailLevelAt(double effectiveDistanceBlocks) {
        if (effectiveDistanceBlocks <= 192.0) return 0;
        int level = (int) Math.floor(Math.log(effectiveDistanceBlocks / 192.0) / Math.log(2.0));
        return Math.max(0, Math.min(4, level));
    }

    @Override
    public void beginFarDepthPass(LongRangeContext ctx) {
        DhDepthScope.beginFarDepth(this);
    }

    @Override
    public void endFarDepthPass() {
        DhDepthScope.endFarDepth();
    }
}
