package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.platform.legacy.LegacyBlockBehaviourHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * [26.x] Leitet die neuen {@code BlockStateBase}-Aufrufe auf die alten Hooks aus {@link LegacyBlockBehaviourHooks} um.
 * Deren Defaults rufen die neue Block-Methode auf, daher bleibt Vanilla-Verhalten erhalten, wenn ein Block nichts
 * überschreibt.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseLegacyHooksMixin {

	@Shadow
	public abstract Block getBlock();

	@Shadow
	protected abstract BlockState asState();

	private LegacyBlockBehaviourHooks hbm_m$hooks() {
		return (LegacyBlockBehaviourHooks) this.getBlock();
	}

	@Inject(method = "handleNeighborChanged", at = @At("TAIL"))
	private void hbm_m$neighborChanged(Level level, BlockPos pos, Block neighborBlock, Orientation orientation,
			boolean movedByPiston, CallbackInfo ci) {
		BlockPos fromPos = orientation == null ? pos : pos.relative(orientation.getFront().getOpposite());
		hbm_m$hooks().neighborChanged(this.asState(), level, pos, neighborBlock, fromPos, movedByPiston);
	}

	@Inject(method = "entityInside", at = @At("TAIL"))
	private void hbm_m$entityInside(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier,
			boolean intersects, CallbackInfo ci) {
		hbm_m$hooks().entityInside(this.asState(), level, pos, entity);
	}

	@Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
	private void hbm_m$updateShape(LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
			BlockPos neighborPos, BlockState neighborState, RandomSource random, CallbackInfoReturnable<BlockState> cir) {
		if (!(level instanceof LevelAccessor accessor)) {
			return;
		}
		LegacyBlockBehaviourHooks.Context c = LegacyBlockBehaviourHooks.Context.CURRENT.get();
		ScheduledTickAccess prevTicks = c.tickAccess;
		RandomSource prevRandom = c.random;
		c.tickAccess = ticks;
		c.random = random;
		try {
			cir.setReturnValue(hbm_m$hooks().updateShape(this.asState(), direction, neighborState, accessor, pos, neighborPos));
		} finally {
			c.tickAccess = prevTicks;
			c.random = prevRandom;
		}
	}

	@Inject(method = "getCloneItemStack", at = @At("HEAD"), cancellable = true)
	private void hbm_m$getCloneItemStack(LevelReader level, BlockPos pos, boolean includeData, CallbackInfoReturnable<ItemStack> cir) {
		LegacyBlockBehaviourHooks.Context c = LegacyBlockBehaviourHooks.Context.CURRENT.get();
		boolean prev = c.includeData;
		c.includeData = includeData;
		try {
			cir.setReturnValue(hbm_m$hooks().getCloneItemStack(level, pos, this.asState()));
		} finally {
			c.includeData = prev;
		}
	}

	@Inject(method = "getAnalogOutputSignal", at = @At("HEAD"), cancellable = true)
	private void hbm_m$getAnalogOutputSignal(Level level, BlockPos pos, Direction direction, CallbackInfoReturnable<Integer> cir) {
		LegacyBlockBehaviourHooks.Context c = LegacyBlockBehaviourHooks.Context.CURRENT.get();
		Direction prev = c.direction;
		c.direction = direction;
		try {
			cir.setReturnValue(hbm_m$hooks().getAnalogOutputSignal(this.asState(), level, pos));
		} finally {
			c.direction = prev;
		}
	}

	@Redirect(method = "initCache", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;getOcclusionShape(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
	private VoxelShape hbm_m$getOcclusionShape(Block block, BlockState state) {
		return ((LegacyBlockBehaviourHooks) block).getOcclusionShape(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	@Redirect(method = "initCache", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;propagatesSkylightDown(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
	private boolean hbm_m$propagatesSkylightDown(Block block, BlockState state) {
		return ((LegacyBlockBehaviourHooks) block).propagatesSkylightDown(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}
}
