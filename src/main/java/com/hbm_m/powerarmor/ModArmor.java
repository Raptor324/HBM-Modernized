package com.hbm_m.powerarmor;

import com.hbm_m.item.ModItems;
import com.hbm_m.item.tools_and_armor.ModArmorMaterials;
import com.hbm_m.item.tools_and_armor.ModArmorMaterialsAccess;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/** 1:1 {@code com.hbm.items.armor.ModArmor}: einfache Ruestung mit fester Textur (jackt, jackt2). */
public class ModArmor extends ArmorItem {

    public ModArmor(ModArmorMaterials material, Type type, Properties properties) {
        super(ModArmorMaterialsAccess.holder(material), type, ModArmorMaterialsAccess.withDurability(properties, material, type));
    }

    //? if forge {
    @Override
    //?}
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        if (stack.getItem() == ModItems.JACKT.get()) {
            return "hbm_m:textures/armor/jackt.png";
        }
        if (stack.getItem() == ModItems.JACKT2.get()) {
            return "hbm_m:textures/armor/jackt2.png";
        }
        return null;
    }

    //? if neoforge {
    /*/^* NeoForge: Textur ueber die String-Variante (1.20.1 Forge {@code getArmorTexture(.., String type)}). ^/
    @Override
    public net.minecraft.resources.ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
            net.minecraft.world.item.ArmorMaterial.Layer layer, boolean innerModel) {
        String tex = this.getArmorTexture(stack, entity, slot, (String) null);
        return tex == null ? null : net.minecraft.resources.ResourceLocation.parse(tex);
    }
    *///?}
}
