package com.hbm_m.platform.legacy;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

/**
 * [26.x] Das alte Werkzeug-Material-Interface {@code net.minecraft.world.item.Tier} (1.21.1). In 26.x gibt es
 * stattdessen den Record {@link ToolMaterial}. Stonecutter biegt den Import um (Regel {@code mc26_tools}).
 *
 * <p>{@link #toolMaterial()} rechnet das Material um. Reparatur läuft in 26.x über ein Item-Tag; das alte
 * {@link #getRepairIngredient()} lässt sich nicht in ein Tag übersetzen, daher {@code hbm_m:repairs_tool/<name>}
 * (Datenpaket). Die Abbaustufe kommt wie in 1.21.1 aus {@link #getIncorrectBlocksForDrops()}.
 */
public interface Tier {

	int getUses();

	float getSpeed();

	float getAttackDamageBonus();

	default TagKey<Block> getIncorrectBlocksForDrops() {
		return BlockTags.INCORRECT_FOR_WOODEN_TOOL;
	}

	int getEnchantmentValue();

	default Ingredient getRepairIngredient() {
		return IngredientCompat.EMPTY;
	}

	default ToolMaterial toolMaterial() {
		return Cache.MATERIALS.computeIfAbsent(this, Tier::createToolMaterial);
	}

	private static ToolMaterial createToolMaterial(Tier tier) {
		String name = tier instanceof Enum<?> e ? e.name().toLowerCase(java.util.Locale.ROOT) : "generic";
		TagKey<Item> repair = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("hbm_m", "repairs_tool/" + name));
		return new ToolMaterial(tier.getIncorrectBlocksForDrops(), tier.getUses(), tier.getSpeed(),
				tier.getAttackDamageBonus(), tier.getEnchantmentValue(), repair);
	}

	final class Cache {
		private static final Map<Tier, ToolMaterial> MATERIALS = new ConcurrentHashMap<>();

		private Cache() {}
	}
}
