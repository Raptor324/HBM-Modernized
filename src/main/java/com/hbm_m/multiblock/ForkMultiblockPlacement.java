package com.hbm_m.multiblock;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.space.SpaceApi;
import com.hbm_m.interfaces.IMultiblockController;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;

/**
 * E7 (Fork divergence, <b>only with Space addon</b>, {@link SpaceApi#forkActive()}): 1:1 NTM Space
 * {@code BlockDummyable.onBlockPlaced/onBlockPlacedBy/drawHighlight}. Multiblock machines can be placed on walls and
 * ceilings - the clicked face determines the orientation:
 * <ul>
 *   <li>Floor/Ceiling: player look direction as before ({@code facingDir} from yaw angle).</li>
 *   <li>Wall: {@code facingDir = placedSide} (the clicked face points out from the wall).</li>
 *   <li>Core: {@code placed + dir * -getOffset()}, y + {@code getHeightOffset()} (as before).</li>
 *   <li>Ceiling ({@code placedSide == DOWN}): core shifted down by full height ({@code up + down}).</li>
 *   <li>Wall: core offset far enough from the wall that the structure sits flush against it
 *       ({@code placed + placedSide * rotDim[placedSide.getOpposite()]}).</li>
 * </ul>
 * Additionally, the player may stand inside the newly placed multiblock until leaving it ({@code internalPlayers}).
 *
 * <p>Without the addon none of this is used - {@link MultiblockBlockItem} and {@link DummyableStructureBuilder}
 * work exactly as before.
 *
 * <p>Technical deviation: HBM only knows the finished structure per machine (no {@code getDimensions()} of the
 * main bounding box), so dimensions are determined from all parts of the rotated structure.
 */
public final class ForkMultiblockPlacement {

    private ForkMultiblockPlacement() {}

    /** Players currently standing inside a newly placed multiblock (original {@code internalPlayers}). */
    private static final Map<UUID, Boolean> INTERNAL_PLAYERS = new ConcurrentHashMap<>();

    /**
     * Placement context at the core according to the fork rules, or null (fork off / not a multiblock). The context
     * provides {@code facingDir.getOpposite()} as the look direction so {@code getStateForPlacement} sets the fork orientation.
     */
    @Nullable
    public static BlockPlaceContext shift(BlockPlaceContext context, Block block) {
        if (!SpaceApi.forkActive()) return null;
        if (!(block instanceof IMultiblockController controller)) return null;
        MultiblockStructureHelper helper = controller.getStructureHelper();
        if (helper == null) return null;

        Direction placedSide = context.getClickedFace();
        Direction facingDir = placedSide.getAxis() == Direction.Axis.Y ? context.getHorizontalDirection().getOpposite() : placedSide;
        Direction look = facingDir.getOpposite();

        BlockPos placed = context.getClickedPos();
        BlockState preview = block.getStateForPlacement(withLook(context, look, null));
        if (preview == null || !preview.hasProperty(HorizontalDirectionalBlock.FACING)) return null;
        Direction dir = preview.getValue(HorizontalDirectionalBlock.FACING);

        int offset = controller.getOffset();
        if (offset < 0) offset = helper.getPlacementOffset();
        // Original: placed + facingDir * -getOffset(). HBM determines the core (like MultiblockBlockItem) via the
        // block orientation - for machines without getDirModified this is the same cell.
        int ox = placed.getX() - dir.getStepX() * offset;
        int oy = placed.getY() + controller.getHeightOffset();
        int oz = placed.getZ() - dir.getStepZ() * offset;

        if (placedSide == Direction.DOWN) {
            int[] b = bounds(helper, dir);
            oy -= b[1] - b[0];
        } else if (placedSide != Direction.UP) {
            int ext = extent(helper, dir, placedSide.getOpposite());
            ox = placed.getX() + placedSide.getStepX() * ext;
            oz = placed.getZ() + placedSide.getStepZ() * ext;
        }

        BlockPos core = new BlockPos(ox, oy, oz);
        return withLook(context, look, core);
    }

    /** Context with fixed look direction, optionally offset to another block (clicked face preserved). */
    private static BlockPlaceContext withLook(BlockPlaceContext context, Direction look, @Nullable BlockPos at) {
        BlockPos pos = at != null ? at : context.getClickedPos();
        BlockHitResult hit = new BlockHitResult(at != null ? Vec3.atCenterOf(pos) : context.getClickLocation(),
                context.getClickedFace(), pos, context.isInside());
        BlockPlaceContext base = context;
        return new BlockPlaceContext(base.getPlayer(), base.getHand(), base.getItemInHand(), hit) {
            @Override
            public Direction getHorizontalDirection() {
                return look;
            }

            @Override
            public BlockPos getClickedPos() {
                return at != null ? at : base.getClickedPos();
            }

            @Override
            public boolean canPlace() {
                return at != null ? getLevel().getBlockState(at).canBeReplaced(this) : base.canPlace();
            }

            @Override
            public boolean replacingClickedOnBlock() {
                return at != null || base.replacingClickedOnBlock();
            }
        };
    }

    /** {minY, maxY} of the rotated structure relative to the core (core inclusive). */
    private static int[] bounds(MultiblockStructureHelper helper, Direction facing) {
        int min = 0, max = 0;
        for (BlockPos rel : helper.getPartOffsets()) {
            BlockPos p = helper.getRotatedPos(BlockPos.ZERO, rel, facing);
            min = Math.min(min, p.getY());
            max = Math.max(max, p.getY());
        }
        return new int[] { min, max };
    }

    /** How far the rotated structure extends from the core in direction {@code toward} (original {@code rotDim[..]}). */
    private static int extent(MultiblockStructureHelper helper, Direction facing, Direction toward) {
        int ext = 0;
        for (BlockPos rel : helper.getPartOffsets()) {
            BlockPos p = helper.getRotatedPos(BlockPos.ZERO, rel, facing);
            ext = Math.max(ext, p.getX() * toward.getStepX() + p.getY() * toward.getStepY() + p.getZ() * toward.getStepZ());
        }
        return ext;
    }

    // ───────────────────────────── Players in multiblock ─────────────────────────────

    /** After placement: if the player is standing inside the structure, they may walk through until leaving. */
    public static void onPlaced(Level level, @Nullable Player player) {
        if (player == null || !SpaceApi.forkActive()) return;
        if (isPlayerInside(level, player)) INTERNAL_PLAYERS.put(player.getUUID(), Boolean.TRUE);
    }

    /** true = no collision for this part (original {@code addCollisionBoxesToList}: {@code internalPlayers.contains}). */
    public static boolean ignoresCollision(BlockGetter level, CollisionContext context) {
        if (INTERNAL_PLAYERS.isEmpty() || !(context instanceof EntityCollisionContext ec)) return false;
        Entity entity = ec.getEntity();
        if (!(entity instanceof Player player) || !INTERNAL_PLAYERS.containsKey(player.getUUID())) return false;
        if (isPlayerInside(level, player)) return true;
        INTERNAL_PLAYERS.remove(player.getUUID());
        return false;
    }

    /** Original {@code isPlayerInside}: feet or head block is part of a multiblock. */
    private static boolean isPlayerInside(BlockGetter level, Player player) {
        BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.1D, player.getZ());
        return isMultiblock(level.getBlockState(feet)) || isMultiblock(level.getBlockState(feet.above()));
    }

    private static boolean isMultiblock(BlockState state) {
        return state.getBlock() instanceof com.hbm_m.block.UniversalMachinePartBlock || state.getBlock() instanceof IMultiblockController;
    }
}
