package com.hbm_m.platform.legacy.client.item;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * [26.x] Item-Farben im Stil von {@code ColorHandlerRegistry.registerItemColors(color, items...)} (Architectury 22 hat
 * das nicht mehr). In 26.x kommen Tönungen aus Tint-Quellen in den Item-Definitionen; die generierten Definitionen
 * nutzen {@code {"type": "hbm_m:legacy_color", "index": n}} ({@link LegacyTint}), das hier nachschlägt.
 * Regel {@code mc26_item_colors}.
 */
public final class ItemColors {

	private static final Map<Item, ItemColor> COLORS = new ConcurrentHashMap<>();

	private ItemColors() {}

	@FunctionalInterface
	public interface ItemColor {
		int getColor(ItemStack stack, int tintIndex);
	}

	/** Items als {@link ItemLike}, {@code Supplier<? extends ItemLike>} oder Arrays davon. */
	public static void registerItemColors(ItemColor color, Object... items) {
		for (Object item : items) {
			register(color, item);
		}
	}

	private static void register(ItemColor color, Object item) {
		if (item instanceof Object[] array) {
			for (Object o : array) register(color, o);
		} else if (item instanceof ItemLike like) {
			COLORS.put(like.asItem(), color);
		} else if (item instanceof Supplier<?> supplier) {
			register(color, supplier.get());
		}
	}

	/** Weiß (keine Tönung), wenn kein Handler registriert ist. */
	public static int color(ItemStack stack, int tintIndex) {
		ItemColor color = COLORS.get(stack.getItem());
		return color == null ? -1 : color.getColor(stack, tintIndex);
	}

	public record LegacyTint(int index) implements ItemTintSource {
		public static final MapCodec<LegacyTint> MAP_CODEC = Codec.INT.fieldOf("index").xmap(LegacyTint::new, LegacyTint::index);

		@Override
		public int calculate(ItemStack stack, ClientLevel level, LivingEntity entity) {
			return ItemColors.color(stack, index);
		}

		@Override
		public MapCodec<LegacyTint> type() {
			return MAP_CODEC;
		}
	}
}
