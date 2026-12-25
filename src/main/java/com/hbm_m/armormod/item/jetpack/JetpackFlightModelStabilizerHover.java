package com.hbm_m.armormod.item.jetpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackFlightModelStabilizerHover}. */
public class JetpackFlightModelStabilizerHover extends JetpackFlightModelBase {

    public static final JetpackFlightModelStabilizerHover INSTANCE = new JetpackFlightModelStabilizerHover();

    @Override
    public boolean handleFlight(Level world, Player player, ItemStack stack, boolean hasFuel, boolean powered, double thrusterSpeed, double fuelSpeed) {
        if (!hasFuel || player.onGround()) return false;
        if (powered) {
            Vec3 m = player.getDeltaMovement();
            player.setDeltaMovement(m.x, m.y + thrusterSpeed * fuelSpeed, m.z);
        }
        this.hoverBrake(player);
        return true;
    }
}
