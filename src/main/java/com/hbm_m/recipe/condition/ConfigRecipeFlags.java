package com.hbm_m.recipe.condition;

import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hbm_m.config.GeneralConfig;

/**
 * Config flags on which recipes depend in the original ({@code GeneralConfig.enableLBSM} + sub-flags,
 * {@code enable528}, {@code enable528PressurizedRecipes}, {@code enableExpensiveMode}). The original reads them when
 * registering recipes; in the port they are evaluated when loading recipe JSONs (restart required, as
 * in the original).
 *
 * <p>Two mechanisms, both using the same flag names:</p>
 * <ul>
 *   <li>Whether a recipe exists: Forge condition {@code {"type":"hbm_m:config","flag":"..."}} under
 *       {@code "conditions"} (see {@code ConfigRecipeCondition}).</li>
 *   <li>Which variant applies (same recipe ID, e.g. {@code inputItemsEx}): {@code "hbm_variants":[{"flags":[...],
 *       "recipe":{...}}]} - the first variant whose flags are all enabled replaces the recipe contents
 *       ({@link #resolveVariants}).</li>
 * </ul>
 * A leading {@code !} negates a flag.
 */
public final class ConfigRecipeFlags {

    public static final String VARIANTS_KEY = "hbm_variants";

    private ConfigRecipeFlags() {}

    /** Value of a flag (with optional {@code !}). Unknown names are an error. */
    public static boolean test(String flag) {
        String f = flag.trim();
        if (f.startsWith("!")) return !test(f.substring(1));
        return switch (f.toLowerCase(Locale.ROOT)) {
            case "528" -> GeneralConfig.enable528;
            // Original: enable528PressurizedRecipes is off without 528 after loadFromConfig
            case "528_pressurized" -> GeneralConfig.pressurizedRecipes528();
            case "expensive" -> GeneralConfig.enableExpensiveMode;
            // Original: if(enable528) enableLBSM = false
            case "lbsm" -> GeneralConfig.lbsm();
            case "lbsm_armor" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMSimpleArmorRecipes;
            case "lbsm_tool" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMSimpleToolRecipes;
            case "lbsm_alloy" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMSimpleAlloy;
            case "lbsm_chemistry" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMSimpleChemsitry;
            case "lbsm_centrifuge" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMSimpleCentrifuge;
            case "lbsm_anvil" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMUnlockAnvil;
            case "lbsm_crafting" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMSimpleCrafting;
            case "lbsm_medicine" -> GeneralConfig.lbsm() && GeneralConfig.enableLBSMSimpleMedicineRecipes;
            default -> throw new IllegalArgumentException("Unbekannter Rezept-Konfigschalter: " + flag);
        };
    }

    /** All flags must be enabled. */
    public static boolean testAll(Iterable<String> flags) {
        for (String f : flags) if (!test(f)) return false;
        return true;
    }

    /**
     * Replaces the recipe contents with the first matching variant from {@value #VARIANTS_KEY}. The recipe type stays;
     * without a matching variant the recipe remains as is. In expensive mode the original uses
     * {@code inputItemsEx} instead of {@code inputItems}, etc.
     */
    public static JsonObject resolveVariants(JsonObject json) {
        if (json == null || !json.has(VARIANTS_KEY)) return json;
        JsonArray variants = json.getAsJsonArray(VARIANTS_KEY);
        for (JsonElement e : variants) {
            JsonObject v = e.getAsJsonObject();
            boolean ok = true;
            for (JsonElement f : v.getAsJsonArray("flags")) {
                if (!test(f.getAsString())) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;
            JsonObject out = v.getAsJsonObject("recipe").deepCopy();
            if (json.has("type")) out.add("type", json.get("type"));
            return out;
        }
        JsonObject out = json.deepCopy();
        out.remove(VARIANTS_KEY);
        return out;
    }
}
