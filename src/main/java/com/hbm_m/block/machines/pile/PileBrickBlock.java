package com.hbm_m.block.machines.pile;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.MachinePWRControllerBlock;
import com.hbm_m.blockentity.machines.pile.PileBaseBlockEntity;
import com.hbm_m.blockentity.machines.pile.PileCoreBlockEntity;
import com.hbm_m.blockentity.machines.pile.PileOrientation;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 1:1 port of {@code BlockPileBrick} (1.7.10): the graphite brick used to build the pile.
 *
 * <p>Right-clicking a <b>vertical</b> wall of the stack with the hand drill starts assembly. The
 * clicked brick becomes the core, and the clicked face determines the build axis: channels along
 * this axis become fuel channels, while channels perpendicular to it become cooling channels.</p>
 *
 * <p>The drill first probes the cuboid dimensions - at most {@value #MAX_H_SIZE} blocks per axis,
 * at least {@value #MIN_H_SIZE} - then checks that the cuboid consists exclusively of bricks, and
 * converts it only afterward. Every error reports the exact position where it fails.</p>
 *
 * <p>The core must not sit on an outer face: it needs at least one brick on all four sides - top,
 * bottom, left, right - otherwise no channel can be routed past it.</p>
 */
// audit10: Original BlockPileBrick extends BlockFlammable(rock, 30, 5) - flammable like the original.
public class PileBrickBlock extends com.hbm_m.block.bomb.BlockFlammable {

    /** Original: {@code MIN_V_SIZE}/{@code MIN_H_SIZE} = 5, {@code MAX_*_SIZE} = 15. */
    public static final int MIN_V_SIZE = 5;
    public static final int MIN_H_SIZE = 5;
    public static final int MAX_V_SIZE = 15;
    public static final int MAX_H_SIZE = 15;

    public PileBrickBlock(Properties properties) {
        super(properties, 30, 5);
    }

    /** 1:1-Port von {@code onScrew}. */
    private InteractionResult assemble(Level level, BlockPos pos, Player player,
                                       InteractionHand hand, BlockHitResult hit) {

        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() != ModItems.HAND_DRILL.get() && held.getItem() != ModItems.HAND_DRILL_DESH.get()) {
            return InteractionResult.PASS;
        }

        Direction side = hit.getDirection();
        // Original: cannot assemble from the top or bottom.
        if (side.getAxis() == Direction.Axis.Y) return InteractionResult.PASS;

        if (level.isClientSide()) return InteractionResult.SUCCESS;

        Direction dir = side.getOpposite();          // into the pile
        Direction dirLeft = dir.getCounterClockWise(); // quer dazu

        int negHeight = 0, posHeight = 0, left = 0, right = 0, depth = 0;

        // ── Ausmasse abtasten ──
        for (int i = 1; i <= MAX_V_SIZE - 1; i++) {
            if (!isBrick(level, pos.above(i))) break;
            posHeight = i;
        }
        for (int i = 1; i <= MAX_V_SIZE - posHeight - 1; i++) {
            if (!isBrick(level, pos.below(i))) break;
            negHeight = i;
        }
        for (int i = 1; i <= MAX_H_SIZE - 1; i++) {
            if (!isBrick(level, pos.relative(dirLeft, i))) break;
            left = i;
        }
        for (int i = 1; i <= MAX_H_SIZE - left - 1; i++) {
            if (!isBrick(level, pos.relative(dirLeft, -i))) break;
            right = i;
        }
        for (int i = 1; i <= MAX_H_SIZE; i++) {
            if (!isBrick(level, pos.relative(dir, i))) break;
            depth = i;
        }

        // ── Size check ──
        if (posHeight + negHeight + 1 < MIN_V_SIZE) {
            MachinePWRControllerBlock.sendError(level, pos.above(posHeight), "Height too low (<" + MIN_V_SIZE + ")", player);
            return InteractionResult.CONSUME;
        }
        if (left + right + 1 < MIN_H_SIZE) {
            MachinePWRControllerBlock.sendError(level, pos.relative(dirLeft, left), "Width too low (<" + MIN_H_SIZE + ")", player);
            return InteractionResult.CONSUME;
        }
        if (depth + 1 < MIN_H_SIZE) {
            MachinePWRControllerBlock.sendError(level, pos.relative(dir, depth), "Depth too low (<" + MIN_H_SIZE + ")", player);
            return InteractionResult.CONSUME;
        }

        // ── The core must not lie on an outer face ──
        if (posHeight == 0 || negHeight == 0 || left == 0 || right == 0) {
            MachinePWRControllerBlock.sendError(level, pos, "Core cannot be on an edge", player);
            return InteractionResult.CONSUME;
        }

        // ── The entire cuboid must consist of bricks ──
        for (int h = -negHeight; h <= posHeight; h++) {
            for (int v = -left; v <= right; v++) {
                for (int d = 0; d <= depth; d++) {
                    BlockPos at = pos.relative(dirLeft, -v).relative(dir, d).above(h);
                    if (!isBrick(level, at)) {
                        MachinePWRControllerBlock.sendError(level, at, "Graphite block missing", player);
                        return InteractionResult.CONSUME;
                    }
                }
            }
        }

        // ── Umwandeln ──
        BlockState pileState = ModBlocks.PILE_BLOCK.get().defaultBlockState();

        for (int h = -negHeight; h <= posHeight; h++) {
            for (int v = -left; v <= right; v++) {
                for (int d = 0; d <= depth; d++) {
                    BlockPos at = pos.relative(dirLeft, -v).relative(dir, d).above(h);

                    if (at.equals(pos)) {
                        level.setBlock(at, pileState.setValue(PileBlock.TYPE, PileBlockType.CORE), 3);
                        if (level.getBlockEntity(at) instanceof PileCoreBlockEntity core) {
                            core.setOrientation(PileOrientation.of(dir));
                            core.setupSize(posHeight, negHeight, left, right, depth + 1);
                            core.setChanged();
                        }
                        continue;
                    }

                    // Edge means: the block lies on at least two of the three outer faces.
                    int edgeCount = 0;
                    if (h == -negHeight || h == posHeight) edgeCount++;
                    if (v == -left || v == right) edgeCount++;
                    if (d == 0 || d == depth) edgeCount++;

                    level.setBlock(at, pileState.setValue(PileBlock.TYPE,
                            edgeCount > 1 ? PileBlockType.EDGE : PileBlockType.DUMMY), 3);

                    BlockEntity be = level.getBlockEntity(at);
                    if (be instanceof PileBaseBlockEntity pile) pile.setCore(pos);
                }
            }
        }

        return InteractionResult.CONSUME;
    }

    private boolean isBrick(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(this);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult r = assemble(level, pos, player, hand, hit);
        // Original onScrew always returns true after the face check -> drill durability wear
        if (r != InteractionResult.PASS) com.hbm_m.item.tool.ItemTooling.onScrewed(player, hand);
        return r;
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return assemble(level, pos, player, InteractionHand.MAIN_HAND, hit);
    }
    *///?}
}
