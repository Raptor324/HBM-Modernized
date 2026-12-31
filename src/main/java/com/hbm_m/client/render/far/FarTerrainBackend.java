package com.hbm_m.client.render.far;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * Pluggable backend for distant-terrain / LOD rendering mods (e.g., Distant Horizons,
 * Voxy, etc.). {@link LongRangePipeline}, {@link LongRangeSpace}, and
 * {@code RawScreenSpaceLight} interact only with this interface and have no direct
 * dependency on any specific LOD mod.
 */
@OnlyIn(Dist.CLIENT)
public interface FarTerrainBackend {

    Vector4fc ZERO_ROW = new Vector4f();

    /** Stable identifier for this backend (e.g. {@code "distant_horizons"}, {@code "voxy"}). */
    String id();

    /** Returns {@code true} if this backend is actively rendering far terrain for the current frame. */
    boolean isActive();

    /**
     * Near/far bucket split distance in blocks (typically the vanilla chunk geometry boundary).
     * Objects farther than this distance render in the far pass against this backend's depth.
     */
    float splitDistanceBlocks();

    /**
     * Returns an extended projection matrix covering this backend's far plane while
     * preserving the frame's X, Y, and W (FOV, view bob, zoom, roll).
     */
    default Matrix4f extendedProjection(Matrix4fc frameProjection) {
        return LongRangeSpace.extendedProjection(frameProjection);
    }

    /** Active OpenGL LOD depth texture ID, or {@code -1} if unavailable. */
    default int depthTextureId() { return -1; }

    /** Row 3 of {@code inverse(lodProjection)} mapping {@code (ndc, 1)} to {@code 1 / clipW}. */
    default Vector4fc depthRow() { return ZERO_ROW; }

    /** LOD projection near clip plane (blocks). */
    default float nearPlane() { return 0.05F; }

    /** LOD projection far clip plane (blocks). */
    default float farPlane() { return 4096.0F; }

    /** Whether the LOD depth texture uses reverse-Z (near=1, sky=0). */
    default boolean reverseZ() { return false; }

    /** Whether the LOD depth texture uses {@code [0, 1]} NDC Z instead of {@code [-1, 1]}. */
    default boolean zeroToOne() { return false; }

    /** Lower bound (blocks) of valid LOD depth (e.g. DH dither-fade ring), or {@code 0} if none. */
    default float fadeMaskDist() { return 0.0F; }

    /**
     * Returns the terrain LOD mip/detail level at the given zoom-adjusted distance in blocks:
     * {@code 0} = 1x1 block detail, {@code 1} = 2x2 blocks, {@code 2} = 4x4 blocks, etc.
     */
    default int detailLevelAt(double effectiveDistanceBlocks) { return 0; }

    /**
     * Prepares the active framebuffer's depth buffer for the far pass (for example,
     * copying the backend's LOD depth into the active FBO). Always paired with
     * {@link #endFarDepthPass()} in a {@code finally} block.
     */
    void beginFarDepthPass(LongRangeContext ctx);

    /** Restores clean vanilla depth after the far pass completes. */
    void endFarDepthPass();
}
