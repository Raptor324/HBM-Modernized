package com.hbm_m.platform.legacy.client.model;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Ersatz für das entfernte {@code ItemOverrides}. Item-Varianten laufen in 26.x über Item-Definitionen
 * ({@code assets/<ns>/items}); die alten Overrides kompilieren weiter, werden aber nicht mehr befragt.
 */
public class ItemOverrides {

	public static final ItemOverrides EMPTY = new ItemOverrides();

	public @Nullable BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
			@Nullable LivingEntity entity, int seed) {
		return model;
	}
}
