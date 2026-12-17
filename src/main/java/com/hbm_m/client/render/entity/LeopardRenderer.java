package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntityLeopard2;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** Leopard 2A8: Turm und Rohr folgen dem Richtschuetzen, das Rohr laeuft beim Schuss zurueck. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
*///?}
public class LeopardRenderer extends VehicleRenderer<EntityLeopard2> {

    private static final String MODEL = "leopard2a8";
    private static final ObjAtlasMesh HULL = mesh(MODEL, "hull");
    private static final ObjAtlasMesh TURRET = mesh(MODEL, "turret");
    private static final ObjAtlasMesh BARREL = mesh(MODEL, "barrel");
    private static final WheelSet WHEELS = new WheelSet(MODEL, EntityLeopard2.WHEELS, new float[EntityLeopard2.WHEELS.length],
            1.3D, EntityLeopard2.WHEEL_Y);
    private static final double TRACK_WIDTH = 1.3D;
    private static final double RECOIL = 0.45D;

    public LeopardRenderer(EntityRendererProvider.Context context) {
        super(context, MODEL);
    }

    @Override
    protected float roll(EntityLeopard2 vehicle, float partialTick) {
        return vehicle.getRoll();
    }

    @Override
    protected void drawParts(EntityLeopard2 vehicle, float partialTick, Brush brush) {
        brush.draw(HULL);
        WHEELS.draw(vehicle, partialTick, TRACK_WIDTH, brush);
        brush.pose().pushPose();
        brush.yaw(0.0D, EntityLeopard2.TURRET_Z, vehicle.getTurretYaw(partialTick));
        brush.draw(TURRET);
        brush.pitch(EntityLeopard2.GUN_Y, EntityLeopard2.GUN_Z, vehicle.getGunPitch(partialTick));
        brush.pose().translate(0.0D, 0.0D, -vehicle.getRecoil(partialTick) * RECOIL);
        brush.draw(BARREL);
        brush.pose().popPose();
    }
}
