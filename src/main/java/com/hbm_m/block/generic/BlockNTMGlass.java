package com.hbm_m.block.generic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 1:1 {@link com.hbm.blocks.generic.BlockNTMGlass}/{@code BlockNTMGlassCT} (boron glass, lead glass, uranium glass, quartz glass,
 * laminate ...): translucent (BlockBreakable, identical neighbors cull each other), render pass 0 = cutout, 1 =
 * translucent (via model render_type), connected textures via the CT wrapper, drops only with Silk Touch or
 * {@code doesDrop} (loot table).
 */
public class BlockNTMGlass extends HalfTransparentBlock {

    public BlockNTMGlass(Properties properties) {
        super(properties.noOcclusion().isViewBlocking((s, w, p) -> false).isSuffocating((s, w, p) -> false).isRedstoneConductor((s, w, p) -> false));
    }

    @Override
    public VoxelShape getVisualShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return true;
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacent, Direction dir) {
        return adjacent.is(this) || super.skipRendering(state, adjacent, dir);
    }
}
