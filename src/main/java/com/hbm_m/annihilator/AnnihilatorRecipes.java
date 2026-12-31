package com.hbm_m.annihilator;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.hbm_m.config.GeneralConfig;
import com.hbm_m.item.industrial.BlueprintPools;
import com.hbm_m.item.industrial.ItemBlueprints;

import net.minecraft.world.item.ItemStack;

/**
 * 1:1 {@code AnnihilatorRecipes}: milestones per pool key. When a key's counter reaches a tier,
 * the Annihilator pays out the highest newly reached milestone. By default (as in the original), only populated
 * in 528 mode: blueprints for the 528 recipe pools.
 *
 * <p>Keys as in {@link AnnihilatorPoolManager}: {@code item:<id>}, {@code comp:<id>}, {@code fluid:<id>},
 * {@code dict:<tag>} (OreDict names are item tags in the port, see {@code ModulePatternMatcher.getOreDictNames}).</p>
 */
public final class AnnihilatorRecipes {

    public record Milestone(BigInteger amount, Supplier<ItemStack> payout) { }

    public static final Map<String, List<Milestone>> recipes = new HashMap<>();
    private static boolean initialized = false;

    private AnnihilatorRecipes() {}

    private static void put(String key, String amount, String pool) {
        recipes.computeIfAbsent(key, k -> new ArrayList<>())
                .add(new Milestone(new BigInteger(amount), () -> ItemBlueprints.make(BlueprintPools.POOL_PREFIX_528 + pool)));
    }

    /**
     * Original {@code registerDefaults}. OreDict keys map to Forge tags; the aggregate names
     * {@code ANY_PLASTIC}, {@code ANY_HARDPLASTIC}, {@code ANY_RESISTANTALLOY} map to the synthetic names from
     * {@link AnnihilatorPoolManager#dictNames}.
     */
    public static void registerDefaults() {
        if (initialized) return;
        initialized = true;

        if (GeneralConfig.enable528) {
            // Keys = tag locations from {@link AnnihilatorPoolManager#dictNames}: OreDict names from the
            // original (billetSilicon, billetUranium, dustStrontium, ...) are the hbm_m:oredict/* tags here;
            // forge:billets/* and forge:dusts/* do not exist in the port.
            put("dict:forge:ingots/steel", "256", "steel");
            put("dict:hbm_m:oredict/billet/silicon", "256", "chip");
            put("dict:forge:nuggets/bismuth", "128", "chip_bismoid");
            put("item:hbm_m:pellet_charged", "1024", "chip_quantum");

            put("dict:hbm_m:oredict/billet/uranium", "256", "gascent");
            put("dict:" + AnnihilatorPoolManager.ANY_PLASTIC, "512", "plastic");
            put("dict:forge:ingots/rubber", "512", "rubber");
            put("dict:forge:ingots/ferrouranium", "1024", "ferrouranium");
            put("dict:hbm_m:oredict/dust/strontium", "256", "strontium");
            put("dict:" + AnnihilatorPoolManager.ANY_HARDPLASTIC, "1024", "hardplastic");
            put("dict:" + AnnihilatorPoolManager.ANY_RESISTANTALLOY, "1024", "tcalloy");
            put("item:hbm_m:powder_chlorophyte", "1024", "chlorophyte");

            put("item:hbm_m:drive_flash_flightsim", "64", "soyuz");
            put("comp:hbm_m:ammo_standard_bmg50_fmj", "256", "bmg");
            put("comp:hbm_m:ammo_arty", "128", "arty");
            put("comp:hbm_m:controller", "128", "controller");
        }
    }

    /**
     * Original {@code getHighestPayoutFromKey}: if {@code prevAmount} is null, pays out once the counter
     * reaches the threshold; otherwise the previous amount must have been below it.
     */
    public static ItemStack getHighestPayoutFromKey(String key, BigInteger prevAmount, BigInteger currentAmount) {
        registerDefaults();
        List<Milestone> recipe = recipes.get(key);
        if (recipe != null) return getHighestPayoutFromRecipe(recipe, prevAmount, currentAmount);
        return null;
    }

    public static ItemStack getHighestPayoutFromRecipe(List<Milestone> recipe, BigInteger prevAmount, BigInteger currentAmount) {

        BigInteger highestYet = BigInteger.ZERO;
        Milestone highestPayout = null;
        for (Milestone milestone : recipe) {
            if (prevAmount != null && prevAmount.compareTo(milestone.amount()) != -1) continue; // previous amount already above threshold
            if (currentAmount.compareTo(highestYet) != 1) continue;
            if (currentAmount.compareTo(milestone.amount()) != -1) {
                highestYet = milestone.amount();
                highestPayout = milestone;
            }
        }

        return highestPayout != null ? highestPayout.payout().get().copy() : null;
    }
}
