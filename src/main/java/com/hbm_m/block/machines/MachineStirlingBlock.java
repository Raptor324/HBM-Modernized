package com.hbm_m.block.machines;

import com.hbm_m.platform.StackNbt;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineStirlingBlockEntity;
import com.hbm_m.multiblock.DummyableStructureBuilder;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 1:1 {@code MachineStirling} (BlockDummyable): {@code getDimensions {1,0,1,1,1,1}}, {@code getOffset 1}, the four
 * side centers of the base are {@code makeExtra} cells ({@code TileEntityProxyCombo().power()}). One class for all
 * 3 variants (normal/steel/creative), distinguished by block identity as in the original. No GUI - right-clicking with
 * the matching large cog inserts a missing cog. Broken without a cog, it drops the "no cog" variant
 * (original item damage 1, here item tag {@link #TAG_NO_COG}).
 *
 * <p>Old worlds (single-block port): the core stays in place, and the dummy cells are added by
 * multiblock auto-repair on load ({@code MultiblockStructureHelper.attemptAutoRepair}) as soon as space is available.</p>
 */
public class MachineStirlingBlock extends DummyableMachineBlock implements com.hbm_m.interfaces.ILookOverlay {

    public MachineStirlingBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        // Original fillSpace: makeExtra at x+1, x-1, z+1, z-1 around the core
        return DummyableStructureBuilder.create()
                .box(1, 0, 1, 1, 1, 1)
                .extra(1, 0, 0)
                .extra(-1, 0, 0)
                .extra(0, 0, 1)
                .extra(0, 0, -1)
                .placementOffset(1)
                .build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Override
    public double[][] getAABBExtras() {
        return new double[][] {
            {0, 0, 0.5, -0.3, 0.4, -0.4, 1}
        };
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        // Cogs and pistons rendered by StirlingRenderer (RenderStirling); the block model remains for particles.
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineStirlingBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.STIRLING_BE.get(), MachineStirlingBlockEntity::tick);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return activate(level, pos, player, player.getItemInHand(hand));
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return activate(level, pos, player, player.getMainHandItem());
    }
    *///?}

    /** Original {@code onBlockActivated}: not sneaking, matching cog ({@code getGeatMeta}), and none installed. */
    private InteractionResult activate(Level level, BlockPos pos, Player player, ItemStack held) {

        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;

        } else if (!player.isShiftKeyDown()) {

            if (!(level.getBlockEntity(pos) instanceof MachineStirlingBlockEntity stirling))
                return InteractionResult.PASS;

            if (stirling.tryRepair(player, held)) {
                return InteractionResult.CONSUME;
            }
        }

        return InteractionResult.PASS;
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineStirlingBlock> CODEC = simpleCodec(MachineStirlingBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}

    // ---- Original Meta 1: Engine without cog (item damage 1) - in the port as an item tag ----
    // Item model: ItemProperty hbm_m:no_cog (ClientSetup) or AnimatedMachineItemRenderer ("Cog" part hidden).

    /** Item tag for original meta 1 ({@code hasCog = false}). */
    public static final String TAG_NO_COG = "no_cog";

    /** Original {@code new ItemStack(machine_stirling, 1, 1)}. */
    public static ItemStack noCogStack(net.minecraft.world.level.ItemLike item) {
        ItemStack s = new ItemStack(item);
        StackNbt.orCreate(s).putBoolean(TAG_NO_COG, true);
        return s;
    }

    public static boolean isNoCog(ItemStack stack) {
        net.minecraft.nbt.CompoundTag t = StackNbt.read(stack);
        return t != null && t.getBoolean(TAG_NO_COG);
    }

    /** Original {@code onBlockPlacedBy}: item damage 1 sets {@code hasCog = false} on the core. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (isNoCog(stack) && level.getBlockEntity(pos) instanceof MachineStirlingBlockEntity stirling) {
            stirling.setHasCog(false);
        }
    }

    /** Original {@code getDrops}: without cog drops meta 1. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> drops = super.getDrops(state, builder);
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof MachineStirlingBlockEntity stirling && !stirling.hasCog()) {
            for (ItemStack s : drops) {
                if (s.is(asItem())) StackNbt.orCreate(s).putBoolean(TAG_NO_COG, true);
            }
        }
        return drops;
    }

    /** Original {@code printHook}: heat, power, for non-creative engines load, overspeed, missing cog. */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink g, Level world, BlockPos pos) {
        if (!(world.getBlockEntity(pos) instanceof MachineStirlingBlockEntity stirling)) return;

        List<Component> text = new ArrayList<>();
        text.add(Component.literal(stirling.getHeat() + "TU/t"));
        text.add(Component.literal((stirling.hasCog() ? stirling.getPowerBuffer() : 0) + "HE/t"));

        if (this != ModBlocks.STIRLING_CREATIVE.get()) {
            int maxHeat = stirling.renderMaxHeat();
            double percent = (double) stirling.getHeat() / (double) maxHeat;
            int color = ((int) (0xFF - 0xFF * percent)) << 16 | ((int) (0xFF * percent) << 8);

            if (percent > 1D)
                color = 0xff0000;

            final int c = color;
            text.add(Component.literal(((stirling.getHeat() * 1000 / maxHeat) / 10D) + "%").withStyle(s -> s.withColor(c)));

            if (stirling.getHeat() > maxHeat) {
                final int blink = com.hbm_m.util.BobMathUtil.getBlink() ? 0xff0000 : 0xffff00;
                text.add(Component.literal("! ! ! OVERSPEED ! ! !").withStyle(s -> s.withColor(blink)));
            }

            if (!stirling.hasCog()) {
                text.add(Component.literal("Gear missing!").withStyle(s -> s.withColor(0xff0000)));
            }
        }

        com.hbm_m.interfaces.ILookOverlay.printGeneric(g, Component.translatable(getDescriptionId()), 0xffff00, 0x404000, text);
    }

    /** Original {@code addInformation}: {@code addStandardInfo} (Umschalttaste zeigt {@code .desc}). */
    @Override
    //? if < 1.21.1 {
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> list, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> list, TooltipFlag flag) {
    *///?}
        com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
    }

    // Verbatim port of the original MachineStirling.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {1, 0, 0, Direction.EAST.get3DDataValue()},
            {-1, 0, 0, Direction.WEST.get3DDataValue()},
            {0, 0, 1, Direction.SOUTH.get3DDataValue()},
            {0, 0, -1, Direction.NORTH.get3DDataValue()}
        }, facing);
    }
}
