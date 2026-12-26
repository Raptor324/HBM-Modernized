package com.hbm_m.armormod.item.jetpack;

import com.hbm_m.util.Vec3NT;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackFlightModelTiltHover}. */
public class JetpackFlightModelTiltHover extends JetpackFlightModelBase {

    public static final JetpackFlightModelTiltHover INSTANCE = new JetpackFlightModelTiltHover();

    @Override
    public boolean handleFlight(Level world, Player player, ItemStack stack, boolean hasFuel, boolean powered, double thrusterSpeed, double fuelSpeed) {
        if (!hasFuel || player.onGround()) return false;
        float pitchRange = 10F;
        Vec3NT moveVec = new Vec3NT(0, 1, 0)
                .rotateAroundZDeg(Mth.clamp(-player.getXRot(), -pitchRange, pitchRange))
                .rotateAroundYDeg(-player.getYRot() + 90);
        Vec3 m = player.getDeltaMovement();
        double mx = m.x + moveVec.xCoord * thrusterSpeed * fuelSpeed;
        double my = powered ? m.y + moveVec.yCoord * thrusterSpeed * fuelSpeed : m.y;
        double mz = m.z + moveVec.zCoord * thrusterSpeed * fuelSpeed;
        player.setDeltaMovement(mx, my, mz);
        this.hoverBrake(player);
        return true;
    }
}
