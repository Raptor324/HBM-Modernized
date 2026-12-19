package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntityNasamsRadar;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** NASAMS-3-Radar: die Antenne dreht sich, solange das Radar sucht. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public class NasamsRadarRenderer extends VehicleRenderer<EntityNasamsRadar> {

    private static final String MODEL = "nasams3_radar";
    private static final ObjAtlasMesh BODY = mesh(MODEL, "body");
    private static final ObjAtlasMesh RADAR = mesh(MODEL, "radar");
    private static final WheelSet WHEELS = new WheelSet(MODEL, new double[] {-1.68D, 1.92D}, new float[] {0.0F, 1.0F}, 0.83D, 0.445D);

    public NasamsRadarRenderer(EntityRendererProvider.Context context) {
        super(context, MODEL);
    }

    @Override
    protected float roll(EntityNasamsRadar vehicle, float partialTick) {
        return vehicle.getRoll();
    }

    @Override
    protected void drawParts(EntityNasamsRadar vehicle, float partialTick, Brush brush) {
        brush.draw(BODY);
        WHEELS.draw(vehicle, partialTick, 0.0D, brush);
        brush.pose().pushPose();
        brush.yaw(0.0D, EntityNasamsRadar.RADAR_Z, vehicle.getRadarAngle(partialTick));
        brush.draw(RADAR);
        brush.pose().popPose();
    }
}
