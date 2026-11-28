package com.hbm_m.platform.legacy;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;

/**
 * [26.x] Nachbau von {@code net.minecraft.world.item.ArmorItem} (in 1.21.2 entfernt; Rüstung ist dort nur noch
 * {@code Item.Properties#humanoidArmor} plus Komponenten). Stonecutter biegt den Import um (Regel {@code mc26_armor}).
 *
 * <p>Konstruktor und Getter wie in 1.21.1, {@link Type} mit den alten Konstanten. Rüstungswerte, Attribute,
 * Haltbarkeit und Ausrüstungs-Slot setzt {@code humanoidArmor} als Komponenten.
 */
public class ArmorItem extends Item {

	public enum Type {
		HELMET(ArmorType.HELMET),
		CHESTPLATE(ArmorType.CHESTPLATE),
		LEGGINGS(ArmorType.LEGGINGS),
		BOOTS(ArmorType.BOOTS),
		BODY(ArmorType.BODY);

		private final ArmorType modern;

		Type(ArmorType modern) {
			this.modern = modern;
		}

		public ArmorType modern() {
			return modern;
		}

		public EquipmentSlot getSlot() {
			return modern.getSlot();
		}

		public String getName() {
			return modern.getName();
		}

		public int getDurability(int baseMultiplier) {
			return modern.getDurability(baseMultiplier);
		}

		public static Type of(EquipmentSlot slot) {
			for (Type type : values()) {
				if (type.getSlot() == slot) return type;
			}
			return null;
		}
	}

	protected final Type type;
	protected final Holder<ArmorMaterial> material;

	public ArmorItem(Holder<ArmorMaterial> material, Type type, Item.Properties properties) {
		super(properties.humanoidArmor(material.value(), type.modern()));
		this.material = material;
		this.type = type;
	}

	public Type getType() {
		return type;
	}

	public Holder<ArmorMaterial> getMaterial() {
		return material;
	}

	public EquipmentSlot getEquipmentSlot() {
		return type.getSlot();
	}

	public int getDefense() {
		return material.value().defense().getOrDefault(type.modern(), 0);
	}

	public float getToughness() {
		return material.value().toughness();
	}
}
