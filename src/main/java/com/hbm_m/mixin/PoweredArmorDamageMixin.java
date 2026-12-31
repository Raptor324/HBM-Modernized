package com.hbm_m.mixin;

import com.hbm_m.powerarmor.ModArmorFSBPowered;
import com.hbm_m.util.EntityDamageUtil;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(LivingEntity.class)
public abstract class PoweredArmorDamageMixin {
    @WrapOperation(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtArmor(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void hbm$armorWear(LivingEntity entity, DamageSource source, float amount, Operation<Void> original) {
        if (entity instanceof Player player) {
            ModArmorFSBPowered.withArmorHit(player, EntityDamageUtil.isNtHit(source) ? 0F : amount,
                    () -> original.call(entity, source, amount));
        } else {
            original.call(entity, source, amount);
        }
    }

    // DamageResistanceHandler handles powered helmets before resistance on both loaders.
    // Vanilla applies this after health loss on Forge and after resistance on NeoForge.
    //? if >= 26.1 {
    /*@WrapOperation(method = "hurtServer", at = @At(value = "INVOKE",
    *///?} else {
    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
    //?}
            target = "Lnet/minecraft/world/damagesource/DamageSource;is(Lnet/minecraft/tags/TagKey;)Z"),
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/tags/DamageTypeTags;DAMAGES_HELMET:Lnet/minecraft/tags/TagKey;"),
                    to = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurtHelmet(Lnet/minecraft/world/damagesource/DamageSource;F)V")))
    private boolean hbm$helmetProtection(DamageSource source, TagKey<DamageType> tag, Operation<Boolean> original) {
        return original.call(source, tag) && !(tag == DamageTypeTags.DAMAGES_HELMET
                && (Object) this instanceof Player player
                && player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ModArmorFSBPowered);
    }
}
