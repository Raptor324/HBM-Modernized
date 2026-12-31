package com.hbm_m.inventory.recipes;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.inventory.material.Mats;
import com.hbm_m.inventory.material.Mats.MaterialStack;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;

/**
 * 1:1 {@code RotaryFurnaceRecipes}: up to three inputs plus an optional fluid are smelted using steam into a
 * melt ({@link MaterialStack}), which the rotary furnace pours into a casting basin. The code table is
 * empty since the datapack migration — the source is the {@code hbm_m:rotary_furnace} JSONs (datagen:
 * {@code RotaryFurnaceRecipeGenerator}). Because the BlockEntity queries the table without a Level, {@link #noteManager}
 * materializes the JSONs directly into the list (remove-then-reapply); {@link #all(net.minecraft.world.item.crafting.RecipeManager)}
 * also provides them as a merged view (MERGED cache per RecipeManager, ordered by recipe ID).
 */
public final class RotaryFurnaceRecipes {

    public static final List<RotaryFurnaceRecipe> recipes = new ArrayList<>();
    private static boolean loaded;

    private RotaryFurnaceRecipes() { }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        registerDefaults();
    }

    /** W-R9B5-6 (Space addon): append recipe (following HBM standards). */
    public static synchronized void addExternal(RotaryFurnaceRecipe recipe) {
        ensureLoaded();
        recipes.add(recipe);
        baseVersion++;
    }

    public static List<RotaryFurnaceRecipe> all() {
        ensureLoaded();
        return recipes;
    }

    // ---------------------------------------------------------------- Datapack recipes (hbm_m:rotary_furnace)

    private static int baseVersion;

    private record Merged(int baseVersion, int fingerprint, List<RotaryFurnaceRecipe> list) { }

    private static final java.util.WeakHashMap<net.minecraft.world.item.crafting.RecipeManager, Merged> MERGED = new java.util.WeakHashMap<>();

    private static java.lang.ref.WeakReference<net.minecraft.world.item.crafting.RecipeManager> notedManager;
    private static int notedFingerprint;
    /** Most recently registered datapack entries — removed first during rebuild. */
    private static final List<RotaryFurnaceRecipe> appliedDatapack = new ArrayList<>();

    /**
     * Loads the manager's {@code hbm_m:rotary_furnace} JSONs into the table (remove-then-reapply,
     * deterministic order by recipe ID; same manager + unchanged recipe set = no-op).
     * External entries registered via {@link #addExternal} are preserved.
     */
    public static synchronized void noteManager(@Nullable net.minecraft.world.item.crafting.RecipeManager manager) {
        if (manager == null) return;
        Map<net.minecraft.resources.ResourceLocation, com.hbm_m.recipe.RotaryFurnaceRecipe> data =
                com.hbm_m.platform.recipe.RecipeHooks.getAllRecipesById(manager, com.hbm_m.recipe.RotaryFurnaceRecipe.Type.INSTANCE);
        int fp = 1;
        for (Object r : data.values()) fp = 31 * fp + System.identityHashCode(r);
        if (notedManager != null && manager == notedManager.get() && fp == notedFingerprint) return;

        recipes.removeAll(appliedDatapack);
        appliedDatapack.clear();
        ensureLoaded();
        data.entrySet().stream().sorted(Map.Entry.comparingByKey(java.util.Comparator.comparing(Object::toString))).forEach(e -> {
            RotaryFurnaceRecipe rec = toInner(e.getValue());
            if (rec != null) {
                recipes.add(rec);
                appliedDatapack.add(rec);
            }
        });
        notedManager = new java.lang.ref.WeakReference<>(manager);
        notedFingerprint = fp;
    }

    /**
     * Table including datapack as a merged view: code table plus {@code hbm_m:rotary_furnace} recipes from the
     * RecipeManager (deterministically sorted by recipe ID, cached per manager). The manager is also forwarded
     * to {@link #noteManager} — the BlockEntity queries the same table without a Level and therefore sees the
     * JSONs via the materialized entries (see above).
     */
    public static synchronized List<RotaryFurnaceRecipe> all(@Nullable net.minecraft.world.item.crafting.RecipeManager manager) {
        if (manager == null) return all();
        noteManager(manager);
        Map<net.minecraft.resources.ResourceLocation, com.hbm_m.recipe.RotaryFurnaceRecipe> data =
                com.hbm_m.platform.recipe.RecipeHooks.getAllRecipesById(manager, com.hbm_m.recipe.RotaryFurnaceRecipe.Type.INSTANCE);
        if (data.isEmpty()) return all();
        int fp = 1;
        for (Object r : data.values()) fp = 31 * fp + System.identityHashCode(r);
        Merged m = MERGED.get(manager);
        if (m != null && m.baseVersion == baseVersion && m.fingerprint == fp) return m.list;
        List<RotaryFurnaceRecipe> merged = new ArrayList<>(recipes);
        merged.removeAll(appliedDatapack); // JSONs are loaded fresh below, not duplicated
        data.entrySet().stream().sorted(Map.Entry.comparingByKey(java.util.Comparator.comparing(Object::toString))).forEach(e -> {
            RotaryFurnaceRecipe rec = toInner(e.getValue());
            if (rec != null) merged.add(rec);
        });
        MERGED.put(manager, new Merged(baseVersion, fp, merged));
        return merged;
    }

    /** {@code com.hbm_m.recipe.RotaryFurnaceRecipe} (JSON) as a code recipe for the machine table. */
    @Nullable
    private static RotaryFurnaceRecipe toInner(com.hbm_m.recipe.RotaryFurnaceRecipe r) {
        MaterialStack output = molten(r.getOutput());
        if (output == null) return null; // Output is not a form item -> unusable for the furnace

        RecipeInput[] ingredients = new RecipeInput[r.getInputs().length];
        for (int i = 0; i < ingredients.length; i++) {
            Ingredient ingredient = r.getInputs()[i];
            int count = r.getInputCount(i);
            List<ItemStack> display = new ArrayList<>();
            for (ItemStack s : ingredient.getItems()) {
                ItemStack copy = s.copy();
                copy.setCount(count);
                display.add(copy);
            }
            ingredients[i] = new RecipeInput(ingredient::test, display, count);
        }
        FluidInput fluid = r.getFluid() != null ? new FluidInput(r.getFluid().getFluid(), r.getFluidAmountMb()) : null;
        return new RotaryFurnaceRecipe(output, r.getDuration(), r.getSteam(), fluid, ingredients);
    }

    /** Output form item (ingot/powder/fragment) as melt amount in quanta; {@code null} = not a form item. */
    @Nullable
    private static MaterialStack molten(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Mats.MatShape shape = Mats.getShape(stack);
        if (shape == null) return null;
        return new MaterialStack(shape.material(), shape.shape().q(stack.getCount()));
    }

    /**
     * Datapack migration: the 13 default FFA entries (five steel recipes from iron/coal coke/flux, desh from
     * oil, red copper, weapon steel from coke gas, two saturnite from reformate gas, two aluminum from sodium aluminate,
     * titanium from titanium tetrachloride) live as {@code hbm_m:rotary_furnace} JSONs in datagen
     * ({@code RotaryFurnaceRecipeGenerator}); the code table remains empty.
     */
    private static void registerDefaults() { }

    // ═══════════════════════════ Eingaben ═══════════════════════════

    /** Counterpart to {@code AStack}: matching plus display stack and count. */
    public record RecipeInput(Predicate<ItemStack> test, List<ItemStack> display, int stacksize) {
        /** Original {@code matchesRecipe(stack, true)}: item matches, count is checked separately. */
        public boolean matchesRecipe(ItemStack stack) {
            return !stack.isEmpty() && test.test(stack);
        }
    }

    /** Gegenstueck zu {@code FluidStack}. */
    public record FluidInput(Fluid type, int fill) { }

    // ═══════════════════════════ Suche ═══════════════════════════

    /** 1:1 {@code getRecipe(ItemStack...)}: each occupied input must consume exactly one recipe ingredient. */
    @Nullable
    public static RotaryFurnaceRecipe getRecipe(ItemStack... inputs) {
        ensureLoaded();

        outer:
        for (RotaryFurnaceRecipe recipe : recipes) {

            List<RecipeInput> recipeList = new ArrayList<>(List.of(recipe.ingredients));

            for (ItemStack inputStack : inputs) {

                if (inputStack != null && !inputStack.isEmpty()) {

                    boolean hasMatch = false;
                    Iterator<RecipeInput> iterator = recipeList.iterator();

                    while (iterator.hasNext()) {
                        RecipeInput recipeStack = iterator.next();

                        if (recipeStack.matchesRecipe(inputStack) && inputStack.getCount() >= recipeStack.stacksize()) {
                            hasMatch = true;
                            iterator.remove();
                            break;
                        }
                    }

                    if (!hasMatch) {
                        continue outer;
                    }
                }
            }

            if (recipeList.isEmpty()) return recipe;
        }

        return null;
    }

    /** Recipe including datapack ({@code level} null = code table only). */
    @Nullable
    public static RotaryFurnaceRecipe getRecipe(@Nullable net.minecraft.world.level.Level level, ItemStack... inputs) {
        if (level != null) noteManager(level.getRecipeManager());
        return getRecipe(inputs);
    }

    public static class RotaryFurnaceRecipe {

        public RecipeInput[] ingredients;
        @Nullable public FluidInput fluid;
        public MaterialStack output;
        public int duration;
        public int steam;

        public RotaryFurnaceRecipe(MaterialStack output, int duration, int steam, @Nullable FluidInput fluid, RecipeInput... ingredients) {
            this.ingredients = ingredients;
            this.fluid = fluid;
            this.output = output;
            this.duration = duration;
            this.steam = steam;
        }

        public RotaryFurnaceRecipe(MaterialStack output, int duration, int steam, RecipeInput... ingredients) {
            this(output, duration, steam, null, ingredients);
        }
    }
}
