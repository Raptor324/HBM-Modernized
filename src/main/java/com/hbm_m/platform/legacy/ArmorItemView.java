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
 * [26.x] {@code stack.getItem() instanceof ArmorItem} from 1.20.1/1.21.1: vanilla armor was also an
 * {@code ArmorItem} there. In 26.x, vanilla armor is a normal item with an {@link Equippable} component; the
 * {@link ArmorItem} bridge only covers mod armor. This view detects both (rule {@code mc26_armor_item_view}).
 *
 * <p>Armor = mod {@link ArmorItem} or Equippable on a humanoid armor slot with an armor value (so no
 * elytra, pumpkin, or head).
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

	/** View of the armor, or {@code null} if the stack is not armor. */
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
