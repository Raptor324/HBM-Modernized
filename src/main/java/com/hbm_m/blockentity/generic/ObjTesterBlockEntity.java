package com.hbm_m.blockentity.generic;

import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 1:1 {@code TileEntityObjTester}: no logic, only a carrier for the renderer (infinite render bounding box). */
public class ObjTesterBlockEntity extends BlockEntity {

    public ObjTesterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.OBJ_TESTER.get(), pos, state);
    }
}
