package com.hbm_m.platform.legacy;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.Block;

/** [26.x] Die Vanilla-Stufen aus 1.21.1 als {@link Tier} (aus den {@link ToolMaterial}-Konstanten). */
public enum Tiers implements Tier {
	WOOD(ToolMaterial.WOOD),
	STONE(ToolMaterial.STONE),
	IRON(ToolMaterial.IRON),
	DIAMOND(ToolMaterial.DIAMOND),
	GOLD(ToolMaterial.GOLD),
	NETHERITE(ToolMaterial.NETHERITE);

	private final ToolMaterial material;

	Tiers(ToolMaterial material) {
		this.material = material;
	}

	@Override
	public int getUses() {
		return material.durability();
	}

	@Override
	public float getSpeed() {
		return material.speed();
	}

	@Override
	public float getAttackDamageBonus() {
		return material.attackDamageBonus();
	}

	@Override
	public TagKey<Block> getIncorrectBlocksForDrops() {
		return material.incorrectBlocksForDrops();
	}

	@Override
	public int getEnchantmentValue() {
		return material.enchantmentValue();
	}

	@Override
	public ToolMaterial toolMaterial() {
		return material;
	}
}
