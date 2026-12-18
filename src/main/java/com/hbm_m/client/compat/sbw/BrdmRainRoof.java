package com.hbm_m.client.compat.sbw;

import com.hbm_m.compat.sbw.SbwCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/** Render-only roof for precipitation columns. Never modify the level heightmap. */
public record BrdmRainRoof(double x, double z, float sin, float cos, int top) {
    @Nullable
    public static BrdmRainRoof current(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()
                || !SbwCompat.isRidingBrdm(mc.player)) return null;
        var vehicle = mc.player.getVehicle();
        if (vehicle == null || vehicle.isRemoved()) return null;
        var pos = vehicle.getPosition(partialTick);
        float yaw = vehicle.getViewYRot(partialTick) * Mth.DEG_TO_RAD;
        return new BrdmRainRoof(pos.x, pos.z, Mth.sin(yaw), Mth.cos(yaw), Mth.ceil(pos.y + 2.6));
    }

    public int clip(int blockX, int blockZ, int ground) {
        double dx = blockX + 0.5 - x;
        double dz = blockZ + 0.5 - z;
        // Cabin box from brdm_2.json, padded by half the width of a weather quad.
        double side = dx * cos + dz * sin;
        double forward = dz * cos - dx * sin;
        return Math.abs(side) <= 1.95 && Math.abs(forward - 0.35) <= 3.05
                ? Math.max(ground, top) : ground;
    }
}
