package com.hbm_m.inventory.recipes;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.inventory.fluid.ModFluids;

import dev.architectury.fluid.FluidStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * 1:1 {@code ElectrolyserFluidRecipes}: per input fluid an amount, two output fluids, optional byproducts,
 * and a duration (default 20 ticks). The code table is empty since the datapack migration —
 * the source is the {@code hbm_m:electrolyser_fluid} JSONs (datagen: {@code ElectrolyserFluidRecipeGenerator}).
 */
public final class ElectrolyserFluidRecipes {

    public static final Map<Fluid, ElectrolysisRecipe> recipes = new LinkedHashMap<>();
    private static boolean loaded;

    private ElectrolyserFluidRecipes() { }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        registerDefaults();
    }

    /** W-R9B5-2 (Space addon): register an electrolysis recipe for an input fluid (following HBM standards). */
    public static synchronized void addExternal(Fluid input, ElectrolysisRecipe recipe) {
        ensureLoaded();
        recipes.put(input, recipe);
        baseVersion++;
    }

    // ---------------------------------------------------------------- Datapack recipes (hbm_m:electrolyser_fluid)

    private static int baseVersion;

    private record Merged(int baseVersion, int fingerprint, Map<Fluid, ElectrolysisRecipe> map) { }

    private static final java.util.WeakHashMap<net.minecraft.world.item.crafting.RecipeManager, Merged> MERGED = new java.util.WeakHashMap<>();

    /**
     * Code table plus {@link com.hbm_m.recipe.ElectrolyserFluidRecipe}s from the RecipeManager (same input fluid =
     * overrides, ordered by recipe ID). The manager is also forwarded to {@link ElectrolyserMetalRecipes#noteManager}:
     * the metal side is queried by the BlockEntity without a Level and therefore materializes its JSONs
     * directly into the table (see there).
     */
    public static synchronized Map<Fluid, ElectrolysisRecipe> all(@Nullable net.minecraft.world.item.crafting.RecipeManager manager) {
        Map<Fluid, ElectrolysisRecipe> base = all();
        if (manager == null) return base;
        ElectrolyserMetalRecipes.noteManager(manager);
        Map<net.minecraft.resources.ResourceLocation, com.hbm_m.recipe.ElectrolyserFluidRecipe> data =
                com.hbm_m.platform.recipe.RecipeHooks.getAllRecipesById(manager, com.hbm_m.recipe.ElectrolyserFluidRecipe.Type.INSTANCE);
        if (data.isEmpty()) return base;
        int fp = 1;
        for (Object r : data.values()) fp = 31 * fp + System.identityHashCode(r);
        Merged m = MERGED.get(manager);
        if (m != null && m.baseVersion == baseVersion && m.fingerprint == fp) return m.map;
        Map<Fluid, ElectrolysisRecipe> merged = new LinkedHashMap<>(base);
        data.entrySet().stream().sorted(Map.Entry.comparingByKey(java.util.Comparator.comparing(Object::toString))).forEach(e -> {
            com.hbm_m.recipe.ElectrolyserFluidRecipe r = e.getValue();
            if (r.getInput().isEmpty()) return; // Input fluid not registered -> skip
            ElectrolysisRecipe rec = toElectrolysis(r);
            if (rec != null) merged.put(r.getInputFluid(), rec);
        });
        MERGED.put(manager, new Merged(baseVersion, fp, merged));
        return merged;
    }

    /** {@code ElectrolyserFluidRecipe} (JSON) as a code {@code ElectrolysisRecipe} for the machine. */
    private static ElectrolysisRecipe toElectrolysis(com.hbm_m.recipe.ElectrolyserFluidRecipe r) {
        ItemStack[] bp = new ItemStack[r.getByproducts().length];
        for (int i = 0; i < bp.length; i++) bp[i] = r.getByproducts()[i].copy();
        return new ElectrolysisRecipe(r.getInputAmount(), out(r.getOutputA()), out(r.getOutputB()), r.getDuration(), bp);
    }

    /** Missing output = {@code NONE}/0 mB (no second product), matching the FFA table. */
    private static FluidOut out(@Nullable FluidStack stack) {
        if (stack == null || stack.isEmpty() || stack.getAmount() <= 0) return new FluidOut(ModFluids.NONE.getSource(), 0);
        return new FluidOut(stack.getFluid(), (int) Math.min(Integer.MAX_VALUE, stack.getAmount()));
    }

    /** Recipe for an input fluid including datapack ({@code level} null = code table only). */
    @Nullable
    public static ElectrolysisRecipe getRecipe(@Nullable net.minecraft.world.level.Level level, @Nullable Fluid type) {
        if (type == null) return null;
        return all(level != null ? level.getRecipeManager() : null).get(type);
    }

    public static Map<Fluid, ElectrolysisRecipe> all() {
        ensureLoaded();
        return recipes;
    }

    /**
     * Datapack migration: the eight default FFA entries (water, heavy water, vitriol, slop, red mud,
     * alumina, potassium chloride, calcium chloride) live as {@code hbm_m:electrolyser_fluid} JSONs in datagen
     * ({@code ElectrolyserFluidRecipeGenerator}); the code table remains empty.
     */
    private static void registerDefaults() { }

    @Nullable
    public static ElectrolysisRecipe getRecipe(@Nullable Fluid type) {
        if (type == null) return null;
        ensureLoaded();
        return recipes.get(type);
    }

    /** Counterpart to {@code FluidStack}; {@code NONE} with 0 mB means no second product. */
    public record FluidOut(Fluid type, int fill) { }

    public static class ElectrolysisRecipe {
        public FluidOut output1;
        public FluidOut output2;
        public int amount;
        public ItemStack[] byproduct;
        public int duration;

        public ElectrolysisRecipe(int amount, FluidOut output1, FluidOut output2, ItemStack... byproduct) {
            this(amount, output1, output2, 20, byproduct);
        }

        public ElectrolysisRecipe(int amount, FluidOut output1, FluidOut output2, int duration, ItemStack... byproduct) {
            this.output1 = output1;
            this.output2 = output2;
            this.amount = amount;
            this.byproduct = byproduct;
            this.duration = duration;
        }
    }
}
