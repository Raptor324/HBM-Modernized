package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.world.gen.ImpactWorldGen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * [26.x] Ersatz für {@code ImpactConfiguredFeatureMixin}: {@code ConfiguredFeature} gibt es nicht mehr, deshalb
 * fragt der Filter beim Platzieren des {@link PlacedFeature} (siehe {@link ImpactWorldGen#allowDecoration}).
 */
@Mixin(PlacedFeature.class)
public abstract class ImpactPlacedFeatureMixin {

	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void hbm_m$impactDecoration(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		PlacedFeature self = (PlacedFeature) (Object) this;
		if (!ImpactWorldGen.allowDecoration(level, self.feature().value(), pos, random)) {
			cir.setReturnValue(false);
		}
	}
}
