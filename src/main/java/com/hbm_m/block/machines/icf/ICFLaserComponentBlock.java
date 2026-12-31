package com.hbm_m.block.machines.icf;

import net.minecraft.world.level.block.Block;

/**
 * A component of the ICF laser assembly. There are six variants of this block, see
 * {@link ICFLaserPart}; which one it is is fixed per block rather than in blockstate, because they
 * need to be craftable separately.
 */
public class ICFLaserComponentBlock extends Block {

    private final ICFLaserPart part;

    public ICFLaserComponentBlock(Properties properties, ICFLaserPart part) {
        super(properties);
        this.part = part;
    }

    public ICFLaserPart getPart() {
        return part;
    }
}
