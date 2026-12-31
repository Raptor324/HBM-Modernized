package com.hbm_m.item.weapon.sedna.impl;

import com.hbm_m.item.weapon.sedna.ItemGunBaseNT.LambdaContext;
import com.hbm_m.render.anim.AnimationEnums.GunAnimation;
import com.hbm_m.render.anim.BusAnimation;

import net.minecraft.world.item.ItemStack;

/**
 * 1:1 {@code com.hbm.items.armor.IPAMelee}: melee component of power armor (provided by chestplate via
 * {@link IPAWeaponsProvider}). Placed in the weapon package because the power armor side lacks it in the port yet.
 */
public interface IPAMelee {

    public void setupFirstPerson(ItemStack stack);
    public void renderFirstPerson(ItemStack stack);

    public BusAnimation playAnim(ItemStack stack, GunAnimation type);
    public void orchestra(ItemStack stack, LambdaContext ctx);

    public void clickPrimary(ItemStack stack, LambdaContext ctx);
    public void clickSecondary(ItemStack stack, LambdaContext ctx);
}
