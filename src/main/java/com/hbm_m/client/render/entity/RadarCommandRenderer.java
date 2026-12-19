package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntityRadarCommand;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** Radar-Kommandofahrzeug: Teleskopmast mit drehender Antenne und klappbare Startzellen. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public class RadarCommandRenderer extends VehicleRenderer<EntityRadarCommand> {

    private static final String MODEL = "mobile_radar_command_vehicle";
    private static final ObjAtlasMesh BODY = mesh(MODEL, "body");
    private static final ObjAtlasMesh LEGS = mesh(MODEL, "legs");
    private static final ObjAtlasMesh CELLS = mesh(MODEL, "cells");
    private static final ObjAtlasMesh MAST = mesh(MODEL, "mast");
    private static final ObjAtlasMesh ANTENNA = mesh(MODEL, "antenna");
    private static final WheelSet WHEELS = new WheelSet(MODEL, new double[] {-2.75D, -1.5D, 2.45D, 4.25D},
            new float[] {0.0F, 0.0F, 0.6F, 1.0F}, 1.2D, 0.555D);
    private static final double LEG_TRAVEL = 0.35D;

    public RadarCommandRenderer(EntityRendererProvider.Context context) {
        super(context, MODEL);
    }

    @Override
    protected float roll(EntityRadarCommand vehicle, float partialTick) {
        return vehicle.getRoll();
    }

    @Override
    protected void drawParts(EntityRadarCommand vehicle, float partialTick, Brush brush) {
        float stowed = 1.0F - vehicle.getDeployment(partialTick);
        brush.draw(BODY);
        WHEELS.draw(vehicle, partialTick, 0.0D, brush);
        brush.pose().pushPose();
        brush.pose().translate(0.0D, stowed * LEG_TRAVEL, 0.0D);
        brush.draw(LEGS);
        brush.pose().popPose();

        brush.pose().pushPose();
        brush.pitch(EntityRadarCommand.CELL_HINGE_Y, EntityRadarCommand.CELL_HINGE_Z, stowed * 90.0F);
        brush.draw(CELLS);
        brush.pose().popPose();

        brush.pose().pushPose();
        brush.pose().translate(0.0D, -stowed * EntityRadarCommand.MAST_TRAVEL, 0.0D);
        brush.draw(MAST);
        brush.yaw(0.0D, EntityRadarCommand.ANTENNA_Z, vehicle.getAntenna(partialTick));
        brush.draw(ANTENNA);
        brush.pose().popPose();
    }
}
