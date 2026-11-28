package com.hbm_m.platform.legacy;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** [26.x] Nachbau von {@code SwordItem} (1.21.1), siehe {@link TieredItem}. */
public class SwordItem extends TieredItem {

	public SwordItem(Tier tier, Item.Properties properties) {
		super(tier, swordComponents(properties));
	}

	/** 1.20.1-Signatur (Schaden/Tempo direkt); einige Klassen rufen sie noch auf. */
	public SwordItem(Tier tier, int attackDamage, float attackSpeed, Item.Properties properties) {
		this(tier, properties.attributes(createAttributes(tier, attackDamage, attackSpeed)));
	}

	public static ItemAttributeModifiers createAttributes(Tier tier, int attackDamage, float attackSpeed) {
		return attributes(tier, attackDamage, attackSpeed);
	}

	public static ItemAttributeModifiers createAttributes(Tier tier, float attackDamage, float attackSpeed) {
		return attributes(tier, attackDamage, attackSpeed);
	}
}
