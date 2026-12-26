package com.hbm_m.armormod.item.jetpack;

import com.hbm_m.util.Vec3NT;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackFlightModelTilt}. */
public class JetpackFlightModelTilt extends JetpackFlightModelBase {

    public static final JetpackFlightModelTilt INSTANCE = new JetpackFlightModelTilt();

    @Override
    public boolean handleFlight(Level world, Player player, ItemStack stack, boolean hasFuel, boolean powered, double thrusterSpeed, double fuelSpeed) {
        if (!hasFuel || !powered) return false;
        Vec3NT moveVec = new Vec3NT(0, 1, 0).rotateAroundZDeg(-player.getXRot()).rotateAroundYDeg(-player.getYRot() + 90);
        Vec3 m = player.getDeltaMovement();
        player.setDeltaMovement(
                m.x + moveVec.xCoord * thrusterSpeed * fuelSpeed,
                m.y + moveVec.yCoord * thrusterSpeed * fuelSpeed,
                m.z + moveVec.zCoord * thrusterSpeed * fuelSpeed);
        return true;
    }
}
