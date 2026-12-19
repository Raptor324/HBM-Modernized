package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntitySu47;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** Su-47: das Fahrwerk klappt nach vorn in den Rumpf. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public class Su47Renderer extends VehicleRenderer<EntitySu47> {

    private static final String MODEL = "su47";
    private static final ObjAtlasMesh BODY = mesh(MODEL, "body");
    private static final ObjAtlasMesh GEAR_NOSE = mesh(MODEL, "gear_nose");
    private static final ObjAtlasMesh GEAR_LEFT = mesh(MODEL, "gear_left");
    private static final ObjAtlasMesh GEAR_RIGHT = mesh(MODEL, "gear_right");
    private static final float FOLD = -78.0F;

    public Su47Renderer(EntityRendererProvider.Context context) {
        super(context, MODEL);
    }

    @Override
    protected float roll(EntitySu47 vehicle, float partialTick) {
        return vehicle.getRoll(partialTick);
    }

    @Override
    protected double rotationCenter(EntitySu47 vehicle) {
        return vehicle.rotationCenter();
    }

    @Override
    protected void drawParts(EntitySu47 vehicle, float partialTick, Brush brush) {
        if (!isCockpitView(vehicle)) {
            brush.draw(BODY);
        }
        float retraction = vehicle.getGearRetraction();
        if (retraction < 1.0F) {
            gear(GEAR_NOSE, 2.1D, 4.2D, retraction, brush);
            gear(GEAR_LEFT, 2.3D, -3.0D, retraction, brush);
            gear(GEAR_RIGHT, 2.3D, -3.0D, retraction, brush);
        }
    }

    private static void gear(ObjAtlasMesh mesh, double y, double z, float retraction, Brush brush) {
        brush.pose().pushPose();
        brush.pitch(y, z, retraction * FOLD);
        brush.draw(mesh);
        brush.pose().popPose();
    }
}
