package com.hbm_m.item.special;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Particle capsule with container: original {@code setContainerItem(ModItems.particle_empty)}. The empty container is
 * resolved lazily on query because some capsules are registered before {@code particle_empty}.
 */
public class ItemParticleCapsule extends Item {

    public ItemParticleCapsule(Properties properties) {
        super(properties);
    }

    public static ItemStack emptyCapsule() {
        return new ItemStack(com.hbm_m.item.ModItems.PARTICLE_EMPTY.get());
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return emptyCapsule();
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }
}
