package com.hbm_m.block.bomb;

import com.hbm_m.platform.StackNbt;

import java.util.List;

import javax.annotation.Nullable;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.bomb.VolcanoCoreBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import com.hbm_m.platform.BlockHooks;
import com.hbm_m.platform.BlockEntityItemData;

/**
 * 1:1 {@code BlockVolcano} ({@code volcano_core}, {@code volcano_rad_core}): volcano core with five modes (meta as
 * {@code MODE}, carried by the item as {@code BlockStateTag}): 0 active, 1 active/extinguishing, 2 growing, 3 growing/
 * extinguishing, 4 shield volcano (smoldering).
 */
public class VolcanoBlock extends BaseEntityBlock {

    public static final int META_STATIC_ACTIVE = 0;
    public static final int META_STATIC_EXTINGUISHING = 1;
    public static final int META_GROWING_ACTIVE = 2;
    public static final int META_GROWING_EXTINGUISHING = 3;
    public static final int META_SMOLDERING = 4;

    public static final IntegerProperty MODE = IntegerProperty.create("mode", 0, 4);

    public final boolean radioactive;

    public VolcanoBlock(Properties properties, boolean radioactive) {
        super(properties);
        this.radioactive = radioactive;
        registerDefaultState(stateDefinition.any().setValue(MODE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE);
    }

    public static boolean isGrowing(int meta) { return meta == META_GROWING_ACTIVE || meta == META_GROWING_EXTINGUISHING; }
    public static boolean isExtinguishing(int meta) { return meta == META_STATIC_EXTINGUISHING || meta == META_GROWING_EXTINGUISHING; }

    /** Item for a mode (original: item damage). */
    public static ItemStack stack(Item item, int mode) {
        ItemStack s = new ItemStack(item);
        CompoundTag bst = new CompoundTag();
        bst.putString("mode", Integer.toString(mode));
        com.hbm_m.platform.BlockEntityItemData.putState(s, bst);
        return s;
    }

    public static int modeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        //? if >= 1.21.1 {
        /*net.minecraft.world.item.component.BlockItemStateProperties bs = stack.get(net.minecraft.core.component.DataComponents.BLOCK_STATE);
        if (bs != null) {
            String m = bs.properties().get("mode");
            if (m != null) {
                try { return Integer.parseInt(m); } catch (NumberFormatException ignored) {}
            }
        }
        *///?}
        CompoundTag t = StackNbt.tag(stack);
        if (t == null || !t.contains("BlockStateTag")) return 0;
        try { return Integer.parseInt(t.getCompound("BlockStateTag").getString("mode")); } catch (NumberFormatException e) { return 0; }
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        int mode = modeOf(context.getItemInHand());
        return defaultBlockState().setValue(MODE, mode);
    }

    @Override
    //? if < 1.21.1 {
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> list, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> list, TooltipFlag flag) {
    *///?}
        int meta = modeOf(stack);
        if (meta == META_SMOLDERING) {
            list.add(Component.translatable("tooltip.hbm_m.volcano.shield").withStyle(ChatFormatting.GOLD));
            return;
        }
        list.add(isGrowing(meta) ? Component.translatable("tooltip.hbm_m.volcano.grow").withStyle(ChatFormatting.RED) : Component.translatable("tooltip.hbm_m.volcano.no_grow").withStyle(ChatFormatting.DARK_GRAY));
        list.add(isExtinguishing(meta) ? Component.translatable("tooltip.hbm_m.volcano.extinguish").withStyle(ChatFormatting.RED) : Component.translatable("tooltip.hbm_m.volcano.no_extinguish").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    //? if < 1.21.1 {
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
    //?} else {
    /*public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
    *///?}
        return stack(asItem(), state.getValue(MODE));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VolcanoCoreBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.VOLCANO_CORE.get(), VolcanoCoreBlockEntity::serverTick);
    }
    //? if >= 1.21.1 {
    /*public static final com.mojang.serialization.MapCodec<VolcanoBlock> CODEC = com.hbm_m.platform.BlockHooks.unsupportedCodec(VolcanoBlock.class);
    @Override protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() { return CODEC; }
    *///?}
}
