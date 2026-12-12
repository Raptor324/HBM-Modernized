package com.hbm_m.powerarmor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Consumer;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.client.render.armor.ArmorClientExtensions;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.item.ModItems;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.network.sounds.GeigerSoundPacket;
import com.hbm_m.radiation.ChunkRadiationManager;
import com.hbm_m.radiation.PlayerHandler;
import com.hbm_m.sound.ModSounds;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import com.hbm_m.item.tools_and_armor.ModArmorMaterials;
import net.minecraft.world.item.ItemStack;
//? if forge {
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
//?}

public class ModPowerArmorItem extends ModArmorFSBPowered {
    private static final Random RANDOM = new Random();
    private static final String TAG_HAS_GEIGER_DEVICE = "hbm_has_geiger_device";
    private static final String TAG_GEIGER_CHECK_TICK = "hbm_geiger_check_tick";
    private final PowerArmorSpecs specs;

    public ModPowerArmorItem(ModArmorMaterials material, Type type, Properties properties, PowerArmorSpecs specs) {
        // NOTE: the texture passed to the base class is not used on Forge because we override getArmorTexture()
        // below. Keep this value generic to avoid hard-coding a specific armor set (e.g. T51) into the base class.
        super(material, type, properties, MainRegistry.MOD_ID + ":textures/block/armor/power_armor.png",
                specs.capacity, specs.maxReceive, specs.consumption, specs.drain);
        this.specs = specs;
        
        // Apply FSB properties from specs
        this.enableVATS(specs.hasVats);
        this.enableThermalSight(specs.hasThermal);
        this.setHasGeigerSound(specs.hasGeigerSound);
        this.setHasCustomGeiger(specs.hasCustomGeiger);
        this.setHasHardLanding(specs.hasHardLanding);
        this.setDashCount(specs.dashCount);
        this.setStepSize(specs.stepSize);
        this.setStepSound(specs.stepSound);
        this.setJumpSound(specs.jumpSound);
        this.setFallSound(specs.fallSound);
        
        // Add effects from specs
        for (var effect : specs.passiveEffects) {
            this.addEffect(effect);
        }
    }

    @Override
    public boolean isObjArmor() {
        return true;
    }

    public PowerArmorSpecs getSpecs() {
        return specs;
    }

    // ПУТЬ К ТЕКСТУРЕ (для совместимости; основной 3D рендер — через UnifiedObjArmorLayer и ArmorItemRenderer)
    //? if forge {
    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        String tex = resolveArmorTextureName(stack, slot);
        return MainRegistry.MOD_ID + ":textures/armor/" + tex + ".png";
    }
    //?} else {
    /*@Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
            net.minecraft.world.item.ArmorMaterial.Layer layer, boolean innerModel) {
        String tex = resolveArmorTextureName(stack, slot);
        return ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/armor/" + tex + ".png");
    }
    *///?}

    /**
     * Resolves the armor texture name (without extension) based on the item's registry id.
     *
     * Examples:
     * - hbm_m:t51_helmet     -> t51_helmet / t51_chest / t51_leg (depending on slot)
     * - hbm_m:ajr_chestplate -> ajr_helmet / ajr_chest / ajr_leg (depending on slot)
     */
    private static String resolveArmorTextureName(ItemStack stack, EquipmentSlot slot) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id != null ? id.getPath() : "";

        String prefix = stripKnownArmorSuffix(path);
        return switch (slot) {
            case HEAD -> prefix + "_helmet";
            case CHEST -> prefix + "_chest";
            case LEGS, FEET -> prefix + "_leg";
            default -> prefix + "_chest";
        };
    }

    private static String stripKnownArmorSuffix(String itemPath) {
        if (itemPath == null || itemPath.isBlank()) return "power_armor";

        if (itemPath.endsWith("_helmet")) return itemPath.substring(0, itemPath.length() - "_helmet".length());
        if (itemPath.endsWith("_chestplate")) return itemPath.substring(0, itemPath.length() - "_chestplate".length());
        if (itemPath.endsWith("_plate")) return itemPath.substring(0, itemPath.length() - "_plate".length());
        if (itemPath.endsWith("_leggings")) return itemPath.substring(0, itemPath.length() - "_leggings".length());
        if (itemPath.endsWith("_legs")) return itemPath.substring(0, itemPath.length() - "_legs".length());
        if (itemPath.endsWith("_boots")) return itemPath.substring(0, itemPath.length() - "_boots".length());

        // Fallback: treat the whole path as a "prefix" if it doesn't match a known armor naming scheme.
        return itemPath;
    }

    //? if forge {
    @Override
    @SuppressWarnings("removal")
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        ArmorClientExtensions.acceptForge3dArmor(consumer, ModPowerArmorItem.this::renderHelmetOverlay);
    }
    //?}

    public static boolean hasFullSet(Player player) {
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        ItemStack legs = player.getItemBySlot(EquipmentSlot.LEGS);
        ItemStack feet = player.getItemBySlot(EquipmentSlot.FEET);
        
        if (head.isEmpty() || chest.isEmpty() || legs.isEmpty() || feet.isEmpty()) return false;
        if (!(head.getItem() instanceof ModPowerArmorItem) || 
            !(chest.getItem() instanceof ModPowerArmorItem) || 
            !(legs.getItem() instanceof ModPowerArmorItem) || 
            !(feet.getItem() instanceof ModPowerArmorItem)) return false;
        
        ModPowerArmorItem armorItem = (ModPowerArmorItem) chest.getItem();
        return ((ModPowerArmorItem) head.getItem()).getMaterial() == armorItem.getMaterial() && 
               ((ModPowerArmorItem) legs.getItem()).getMaterial() == armorItem.getMaterial() && 
               ((ModPowerArmorItem) feet.getItem()).getMaterial() == armorItem.getMaterial();
    }

    /**
     * Проверяет, носит ли игрок полный сет силовой брони (FSB).
     * Использует базовую реализацию из ModArmorFSB
     */
    public static boolean hasFSBArmor(Player player) {
        return ModArmorFSB.hasFSBArmor(player);
    }

    /**
     * Проверяет, носит ли игрок полный сет силовой брони, игнорируя заряд.
     * Использует базовую реализацию из ModArmorFSB
     */
    public static boolean hasFSBArmorIgnoreCharge(Player player) {
        return ModArmorFSB.hasFSBArmorIgnoreCharge(player);
    }

    public long getEnergy(ItemStack stack) {
        return getCharge(stack);
    }

    public void extractEnergy(ItemStack stack, long amount, boolean simulate) {
        if (!simulate) {
            dischargeBattery(stack, amount);
        }
    }

    public long getModifiedCapacity(ItemStack stack) {
        return getMaxCharge(stack);
    }

    public float getRadiationResistance(ItemStack stack) {
        long energy = getCharge(stack);
        if (energy <= 0) return 0.0f;
        return specs.resRadiation;
    }

}