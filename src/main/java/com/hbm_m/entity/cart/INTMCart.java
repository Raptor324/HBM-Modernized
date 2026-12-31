package com.hbm_m.entity.cart;

import com.hbm_m.item.tool.ItemModMinecart.EnumCartBase;

import net.minecraft.world.item.ItemStack;

/** Common view of NTM minecarts (with and without inventory) for the renderer. */
public interface INTMCart {

    EnumCartBase getBase();

    ItemStack getCartItem();

    /** Original {@code renderSpecialContent}: type of cargo structure drawn by the renderer. */
    default String specialContent() {
        return null;
    }
}
