package com.hbm_m.client.render.implementations;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineWoodBurnerBlockEntity;
import com.hbm_m.client.render.machine.MachineRenderers;

/**
 * Nucleus renderer for Wood Burner ({@code machine_wood_burner}),
 * 1:1 port of 1.7.10 {@code RenderWoodBurner}.
 */
public final class MachineWoodBurnerRenderer {

    private MachineWoodBurnerRenderer() {}

    public static void register() {
        MachineRenderers.machine("wood_burner", ModBlockEntities.WOOD_BURNER_BE.get(),
                MachineWoodBurnerBlockEntity.class)
            .part("Cylinder")
            .blockTransform((be, animator) -> {
                animator.translate(0.5, 0.0, 0.5);
                switch (ObjBerHelper.facing(be)) {
                    case NORTH -> animator.rotate(180, 0, 1, 0);
                    case WEST  -> animator.rotate(270, 0, 1, 0);
                    case SOUTH -> {}
                    case EAST  -> animator.rotate(90, 0, 1, 0);
                    default    -> {}
                }
                animator.translate(-0.5, 0.0, -0.5);
            })
            .facing(ObjBerHelper::facing)
            .viewDistance(256)
            .itemParts("Cylinder")
            .register();
    }
}
