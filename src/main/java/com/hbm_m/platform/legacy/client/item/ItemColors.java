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
 * [26.x] Item colors in the style of {@code ColorHandlerRegistry.registerItemColors(color, items...)} (Architectury 22
 * no longer has this). In 26.x tints come from tint sources in the item definitions; the generated definitions
 * use {@code {"type": "hbm_m:legacy_color", "index": n}} ({@link LegacyTint}), which looks them up here.
 * Rule {@code mc26_item_colors}.
 */
public final class ItemColors {

	private static final Map<Item, ItemColor> COLORS = new ConcurrentHashMap<>();

	private ItemColors() {}

	@FunctionalInterface
	public interface ItemColor {
		int getColor(ItemStack stack, int tintIndex);
	}

	/** Items as {@link ItemLike}, {@code Supplier<? extends ItemLike>}, or arrays thereof. */
	public static void registerItemColors(ItemColor color, Object... items) {
		for (Object item : items) {
			register(color, item);
		}
	}

	/**
	 * Registered in the mod constructor, i.e. before items exist - Supplier/ItemLike are therefore resolved
	 * on the first color lookup (after registration).
	 */
	private static final java.util.List<Map.Entry<ItemColor, Object>> PENDING = new java.util.ArrayList<>();

	private static void register(ItemColor color, Object item) {
		synchronized (PENDING) {
			PENDING.add(Map.entry(color, item));
		}
	}

	private static void resolvePending() {
		synchronized (PENDING) {
			if (PENDING.isEmpty()) return;
			for (Map.Entry<ItemColor, Object> e : PENDING) {
				resolve(e.getKey(), e.getValue());
			}
			PENDING.clear();
		}
	}

	private static void resolve(ItemColor color, Object item) {
		if (item instanceof Object[] array) {
			for (Object o : array) resolve(color, o);
		} else if (item instanceof Supplier<?> supplier) {
			try {
				resolve(color, supplier.get());
			} catch (RuntimeException ex) {
				// Item not registered in this version
			}
		} else if (item instanceof ItemLike like) {
			COLORS.put(like.asItem(), color);
		}
	}

	/** White (no tint) when no handler is registered. */
	public static int color(ItemStack stack, int tintIndex) {
		resolvePending();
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
