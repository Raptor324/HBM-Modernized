package com.hbm_m.block.machines.albion;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.albion.PADipoleBlockEntity;
import com.hbm_m.multiblock.DummyableStructureBuilder;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code BlockPADipole} (1.7.10): the bending dipole magnet.
 *
 * <p>It accepts the particle from any of the four horizontal directions and sends it onward into
 * another depending on momentum and redstone signal - this is how the ring is formed. The eight
 * connector cells sit above and below the four sides and are therefore the same in every orientation.</p>
 */
public class PADipoleBlock extends PAMultiblockBlock {

    public PADipoleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        // Original: BlockPADipole - getDimensions {1,1,1,1,1,1}, getOffset 0, acht Zusatzzellen.
        return DummyableStructureBuilder.create()
                .box(1, 1, 1, 1, 1, 1)
                .extra(1, -1, 0)
                .extra(-1, -1, 0)
                .extra(0, -1, 1)
                .extra(0, -1, -1)
                .extra(1, 1, 0)
                .extra(-1, 1, 0)
                .extra(0, 1, 1)
                .extra(0, 1, -1)
                .placementOffset(0)
                .build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Override
    public int getHeightOffset() {
        return 1;
    }

    /** audit13: Original {@code onBlockActivated -> standardOpenBehavior} - core GUI accessible from every cell. */
    @Override
    protected boolean hasMenu() {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PADipoleBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PA_DIPOLE_BE.get(),
                (lvl, pos, st, be) -> PADipoleBlockEntity.tick(lvl, pos, st, (PADipoleBlockEntity) be));
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PADipoleBlock> CODEC = simpleCodec(PADipoleBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}

    /** Original {@code addInformation}: {@code addStandardInfo} (Umschalttaste zeigt {@code .desc}). */
    @Override
    //? if < 1.21.1 {
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.BlockGetter level,
                                java.util.List<net.minecraft.network.chat.Component> list, net.minecraft.world.item.TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, java.util.List<net.minecraft.network.chat.Component> list, net.minecraft.world.item.TooltipFlag flag) {
    *///?}
        com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
    }

    // Verbatim port of the original BlockPADipole.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {1, -1, 0, Direction.DOWN.get3DDataValue()},
            {-1, -1, 0, Direction.DOWN.get3DDataValue()},
            {0, -1, 1, Direction.DOWN.get3DDataValue()},
            {0, -1, -1, Direction.DOWN.get3DDataValue()},
            {1, 1, 0, Direction.UP.get3DDataValue()},
            {-1, 1, 0, Direction.UP.get3DDataValue()},
            {0, 1, 1, Direction.UP.get3DDataValue()},
            {0, 1, -1, Direction.UP.get3DDataValue()}
        }, facing);
    }
}
