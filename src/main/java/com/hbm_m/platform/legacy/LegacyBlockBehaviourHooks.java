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
 * [26.x] {@code BlockBehaviour}-Hooks mit der Signatur aus 1.21.1, die sich ab 1.21.2 geändert hat.
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf
 * {@code BlockBehaviour}, sodass die bestehenden {@code @Override}s unverändert kompilieren. Zur Laufzeit hängt es
 * {@link com.hbm_m.platform.legacy.mixin.BlockBehaviourLegacyHooksMixin} an;
 * {@link com.hbm_m.platform.legacy.mixin.BlockStateBaseLegacyHooksMixin} ruft die alten Methoden an den Aufrufstellen
 * in {@code BlockStateBase} auf. Die Defaults rufen die neue Vanilla-Methode des Blocks auf (die Zusatz-Argumente
 * der neuen Signatur kommen aus {@link Context}), sodass {@code super.xyz(...)} das Vanilla-Verhalten liefert.
 *
 * <p>Näherungen: {@code neighborChanged} bekommt als {@code fromPos} die Nachbarposition aus der {@code Orientation}
 * (oder {@code pos}, wenn keine gesetzt ist); {@code getOcclusionShape}/{@code propagatesSkylightDown} werden wie in
 * 1.21.1 im State-Cache mit {@code EmptyBlockGetter}/{@code BlockPos.ZERO} abgefragt.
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

	/** Argumente der neuen Signatur, die die alte nicht kennt (pro Thread, gesetzt vom BlockStateBase-Mixin). */
	final class Context {
		public static final ThreadLocal<Context> CURRENT = ThreadLocal.withInitial(Context::new);

		public ScheduledTickAccess tickAccess;
		public RandomSource random;
		public boolean includeData;
		public Direction direction = Direction.NORTH;
	}
}
