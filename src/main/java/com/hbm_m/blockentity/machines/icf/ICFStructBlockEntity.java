package com.hbm_m.blockentity.machines.icf;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IMultiblockController;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 port of {@code TileEntityICFStruct} (1.7.10): the assembly core of the ICF reactor.
 *
 * <p>The reactor cannot be placed directly - you <b>build it in place</b>. Every twenty ticks,
 * the core checks whether the complete shell of ICF components stands around it; only then does
 * it transform into the actual reactor and populate its multiblock.</p>
 *
 * <p>The shell extends {@value #HALF_LENGTH} blocks to either side and consists of three types:
 * the bare <b>component</b> for the central corridor, the <b>welded vessel wall</b> in the middle
 * five slices, and the <b>riveted component</b> farther out. If any block is missing or not yet
 * finished, the check aborts and nothing happens - the original gives no feedback here.</p>
 *
 * <p>The check positions come unchanged from {@code updateEntity}; {@code cbarp} there stands for
 * "check block at relative position" and computes across, up, and along the facing direction.</p>
 */
public class ICFStructBlockEntity extends BlockEntity implements com.hbm_m.api.render.RenderBoundsProvider {

    /** Original: the loop runs from -8 to 8. */
    private static final int HALF_LENGTH = 8;
    /** Original: {@code Math.abs(i) <= 2 ? 2 : 4} - vessel wall inside, riveted component outside. */
    private static final int VESSEL_RANGE = 2;

    public ICFStructBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ICF_STRUCT_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ICFStructBlockEntity be) {
        if (level.isClientSide()) return;
        if (level.getGameTime() % 20 != 0) return;

        Direction dir = state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING) : Direction.NORTH;

        if (!be.checkShell(level, pos, dir)) return;

        // The shell is complete - the core becomes the reactor.
        Block icf = ModBlocks.ICF.get();
        BlockState reactor = icf.defaultBlockState();
        if (reactor.hasProperty(HorizontalDirectionalBlock.FACING)) {
            reactor = reactor.setValue(HorizontalDirectionalBlock.FACING, dir);
        }

        level.setBlock(pos, reactor, 3);

        // Original: {@code fillSpace} subsequently places the shell cells of the multiblock.
        if (icf instanceof IMultiblockController controller && level.getBlockEntity(pos) != null) {
            controller.getStructureHelper().placeStructure(level, pos, dir, controller);
        }
    }

    /** 1:1 port of the check loop from {@code updateEntity}. */
    private boolean checkShell(Level level, BlockPos pos, Direction dir) {
        Block plain = ModBlocks.ICF_COMPONENT.get();
        Block vessel = ModBlocks.ICF_COMPONENT_VESSEL_WELDED.get();
        Block bolted = ModBlocks.ICF_COMPONENT_STRUCTURE_BOLTED.get();

        for (int i = -HALF_LENGTH; i <= HALF_LENGTH; i++) {

            // 1:1 with TileEntityICFStruct: bottom 3-wide base (widthwise -1, 0, +1 at y=0) + center vessel core at (0, 3, i).
            if (!check(level, pos, dir, plain, 1, 0, i)) return false;
            if (i != 0 && !check(level, pos, dir, plain, 0, 0, i)) return false;
            if (!check(level, pos, dir, plain, -1, 0, i)) return false;
            if (!check(level, pos, dir, vessel, 0, 3, i)) return false;

            // The casing: welded vessel wall inside, riveted component farther out.
            Block shell = Math.abs(i) <= VESSEL_RANGE ? vessel : bolted;

            for (int j = -1; j <= 1; j++) if (!check(level, pos, dir, shell, j, 1, i)) return false;
            for (int j = -2; j <= 2; j++) if (!check(level, pos, dir, shell, j, 2, i)) return false;
            for (int j = -2; j <= 2; j++) if (j != 0 && !check(level, pos, dir, shell, j, 3, i)) return false;
            for (int j = -2; j <= 2; j++) if (!check(level, pos, dir, shell, j, 4, i)) return false;
            for (int j = -1; j <= 1; j++) if (!check(level, pos, dir, shell, j, 5, i)) return false;
        }

        return true;
    }

    /**
     * 1:1 port of {@code cbarp} - "check block at relative position".
     *
     * @param widthwise multiple along the facing direction
     * @param y         height above the core
     * @param lengthwise multiple along the lateral axis
     */
    private boolean check(Level level, BlockPos pos, Direction dir, Block block,
                          int widthwise, int y, int lengthwise) {
        Direction rot = dir.getClockWise();

        BlockPos at = pos
                .relative(rot, lengthwise)
                .relative(dir, widthwise)
                .above(y);

        return level.getBlockState(at).is(block);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(HALF_LENGTH + 1);
    }
}
