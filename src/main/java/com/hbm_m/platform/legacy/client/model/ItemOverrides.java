package com.hbm_m.platform.legacy.client.model;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Replacement for the removed {@code ItemOverrides}. Item variants in 26.x run through item definitions
 * ({@code assets/<ns>/items}); the legacy overrides still compile, but are no longer queried.
 */
public class ItemOverrides {

	public static final ItemOverrides EMPTY = new ItemOverrides();

	public @Nullable BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
			@Nullable LivingEntity entity, int seed) {
		return model;
	}
}
