package com.hbm_m.platform.legacy;

import com.hbm_m.platform.legacy.mixin.BlockBehaviourInvoker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * [26.x] {@code BlockBehaviour} hooks with the 1.21.1 signature, which changed in 1.21.2+.
 *
 * <p>Via interface injection ({@code aw/26.3.interfaces.json}), the compiler sees this interface on
 * {@code BlockBehaviour} so existing {@code @Override}s compile unchanged. At runtime, it is attached by
 * {@link com.hbm_m.platform.legacy.mixin.BlockBehaviourLegacyHooksMixin};
 * {@link com.hbm_m.platform.legacy.mixin.BlockStateBaseLegacyHooksMixin} calls the old methods at the call sites
 * in {@code BlockStateBase}. The defaults call the block's new vanilla method (the extra arguments
 * of the new signature come from {@link Context}), so {@code super.xyz(...)} yields the vanilla behavior.
 *
 * <p>Approximations: {@code neighborChanged} receives as {@code fromPos} the neighbor position from {@code Orientation}
 * (or {@code pos} if none is set); {@code getOcclusionShape}/{@code propagatesSkylightDown} are queried as in
 * 1.21.1 in the state cache with {@code EmptyBlockGetter}/{@code BlockPos.ZERO}.
 */
public interface LegacyBlockBehaviourHooks {

	default void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos fromPos, boolean movedByPiston) {
	}

	default void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
	}

	default VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
		return ((BlockBehaviourInvoker) this).hbm_m$getOcclusionShape(state);
	}

	default boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
		return ((BlockBehaviourInvoker) this).hbm_m$propagatesSkylightDown(state);
	}

	default BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
			BlockPos pos, BlockPos neighborPos) {
		Context c = Context.CURRENT.get();
		return ((BlockBehaviourInvoker) this).hbm_m$updateShape(state, level, c.tickAccess != null ? c.tickAccess : level,
				pos, direction, neighborPos, neighborState, c.random != null ? c.random : level.getRandom());
	}

	default ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return ((BlockBehaviourInvoker) this).hbm_m$getCloneItemStack(level, pos, state, Context.CURRENT.get().includeData);
	}

	default int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
		return ((BlockBehaviourInvoker) this).hbm_m$getAnalogOutputSignal(state, level, pos, Context.CURRENT.get().direction);
	}

	/** Arguments of the new signature unknown to the old one (per thread, set by the BlockStateBase mixin). */
	final class Context {
		public static final ThreadLocal<Context> CURRENT = ThreadLocal.withInitial(Context::new);

		public ScheduledTickAccess tickAccess;
		public RandomSource random;
		public boolean includeData;
		public Direction direction = Direction.NORTH;
	}
}
