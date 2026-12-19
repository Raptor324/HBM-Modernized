package com.hbm_m.client.render.entity;

import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.vehicle.GroundVehicle;
import com.mojang.math.Axis;

/** Die Raeder eines Fahrzeugs, je Achse links und rechts ein Mesh namens {@code wheel_0l}, {@code wheel_0r} und so weiter. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
final class WheelSet {

    private final ObjAtlasMesh[] left;
    private final ObjAtlasMesh[] right;
    private final double[] axles;
    private final float[] steering;
    private final double hubX;
    private final double hubY;

    /**
     * @param axles    Lage der Achsen laengs, in der Reihenfolge der Meshes
     * @param steering Anteil am Lenkeinschlag je Achse
     * @param hubX     Abstand der Raeder von der Mitte
     * @param hubY     Hoehe der Nabe, zugleich der Radhalbmesser
     */
    WheelSet(String model, double[] axles, float[] steering, double hubX, double hubY) {
        this.left = new ObjAtlasMesh[axles.length];
        this.right = new ObjAtlasMesh[axles.length];
        for (int i = 0; i < axles.length; i++) {
            this.left[i] = VehicleRenderer.mesh(model, "wheel_" + i + "l");
            this.right[i] = VehicleRenderer.mesh(model, "wheel_" + i + "r");
        }
        this.axles = axles;
        this.steering = steering;
        this.hubX = hubX;
        this.hubY = hubY;
    }

    /** @param trackWidth halber Abstand der Ketten, damit sie beim Wenden gegenlaeufig laufen, 0 bei Raedern */
    void draw(GroundVehicle vehicle, float partialTick, double trackWidth, VehicleRenderer.Brush brush) {
        double travel = vehicle.getTravel(partialTick);
        double turning = Math.toRadians(vehicle.getTurnTravel(partialTick)) * trackWidth;
        for (int i = 0; i < this.axles.length; i++) {
            float steer = -vehicle.getSteer() * this.steering[i];
            draw(this.left[i], this.hubX, this.axles[i], steer, travel + turning, brush);
            draw(this.right[i], -this.hubX, this.axles[i], steer, travel - turning, brush);
        }
    }

    private void draw(ObjAtlasMesh mesh, double x, double z, float steer, double distance, VehicleRenderer.Brush brush) {
        brush.pose().pushPose();
        brush.yaw(x, z, steer);
        brush.pose().translate(0.0D, this.hubY, z);
        brush.pose().mulPose(Axis.XP.rotationDegrees((float) Math.toDegrees(distance / this.hubY) % 360.0F));
        brush.pose().translate(0.0D, -this.hubY, -z);
        brush.draw(mesh);
        brush.pose().popPose();
    }
}
