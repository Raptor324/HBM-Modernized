package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntityDesertDefender;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** Desert Defender: die Startrohre liegen zum Fahren auf dem Dach und richten sich in Stellung auf. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public class DesertDefenderRenderer extends VehicleRenderer<EntityDesertDefender> {

    private static final String MODEL = "desert_defender";
    private static final ObjAtlasMesh BODY = mesh(MODEL, "body");
    private static final ObjAtlasMesh LEGS = mesh(MODEL, "legs");
    private static final ObjAtlasMesh TUBES = mesh(MODEL, "tubes");
    private static final WheelSet WHEELS = new WheelSet(MODEL, new double[] {-3.6D, -1.83D, 1.07D, 3.05D},
            new float[] {0.0F, 0.0F, 0.6F, 1.0F}, 1.15D, 0.75D);
    private static final double LEG_TRAVEL = 0.4D;

    public DesertDefenderRenderer(EntityRendererProvider.Context context) {
        super(context, MODEL);
    }

    @Override
    protected float roll(EntityDesertDefender vehicle, float partialTick) {
        return vehicle.getRoll();
    }

    @Override
    protected void drawParts(EntityDesertDefender vehicle, float partialTick, Brush brush) {
        float stowed = 1.0F - vehicle.getDeployment(partialTick);
        brush.draw(BODY);
        WHEELS.draw(vehicle, partialTick, 0.0D, brush);
        brush.pose().pushPose();
        brush.pose().translate(0.0D, stowed * LEG_TRAVEL, 0.0D);
        brush.draw(LEGS);
        brush.pose().popPose();

        brush.pose().pushPose();
        brush.pose().translate(0.0D, 0.0D, stowed * EntityDesertDefender.STOW_SHIFT);
        brush.pitch(EntityDesertDefender.HINGE_Y, EntityDesertDefender.HINGE_Z, stowed * EntityDesertDefender.STOW_ANGLE);
        brush.draw(TUBES);
        brush.pose().popPose();
    }
}
