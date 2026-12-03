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

	/**
	 * Registriert wird im Mod-Konstruktor, also bevor die Items existieren - Supplier/ItemLike werden deshalb erst
	 * beim ersten Farbaufruf (nach der Registrierung) aufgeloest.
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
				// Item in dieser Version nicht registriert
			}
		} else if (item instanceof ItemLike like) {
			COLORS.put(like.asItem(), color);
		}
	}

	/** Weiß (keine Tönung), wenn kein Handler registriert ist. */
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
