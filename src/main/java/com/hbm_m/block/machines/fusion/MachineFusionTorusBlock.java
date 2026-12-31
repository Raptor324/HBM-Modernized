package com.hbm_m.block.machines.fusion;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.fusion.FusionTorusBlockEntity;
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
 * 1:1 port of {@code MachineFusionTorus} (1.7.10) - the fusion torus itself.
 *
 * <p>Unlike the other machines, the original does not fill cuboids here, but rather the exact
 * cells of the {@link #LAYOUT} pattern: a 15x15 slice mirrored across five layers
 * ({@code l = iy > 2 ? 4 - iy : iy}). During assembly by the torus core, each cell's value
 * determines which component must sit there (1 = welded BSCCO coil, 2 = blanket,
 * 3 = pipes/motor); for the structure itself, only "occupied or not" matters.</p>
 */
public class MachineFusionTorusBlock extends FusionMultiblockBlock {

    /** 1:1 from {@code MachineFusionTorus.layout}. Indexing: {@code [layer][x][z]}. */
    public static final int[][][] LAYOUT = new int[][][] {

        new int[][] {
            new int[] {0,0,0,0,3,3,3,3,3,3,3,0,0,0,0},
            new int[] {0,0,0,3,1,1,1,1,1,1,1,3,0,0,0},
            new int[] {0,0,3,1,1,1,1,1,1,1,1,1,3,0,0},
            new int[] {0,3,1,1,1,1,1,1,1,1,1,1,1,3,0},
            new int[] {3,1,1,1,1,3,3,3,3,3,1,1,1,1,3},
            new int[] {3,1,1,1,3,3,3,3,3,3,3,1,1,1,3},
            new int[] {3,1,1,1,3,3,3,3,3,3,3,1,1,1,3},
            new int[] {3,1,1,1,3,3,3,3,3,3,3,1,1,1,3},
            new int[] {3,1,1,1,3,3,3,3,3,3,3,1,1,1,3},
            new int[] {3,1,1,1,3,3,3,3,3,3,3,1,1,1,3},
            new int[] {3,1,1,1,1,3,3,3,3,3,1,1,1,1,3},
            new int[] {0,3,1,1,1,1,1,1,1,1,1,1,1,3,0},
            new int[] {0,0,3,1,1,1,1,1,1,1,1,1,3,0,0},
            new int[] {0,0,0,3,1,1,1,1,1,1,1,3,0,0,0},
            new int[] {0,0,0,0,3,3,3,3,3,3,3,0,0,0,0},
        },
        new int[][] {
            new int[] {0,0,0,0,1,1,3,3,3,1,1,0,0,0,0},
            new int[] {0,0,0,1,1,1,1,1,1,1,1,1,0,0,0},
            new int[] {0,0,1,1,2,2,2,2,2,2,2,1,1,0,0},
            new int[] {0,1,1,2,1,1,1,1,1,1,1,2,1,1,0},
            new int[] {1,1,2,1,1,1,1,1,1,1,1,1,2,1,1},
            new int[] {1,1,2,1,1,3,3,3,3,3,1,1,2,1,1},
            new int[] {3,1,2,1,1,3,3,3,3,3,1,1,2,1,3},
            new int[] {3,1,2,1,1,3,3,3,3,3,1,1,2,1,3},
            new int[] {3,1,2,1,1,3,3,3,3,3,1,1,2,1,3},
            new int[] {1,1,2,1,1,3,3,3,3,3,1,1,2,1,1},
            new int[] {1,1,2,1,1,1,1,1,1,1,1,1,2,1,1},
            new int[] {0,1,1,2,1,1,1,1,1,1,1,2,1,1,0},
            new int[] {0,0,1,1,2,2,2,2,2,2,2,1,1,0,0},
            new int[] {0,0,0,1,1,1,1,1,1,1,1,1,0,0,0},
            new int[] {0,0,0,0,1,1,3,3,3,1,1,0,0,0,0},
        },
        new int[][] {
            new int[] {0,0,0,0,1,1,3,3,3,1,1,0,0,0,0},
            new int[] {0,0,0,1,2,2,2,2,2,2,2,1,0,0,0},
            new int[] {0,0,1,2,2,2,2,2,2,2,2,2,1,0,0},
            new int[] {0,1,2,2,2,2,2,2,2,2,2,2,2,1,0},
            new int[] {1,2,2,2,1,1,1,1,1,1,1,2,2,2,1},
            new int[] {1,2,2,2,1,3,3,3,3,3,1,2,2,2,1},
            new int[] {3,2,2,2,1,3,3,3,3,3,1,2,2,2,3},
            new int[] {3,2,2,2,1,3,3,3,3,3,1,2,2,2,3},
            new int[] {3,2,2,2,1,3,3,3,3,3,1,2,2,2,3},
            new int[] {1,2,2,2,1,3,3,3,3,3,1,2,2,2,1},
            new int[] {1,2,2,2,1,1,1,1,1,1,1,2,2,2,1},
            new int[] {0,1,2,2,2,2,2,2,2,2,2,2,2,1,0},
            new int[] {0,0,1,2,2,2,2,2,2,2,2,2,1,0,0},
            new int[] {0,0,0,1,2,2,2,2,2,2,2,1,0,0,0},
            new int[] {0,0,0,0,1,1,3,3,3,1,1,0,0,0,0},
        }
    };

    /** Returns the component value at a position in the torus shape, 0 = air. */
    public static int layoutAt(int localX, int y, int localZ) {
        if (y < 0 || y > 4) return 0;
        int ix = localX + 7;
        int iz = localZ + 7;
        if (ix < 0 || ix > 14 || iz < 0 || iz > 14) return 0;
        int l = y > 2 ? 4 - y : y;
        return LAYOUT[l][ix][iz];
    }

    public MachineFusionTorusBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        DummyableStructureBuilder builder = DummyableStructureBuilder.create();

        // Original: MachineFusionTorus.fillSpace - the shape has four-fold symmetry, so
        // mirroring between the 1.7.10 and local coordinate systems does not matter.
        for (int y = 0; y < 5; y++) {
            for (int x = -7; x <= 7; x++) {
                for (int z = -7; z <= 7; z++) {
                    if (layoutAt(x, y, z) > 0) builder.cell(-z, y, x);
                }
            }
        }

        // "is that enough ports?" - original comment. 25 port cells.
        builder.extra(0, 4, 0);

        for (int side : new int[] { 6, -6 }) {
            for (int off : new int[] { 0, 2, -2 }) {
                builder.extra(off, 0, side);
                builder.extra(off, 4, side);
                builder.extra(side, 0, off);
                builder.extra(side, 4, off);
            }
        }

        return builder.placementOffset(7)
                .build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Override
    protected boolean hasMenu() {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FusionTorusBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.FUSION_TORUS_BE.get(), FusionTorusBlockEntity::tick);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineFusionTorusBlock> CODEC = simpleCodec(MachineFusionTorusBlock::new);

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
    // Verbatim port of the original MachineFusionTorus.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {0, 4, 0, Direction.UP.get3DDataValue()},
            {0, 0, 0, Direction.DOWN.get3DDataValue()},
            {2, 0, 6, Direction.DOWN.get3DDataValue()},
            {2, 4, 6, Direction.UP.get3DDataValue()},
            {2, 0, -6, Direction.DOWN.get3DDataValue()},
            {2, 4, -6, Direction.UP.get3DDataValue()},
            {-2, 0, 6, Direction.DOWN.get3DDataValue()},
            {-2, 4, 6, Direction.UP.get3DDataValue()},
            {-2, 0, -6, Direction.DOWN.get3DDataValue()},
            {-2, 4, -6, Direction.UP.get3DDataValue()},
            {6, 0, 0, Direction.DOWN.get3DDataValue()},
            {6, 4, 0, Direction.UP.get3DDataValue()},
            {6, 0, 2, Direction.DOWN.get3DDataValue()},
            {6, 4, 2, Direction.UP.get3DDataValue()},
            {6, 0, -2, Direction.DOWN.get3DDataValue()},
            {6, 4, -2, Direction.UP.get3DDataValue()},
            {-6, 0, 0, Direction.DOWN.get3DDataValue()},
            {-6, 4, 0, Direction.UP.get3DDataValue()},
            {-6, 0, 2, Direction.DOWN.get3DDataValue()},
            {-6, 4, 2, Direction.UP.get3DDataValue()},
            {-6, 0, -2, Direction.DOWN.get3DDataValue()},
            {-6, 4, -2, Direction.UP.get3DDataValue()},
            {0, 0, 6, Direction.DOWN.get3DDataValue()},
            {0, 4, 6, Direction.UP.get3DDataValue()},
            {0, 0, -6, Direction.DOWN.get3DDataValue()},
            {0, 4, -6, Direction.UP.get3DDataValue()}
        }, facing);
    }

    // Verbatim port of the original MachineFusionTorus.getAABBExtras (pipe-stub wire boxes).
    @Override
    public double[][] getAABBExtras() {
        return new double[][] {
            {3.5, 1.5, 7.5, 7.5, 1, -1},
            {3.5, 1.5, -7.5, -7.5, 1, -1},
            {3.5, 1.5, 1, -1, 7.5, 7.5},
            {3.5, 1.5, 1, -1, -7.5, -7.5}
        };
    }
}
