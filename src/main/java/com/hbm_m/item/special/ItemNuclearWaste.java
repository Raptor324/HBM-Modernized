package com.hbm_m.item.special;

import java.util.List;

import com.hbm_m.item.LoreTooltipItem;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 {@code com.hbm.items.special.ItemNuclearWaste}: when dropped, the stack becomes an
 * {@code EntityItemWaste} - invulnerable (immune to fire, lava, and explosions) and with no
 * despawn timer ({@code getEntityLifespan = Integer.MAX_VALUE}). In the port, the first
 * item tick sets both on the regular {@link ItemEntity}. Carriers: nuclear_waste(_tiny/_vitrified),
 * trinitite, long-term wastes ({@code ItemWasteLong}), and depleted fuels
 * ({@code ItemDepletedFuel}).
 */
public class ItemNuclearWaste extends LoreTooltipItem {

    public ItemNuclearWaste(Properties properties) {
        this(List.of(), properties);
    }

    public ItemNuclearWaste(List<Component> lore, Properties properties) {
        super(lore, properties);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.isInvulnerable()) {
            entity.setInvulnerable(true);
            entity.lifespan = Integer.MAX_VALUE;
        }
        return false;
    }
}
