package com.hbm_m.block.bomb;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.advancement.ModAdvancements;
import com.hbm_m.api.bomb.IBomb;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.bomb.NukeThinManBlockEntity;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.effect.EntityFalloutRain;
import com.hbm_m.explosion.ExplosionNukeSmall;
import com.hbm_m.explosion.NuclearExplosionAPI;
import com.hbm_m.interfaces.IDetonatable;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;
import com.hbm_m.util.WorldUtil;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Thin Man: a five block long bomb whose result depends on how pure its plutonium is
 * (see {@link ThinManCharge}) - full detonation, or a small but very dirty fizzle.
 */
public class NukeThinManBlock extends BaseEntityBlock implements IMultiblockController, IBomb, IDetonatable {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** The fizzle barely leaves a crater ... */
    private static final ExplosionNukeSmall.MukeParams FIZZLE = new ExplosionNukeSmall.MukeParams()
            .particle("tinytot").blastRadius(6F).killRadius(15F).resolution(32).shrapnelCount(0)
            // ... but five times the chunk radiation of a medium mini nuke
            .radiationLevel(15F);
    private static final int FIZZLE_FALLOUT_RADIUS = 60;
    /** Igniter and everyone this close get the advancement for the outcome they saw. */
    private static final double WITNESS_RANGE = 150D;

    private final MultiblockStructureHelper structureHelper;

    public NukeThinManBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        this.structureHelper = defineStructure();
    }

    /** 1 wide, 1 high, 5 long; the core sits in the middle, the nose points to FACING. */
    private static MultiblockStructureHelper defineStructure() {
        VoxelShape body = Block.box(2, 0, 0, 14, 14, 16);
        Map<Character, VoxelShape> shapes = Map.of('A', body, 'C', body);
        return MultiblockStructureHelper.createFromLayersWithRoles(
            new String[][] { { "A", "A", "C", "A", "A" } },
            Map.of(),
            () -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState(),
            Map.of('A', PartRole.DEFAULT, 'C', PartRole.CONTROLLER),
            shapes,
            shapes
        );
    }

    // ─── Detonation ──────────────────────────────────────────────────────────

    @Override
    public boolean onDetonate(Level level, BlockPos pos, BlockState state, Player player) {
        if (level.isClientSide) return false;
        return detonate(level, pos, player).wasSuccessful();
    }

    @Override
    public BombReturnCode explode(Level level, BlockPos pos) {
        return detonate(level, pos, null);
    }

    private BombReturnCode detonate(Level level, BlockPos pos, @Nullable Player igniter) {
        if (level.isClientSide) return BombReturnCode.UNDEFINED;
        if (!(level.getBlockEntity(pos) instanceof NukeThinManBlockEntity bomb)) return BombReturnCode.UNDEFINED;
        return detonate(level, pos, igniter, ThinManCharge.rollFizzle(bomb.getPu240Share(), level.random));
    }

    /**
     * Sets off a loaded bomb at its core with a fixed outcome instead of rolling the dice.
     * Used by {@link #explode}/{@link #onDetonate} after the roll, and by the GameTests.
     */
    public BombReturnCode detonate(Level level, BlockPos pos, @Nullable Player igniter, boolean fizzle) {
        if (level.isClientSide) return BombReturnCode.UNDEFINED;
        if (!(level.getBlockEntity(pos) instanceof NukeThinManBlockEntity bomb)) return BombReturnCode.UNDEFINED;
        if (!bomb.isReady()) return BombReturnCode.ERROR_MISSING_COMPONENT;

        bomb.clearContent();
        structureHelper.destroyStructure(level, pos, level.getBlockState(pos).getValue(FACING));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);

        double x = pos.getX() + 0.5D, y = pos.getY() + 0.5D, z = pos.getZ() + 0.5D;
        // Before the blast, so that it also counts for whoever dies in it
        String advancement = fizzle ? ModAdvancements.THIN_MAN_FIZZLE : ModAdvancements.THIN_MAN_JACKPOT;
        if (igniter != null) ModAdvancements.grant(igniter, advancement);
        ModAdvancements.grantNearby(level, x, y, z, WITNESS_RANGE, advancement);

        if (fizzle) {
            tellWitnesses(level, x, y, z, igniter, Component.translatable("message.hbm_m.thin_man_fizzle"));
            fizzle(level, x, y, z);
        } else {
            NuclearExplosionAPI.startLargeNuke(level, x, y, z, ThinManCharge.fullRadius());
        }
        return BombReturnCode.DETONATED;
    }

    /** Chat line for the igniter (wherever they are) and everyone within {@link #WITNESS_RANGE}. */
    private static void tellWitnesses(Level level, double x, double y, double z, @Nullable Player igniter, Component text) {
        Set<Player> players = new HashSet<>(level.getEntitiesOfClass(Player.class,
                new AABB(x, y, z, x, y, z).inflate(WITNESS_RANGE)));
        if (igniter != null) players.add(igniter);
        for (Player player : players) {
            if (player instanceof ServerPlayer serverPlayer) serverPlayer.sendSystemMessage(text);
        }
    }

    private static void fizzle(Level level, double x, double y, double z) {
        ExplosionNukeSmall.explode(level, x, y, z, FIZZLE);

        EntityFalloutRain fallout = new EntityFalloutRain(ModEntities.NUKE_FALLOUT_RAIN.get(), level);
        fallout.setPos(x, y, z);
        fallout.setScale(FIZZLE_FALLOUT_RADIUS);
        WorldUtil.loadAndSpawnEntityInWorld(fallout);
    }

    // ─── Multiblock ──────────────────────────────────────────────────────────

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            placeMultiblockStructure(level, pos, state);
        }
        if (level.hasNeighborSignal(pos)) {
            explode(level, pos);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        if (!level.isClientSide && level.getBlockState(pos).getBlock() == this && level.hasNeighborSignal(pos)) {
            explode(level, pos);
        }
    }

    @Override
    public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        return super.canSurvive(state, level, pos) && canSurviveMultiblockPlacement(state, level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof NukeThinManBlockEntity bomb) {
                Containers.dropContents(level, pos, bomb);
            }
            structureHelper.destroyStructure(level, pos, state.getValue(FACING));
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public MultiblockStructureHelper getStructureHelper() {
        return structureHelper;
    }

    @Override
    public PartRole getPartRole(BlockPos localOffset) {
        return structureHelper != null ? structureHelper.resolvePartRole(localOffset, this) : PartRole.DEFAULT;
    }

    // ─── Block basics ────────────────────────────────────────────────────────

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // Own cell only: otherwise the server rejects clicks that land in another cell of the long body
        return structureHelper.getControllerCellShape(state.getValue(FACING));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NukeThinManBlockEntity(pos, state);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return openMenu(level, pos, player);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return openMenu(level, pos, player);
    }
    *///?}

    private InteractionResult openMenu(Level level, BlockPos pos, Player player) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof MenuProvider provider) {
            MenuRegistry.openExtendedMenu(sp, provider, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    //? if > 1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<NukeThinManBlock> CODEC = simpleCodec(NukeThinManBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    *///?}
}
