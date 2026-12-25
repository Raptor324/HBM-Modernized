package com.hbm_m.client.render.far;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Extension point for any long-range renderer (3D meshes or particle engines)
 * that participates in {@link LongRangePipeline} with automatic Distant Horizons
 * LOD depth occlusion, Iris/Oculus compatibility, and non-DH virtualization.
 *
 * <p>To add a new DH-compatible 3D object or effect, implement this interface
 * and register it via {@link LongRangePipeline#register(LongRangeRenderLayer)}.</p>
 */
@OnlyIn(Dist.CLIENT)
public interface LongRangeRenderLayer {

    enum Phase {
        /** Depth-writing 3D meshes (drawn before translucent particles). */
        OPAQUE_MESH,
        /** Translucent / additive particles and billboards (drawn after meshes). */
        TRANSLUCENT_PARTICLE
    }

    Phase phase();

    /** Fast check used for the empty-frame early-exit guard. */
    boolean hasAnyContent();

    /**
     * Fast check used to gate the DH depth copy pass: returns {@code true} if this
     * layer has at least one item in the requested distance bucket ({@code far=true}
     * means beyond {@code ctx.splitDist()}).
     */
    boolean hasContentInBucket(LongRangeContext ctx, boolean far);

    /**
     * Renders this layer. When {@code ctx.isFiltered()} is {@code true}, only render
     * items in the {@code far} bucket; otherwise render all items.
     */
    void render(LongRangeContext ctx, boolean far);

    /**
     * Whether this layer's custom shaders should run inside {@code NtDirectPass}
     * (required for mod-owned core shaders like {@code nuke_cloud}/{@code nuke_add}
     * under Iris/Oculus).
     */
    default boolean usesNtDirectPass() {
        return false;
    }

    /** Optional post-pass drawn after depth restoration (e.g., blinding nuke flash). */
    default void renderPostFlash(LongRangeContext ctx) {}

    /** Optional screen-space coverage mask capture after each bucket pass. */
    default void captureMask(LongRangeContext ctx, boolean filtered, boolean far) {}
}
