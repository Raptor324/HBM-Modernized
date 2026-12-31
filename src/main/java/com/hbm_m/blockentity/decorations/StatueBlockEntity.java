package com.hbm_m.blockentity.decorations;

import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 {@code TileEntityDecoBlockAltF}: pure carrier for the statue renderer ({@code RenderDecoBlockAlt}),
 * without its own logic. The original also has variants without accessories, with watch (W), and with rifle (G);
 * however, only {@code statue_elb_f} with watch and rifle is registered.
 */
public class StatueBlockEntity extends BlockEntity {

    public StatueBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STATUE_ELB_F.get(), pos, state);
    }
}
