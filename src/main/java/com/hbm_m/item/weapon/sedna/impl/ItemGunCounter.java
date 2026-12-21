package com.hbm_m.item.weapon.sedna.impl;

import com.hbm_m.item.weapon.sedna.GunConfig;
import com.hbm_m.item.weapon.sedna.ItemGunBaseNT;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class ItemGunCounter extends ItemGunBaseNT {
    public ItemGunCounter(WeaponQuality quality, GunConfig... cfg) {
        super(quality, cfg);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(Integer.toString(getValueInt(stack, "stattrack")));
    }

    public void tickUp(ItemStack stack) {
        setValueInt(stack, "stattrack", getValueInt(stack, "stattrack") + 1);
    }
}
