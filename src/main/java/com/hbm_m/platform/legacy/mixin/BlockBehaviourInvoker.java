package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** [26.x] Aufruf der geschützten neuen {@code BlockBehaviour}-Methoden aus {@code LegacyBlockBehaviourHooks}. */
@Mixin(BlockBehaviour.class)
public interface BlockBehaviourInvoker {

	@Invoker("getOcclusionShape")
	VoxelShape hbm_m$getOcclusionShape(BlockState state);

	@Invoker("propagatesSkylightDown")
	boolean hbm_m$propagatesSkylightDown(BlockState state);

	@Invoker("updateShape")
	BlockState hbm_m$updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random);

	@Invoker("getCloneItemStack")
	ItemStack hbm_m$getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData);

	@Invoker("getAnalogOutputSignal")
	int hbm_m$getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction);
}
