package com.hbm_m.item.industrial;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.recipe.AssemblerRecipe;
import com.hbm_m.recipe.ChemicalPlantRecipe;
import com.hbm_m.recipe.PlasmaForgeRecipe;
import com.hbm_m.recipe.PurexRecipe;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/**
 * {@code GenericRecipes.blueprintPools} des Originals: welche Rezepte (Montagemaschine, Chemiefabrik, Plasmaschmiede,
 * PUREX) zu welchem Blaupausen-Pool gehoeren. Im Port aus den geladenen Rezepten gesammelt.
 */
public final class BlueprintPools {

    public static final String POOL_PREFIX_ALT = "alt.";
    public static final String POOL_PREFIX_DISCOVER = "discover.";
    public static final String POOL_PREFIX_SECRET = "secret.";
    public static final String POOL_PREFIX_528 = "528.";
    /** Original {@code PrecAssRecipes}: {@code POOL_PREFIX_DISCOVER + ".rpa"} (discoverbare RPA-Panzerrezepte). */
    public static final String RPA_DISCOVER_POOL = POOL_PREFIX_DISCOVER + ".rpa";

    private BlueprintPools() {}

    /** Pool -> Anzeigenamen der Rezepte (Ergebnisgegenstand). */
    public static Map<String, List<Component>> getPools(Level level) {
        Map<String, List<Component>> pools = new LinkedHashMap<>();
        var access = level.registryAccess();
        for (AssemblerRecipe r : RecipeHooks.getAllRecipes(level, AssemblerRecipe.Type.INSTANCE))
            add(pools, r.getBlueprintPool(), r.getResultItem(access).getHoverName());
        RecipeHooks.getAllRecipesById(level, ChemicalPlantRecipe.Type.INSTANCE).forEach((id, recipe) -> {
            String pool = recipe.getBlueprintPool();
            if (pool == null || pool.isEmpty()) return;
            // Original GenericRecipe.setupNamed recipes use chem.* instead of the icon item name.
            if (id.getNamespace().equals("hbm_m") && id.getPath().startsWith("chemplant/")) {
                String name = id.getPath().substring("chemplant/".length());
                switch (name) {
                    case "xenonoxy", "aggregate", "birkeland", "biooilsolidfuel", "biosolidfuel",
                            "coallube", "heavylube", "oilelectrodes", "lubeelectrodes" -> {
                        add(pools, pool, Component.translatable("chem." + name));
                        return;
                    }
                }
            }
            var icon = recipe.getResultItem(access);
            add(pools, pool, icon.getItem() instanceof FluidIdentifierItem
                    ? FluidIdentifierItem.getFluidDisplayName(FluidIdentifierItem.getType(icon, true))
                    : icon.getHoverName());
        });
        for (PlasmaForgeRecipe r : RecipeHooks.getAllRecipes(level, PlasmaForgeRecipe.Type.INSTANCE))
            add(pools, r.getBlueprintPool(), r.getResultItem(access).getHoverName());
        for (PurexRecipe r : RecipeHooks.getAllRecipes(level, PurexRecipe.Type.INSTANCE))
            add(pools, r.getBlueprintPool(), r.getResultItem(access).getHoverName());
        for (com.hbm_m.recipe.SuperComputerRecipe r : RecipeHooks.getAllRecipes(level, com.hbm_m.recipe.SuperComputerRecipe.Type.INSTANCE))
            add(pools, r.getBlueprintPool(), r.getResultItem(access).getHoverName());
        for (com.hbm_m.recipe.RockMillRecipe r : RecipeHooks.getAllRecipes(level, com.hbm_m.recipe.RockMillRecipe.Type.INSTANCE))
            add(pools, r.getBlueprintPool(), r.getResultItem(access).getHoverName());
        for (com.hbm_m.recipe.PrecAssRecipe r : RecipeHooks.getAllRecipes(level, com.hbm_m.recipe.PrecAssRecipe.Type.INSTANCE))
            add(pools, r.getBlueprintPool(), r.getResultItemSafe().getHoverName());
        return pools;
    }

    private static void add(Map<String, List<Component>> pools, String pool, Component name) {
        if (pool == null || pool.isEmpty()) return;
        pools.computeIfAbsent(pool, k -> new ArrayList<>()).add(name);
    }
}
