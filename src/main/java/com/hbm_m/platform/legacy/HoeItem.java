package com.hbm_m.platform.legacy;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;

/**
 * [26.x] Recreation of {@code HoeItem} (1.21.1) as {@link DiggerItem} on {@code mineable/hoe}. Tilling
 * dirt (vanilla {@code useOn}) is still missing.
 */
public class HoeItem extends DiggerItem {

	public HoeItem(Tier tier, Item.Properties properties) {
		super(tier, BlockTags.MINEABLE_WITH_HOE, properties);
	}

	/** 1.20.1-Signatur. */
	public HoeItem(Tier tier, int attackDamage, float attackSpeed, Item.Properties properties) {
		this(tier, properties.attributes(createAttributes(tier, attackDamage, attackSpeed)));
	}
}
