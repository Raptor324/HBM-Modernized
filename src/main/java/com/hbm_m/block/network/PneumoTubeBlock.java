package com.hbm_m.block.network;

import com.google.common.collect.ImmutableMap;
import com.hbm_m.api.pneumatic.IPneumaticConnector;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.network.pneumatic.PneumoTubeBlockEntity;
import com.hbm_m.item.ModItems;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * 1:1 port of {@code PneumoTube} (1.7.10): the pneumatic tube.
 *
 * <p>The hitbox is the 5/16 to 11/16 core plus an arm to each side where something is
 * connected - this includes other tubes, blocks with a pneumatic connection, and the
 * two configured working sides of the tube itself.</p>
 *
 * <p>Controls match the original: <b>right-click with a screwdriver</b> cycles the intake side
 * one step, <b>sneaking</b> cycles the output side. It cycles through all six
 * directions plus "off"; sides with another tube are skipped, and it stops on the
 * first side with an inventory. A normal right-click opens
 * the GUI - but only if the tube has one of the two roles.</p>
 */
public class PneumoTubeBlock extends BaseEntityBlock {

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

    public static final Map<Direction, BooleanProperty> PROPERTY_BY_DIRECTION = ImmutableMap.of(
            Direction.NORTH, NORTH, Direction.SOUTH, SOUTH,
            Direction.WEST, WEST, Direction.EAST, EAST,
            Direction.UP, UP, Direction.DOWN, DOWN);

    /** Original: Kern von 0.3125 bis 0.6875, also 5/16 bis 11/16. */
    private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);
    private static final Map<Direction, VoxelShape> ARMS = ImmutableMap.of(
            Direction.NORTH, Block.box(5, 5, 0, 11, 11, 5),
            Direction.SOUTH, Block.box(5, 5, 11, 11, 11, 16),
            Direction.WEST, Block.box(0, 5, 5, 5, 11, 11),
            Direction.EAST, Block.box(11, 5, 5, 16, 11, 11),
            Direction.UP, Block.box(5, 11, 5, 11, 16, 11),
            Direction.DOWN, Block.box(5, 0, 5, 11, 5, 11));

    public PneumoTubeBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any()
                .setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false)
                .setValue(WEST, false).setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = CORE;
        for (Direction dir : Direction.values()) {
            if (state.getValue(PROPERTY_BY_DIRECTION.get(dir))) {
                shape = Shapes.or(shape, ARMS.get(dir));
            }
        }
        return shape;
    }

    // ── Connections ────────────────────────────────────────────────────────

    /** Original: {@code canConnectTo} plus the two working sides from {@code setBlockBoundsBasedOnState}. */
    private boolean connects(LevelAccessor level, BlockPos pos, Direction dir) {
        BlockEntity self = level.getBlockEntity(pos);
        if (self instanceof PneumoTubeBlockEntity tube) {
            if (tube.getInsertionDir() == dir || tube.getEjectionDir() == dir) return true;
        }

        BlockPos neighborPos = pos.relative(dir);
        if (level.getBlockState(neighborPos).is(this)) return true;

        BlockEntity neighbor = level.getBlockEntity(neighborPos);
        if (neighbor instanceof IPneumaticConnector connector) {
            return connector.canConnectPneumatic(dir.getOpposite());
        }
        return false;
    }

    public BlockState getConnectionState(LevelAccessor level, BlockPos pos) {
        BlockState state = defaultBlockState();
        for (Direction dir : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(dir), connects(level, pos, dir));
        }
        return state;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return getConnectionState(ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction facing, BlockState facingState,
                                  LevelAccessor level, BlockPos currentPos, BlockPos facingPos) {
        return getConnectionState(level, currentPos);
    }

    // ── BlockEntity ─────────────────────────────────────────────────────────

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PneumoTubeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PNEUMO_TUBE_BE.get(),
                (lvl, pos, st, be) -> PneumoTubeBlockEntity.tick(lvl, pos, st, (PneumoTubeBlockEntity) be));
    }

    /**
     * The fifteen slots hold filter templates only, not real items - nothing must
     * drop on break, otherwise it could be used for duplication.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        super.onRemove(state, level, pos, newState, isMoving);
    }

    // ── Interaction ───────────────────────────────────────────────────────────

    /**
     * 1:1 port of {@code onScrew}: advance the working side by one step.
     *
     * <p>The cycle goes through the six directions and ends at "off" - hence seven steps.
     * Tubes are skipped because two adjacent tubes are part of the same network anyway,
     * and it stops at the first inventory.</p>
     */
    private InteractionResult screw(Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof PneumoTubeBlockEntity tube)) return InteractionResult.PASS;

        boolean sneaking = player.isShiftKeyDown();
        Direction rot = sneaking ? tube.getEjectionDir() : tube.getInsertionDir();
        Direction other = sneaking ? tube.getInsertionDir() : tube.getEjectionDir();

        for (int i = 0; i < 7; i++) {
            rot = nextDirection(rot);
            if (rot == null) break;              // "off" is always valid
            if (rot == other) continue;          // the other role is already set there
            BlockEntity neighbor = level.getBlockEntity(pos.relative(rot));
            if (neighbor instanceof PneumoTubeBlockEntity) continue;
            if (neighbor != null) break;         // an inventory - stop the cycle here
        }

        if (sneaking) tube.setEjectionDir(rot); else tube.setInsertionDir(rot);

        BlockState nextState = getConnectionState(level, pos);
        level.setBlock(pos, nextState, 3);
        level.sendBlockUpdated(pos, nextState, nextState, 3);
        return InteractionResult.CONSUME;
    }

    /** The original's cycle: {@code (ordinal + 1) % 7}, where 6 stands for "off". */
    @Nullable
    private static Direction nextDirection(@Nullable Direction current) {
        int next = (current == null ? 6 : current.ordinal()) + 1;
        next %= 7;
        return next == 6 ? null : Direction.values()[next];
    }

    private InteractionResult interact(BlockState state, Level level, BlockPos pos,
                                       Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);

        if (held.getItem() == ModItems.SCREWDRIVER.get()) {
            return screw(level, pos, player);
        }

        if (player.isShiftKeyDown()) return InteractionResult.PASS;

        // Original: without a role the tube has nothing to configure, the click does nothing.
        if (!(level.getBlockEntity(pos) instanceof PneumoTubeBlockEntity tube)) return InteractionResult.PASS;
        if (!tube.isCompressor() && !tube.isEndpoint()) return InteractionResult.PASS;

        // E8 (fork, Space addon only): compressor with fluid identifier -> select gas type (Space PneumoTube.onBlockActivated)
        if (tube.isCompressor() && com.hbm_m.api.space.SpaceApi.forkActive()
                && held.getItem() instanceof com.hbm_m.interfaces.IItemFluidIdentifier ident) {
            if (!level.isClientSide()) {
                net.minecraft.world.level.material.Fluid fluid = ident.getType(level, pos, held);
                com.hbm_m.inventory.fluid.FluidType type = fluid == null ? null : com.hbm_m.inventory.fluid.FluidType.forFluid(fluid);
                boolean canUse = type != null
                        && !type.hasTrait(com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Amat.class)
                        && !type.hasTrait(com.hbm_m.inventory.fluid.trait.FT_Corrosive.class)
                        && (type.hasTrait(com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Gaseous.class)
                            || type.hasTrait(com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Gaseous_ART.class));

                if (canUse) {
                    tube.getTank().setTankType(fluid);
                    tube.setChanged();
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Changed type to ").withStyle(net.minecraft.ChatFormatting.YELLOW)
                            .append(type.getLocalizedName()).append("!"));
                } else {
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Invalid gas!").withStyle(net.minecraft.ChatFormatting.RED));
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        if (!level.isClientSide()) {
            MenuRegistry.openExtendedMenu((ServerPlayer) player, tube, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return interact(state, level, pos, player, hand);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return interact(state, level, pos, player, InteractionHand.MAIN_HAND);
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

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PneumoTubeBlock> CODEC = simpleCodec(PneumoTubeBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}
