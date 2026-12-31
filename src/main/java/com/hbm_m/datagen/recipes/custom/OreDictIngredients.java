package com.hbm_m.datagen.recipes.custom;
//? if forge {
import com.hbm_m.lib.RefStrings;
import com.hbm_m.recipe.FluidContainerIngredient;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.crafting.PartialNBTIngredient;

/**
 * Helpers for the auto-translated original recipes: items via their registry ID (unknown IDs
 * abort the datagen run instead of silently writing an empty recipe), OreDict keys as item tags
 * {@code hbm_m:oredict/...}, and {@code Fluids.X.getDict(amount)} as a fluid container ingredient.
 */
public final class OreDictIngredients {

    private OreDictIngredients() {}

    /** Unknown IDs of a run: collected and reported at the end by {@link #checkMissing}. */
    private static final java.util.Set<String> MISSING = new java.util.TreeSet<>();

    public static Item item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Item item = rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) {
            MISSING.add(id);
            return Items.BARRIER;
        }
        return item;
    }

    /** Aborts the datagen run if a translated mapping points to an unregistered item. */
    public static void checkMissing(String where) {
        if (!MISSING.isEmpty()) throw new IllegalStateException("Rezept-Uebersetzung (" + where + "): unbekannte Gegenstaende " + MISSING);
    }

    public static ItemStack stack(String id, int count) {
        return new ItemStack(item(id), count);
    }

    public static TagKey<Item> oreTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, path));
    }

    /** {@code OreDictStack(KEY)} from the original. */
    public static Ingredient ore(String path) {
        if (!OreDictTagData.TAGS.containsKey(path)) throw new IllegalStateException("OreDict-Tag ohne Inhalt: " + path);
        return Ingredient.of(oreTag(path));
    }

    /** {@code Fluids.X.getDict(amount)}: any full container with exactly this amount. */
    public static Ingredient container(Fluid fluid, int amount) {
        return FluidContainerIngredient.of(fluid, amount);
    }

    /** {@code ComparableStack(container, n, Fluids.X.getID())}: this exact container with this fluid. */
    public static Ingredient filled(String id, Fluid fluid) {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", BuiltInRegistries.FLUID.getKey(fluid).toString());
        return PartialNBTIngredient.of(item(id), tag);
    }
}
//?}
