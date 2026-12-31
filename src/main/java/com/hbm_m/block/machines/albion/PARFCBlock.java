package com.hbm_m.block.machines.albion;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.albion.PARFCBlockEntity;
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
 * 1:1 port of {@code BlockPARFC} (1.7.10): the RF cavity.
 *
 * <p>Nine blocks long - the longest component on the beamline. It is what gives the particle
 * momentum; everything else only steers. The particle enters four blocks before the core and
 * exits five blocks behind it.</p>
 */
public class PARFCBlock extends PAMultiblockBlock {

    public PARFCBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        // Original: BlockPARFC - getDimensions {1,1,1,1,4,4}, getOffset 0, six extra cells.
        // fillSpace sets dir = dir.getRotation(UP): the cells lie transversely (+-3 rot), not longitudinally.
        return DummyableStructureBuilder.create()
                .box(1, 1, 1, 1, 4, 4)
                .extra(0, 1, 3)
                .extra(0, 1, -3)
                .extra(0, 1, 0)
                .extra(0, -1, 3)
                .extra(0, -1, -3)
                .extra(0, -1, 0)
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
        return new PARFCBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PA_RFC_BE.get(),
                (lvl, pos, st, be) -> PARFCBlockEntity.tick(lvl, pos, st, (PARFCBlockEntity) be));
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PARFCBlock> CODEC = simpleCodec(PARFCBlock::new);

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

    // Verbatim port of the original BlockPARFC.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {3, 1, 0, Direction.UP.get3DDataValue()},
            {-3, 1, 0, Direction.UP.get3DDataValue()},
            {0, 1, 0, Direction.UP.get3DDataValue()},
            {3, -1, 0, Direction.DOWN.get3DDataValue()},
            {-3, -1, 0, Direction.DOWN.get3DDataValue()},
            {0, -1, 0, Direction.DOWN.get3DDataValue()}
        }, facing);
    }
}
