package com.hbm_m.item;

import java.util.function.Supplier;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Simple item with a crafting remainder, 1:1 to {@code Item.setContainerItem(...)} in the original
 * (e.g., cells -> cell_empty). The remainder is resolved lazily so registration order does not matter.
 */
public class ContainerItem extends Item {

    private final Supplier<? extends Item> container;

    public ContainerItem(Properties properties, Supplier<? extends Item> container) {
        super(properties);
        this.container = container;
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return new ItemStack(container.get());
    }
}
