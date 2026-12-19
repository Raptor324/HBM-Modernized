package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntityNasamsLauncher;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** NASAMS-3-Werfer: Stuetzen, Drehkranz und Startbehaelter. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public class NasamsLauncherRenderer extends VehicleRenderer<EntityNasamsLauncher> {

    private static final String MODEL = "nasams3_launcher";
    private static final ObjAtlasMesh BODY = mesh(MODEL, "body");
    private static final ObjAtlasMesh LEGS = mesh(MODEL, "legs");
    private static final ObjAtlasMesh TURNTABLE = mesh(MODEL, "turntable");
    private static final ObjAtlasMesh TUBES = mesh(MODEL, "tubes");
    private static final WheelSet WHEELS = new WheelSet(MODEL, new double[] {-2.5D, -1.13D, 2.9D}, new float[] {0.0F, 0.0F, 1.0F}, 1.0D, 0.62D);
    private static final double LEG_TRAVEL = 0.4D;

    public NasamsLauncherRenderer(EntityRendererProvider.Context context) {
        super(context, MODEL);
    }

    @Override
    protected float roll(EntityNasamsLauncher vehicle, float partialTick) {
        return vehicle.getRoll();
    }

    @Override
    protected void drawParts(EntityNasamsLauncher vehicle, float partialTick, Brush brush) {
        float stowed = 1.0F - vehicle.getDeployment(partialTick);
        brush.draw(BODY);
        WHEELS.draw(vehicle, partialTick, 0.0D, brush);
        brush.pose().pushPose();
        brush.pose().translate(0.0D, stowed * LEG_TRAVEL, 0.0D);
        brush.draw(LEGS);
        brush.pose().popPose();

        brush.pose().pushPose();
        brush.yaw(0.0D, EntityNasamsLauncher.TURNTABLE_Z, vehicle.getLauncherYaw(partialTick));
        brush.draw(TURNTABLE);
        brush.pitch(EntityNasamsLauncher.HINGE_Y, EntityNasamsLauncher.HINGE_Z, stowed * EntityNasamsLauncher.TUBE_ELEVATION);
        brush.draw(TUBES);
        brush.pose().popPose();
    }
}
