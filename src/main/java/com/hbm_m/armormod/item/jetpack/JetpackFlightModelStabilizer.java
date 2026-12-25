package com.hbm_m.armormod.item.jetpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackFlightModelStabilizer}. */
public class JetpackFlightModelStabilizer extends JetpackFlightModelBase {

    public static final JetpackFlightModelStabilizer INSTANCE = new JetpackFlightModelStabilizer();

    @Override
    public boolean handleFlight(Level world, Player player, ItemStack stack, boolean hasFuel, boolean powered, double thrusterSpeed, double fuelSpeed) {
        if (!powered) return false;
        Vec3 m = player.getDeltaMovement();
        player.setDeltaMovement(m.x, m.y + thrusterSpeed * fuelSpeed, m.z);
        return true;
    }
}
