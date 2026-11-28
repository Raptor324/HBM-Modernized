package com.hbm_m.platform.legacy;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;

/**
 * [26.x] Nachbau von {@code HoeItem} (1.21.1) als {@link DiggerItem} auf {@code mineable/hoe}. Das Umpflügen von
 * Erde (Vanilla-{@code useOn}) fehlt noch.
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
