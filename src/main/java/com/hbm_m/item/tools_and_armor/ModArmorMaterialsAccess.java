package com.hbm_m.item.tools_and_armor;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import com.hbm_m.main.MainRegistry;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;

//? if forge {
import net.minecraft.world.item.ArmorMaterial;
//?}

/**
 * Кросс-версионный мост между enum'ом {@link ModArmorMaterials} и ванильным типом материала брони.
 *
 * На 1.20.1 (Forge) {@link ArmorMaterial} — это интерфейс, который сам enum и реализует,
 * поэтому Holder не нужен и {@link #holder(ModArmorMaterials)} просто возвращает сам enum.
 *
 * На 1.21.1 (NeoForge) {@link ArmorMaterial} стал {@code final record} — его нельзя
 * реализовать через enum, и {@link ArmorItem} ожидает {@code Holder<ArmorMaterial>}.
 * Поэтому мы регистрируем 12 материалов через {@code DeferredRegister<ArmorMaterial>}
 * и {@link #holder(ModArmorMaterials)} возвращает зарегистрированный Holder.
 *
 * Централизованный API (вместо кучи stonecutter-веток в каждом call-site):
 *   {@code ModArmorMaterialsAccess.holder(ModArmorMaterials.ALLOY)}
 */
public final class ModArmorMaterialsAccess {

    private ModArmorMaterialsAccess() {}

    //? if neoforge && <26.1 {
    /*/^*
     * NeoForge 1.21.1: реестр ArmorMaterial как полноценный vanilla registry entry.
     * Holder'ы регистрируются лениво, синхронно с ModItems (в MainRegistry).
     ^/
    public static final dev.architectury.registry.registries.DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            dev.architectury.registry.registries.DeferredRegister.create(MainRegistry.MOD_ID, net.minecraft.core.registries.Registries.ARMOR_MATERIAL);

    private static final Map<ModArmorMaterials, dev.architectury.registry.registries.RegistrySupplier<ArmorMaterial>> HOLDERS =
            new EnumMap<>(ModArmorMaterials.class);

    private static final int[] BASE_DURABILITY = { 11, 16, 16, 13 };

    static {
        for (ModArmorMaterials m : ModArmorMaterials.values()) {
            HOLDERS.put(m, ARMOR_MATERIALS.register(m.name().toLowerCase(java.util.Locale.ROOT), () -> buildMaterial(m)));
        }
    }

    private static ArmorMaterial buildMaterial(ModArmorMaterials m) {
        var defense = new java.util.EnumMap<ArmorItem.Type, Integer>(ArmorItem.Type.class);
        int[] p = m.getProtectionAmounts();
        defense.put(ArmorItem.Type.HELMET,     p[0]);
        defense.put(ArmorItem.Type.CHESTPLATE, p[1]);
        defense.put(ArmorItem.Type.LEGGINGS,    p[2]);
        defense.put(ArmorItem.Type.BOOTS,       p[3]);

        // 1.21.1: SoundEvents.ARMOR_EQUIP_* уже Holder<SoundEvent> — обёртка Holder.direct() не нужна.
        Holder<SoundEvent> equip = switch (m.name()) {
            case "STARMETAL" -> SoundEvents.ARMOR_EQUIP_GOLD;
            case "SECURITY"  -> SoundEvents.ARMOR_EQUIP_CHAIN;
            case "HAZMAT", "HAZMAT_RED", "HAZMAT_GREY" -> SoundEvents.ARMOR_EQUIP_LEATHER;
            case "PAA"       -> SoundEvents.ARMOR_EQUIP_GOLD;
            default          -> SoundEvents.ARMOR_EQUIP_IRON;
        };

        var layers = java.util.List.of(
                new ArmorMaterial.Layer(
                        //? if < 1.21.1 {
                        new ResourceLocation(MainRegistry.MOD_ID, m.name().toLowerCase(java.util.Locale.ROOT))//?} else {
                        /^ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, m.name().toLowerCase(java.util.Locale.ROOT))
                        ^///?}
                        , "", false)
        );

        return new ArmorMaterial(
                defense,
                m.getEnchantmentValue(),
                equip,
                (Supplier<Ingredient>) () -> m.getRepairIngredientSupplier().get(),
                layers,
                m.getToughness(),
                m.getKnockbackResistance()
        );
    }

    /^* Возвращает Holder<ArmorMaterial> для NeoForge — он передаётся в ArmorItem. ^/
    public static Holder<ArmorMaterial> holder(ModArmorMaterials m) {
        return (Holder<ArmorMaterial>) (Object) HOLDERS.get(m);
    }

    /^* Регистрирует ARMOR_MATERIALS через Architectury (NeoForge). ^/
    public static void init() {
        ARMOR_MATERIALS.register();
    }
    /^*
     * On 1.21.1 ArmorItem no longer takes durability from the material - vanilla items pass it in
     * the item properties instead. Every HBM armour piece was registered with a bare
     * Item.Properties(), so all of it was unbreakable. ModArmorMaterials.getDurabilityForType now
     * only exists in the 1.20.1 branch, hence durabilityFor().
     ^/
    public static net.minecraft.world.item.Item.Properties armorProps(ModArmorMaterials m, ArmorItem.Type type) {
        return new net.minecraft.world.item.Item.Properties().durability(m.durabilityFor(type));
    }

    /^* Setzt die Material-Haltbarkeit auf bereits vorhandene Properties (Aufruf in den Ruestungs-Konstruktoren). ^/
    public static net.minecraft.world.item.Item.Properties withDurability(net.minecraft.world.item.Item.Properties props, ModArmorMaterials m, ArmorItem.Type type) {
        return props.durability(m.durabilityFor(type));
    }
    *///?} elif >=26.1 {
    /*// 26.x: ArmorMaterial ist ein Record ohne Registry (net.minecraft.world.item.equipment). Haltbarkeit, Schutz und
    // Attribute setzt Item.Properties#humanoidArmor (siehe platform/legacy/ArmorItem). Reparatur läuft über das Item-Tag
    // hbm_m:repairs_armor/<material>, die Optik über das Equipment-Asset hbm_m:<material> (beides Daten/Assets).
    private static final Map<ModArmorMaterials, Holder<ArmorMaterial>> HOLDERS = new EnumMap<>(ModArmorMaterials.class);

    public static Holder<ArmorMaterial> holder(ModArmorMaterials m) {
        return HOLDERS.computeIfAbsent(m, k -> Holder.direct(buildMaterial(k)));
    }

    private static ArmorMaterial buildMaterial(ModArmorMaterials m) {
        int[] p = m.getProtectionAmounts();
        var defense = new EnumMap<net.minecraft.world.item.equipment.ArmorType, Integer>(net.minecraft.world.item.equipment.ArmorType.class);
        defense.put(net.minecraft.world.item.equipment.ArmorType.HELMET, p[0]);
        defense.put(net.minecraft.world.item.equipment.ArmorType.CHESTPLATE, p[1]);
        defense.put(net.minecraft.world.item.equipment.ArmorType.LEGGINGS, p[2]);
        defense.put(net.minecraft.world.item.equipment.ArmorType.BOOTS, p[3]);
        defense.put(net.minecraft.world.item.equipment.ArmorType.BODY, p[1]);

        Holder<SoundEvent> equip = switch (m.name()) {
            case "STARMETAL", "PAA" -> SoundEvents.ARMOR_EQUIP_GOLD;
            case "SECURITY" -> SoundEvents.ARMOR_EQUIP_CHAIN;
            case "HAZMAT", "HAZMAT_RED", "HAZMAT_GREY" -> SoundEvents.ARMOR_EQUIP_LEATHER;
            default -> SoundEvents.ARMOR_EQUIP_IRON;
        };
        String name = m.name().toLowerCase(java.util.Locale.ROOT);
        // Basis-Multiplikator: durabilityFor(HELMET) = 11 * Multiplikator (gleiche Faktoren wie ArmorType#getDurability).
        int durability = m.durabilityFor(ArmorItem.Type.HELMET) / 11;
        return new ArmorMaterial(durability, defense, m.getEnchantmentValue(), equip, m.getToughness(), m.getKnockbackResistance(),
                net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                        ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "repairs_armor/" + name)),
                net.minecraft.resources.ResourceKey.create(net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID,
                        ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, name)));
    }

    public static void init() {
    }

    /^* Haltbarkeit kommt in 26.x aus dem Material (humanoidArmor). ^/
    public static net.minecraft.world.item.Item.Properties armorProps(ModArmorMaterials m, ArmorItem.Type type) {
        return new net.minecraft.world.item.Item.Properties();
    }

    public static net.minecraft.world.item.Item.Properties withDurability(net.minecraft.world.item.Item.Properties props, ModArmorMaterials m, ArmorItem.Type type) {
        return props;
    }
    *///?}

    //? if forge {
    public static ModArmorMaterials holder(ModArmorMaterials m) {
        return m;
    }

    // On 1.20.1 the material supplies durability through getDurabilityForType.
    public static net.minecraft.world.item.Item.Properties armorProps(ModArmorMaterials m, ArmorItem.Type type) {
        return new net.minecraft.world.item.Item.Properties();
    }

    // 1.20.1: ArmorItem holt sich die Haltbarkeit selbst (defaultDurability).
    public static net.minecraft.world.item.Item.Properties withDurability(net.minecraft.world.item.Item.Properties props, ModArmorMaterials m, ArmorItem.Type type) {
        return props;
    }
    //?}
}
