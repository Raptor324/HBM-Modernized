package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * [26.x] Nachbau von {@code TieredItem} (1.21.1): Haltbarkeit, Reparatur und Verzauberbarkeit aus dem {@link Tier}.
 * Die Unterklassen {@link SwordItem}/{@link DiggerItem} setzen wie in 1.21.1 nur die {@code TOOL}-Komponente; die
 * Attribute kommen weiter vom Mod-Code ({@link SwordItem#createAttributes}), deshalb wird hier nicht
 * {@code ToolMaterial#applySwordProperties} benutzt (das würde sie überschreiben).
 */
public class TieredItem extends Item {

	private final Tier tier;

	public TieredItem(Tier tier, Item.Properties properties) {
		super(applyCommon(tier, properties));
		this.tier = tier;
	}

	public Tier getTier() {
		return tier;
	}

	private static Item.Properties applyCommon(Tier tier, Item.Properties properties) {
		ToolMaterial material = tier.toolMaterial();
		properties = properties.durability(material.durability()).repairable(material.repairItems());
		// enchantable(0) wirft in 26.x; Wert 0 hiess frueher "nicht verzauberbar" (z. B. ItemCrucible).
		return material.enchantmentValue() > 0 ? properties.enchantable(material.enchantmentValue()) : properties;
	}

	/** Wie {@code ToolMaterial#applySwordProperties}, aber ohne Attribute. */
	static Item.Properties swordComponents(Item.Properties properties) {
		HolderGetter<Block> blocks = BuiltInRegistries.acquireBootstrapRegistrationLookup(net.minecraft.core.registries.BuiltInRegistries.BLOCK);
		Tool tool = new Tool(List.of(
				Tool.Rule.minesAndDrops(HolderSet.direct(Blocks.COBWEB.builtInRegistryHolder()), 15.0F),
				Tool.Rule.overrideSpeed(blocks.getOrThrow(BlockTags.SWORD_INSTANTLY_MINES), Float.MAX_VALUE),
				Tool.Rule.overrideSpeed(blocks.getOrThrow(BlockTags.SWORD_EFFICIENT), 1.5F)), 1.0F, 2, false);
		return properties.component(DataComponents.TOOL, tool).component(DataComponents.WEAPON, new Weapon(1));
	}

	/** Wie {@code ToolMaterial#applyToolProperties}, aber ohne Attribute. */
	static Item.Properties toolComponents(Tier tier, TagKey<Block> mineable, Item.Properties properties) {
		HolderGetter<Block> blocks = BuiltInRegistries.acquireBootstrapRegistrationLookup(net.minecraft.core.registries.BuiltInRegistries.BLOCK);
		Tool tool = new Tool(List.of(
				Tool.Rule.deniesDrops(blocks.getOrThrow(tier.getIncorrectBlocksForDrops())),
				Tool.Rule.minesAndDrops(blocks.getOrThrow(mineable), tier.getSpeed())), 1.0F, 1, true);
		return properties.component(DataComponents.TOOL, tool).component(DataComponents.WEAPON, new Weapon(2, 0.0F));
	}

	/** Wie {@code SwordItem/DiggerItem.createAttributes} in 1.21.1. */
	static ItemAttributeModifiers attributes(Tier tier, float attackDamage, float attackSpeed) {
		return ItemAttributeModifiers.builder()
				.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,
						attackDamage + tier.getAttackDamageBonus(), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
				.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID,
						attackSpeed, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
				.build();
	}
}
