package com.hbm_m.datagen;
//? if forge {
import java.util.concurrent.CompletableFuture;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.damagesource.ModDamageTypes;

// Провайдер генерации тегов типов урона для мода.
// Здесь мы добавляем наши пользовательские типы урона в ванильные теги,
// используя стандартный API Minecraft.

import com.hbm_m.lib.RefStrings;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.minecraftforge.common.data.ExistingFileHelper;

public class ModDamageTypeTagProvider extends DamageTypeTagsProvider {

    public ModDamageTypeTagProvider(PackOutput pOutput, CompletableFuture<HolderLookup.Provider> pLookupProvider, @Nullable ExistingFileHelper existingFileHelper) {
        super(pOutput, pLookupProvider, RefStrings.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(@NotNull HolderLookup.Provider pProvider) {
        // Здесь мы добавляем наши типы урона в ванильные теги, используя стандартный API.

        // Тег: Урон, который игнорирует броню
        tag(DamageTypeTags.BYPASSES_ARMOR).add(
                ModDamageTypes.BOLTGUN,
                ModDamageTypes.RADIATION,
                ModDamageTypes.MUD_POISONING,
                ModDamageTypes.EUTHANIZED_SELF,
                ModDamageTypes.EUTHANIZED_SELF_2,
                ModDamageTypes.TAU_BLAST,
                ModDamageTypes.CHEATER,
                ModDamageTypes.BLACK_HOLE,
                ModDamageTypes.BLENDER,
                ModDamageTypes.METEORITE,
                ModDamageTypes.TAINT,
                ModDamageTypes.CLOUD,
                ModDamageTypes.LEAD,
                ModDamageTypes.ENERVATION,
                ModDamageTypes.ELECTRICITY,
                ModDamageTypes.EXHAUST,
                ModDamageTypes.LUNAR,
                ModDamageTypes.MONOXIDE,
                ModDamageTypes.ASBESTOS,
                ModDamageTypes.BLACKLUNG,
                ModDamageTypes.VACUUM,
                ModDamageTypes.OVERDOSE,
                ModDamageTypes.MICROWAVE,
                ModDamageTypes.NITAN,
                ModDamageTypes.TAU,
                ModDamageTypes.CMB,
                ModDamageTypes.SUB_ATOMIC,
                ModDamageTypes.EUTHANIZED,
                ModDamageTypes.LASER,
                // NEXT data/minecraft/tags/damage_type/bypasses_armor.json:19 — broadcast
                // is setDamageIsAbsolute().setDamageBypassesArmor() in the 1.7.10 original.
                ModDamageTypes.BROADCAST,
                ModDamageTypes.DIGAMMA,
                ModDamageTypes.BOXCAR,
                ModDamageTypes.BOAT,
                ModDamageTypes.BUILDING,
                ModDamageTypes.BANG,
                ModDamageTypes.MKU,
                ModDamageTypes.HARDLANDING_SMASH
        );

        // Тег: урон, который обходит эффекты (сопротивление/абсорбция и т.п.).
        // NEXT data/minecraft/tags/damage_type/bypasses_effects.json:14. Констант
        // DamageTypeTags.BYPASSES_EFFECTS существует уже в 1.20.1 (в отличие от
        // no_knockback ниже), сгенерированный JSON валиден на обеих целях.
        tag(DamageTypeTags.BYPASSES_EFFECTS).add(
                ModDamageTypes.BROADCAST,
                ModDamageTypes.LUNAR,
                ModDamageTypes.DIGAMMA,
                ModDamageTypes.ELECTRICITY,
                ModDamageTypes.MICROWAVE,
                ModDamageTypes.BOXCAR,
                ModDamageTypes.BOAT,
                ModDamageTypes.BUILDING,
                ModDamageTypes.BANG,
                ModDamageTypes.MKU,
                ModDamageTypes.HARDLANDING_SMASH
        );

        // Тег: Урон, считающийся взрывом
        tag(DamageTypeTags.IS_EXPLOSION).add(
                ModDamageTypes.NUCLEAR_BLAST,
                ModDamageTypes.BLAST,
                ModDamageTypes.BANG
        );

        // Тег: Урон, который является снарядом
        // SEDNA: Original setProjectile / setFireDamage / setExplosion je DamageClass
        tag(DamageTypeTags.IS_PROJECTILE).add(ModDamageTypes.SEDNA_PHYSICAL);
        tag(DamageTypeTags.IS_FIRE).add(ModDamageTypes.SEDNA_FIRE);
        tag(DamageTypeTags.IS_EXPLOSION).add(ModDamageTypes.SEDNA_EXPLOSIVE);
        tag(DamageTypeTags.IS_PROJECTILE).add(
                ModDamageTypes.REVOLVER_BULLET,
                ModDamageTypes.CHOPPER_BULLET,
                ModDamageTypes.SHRAPNEL,
                ModDamageTypes.RUBBLE
        );

        // 1.21.1 LivingEntity.hurt() knocks back even without an attacker (random direction), so
        // every attacker-less tick damage (radiation, taint, gas clouds, ...) needs opting out.
        // DamageTypeTags.NO_KNOCKBACK only exists from 1.20.5; datagen runs on 1.20.1, so name it
        // directly - the generated JSON is converted for 1.21.1 in processResources.
        tag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft", "no_knockback"))).add(
                ModDamageTypes.RADIATION,
                ModDamageTypes.TAINT,
                ModDamageTypes.CLOUD,
                ModDamageTypes.MUD_POISONING,
                ModDamageTypes.ACID,
                ModDamageTypes.LEAD,
                ModDamageTypes.ENERVATION,
                ModDamageTypes.ELECTRICITY,
                ModDamageTypes.EXHAUST,
                ModDamageTypes.LUNAR,
                ModDamageTypes.MONOXIDE,
                ModDamageTypes.ASBESTOS,
                ModDamageTypes.BLACKLUNG,
                ModDamageTypes.VACUUM,
                ModDamageTypes.OVERDOSE,
                ModDamageTypes.MICROWAVE,
                ModDamageTypes.NITAN,
                ModDamageTypes.BROADCAST,
                ModDamageTypes.DIGAMMA,
                ModDamageTypes.EUTHANIZED_SELF,
                ModDamageTypes.EUTHANIZED_SELF_2,
                ModDamageTypes.BOIL
        );

        // Тег: Урон, который обходит неуязвимость (например, в креативе или после получения урона)
        tag(DamageTypeTags.BYPASSES_INVULNERABILITY).add(
                ModDamageTypes.CHEATER,
                ModDamageTypes.EUTHANIZED_SELF,
                ModDamageTypes.DIGAMMA,
                ModDamageTypes.EUTHANIZED_SELF_2
        );
        
        // И так далее для других тегов...
        // DamageTypeTags.BYPASSES_EFFECTS
        // DamageTypeTags.BYPASSES_ENCHANTMENTS
        // DamageTypeTags.BYPASSES_RESISTANCE
    }
}
//?}