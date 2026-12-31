package com.hbm_m.platform.legacy;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;

/**
 * [26.x] Recreation of {@code net.minecraft.world.item.ArmorItem} (removed in 1.21.2; armor there is only
 * {@code Item.Properties#humanoidArmor} plus components). Stonecutter redirects the import (rule {@code mc26_armor}).
 *
 * <p>Constructor and getters as in 1.21.1, {@link Type} with the old constants. Armor values, attributes,
 * durability, and equipment slot are set by {@code humanoidArmor} as components.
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
		super(armorProperties(properties, material.value(), type.modern()));
		this.material = material;
		this.type = type;
	}

	/**
	 * In 26.x, {@code humanoidArmor} calls {@code enchantable(enchantmentValue)}, which throws on 0
	 * ("Enchantment value must be positive"). Previously, 0 meant "not enchantable" (e.g. FSB Power Armor):
	 * in that case build with value 1 and remove the ENCHANTABLE component again (null removes it).
	 */
	private static Item.Properties armorProperties(Item.Properties properties, ArmorMaterial material,
			net.minecraft.world.item.equipment.ArmorType armorType) {
		if (material.enchantmentValue() > 0) {
			return properties.humanoidArmor(material, armorType);
		}
		ArmorMaterial enchantable = new ArmorMaterial(material.durability(), material.defense(), 1,
				material.equipSound(), material.toughness(), material.knockbackResistance(),
				material.repairIngredient(), material.assetId());
		return properties.humanoidArmor(enchantable, armorType)
				.component(net.minecraft.core.component.DataComponents.ENCHANTABLE, null);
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

	/** Placeholder for {@code ArmorMaterial.Layer} from 1.21.1 (rule {@code mc26_armor_layer}). */
	public static final class Layer {
		private Layer() {
		}
	}

	/**
	 * Armor texture in the style of NeoForge 1.21.1 ({@code IItemExtension#getArmorTexture}). In 26.x,
	 * {@code LegacyArmorTextures} queries it (without entity); {@code null} means the material's default texture.
	 */
	public net.minecraft.resources.ResourceLocation getArmorTexture(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.Entity entity,
			EquipmentSlot slot, Layer layer, boolean innerModel) {
		return null;
	}

	/**
	 * Equip sound as in 1.21.1. In 26.x, the game plays the sound from the {@code EQUIPPABLE} component
	 * (from the material); overrides have no effect. TODO(26.x): set via the component if needed.
	 */
	public Holder<net.minecraft.sounds.SoundEvent> getEquipSound() {
		return material.value().equipSound();
	}
}
