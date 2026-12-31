package com.hbm_m.inventory.recipes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.inventory.material.MaterialShapes;
import com.hbm_m.inventory.material.Mats;
import com.hbm_m.inventory.material.Mats.MaterialStack;
import com.hbm_m.item.industrial.BedrockOreType;
import com.hbm_m.item.industrial.BedrockOreType.BedrockOreOutput;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 {@code ElectrolyserMetalRecipes}: crystals and bedrock ores are broken down into two melts plus solid
 * byproducts. As in original, bedrock ore recipes are derived from the primary outputs of the six ore
 * types ({@code makeBedrockOreProduct}).
 *
 * <p>Since the datapack migration, the code table is empty — the source is the {@code hbm_m:electrolyser_metal}
 * JSONs (datagen: {@code ElectrolyserMetalRecipeGenerator}). Because the BlockEntity (and slot 14 item
 * recognition) queries the table <i>without</i> a Level, {@link #noteManager} materializes the JSONs directly
 * into the static map; this is triggered by the fluid shim ({@code ElectrolyserFluidRecipes.all}), which the
 * BlockEntity runs in the same tick before the metal check (both power thresholds are identical).</p>
 */
public final class ElectrolyserMetalRecipes {

    public static final Map<Item, ElectrolysisMetalRecipe> recipes = new LinkedHashMap<>();
    private static boolean loaded;

    private ElectrolyserMetalRecipes() { }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        registerDefaults();
    }

    public static Map<Item, ElectrolysisMetalRecipe> all() {
        ensureLoaded();
        return recipes;
    }

    // ---------------------------------------------------------------- Datapack recipes (hbm_m:electrolyser_metal)

    private static java.lang.ref.WeakReference<net.minecraft.world.item.crafting.RecipeManager> notedManager;
    private static int notedFingerprint;
    /** Most recently registered datapack keys — removed first during rebuild. */
    private static final Map<Item, ElectrolysisMetalRecipe> appliedDatapack = new LinkedHashMap<>();

    /**
     * Loads the manager's {@code hbm_m:electrolyser_metal} JSONs into the table (same input item =
     * overrides, deterministic order by recipe ID; same manager + unchanged recipe set =
     * no-op). Previous datapack entries are removed first; external entries registered via the map
     * are preserved.
     */
    public static synchronized void noteManager(@Nullable net.minecraft.world.item.crafting.RecipeManager manager) {
        if (manager == null) return;
        Map<net.minecraft.resources.ResourceLocation, com.hbm_m.recipe.ElectrolyserMetalRecipe> data =
                com.hbm_m.platform.recipe.RecipeHooks.getAllRecipesById(manager, com.hbm_m.recipe.ElectrolyserMetalRecipe.Type.INSTANCE);
        int fp = 1;
        for (Object r : data.values()) fp = 31 * fp + System.identityHashCode(r);
        if (notedManager != null && manager == notedManager.get() && fp == notedFingerprint) return;

        for (Item key : appliedDatapack.keySet()) recipes.remove(key);
        appliedDatapack.clear();
        ensureLoaded();
        data.entrySet().stream().sorted(Map.Entry.comparingByKey(java.util.Comparator.comparing(Object::toString))).forEach(e -> {
            Item in = inputItem(e.getValue());
            ElectrolysisMetalRecipe rec = toElectrolysis(e.getValue());
            if (in != null && rec != null) {
                recipes.put(in, rec);
                appliedDatapack.put(in, rec);
            }
        });
        notedManager = new java.lang.ref.WeakReference<>(manager);
        notedFingerprint = fp;
    }

    /** Table incl. datapack ({@code level} null = code table only). */
    public static synchronized Map<Item, ElectrolysisMetalRecipe> all(@Nullable net.minecraft.world.item.crafting.RecipeManager manager) {
        noteManager(manager);
        return all();
    }

    /** {@code ElectrolyserMetalRecipe} (JSON) as a code {@code ElectrolysisMetalRecipe}: melt outputs resolved via form items. */
    private static ElectrolysisMetalRecipe toElectrolysis(com.hbm_m.recipe.ElectrolyserMetalRecipe r) {
        ItemStack[] bp = new ItemStack[r.getByproducts().length];
        for (int i = 0; i < bp.length; i++) bp[i] = r.getByproducts()[i].copy();
        return new ElectrolysisMetalRecipe(molten(r.getOutputA()), molten(r.getOutputB()), r.getDuration(), bp);
    }

    /** Form item (ingot/powder/nugget) as melt amount in quanta; {@code null} = no melt output. */
    @Nullable
    private static MaterialStack molten(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Mats.MatShape shape = Mats.getShape(stack);
        if (shape == null) return null;
        return new MaterialStack(shape.material(), shape.shape().q(stack.getCount()));
    }

    @Nullable
    private static Item inputItem(com.hbm_m.recipe.ElectrolyserMetalRecipe r) {
        ItemStack[] items = r.getInput().getItems();
        return items != null && items.length > 0 ? items[0].getItem() : null;
    }

    /** Datapack migration: the 18 crystal and 18 bedrock ore recipes live as {@code hbm_m:electrolyser_metal}
     * JSONs in datagen ({@code ElectrolyserMetalRecipeGenerator}); the code table remains empty. */
    private static void registerDefaults() { }

    /** 1:1 {@code makeBedrockOreProduct}. */
    public static ElectrolysisMetalRecipe makeBedrockOreProduct(List<Object[]> products) {
        List<MaterialStack> moltenProducts = new ArrayList<>();
        List<ItemStack> solidProducts = new ArrayList<>();

        for (Object[] product : products) {
            Object key = product[0];
            int value = (Integer) product[1];
            if (moltenProducts.size() < 2 && key instanceof BedrockOreOutput out) {
                MaterialStack melt = BedrockOreType.toFluid(out, value);
                if (melt != null) {
                    moltenProducts.add(melt);
                    continue;
                }
            }

            if (key instanceof BedrockOreOutput out) solidProducts.add(BedrockOreType.extract(out, value));
            if (key instanceof ItemStack stack) solidProducts.add(stack.copy());
        }
        if (moltenProducts.isEmpty()) moltenProducts.add(new MaterialStack(Mats.MAT_SLAG, MaterialShapes.INGOT.q(2)));

        return new ElectrolysisMetalRecipe(
                moltenProducts.get(0),
                moltenProducts.size() > 1 ? moltenProducts.get(1) : null,
                20,
                solidProducts.toArray(new ItemStack[0]));
    }

    /** Original {@code getRecipe}: comparison by item (ComparableStack, count 1). */
    @Nullable
    public static ElectrolysisMetalRecipe getRecipe(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ensureLoaded();
        return recipes.get(stack.getItem());
    }

    /** Recipe including datapack ({@code level} null = code table only). */
    @Nullable
    public static ElectrolysisMetalRecipe getRecipe(@Nullable net.minecraft.world.level.Level level, ItemStack stack) {
        if (level != null) noteManager(level.getRecipeManager());
        return getRecipe(stack);
    }

    public static class ElectrolysisMetalRecipe {

        @Nullable public MaterialStack output1;
        @Nullable public MaterialStack output2;
        public ItemStack[] byproduct;
        public int duration;

        public ElectrolysisMetalRecipe(@Nullable MaterialStack output1, @Nullable MaterialStack output2, ItemStack... byproduct) {
            this(output1, output2, 600, byproduct);
        }

        public ElectrolysisMetalRecipe(@Nullable MaterialStack output1, @Nullable MaterialStack output2, int duration, ItemStack... byproduct) {
            this.output1 = output1;
            this.output2 = output2;
            this.byproduct = byproduct;
            this.duration = duration;
        }
    }
}
