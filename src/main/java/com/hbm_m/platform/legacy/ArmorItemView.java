package com.hbm_m.platform.legacy;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;

/**
 * [26.x] {@code stack.getItem() instanceof ArmorItem} aus 1.20.1/1.21.1: dort war auch Vanilla-Rüstung ein
 * {@code ArmorItem}. In 26.x ist Vanilla-Rüstung ein normales Item mit {@link Equippable}-Komponente; die Brücke
 * {@link ArmorItem} deckt nur Mod-Rüstung ab. Diese Sicht erkennt beides (Regel {@code mc26_armor_item_view}).
 *
 * <p>Rüstung = Mod-{@link ArmorItem} oder Equippable auf einem Menschen-Rüstungsslot mit Rüstungswert (also keine
 * Elytra, kein Kürbis, kein Kopf).
 */
public final class ArmorItemView {

	private final ArmorItem legacy;
	private final EquipmentSlot slot;
	private final Holder<SoundEvent> equipSound;

	private ArmorItemView(ArmorItem legacy, EquipmentSlot slot, Holder<SoundEvent> equipSound) {
		this.legacy = legacy;
		this.slot = slot;
		this.equipSound = equipSound;
	}

	/** Sicht auf die Rüstung oder {@code null}, wenn der Stapel keine Rüstung ist. */
	@Nullable
	public static ArmorItemView of(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		if (stack.getItem() instanceof ArmorItem armor) {
			return new ArmorItemView(armor, armor.getEquipmentSlot(), armor.getEquipSound());
		}
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable == null || equippable.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) return null;
		ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		boolean hasArmor = modifiers.modifiers().stream()
				.anyMatch(entry -> entry.attribute().is(Attributes.ARMOR) || entry.attribute().is(Attributes.ARMOR_TOUGHNESS));
		return hasArmor ? new ArmorItemView(null, equippable.slot(), equippable.equipSound()) : null;
	}

	public static boolean isArmor(ItemStack stack) {
		return of(stack) != null;
	}

	public EquipmentSlot getEquipmentSlot() {
		return slot;
	}

	public ArmorItem.Type getType() {
		return legacy != null ? legacy.getType() : ArmorItem.Type.of(slot);
	}

	public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
		return stack.getItem().getDefaultAttributeModifiers(stack);
	}

	public Holder<SoundEvent> getEquipSound() {
		return equipSound;
	}
}
