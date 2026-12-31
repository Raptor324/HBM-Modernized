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
 * [26.x] The legacy tool material interface {@code net.minecraft.world.item.Tier} (1.21.1). In 26.x, the
 * {@link ToolMaterial} record is used instead. Stonecutter redirects the import (rule {@code mc26_tools}).
 *
 * <p>{@link #toolMaterial()} converts the material. Repair in 26.x uses an item tag; the legacy
 * {@link #getRepairIngredient()} cannot be translated into a tag, hence {@code hbm_m:repairs_tool/<name>}
 * (data pack). The mining level comes from {@link #getIncorrectBlocksForDrops()}, as in 1.21.1.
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
