package com.hbm_m.block.machines;

import com.hbm_m.block.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * 1:1 port of {@code BlockClorineSeal} + {@code TileEntityChlorineSeal} (1.7.10): while the
 * block receives redstone power, it fills the adjacent cavity with chlorine gas.
 *
 * <p>The original uses a TileEntity whose {@code updateEntity} runs every tick. Here,
 * a scheduled block tick with delay 1 handles this - same frequency, but without a dedicated
 * BlockEntity for a completely stateless block.</p>
 */
public class ChlorineSealBlock extends Block {

    /** Original: {@code if(index > 50) return;} - limits recursion depth per tick. */
    private static final int MAX_DEPTH = 50;

    public ChlorineSealBlock() {
        super(Block.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(5.0F, 10.0F)
                .sound(SoundType.STONE)
                .requiresCorrectToolForDrops());
    }

    @Override
    @Deprecated
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        if (!level.isClientSide() && level.hasNeighborSignal(pos)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    @Deprecated
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                BlockPos fromPos, boolean isMoving) {
        // Only schedule if nothing is already running - otherwise the gas escalates itself.
        if (!level.isClientSide() && level.hasNeighborSignal(pos)
                && !level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    @Deprecated
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.hasNeighborSignal(pos)) return;

        spread(level, pos, 0, random);
        level.scheduleTick(pos, this, 1);
    }

    /**
     * Original: {@code TileEntityChlorineSeal.spread} - places chlorine gas and then continues in
     * exactly one random direction as long as gas or another seal is already there.
     */
    private void spread(ServerLevel level, BlockPos pos, int depth, RandomSource random) {
        if (depth > MAX_DEPTH) return;

        BlockState here = level.getBlockState(pos);

        if (here.canBeReplaced()) {
            level.setBlock(pos, ModBlocks.CHLORINE_GAS.get().defaultBlockState(), 3);
            here = level.getBlockState(pos);
        }

        if (!here.is(ModBlocks.CHLORINE_GAS.get()) && !here.is(this)) return;

        spread(level, pos.relative(net.minecraft.core.Direction.from3DDataValue(random.nextInt(6))),
                depth + 1, random);
    }
}
