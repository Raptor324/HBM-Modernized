package com.hbm_m.handler.fusion;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.inventory.fluid.ModFluids;

import net.minecraft.world.level.material.Fluid;

/**
 * 1:1 port of {@code com.hbm.inventory.recipes.FluidBreederRecipes} (1.7.10).
 *
 * <p>Irradiation of fluids in the fusion breeder. As with the already ported
 * {@code RBMKOutgasserRecipes}, the table is static in code - the original also keeps it
 * in a static {@code HashMap} (there additionally overridable via JSON through {@code SerializableRecipe}).</p>
 */
public final class FluidBreederRecipes {

    private FluidBreederRecipes() {}

    /** A recipe: {@code amountIn} mB of input fluid becomes {@code amountOut} mB of output fluid. */
    public record FluidBreederRecipe(int amountIn, Fluid output, int amountOut) {}

    private static final Map<Fluid, FluidBreederRecipe> RECIPES = new LinkedHashMap<>();

    private static void register(Fluid input, int amountIn, Fluid output, int amountOut) {
        RECIPES.put(input, new FluidBreederRecipe(amountIn, output, amountOut));
    }

    private static boolean initialized = false;

    private static void init() {
        if (initialized) return;
        initialized = true;

        register(ModFluids.GAS.getSource(), 1_000, ModFluids.SYNGAS.getSource(), 1_000);
        register(ModFluids.LIGHTOIL.getSource(), 1_000, ModFluids.REFORMGAS.getSource(), 1_000);
        register(ModFluids.LIGHTOIL_CRACK.getSource(), 1_000, ModFluids.REFORMGAS.getSource(), 1_000);
    }

    @Nullable
    public static FluidBreederRecipe getOutput(Fluid type) {
        init();
        return RECIPES.get(type);
    }

    public static Map<Fluid, FluidBreederRecipe> getRecipes() {
        init();
        return RECIPES;
    }
}
