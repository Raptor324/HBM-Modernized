package com.hbm_m.item.tool;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 {@code ItemCraftingDegradation} (chemistry_set / chemistry_set_boron): remains in the crafting
 * grid and takes 1 durability damage per recipe (durability 0 = indestructible); not repairable.
 */
public class ItemCraftingDegradation extends Item {

    public ItemCraftingDegradation(int durability, Properties properties) {
        super(durability > 0 ? properties.durability(durability).setNoRepair() : properties.stacksTo(1).setNoRepair());
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.setCount(1);
        if (copy.getMaxDamage() > 0) {
            copy.setDamageValue(copy.getDamageValue() + 1);
        }
        return copy;
    }
}
