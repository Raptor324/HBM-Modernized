package com.hbm_m.block.machines.icf;

import com.hbm_m.api.fluids.IFluidConnectorBlock;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.fusion.FusionMultiblockBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.icf.MachineICFBlockEntity;
import com.hbm_m.multiblock.DummyableStructureBuilder;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 1:1-Port von {@code MachineICF} (1.7.10): der Traegheitsfusionsreaktor.
 *
 * <p>Der Aufbau ist gewaltig: ein Grundkasten von fuenf Bloecken Hoehe und siebzehn Bloecken
 * Breite, dazu zwei Fluegel drei Bloecke ueber dem Kern, die nach vorn und nach hinten laufen -
 * zusammen ergibt das die typische Scheibenform. Angeschlossen wird ueber sechs Zellen: eine oben,
 * eine unten und vier an den Ecken der Fluegel.</p>
 *
 * <p>Die Werte stammen unveraendert aus {@code getAllDimensions()} und {@code fillSpace()} des
 * Originals.</p>
 */
public class MachineICFBlock extends FusionMultiblockBlock implements IFluidConnectorBlock {

    public MachineICFBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        return DummyableStructureBuilder.create()
                // Original: getDimensions {5, 0, 1, 1, 8, 8}, Offset 1
                .box(5, 0, 1, 1, 8, 8)
                // Die beiden Fluegel, drei Bloecke ueber dem Kern
                .boxAt(0, 3, 0, 1, 1, -1, 2, 8, 8)
                .boxAt(0, 3, 0, 1, 1, 2, -1, 8, 8)
                // Anschlusszellen: oben und die vier Ecken der Fluegel
                .extraFluidItem(0, 5, 0)
                .extraFluidItem(2, 3, 6)
                .extraFluidItem(2, 3, -6)
                .extraFluidItem(-2, 3, 6)
                .extraFluidItem(-2, 3, -6)
                .placementOffset(1)
                .build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Override
    protected boolean hasMenu() {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineICFBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.MACHINE_ICF_BE.get(),
                (lvl, pos, st, be) -> MachineICFBlockEntity.tick(lvl, pos, st, (MachineICFBlockEntity) be));
    }
    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineICFBlock> CODEC = simpleCodec(MachineICFBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}

    // Verbatim port of the original MachineICF.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {0, 5, 0, Direction.UP.get3DDataValue()},
            {6, 3, 2, Direction.SOUTH.get3DDataValue()},
            {-6, 3, 2, Direction.SOUTH.get3DDataValue()},
            {6, 3, -2, Direction.NORTH.get3DDataValue()},
            {-6, 3, -2, Direction.NORTH.get3DDataValue()}
        }, facing);
    }

    @Override
    public boolean canConnect(net.minecraft.world.level.material.Fluid fluid, net.minecraft.world.level.LevelReader level, BlockPos pos, Direction dir) {
        return dir == Direction.DOWN;
    }
}
