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
		super(armorProperties(properties, material.value(), type.modern()));
		this.material = material;
		this.type = type;
	}

	/**
	 * {@code humanoidArmor} ruft in 26.x {@code enchantable(enchantmentValue)} auf, das bei 0 wirft
	 * ("Enchantment value must be positive"). Frueher hiess 0 "nicht verzauberbar" (z. B. FSB-Power-Armor):
	 * dann mit Wert 1 aufbauen und die ENCHANTABLE-Komponente wieder entfernen (null entfernt sie).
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

	/** Platzhalter für {@code ArmorMaterial.Layer} aus 1.21.1 (Regel {@code mc26_armor_layer}). */
	public static final class Layer {
		private Layer() {
		}
	}

	/**
	 * Rüstungstextur im Stil von NeoForge 1.21.1 ({@code IItemExtension#getArmorTexture}). In 26.x kommt die Textur aus
	 * dem Ausrüstungs-Asset ({@code assets/<ns>/equipment/<material>.json}); diese Methode wird dort noch nicht gefragt.
	 * TODO(26.x): Ausrüstungs-Assets erzeugen bzw. über {@code IClientItemExtensions#getArmorTexture} anbinden.
	 */
	public net.minecraft.resources.Identifier getArmorTexture(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.Entity entity,
			EquipmentSlot slot, Layer layer, boolean innerModel) {
		return null;
	}

	/**
	 * Anlege-Geräusch wie in 1.21.1. In 26.x spielt das Spiel das Geräusch der {@code EQUIPPABLE}-Komponente
	 * (aus dem Material); Overrides ändern daran nichts. TODO(26.x): bei Bedarf über die Komponente setzen.
	 */
	public Holder<net.minecraft.sounds.SoundEvent> getEquipSound() {
		return material.value().equipSound();
	}
}
