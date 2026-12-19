package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntityAh64;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

/** AH-64: Haupt- und Heckrotor drehen sich, die Kanone unter dem Bug folgt dem Blick des Piloten. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public class Ah64Renderer extends VehicleRenderer<EntityAh64> {

    private static final String MODEL = "ah64";
    private static final ObjAtlasMesh BODY = mesh(MODEL, "body");
    private static final ObjAtlasMesh ROTOR = mesh(MODEL, "rotor");
    private static final ObjAtlasMesh TAIL_ROTOR = mesh(MODEL, "tail_rotor");
    private static final ObjAtlasMesh GUN = mesh(MODEL, "gun");
    /** Der Heckrotor laeuft beim Vorbild knapp fuenfmal so schnell. */
    private static final float TAIL_RATIO = 4.8F;

    public Ah64Renderer(EntityRendererProvider.Context context) {
        super(context, MODEL);
    }

    @Override
    protected float roll(EntityAh64 vehicle, float partialTick) {
        return vehicle.getRoll(partialTick);
    }

    @Override
    protected double rotationCenter(EntityAh64 vehicle) {
        return vehicle.rotationCenter();
    }

    @Override
    protected void drawParts(EntityAh64 vehicle, float partialTick, Brush brush) {
        if (!isCockpitView(vehicle)) {
            brush.draw(BODY);
        }
        float rotor = vehicle.getRotorAngle(partialTick);
        brush.pose().pushPose();
        brush.yaw(0.0D, 0.0D, -rotor);
        brush.draw(ROTOR);
        brush.pose().popPose();

        brush.pose().pushPose();
        brush.pitch(EntityAh64.TAIL_ROTOR_Y, EntityAh64.TAIL_ROTOR_Z, rotor * TAIL_RATIO);
        brush.draw(TAIL_ROTOR);
        brush.pose().popPose();

        brush.pose().pushPose();
        brush.yaw(0.0D, EntityAh64.GUN_Z, vehicle.getGunYaw());
        float pitch = vehicle.getGunPitch() - Mth.lerp(partialTick, vehicle.xRotO, vehicle.getXRot());
        brush.pitch(EntityAh64.GUN_Y, EntityAh64.GUN_Z, pitch - EntityAh64.GUN_REST_PITCH);
        brush.draw(GUN);
        brush.pose().popPose();
    }
}
