package com.hbm_m.platform.legacy.client.item;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code ItemProperties.register(item, name, function)} aus 1.21.1. In 26.x wählen Item-Definitionen Modelle über
 * {@code range_dispatch} mit registrierten Eigenschaften; die generierten Definitionen nutzen dafür
 * {@code {"property": "hbm_m:legacy", "legacy_property": "<name>"}} ({@link LegacyProperty}), das die hier registrierte
 * Funktion aufruft. Stonecutter biegt {@code ItemProperties} hierher um (Regel {@code mc26_item_properties}).
 */
public final class ItemProperties {

	private static final Map<ResourceLocation, Map<Item, ClampedItemPropertyFunction>> PROPERTIES = new ConcurrentHashMap<>();

	private ItemProperties() {}

	public static void register(Item item, ResourceLocation name, ClampedItemPropertyFunction function) {
		PROPERTIES.computeIfAbsent(name, n -> new ConcurrentHashMap<>()).put(item, function);
	}

	public static float get(ResourceLocation name, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
		Map<Item, ClampedItemPropertyFunction> byItem = PROPERTIES.get(name);
		ClampedItemPropertyFunction function = byItem == null ? null : byItem.get(stack.getItem());
		return function == null ? 0.0F : function.unclampedCall(stack, level, entity, seed);
	}

	@FunctionalInterface
	public interface ClampedItemPropertyFunction {
		float unclampedCall(ItemStack stack, ClientLevel level, LivingEntity entity, int seed);
	}

	/** {@code range_dispatch}-Eigenschaft {@code hbm_m:legacy} mit Feld {@code legacy_property}. */
	public record LegacyProperty(ResourceLocation property) implements RangeSelectItemModelProperty {
		public static final MapCodec<LegacyProperty> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				ResourceLocation.CODEC.fieldOf("legacy_property").forGetter(LegacyProperty::property)
		).apply(i, LegacyProperty::new));

		@Override
		public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed) {
			LivingEntity entity = owner instanceof LivingEntity living ? living : null;
			return ItemProperties.get(property, stack, level, entity, seed);
		}

		@Override
		public MapCodec<LegacyProperty> type() {
			return MAP_CODEC;
		}
	}
}
