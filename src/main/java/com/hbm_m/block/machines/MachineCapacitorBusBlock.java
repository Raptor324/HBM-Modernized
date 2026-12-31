package com.hbm_m.block.machines;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.util.StandardInfo;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * Port of {@code MachineCapacitorBus} (1.7.10 Original): TE-less directional output bus block
 * for {@link MachineCapacitorBlock}. Can be chained in a straight line behind a capacitor.
 */
public class MachineCapacitorBusBlock extends Block {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public MachineCapacitorBusBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Port of {@code MachineCapacitorBus.onBlockPlacedBy} ({@code BlockPistonBase.determineOrientation}). */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    /** Port of {@code MachineCapacitorBus.canConnect} ({@code IEnergyConnectorBlock}). */
    public boolean canConnect(BlockState state, Direction side) {
        return state.getValue(FACING) == side;
    }

    /** Port of {@code MachineCapacitorBus.addInformation} ({@code ITooltipProvider.addStandardInfo}). */
    //? if < 1.21.1 {
    @Override
    public void appendHoverText(ItemStack pStack, @Nullable BlockGetter pLevel, List<Component> pTooltip, TooltipFlag pFlag) {
    //?} else {
    /*@Override
    public void appendHoverText(ItemStack pStack, net.minecraft.world.item.Item.TooltipContext pLevel, List<Component> pTooltip, TooltipFlag pFlag) {
    *///?}
        super.appendHoverText(pStack, pLevel, pTooltip, pFlag);
        StandardInfo.add(pTooltip, this.getDescriptionId() + ".desc");
    }
}
