package com.hbm_m.client.compat.dh;

import com.hbm_m.client.render.far.DhDepthScope;
import com.hbm_m.client.render.far.FarTerrainBackend;
import com.hbm_m.client.render.far.LongRangeContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * {@link FarTerrainBackend} adapter for Distant Horizons.
 * Safe to load even when DH is absent (does not reference DH API classes directly).
 */
@OnlyIn(Dist.CLIENT)
public final class DistantHorizonsBackend implements FarTerrainBackend {

    @Override
    public String id() {
        return "distant_horizons";
    }

    @Override
    public boolean isActive() {
        return DhClientState.isActive();
    }

    @Override
    public float splitDistanceBlocks() {
        return DhOcclusionGpu.vanillaFarPlane();
    }

    @Override
    public int depthTextureId() {
        return DhOcclusionGpu.getDhActiveDepthTextureId();
    }

    @Override
    public org.joml.Vector4fc depthRow() {
        return DhClientState.depthRow();
    }

    @Override
    public float nearPlane() {
        return DhClientState.dhNear();
    }

    @Override
    public float farPlane() {
        return DhClientState.dhFar();
    }

    @Override
    public boolean reverseZ() {
        return DhClientState.dhReverseZ();
    }

    @Override
    public boolean zeroToOne() {
        return DhClientState.dhZeroToOne();
    }

    @Override
    public float fadeMaskDist() {
        return DhOcclusionGpu.ditherFadeMaskDistance();
    }

    @Override
    public int detailLevelAt(double effectiveDistanceBlocks) {
        return DhClientState.detailLevelAt(effectiveDistanceBlocks);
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
