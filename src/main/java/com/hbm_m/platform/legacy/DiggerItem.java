package com.hbm_m.platform.legacy;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;

/** [26.x] Nachbau von {@code DiggerItem} (1.21.1), siehe {@link TieredItem}. */
public class DiggerItem extends TieredItem {

	public DiggerItem(Tier tier, TagKey<Block> mineable, Item.Properties properties) {
		super(tier, toolComponents(tier, mineable, properties));
	}

	public static ItemAttributeModifiers createAttributes(Tier tier, float attackDamage, float attackSpeed) {
		return attributes(tier, attackDamage, attackSpeed);
	}
}
