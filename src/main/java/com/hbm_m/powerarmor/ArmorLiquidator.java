package com.hbm_m.powerarmor;

import com.hbm_m.platform.PlatformHooks;


import com.google.common.collect.Multimap;
import com.hbm_m.item.tools_and_armor.ModArmorMaterials;
import com.hbm_m.powerarmor.overlay.FSBHelmetOverlay;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import com.hbm_m.platform.AttributeHooks;

/** 1:1 {@code com.hbm.items.armor.ArmorLiquidator}: heavy lead suit (no knockback, slower, dark vision). */
public class ArmorLiquidator extends ModArmorFSB {

    private final ResourceLocation hazmatBlur = ResourceLocation.tryParse("hbm_m:textures/misc/overlay_dark.png");

    public ArmorLiquidator(ModArmorMaterials material, Type type, Properties properties, String texture) {
        super(material, type, properties, texture);
    }

    //? if < 1.21.1 {
    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> base = super.getDefaultAttributeModifiers(slot);
    //?} else {
    /*@Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(net.minecraft.world.item.ItemStack stack) {
        return com.hbm_m.platform.AttributeHooks.fromSlots(this::hbmSlotModifiers);
    }

    private Multimap<net.minecraft.core.Holder<Attribute>, AttributeModifier> hbmSlotModifiers(EquipmentSlot slot) {
        Multimap<net.minecraft.core.Holder<Attribute>, AttributeModifier> base =
                com.hbm_m.platform.AttributeHooks.forSlot(super.getDefaultAttributeModifiers(), slot);
    *///?}
        if (slot != this.getEquipmentSlot()) return base;
        return ArmorAttributes.with(base,
                java.util.Map.entry(Attributes.KNOCKBACK_RESISTANCE, AttributeHooks.modifier(ArmorAttributes.fixed(this.getType()), "Armor modifier", 100D, AttributeHooks.ADDITION)),
                java.util.Map.entry(Attributes.MOVEMENT_SPEED, AttributeHooks.modifier(ArmorAttributes.fixed(this.getType()), "Armor modifier", -0.1D, AttributeHooks.MULTIPLY_BASE)));
    }

    /** Original getArmorModel: the Liquidator hood uses the M65 model (GasMaskLayer). Only the helmet (ArmorLiquidatorMask),
     * not the suit. Class check because {@code initializeClient} (Architectury mixin) already runs from the
     * {@code Item} superconstructor: at that point RegistrySupplier AND all instance fields
     * (including {@code ArmorItem.type}) are not set yet — instanceof is the only thing that works there. */
    @Override
    public boolean isObjArmor() {
        return this instanceof ArmorLiquidatorMask;
    }

    @Override
    public void renderHelmetOverlay(ItemStack stack, Player player, int width, int height, float partialTicks) {
        FSBHelmetOverlay.render(hazmatBlur, width, height);
    }
}
