package com.hbm_m.block.gas;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * 1:1 port of {@code BlockGasExplosive} (1.7.10): like flammable gas, except ignition
 * also triggers an explosion of strength 3.
 */
public class BlockGasExplosive extends BlockGasFlammable {

    public BlockGasExplosive() {
        super();
    }

    @Override
    protected void combust(ServerLevel level, BlockPos pos) {
        super.combust(level, pos);
        level.explode(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                3.0F, Level.ExplosionInteraction.TNT);
    }
}
