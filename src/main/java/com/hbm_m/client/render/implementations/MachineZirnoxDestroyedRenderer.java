package com.hbm_m.client.render.implementations;

import com.hbm_m.block.machines.MachineZirnoxDestroyedBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineZirnoxDestroyedBlockEntity;
import com.hbm_m.client.render.LegacyAnimator;
import com.hbm_m.client.render.machine.MachineRenderers;
import com.hbm_m.util.MultipartFacingTransforms;

/**
 * Destroyed ZIRNOX on the {@link MachineRenderers} factory - port of 1.7.10
 * {@code RenderZirnoxDestroyed}: a single static part "Plane"
 * ({@code o Plane} in zirnox_destroyed.obj), no animation.
 * <ul>
 *   <li>FACING rotation follows the original table (metadata-10): N -&gt; 90, S -&gt; 270,
 *       W -&gt; 180, E -&gt; 0;</li>
 *   <li>Invariant: the model JSON uses the repo-wide root transform
 *       {@code origin: corner, T(0.5,0,0.5), R(0,90,0)} (matching intact zirnox), so the
 *       block transform applies {@code T(0.5,0,0.5) * R(legacy) * T(-0.5,0,-0.5)}, yielding
 *       {@code T(0.5,0,0.5) * R(90+legacy)} to match the legacy TESR math.</li>
 * </ul>
 * Culling bounds come from {@code getRenderBoundingBox()} in
 * {@link MachineZirnoxDestroyedBlockEntity} (debris sticks out beyond 5x5x2).
 */
public final class MachineZirnoxDestroyedRenderer {

    public static void register() {
        MachineRenderers.machine("zirnox_destroyed", ModBlockEntities.ZIRNOX_DESTROYED_BE.get(),
                MachineZirnoxDestroyedBlockEntity.class)
            .part("Plane")
            .blockTransform(MachineZirnoxDestroyedRenderer::applyBlockTransform)
            .register();
    }

    private MachineZirnoxDestroyedRenderer() {}

    private static void applyBlockTransform(MachineZirnoxDestroyedBlockEntity be, LegacyAnimator animator) {
        // Standard pattern (crystallizer): the JSON root transform T(0.5,0,0.5)*R(90)
        // is baked into the part quads, so the facing yaw goes in the middle.
        animator.translate(0.5, 0.0, 0.5);
        animator.rotate(MultipartFacingTransforms.legacyFacingRotationYDegrees(
                be.getBlockState().getValue(MachineZirnoxDestroyedBlock.FACING)), 0, 1, 0);
        // Cancel the extra local Z block introduced by the baked quarter-turn.
        animator.translate(-0.5f, 0.0f, -1.5f);
    }
}
