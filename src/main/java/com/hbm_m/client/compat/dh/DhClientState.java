package com.hbm_m.client.compat.dh;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

import com.hbm_m.compat.dh.DhCompat;

/**
 * Frame-local Distant Horizons rendering state.
 * Populated by {@link DhRenderBridge} before DH composites into the main FBO,
 * and consumed by {@code LongRangePipeline} / {@code DhDepthScope} / {@code RawScreenSpaceLight}
 * to decode DH's {@code DEPTH32F} texture and determine whether DH is active this frame.
 */
@OnlyIn(Dist.CLIENT)
public final class DhClientState {

    private static final org.joml.Vector4f depthRow = new org.joml.Vector4f();
    private static final Matrix4f depthProjection = new Matrix4f();
    private static volatile float dhFadeMaskDist = -1.0F;

    public static org.joml.Vector4fc depthRow() { return depthRow; }
    /** Cached per-frame upper bound of DH's dither-fade ring, or {@code < 0} if unset. */
    public static float dhFadeMaskDist() { return dhFadeMaskDist; }
    /** DH projection clip planes (blocks) used to linearize {@code DEPTH32F} in {@link DhDepthCopy}. */
    private static volatile float dhNear = 0.05F;
    private static volatile float dhFar = 4096.0F;
    // Depth clear convention for the active render definition.
    private static volatile boolean dhReverseZ = false;
    private static volatile boolean dhZeroToOne = false;
    /** Timestamp of the last real DH frame to expire state if DH stops rendering while installed. */
    private static volatile long lastBridgeMs = 0;
    /** True if DH rendered in the current frame; prevents mid-frame expiry during lag spikes. */
    private static volatile boolean renderedThisFrame = false;
    // Cached DH horizontal quality settings (from DhApi.Delayed.configs.graphics()).
    private static volatile double detailDropOffUnitBlocks = 192.0; // MEDIUM default (12 * 16)
    private static volatile double detailDropOffLogBase = Math.log(2.0);
    private static volatile int maxHorizontalDetailLevel = 0;

    private DhClientState() {}

    /** Called from DhRenderBridge before DH composites LOD color into the main FBO. */
    public static void recordFrame(Matrix4f proj, float near, float far, boolean reverseDepth,
                                   boolean zeroToOne, float fadeMaskDist) {
        dhReverseZ = reverseDepth;
        dhZeroToOne = zeroToOne;
        dhFadeMaskDist = fadeMaskDist;
        depthRow.zero();
        if (proj != null && near > 0.0F && far > near) {
            dhNear = near;
            dhFar = far;
            // For either depth convention, row 3 maps (ndc, 1) to 1 / clipW.
            depthProjection.set(proj).invert().getRow(3, depthRow);
            if (!depthRow.isFinite()) depthRow.zero();
        }
        renderedThisFrame = true;
        lastBridgeMs = System.currentTimeMillis();
    }

    /** Called at AFTER_LEVEL to age the per-frame flag. */
    public static void onAfterLevel() {
        renderedThisFrame = false;
    }

    public static boolean isActive() {
        if (!DhCompat.isModPresent()) return false;
        // Consider DH active if it rendered this frame or within the last 500 ms.
        return renderedThisFrame || (System.currentTimeMillis() - lastBridgeMs < 500);
    }

    public static float dhNear() { return dhNear; }

    public static float dhFar() { return dhFar; }

    /** Returns {@code true} if the DH frame uses reverse-Z depth (near=1, sky=0; DH 3.3.1+). */
    public static boolean dhReverseZ() { return dhReverseZ; }

    /** Returns {@code true} if the DH frame uses [0, 1] clip Z range (e.g. Blaze render definition). */
    public static boolean dhZeroToOne() { return dhZeroToOne; }

    /** Updates cached DH horizontal quality parameters (matches LodQuadTree detail-level math). */
    public static void recordQualityConfig(double dropOffUnitBlocks, double quadraticBase, int maxDetailLevel) {
        if (dropOffUnitBlocks > 1.0 && quadraticBase > 1.01) {
            detailDropOffUnitBlocks = dropOffUnitBlocks;
            detailDropOffLogBase = Math.log(quadraticBase);
            maxHorizontalDetailLevel = Math.max(0, Math.min(6, maxDetailLevel));
        }
    }

    /**
     * Computes DH's expected mip/detail level at a zoom-adjusted distance in blocks
     * (0 = 1x1 block, 1 = 2x2 blocks, 2 = 4x4 blocks, ...).
     */
    public static int detailLevelAt(double effectiveDistanceBlocks) {
        double unit = detailDropOffUnitBlocks;
        double logBase = detailDropOffLogBase;
        if (unit <= 1.0 || logBase <= 0.0) return maxHorizontalDetailLevel;
        int level = (int) Math.floor(Math.log(Math.max(effectiveDistanceBlocks, 1.0) / unit) / logBase);
        return Math.max(maxHorizontalDetailLevel, Math.min(6, level));
    }
}
