package com.hbm_m.block.machines.icf;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.MachinePWRControllerBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.icf.ICFControllerBlockEntity;
import com.hbm_m.blockentity.machines.icf.ICFPhantomBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code MachineICFController} (1.7.10): the control console that assembles the laser.
 *
 * <p>A right-click starts the search. It begins <b>behind</b> the console and expands from there:
 * cells, emitters, capacitors, and turbochargers continue the search, while casing and ports
 * terminate the path at that block. If the search hits anything other than a laser component, it
 * aborts with an error message at that exact position and nothing is built. At most
 * {@value #MAX_SIZE} blocks.</p>
 *
 * <p>If the search succeeds, each found component is replaced by an {@link ICFPhantomBlock
 * placeholder} that remembers what it was. Afterward the controller counts how much of it is
 * actually connected; see {@link ICFControllerBlockEntity#setup}.</p>
 *
 * <p><b>Deviation:</b> the original works recursively; here the same search runs using a stack
 * so it does not overflow the call stack at a thousand blocks. The result is identical.</p>
 */
public class ICFControllerBlock extends BaseEntityBlock implements com.hbm_m.interfaces.ILookOverlay {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** Original: {@code maxSize = 1024}. */
    public static final int MAX_SIZE = 1024;

    public ICFControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        // Original: the front faces the player, so the laser lies behind it.
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ICFControllerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.ICF_CONTROLLER_BE.get(),
                (lvl, pos, st, be) -> ICFControllerBlockEntity.tick(lvl, pos, st, (ICFControllerBlockEntity) be));
    }

    /** Crosshair HUD: port of {@code MachineICFController.printHook} (console HE buffer). */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof ICFControllerBlockEntity icf)) return;

        java.util.List<net.minecraft.network.chat.Component> text = new java.util.ArrayList<>();
        text.add(net.minecraft.network.chat.Component.literal(
                shortNumber(icf.getSyncedEnergy()) + "/" + shortNumber(icf.getMaxEnergyStored()) + "HE"));

        com.hbm_m.interfaces.ILookOverlay.printGeneric(guiGraphics,
                net.minecraft.network.chat.Component.translatable(getDescriptionId()), 0xffff00, 0x404000, text);
    }

    /** Port of {@code BobMathUtil.getShortNumber} (as in original: k/M/G/T/P/E with two decimal places). */
    private static String shortNumber(long value) {
        double res;
        String suffix = "";
        long abs = Math.abs(value);
        if (abs >= 1_000_000_000_000_000_000L) { res = value / 1.0E18; suffix = "E"; }
        else if (abs >= 1_000_000_000_000_000L) { res = value / 1.0E15; suffix = "P"; }
        else if (abs >= 1_000_000_000_000L) { res = value / 1.0E12; suffix = "T"; }
        else if (abs >= 1_000_000_000L) { res = value / 1.0E9; suffix = "G"; }
        else if (abs >= 1_000_000L) { res = value / 1.0E6; suffix = "M"; }
        else if (abs >= 1_000L) { res = value / 1.0E3; suffix = "k"; }
        else { return Long.toString(value); }
        res = res <= -100.0 ? Math.round(res * 10.0) / 10.0 : Math.round(res * 100.0) / 100.0;
        return res + suffix;
    }

    // ── Zusammenbau ─────────────────────────────────────────────────────────

    /** 1:1-Port von {@code assemble} samt {@code floodFill}. */
    private void assemble(Level level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof ICFControllerBlockEntity controller)) return;

        Map<BlockPos, ICFLaserPart> assembly = new HashMap<>();
        List<BlockPos> ports = new ArrayList<>();
        Set<BlockPos> cells = new HashSet<>();
        Set<BlockPos> emitters = new HashSet<>();
        Set<BlockPos> capacitors = new HashSet<>();
        Set<BlockPos> turbochargers = new HashSet<>();

        // Original: the search starts behind the console.
        Direction dir = level.getBlockState(pos).getValue(FACING).getOpposite();

        boolean errored = !floodFill(level, pos.relative(dir), player, assembly, ports,
                cells, emitters, capacitors, turbochargers);

        if (errored) {
            controller.setAssembled(false);
            return;
        }

        for (Map.Entry<BlockPos, ICFLaserPart> entry : assembly.entrySet()) {
            BlockPos at = entry.getKey();
            ICFLaserPart part = entry.getValue();

            level.setBlock(at, ModBlocks.ICF_BLOCK.get().defaultBlockState()
                    .setValue(ICFPhantomBlock.PORT, part == ICFLaserPart.PORT), 3);

            if (level.getBlockEntity(at) instanceof ICFPhantomBlockEntity phantom) {
                phantom.setup(part, pos);
            }
        }

        controller.setup(ports, cells, emitters, capacitors, turbochargers);
        controller.setAssembled(true);
    }

    /**
     * 1:1 port of {@code floodFill}, using a stack instead of recursion.
     *
     * @return false as soon as an invalid block is encountered or the size limit is exceeded
     */
    private boolean floodFill(Level level, BlockPos start, Player player,
                              Map<BlockPos, ICFLaserPart> assembly, List<BlockPos> ports,
                              Set<BlockPos> cells, Set<BlockPos> emitters,
                              Set<BlockPos> capacitors, Set<BlockPos> turbochargers) {

        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);

        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            if (assembly.containsKey(at)) continue;

            if (assembly.size() >= MAX_SIZE) {
                MachinePWRControllerBlock.sendError(level, at, "Max size exceeded", player);
                return false;
            }

            Block block = level.getBlockState(at).getBlock();
            if (!(block instanceof ICFLaserComponentBlock component)) {
                MachinePWRControllerBlock.sendError(level, at, "Non-laser block", player);
                return false;
            }

            ICFLaserPart part = component.getPart();
            assembly.put(at.immutable(), part);

            switch (part) {
                case CASING -> { }
                case PORT -> ports.add(at.immutable());
                case CELL -> cells.add(at.immutable());
                case EMITTER -> emitters.add(at.immutable());
                case CAPACITOR -> capacitors.add(at.immutable());
                case TURBO -> turbochargers.add(at.immutable());
            }

            // Original: the outer shell ends the path, everything else propagates further.
            if (part.isCasing()) continue;

            for (Direction offset : Direction.values()) queue.add(at.relative(offset));
        }

        return true;
    }

    private InteractionResult interact(Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (player.isShiftKeyDown()) return InteractionResult.PASS;

        if (level.getBlockEntity(pos) instanceof ICFControllerBlockEntity controller
                && !controller.isAssembled()) {
            assemble(level, pos, player);
        }
        return InteractionResult.CONSUME;
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return interact(level, pos, player);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return interact(level, pos, player);
    }
    *///?}

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<ICFControllerBlock> CODEC = simpleCodec(ICFControllerBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}
