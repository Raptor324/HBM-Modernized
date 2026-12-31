package com.hbm_m.compat.jei;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.inventory.material.MatDistribution;
import com.hbm_m.inventory.material.MaterialShapes;
import com.hbm_m.inventory.material.Mats;
import com.hbm_m.inventory.material.Mats.MaterialStack;
import com.hbm_m.inventory.material.NTMMaterial;
import com.hbm_m.inventory.material.NTMMaterial.SmeltingBehavior;
import com.hbm_m.inventory.recipes.ArcFurnaceRecipes;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.ItemScraps;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.recipe.RecipeHooks;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * JEI category for Arc Furnace recipes — 1 item input -&gt; up to 3 item outputs.
 *
 * <p>Port of the 1.7.10 NEI handlers {@code ArcFurnaceSolidHandler}/{@code ArcFurnaceFluidHandler}
 * (both {@code NEIUniversalHandler} subclasses, NEIRegistry.java:76-77): one input at (48, 24),
 * outputs via {@code getOutputCoords}, machine in the frame at (75, 31). In the original, the
 * solid and fluid recipe lists were kept as two NEI pages ({@code ntmArcFurnaceSolid}/
 * {@code ntmArcFurnaceFluid}); here both sets appear in one category.</p>
 *
 * <p>The recipe source is the same as the machine's: the dynamic
 * {@link ArcFurnaceRecipes#getOutput} (handwritten recipes, bedrock ores, autogen). The datapack JSONs
 * {@code hbm_m:arc_furnace} are not a recipe source of the machine and are — as in the original —
 * not displayed. The two original pages:</p>
 * <ul>
 *   <li><b>Solid</b> (original {@code ArcFurnaceRecipes.getSolidRecipes}, :200-206): all
 *       {@code recipeList} entries with solid output (13 handwritten recipes sand/gravel/quartz/fiberglass/
 *       asbestos/borax/ilmenite, :53-66, plus bedrock ore conversions) followed by furnace autogen
 *       (original {@code registerFurnaceSmeltables}, :116,119-134: every furnace entry whose
 *       input or output is arcSmeltable, as long as the input is not already occupied).</li>
 *   <li><b>Fluid</b> (original {@code ArcFurnaceRecipes.getFluidRecipes}, :208-223): all
 *       {@code recipeList} entries with molten output, shown as {@code ItemScraps} stacks
 *       with the amount in NBT (original :213,219 + ItemScraps.create), plus shape autogen
 *       (original :87-104), special smelting values ({@code MatDistribution}, original :107-113),
 *       and a synthetic scraps&rarr;molten entry per smeltable material (:217-221).</li>
 * </ul>
 *
 * <p>As in the original ({@code NEIUniversalHandler} :299-300,317-318,348-349), recipes with
 * secret items (port of the {@code item_secret} family) are not displayed.</p>
 */
@OnlyIn(Dist.CLIENT)
public class ArcFurnaceJeiCategory extends JeiGenericRecipeCategory<ArcFurnaceJeiCategory.Entry> {

    public static final RecipeType<Entry> RECIPE_TYPE =
            RecipeType.create(RefStrings.MODID, "arc_furnace", Entry.class);

    /** Maximum slot count of the original layout ({@code NEIUniversalHandler.getOutputCoords}). */
    private static final int MAX_OUTPUT_SLOTS = 8;

    public ArcFurnaceJeiCategory(IGuiHelper guiHelper) {
        super(guiHelper, new ItemStack[]{
                new ItemStack(ModBlocks.ARC_FURNACE.get())
        });
    }

    /**
     * One displayed recipe: input variants (original: {@code PositionedStack} with
     * {@code extractForNEI} list) and the item outputs (fluid outputs as {@code ItemScraps}).
     */
    public record Entry(List<ItemStack> inputs, List<ItemStack> outputs) { }

    @Override
    public RecipeType<Entry> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("container.hbm_m.arc_furnace");
    }

    // ═══════════════════════════ Rezeptliste ═══════════════════════════

    /** Both original pages: fixed list + autogen, same order as in the original. */
    public static List<Entry> recipes(Level level) {
        ArcFurnaceRecipes.ensureLoaded();
        List<Entry> list = new ArrayList<>();
        addSolidRecipes(list, level);
        addFluidRecipes(list);

        // Original NEIUniversalHandler: recipes with item_secret are not displayed.
        Set<Item> secrets = secretItems();
        list.removeIf(entry -> containsSecret(entry, secrets));
        return list;
    }

    /** Original {@code getSolidRecipes} (:200-206) + Ofen-Autogen ({@code registerFurnaceSmeltables}, :119-134). */
    private static void addSolidRecipes(List<Entry> list, Level level) {

        // Fixed entries with solid output (handwritten recipes + bedrock ore conversions).
        for (ArcFurnaceRecipes.Entry entry : ArcFurnaceRecipes.recipeList) {
            ArcFurnaceRecipes.ArcFurnaceRecipe recipe = entry.recipe();
            if (recipe.solidOutput == null || recipe.solidOutput.isEmpty()) continue;
            List<ItemStack> inputs = resolveInputs(entry);
            if (inputs.isEmpty()) continue;
            list.add(new Entry(inputs, List.of(recipe.solidOutput.copy())));
        }

        // Furnace autogen: every smelting entry whose input or output is arcSmeltable and
        // whose input is not already occupied by a fixed recipe (original: occupiedSolid).
        // The machine picks the first matching furnace entry (RecipeManager.getRecipeFor) -
        // that exact one appears here, no duplicate entry for the same input.
        for (SmeltingRecipe recipe : RecipeHooks.getAllRecipes(level, net.minecraft.world.item.crafting.RecipeType.SMELTING)) {
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) continue;
            if (recipe.getIngredients().isEmpty()) continue;
            for (ItemStack variant : recipe.getIngredients().get(0).getItems()) {
                if (variant.isEmpty()) continue;
                ItemStack input = variant.copyWithCount(1);
                if (occupiedByStaticSolid(input)) continue;
                if (!ArcFurnaceRecipes.isArcSmeltable(input) && !ArcFurnaceRecipes.isArcSmeltable(result)) continue;
                SmeltingRecipe actual = RecipeHooks.getRecipeFor(level, net.minecraft.world.item.crafting.RecipeType.SMELTING, input).orElse(null);
                if (actual != recipe) continue;
                list.add(new Entry(List.of(input), List.of(result.copy())));
            }
        }
    }

    /** Original {@code getFluidRecipes} (:208-223) plus the autogens statically registered in the original. */
    private static void addFluidRecipes(List<Entry> list) {
        // Original occupiedLiquid: occupied inputs are not overwritten by autogen.
        Set<Item> occupied = new HashSet<>();

        // Fixed entries with molten output, displayed as ItemScraps stacks (original :210-215).
        for (ArcFurnaceRecipes.Entry entry : ArcFurnaceRecipes.recipeList) {
            ArcFurnaceRecipes.ArcFurnaceRecipe recipe = entry.recipe();
            if (recipe.fluidOutput == null || recipe.fluidOutput.length == 0) continue;
            List<ItemStack> outputs = scrapOutputs(recipe.fluidOutput);
            if (outputs.isEmpty()) continue;
            List<ItemStack> inputs = resolveInputs(entry);
            if (inputs.isEmpty()) continue;
            for (ItemStack input : inputs) occupied.add(input.getItem());
            list.add(new Entry(inputs, outputs));
        }

        // Shape autogen (original :86-104, port: lookup in ArcFurnaceRecipes): every shape of a
        // material that converts into a smeltable material becomes molten.
        for (NTMMaterial material : Mats.orderedList) {
            NTMMaterial convert = material.smeltsInto;
            if (convert.smeltable != SmeltingBehavior.SMELTABLE) continue;
            for (MaterialShapes shape : MaterialShapes.allShapes) {
                if (shape.noAutogen) continue;
                Item item = Mats.getItemForShape(material, shape);
                if (item == null || item == Items.AIR || occupied.contains(item)) continue;
                ItemStack input = new ItemStack(item);
                if (occupiedByStaticFluid(input)) continue;
                occupied.add(item);
                int amount = (int) (shape.q(1) * material.convOut / material.convIn);
                ItemStack output = ItemScraps.create(new MaterialStack(convert, amount), true);
                if (output.isEmpty()) continue;
                list.add(new Entry(List.of(input), List.of(output)));
            }
        }

        // Special smelting values (original :106-113, port: MatDistribution) - first the ore entries
        // (Forge tags + port ore blocks without tag), then the fixed item entries.
        for (Map.Entry<String, List<MaterialStack>> entry : Mats.oreEntries()) {
            addCustomSmeltable(list, occupied, itemsForOreKey(entry.getKey()), entry.getValue());
        }
        MatDistribution.ensureLoaded();
        for (Map.Entry<Item, List<MaterialStack>> entry : Mats.materialEntries.entrySet()) {
            if (entry.getKey() == null || entry.getKey() == Items.AIR) continue;
            addCustomSmeltable(list, occupied, List.of(new ItemStack(entry.getKey())), entry.getValue());
        }

        // Synthetic scraps entries per smeltable material (original :217-221):
        // a dry scraps stack becomes molten metal of the same material (ingot amount).
        for (NTMMaterial material : Mats.orderedList) {
            if (material.smeltable != SmeltingBehavior.SMELTABLE) continue;
            MaterialStack stack = new MaterialStack(material, MaterialShapes.INGOT.q(1));
            ItemStack input = ItemScraps.create(stack, false);
            ItemStack output = ItemScraps.create(stack, true);
            if (input.isEmpty() || output.isEmpty()) continue;
            list.add(new Entry(List.of(input), List.of(output)));
        }
    }

    /** Original {@code addCustomSmeltable} (:153-164): smeltable parts molten, occupied inputs skipped. */
    private static void addCustomSmeltable(List<Entry> list, Set<Item> occupied, List<ItemStack> inputs, List<MaterialStack> mats) {
        if (inputs.isEmpty()) return;
        List<MaterialStack> smeltables = new ArrayList<>();
        for (MaterialStack mat : mats) {
            if (mat != null && mat.material != null && mat.material.smeltable == SmeltingBehavior.SMELTABLE) smeltables.add(mat);
        }
        if (smeltables.isEmpty()) return;
        for (ItemStack input : inputs) {
            if (occupied.contains(input.getItem())) return;
        }
        List<ItemStack> outputs = scrapOutputs(smeltables.toArray(new MaterialStack[0]));
        if (outputs.isEmpty()) return;
        for (ItemStack input : inputs) occupied.add(input.getItem());
        list.add(new Entry(inputs, outputs));
    }

    /** Fluid outputs as ItemScraps item stacks with the amount in NBT (original getFluidRecipes :213,219). */
    private static List<ItemStack> scrapOutputs(MaterialStack[] fluidOutput) {
        List<ItemStack> outputs = new ArrayList<>();
        for (MaterialStack mat : fluidOutput) {
            if (mat == null || mat.material == null) continue;
            ItemStack scrap = ItemScraps.create(mat, true);
            if (!scrap.isEmpty()) outputs.add(scrap);
        }
        return outputs;
    }

    /** Display stacks of the fixed entry; resolve empty display (tag before binding) via the predicate. */
    private static List<ItemStack> resolveInputs(ArcFurnaceRecipes.Entry entry) {
        List<ItemStack> display = entry.display();
        if (display != null && !display.isEmpty()) return display;
        List<ItemStack> out = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            if (entry.input().test(stack)) {
                out.add(stack);
                if (out.size() >= 64) break;
            }
        }
        return out;
    }

    /** Items of an ore key: tag members plus port ore blocks without tag ({@code Mats.oreItemKeys}). */
    private static List<ItemStack> itemsForOreKey(String key) {
        List<ItemStack> out = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        ResourceLocation loc = ResourceLocation.tryParse(key);
        if (loc != null) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, loc);
            BuiltInRegistries.ITEM.getTagOrEmpty(tag).forEach(holder -> {
                if (seen.add(holder.value())) out.add(new ItemStack(holder.value()));
            });
        }
        for (Map.Entry<String, String> mapped : Mats.oreItemKeys.entrySet()) {
            if (!mapped.getValue().equals(key)) continue;
            ResourceLocation itemId = ResourceLocation.tryParse(mapped.getKey());
            if (itemId == null) continue;
            Item item = BuiltInRegistries.ITEM.get(itemId);
            if (item != Items.AIR && seen.add(item)) out.add(new ItemStack(item));
        }
        return out;
    }

    /** Original occupiedSolid: fixed recipe with solid output claims the input (lookup order). */
    private static boolean occupiedByStaticSolid(ItemStack stack) {
        for (ArcFurnaceRecipes.Entry entry : ArcFurnaceRecipes.recipeList) {
            ArcFurnaceRecipes.ArcFurnaceRecipe recipe = entry.recipe();
            if (recipe.solidOutput == null || recipe.solidOutput.isEmpty()) continue;
            if (entry.input().test(stack)) return true;
        }
        return false;
    }

    /** Original occupiedLiquid: fixed recipe with molten output claims the input (lookup order). */
    private static boolean occupiedByStaticFluid(ItemStack stack) {
        for (ArcFurnaceRecipes.Entry entry : ArcFurnaceRecipes.recipeList) {
            ArcFurnaceRecipes.ArcFurnaceRecipe recipe = entry.recipe();
            if (recipe.fluidOutput == null || recipe.fluidOutput.length == 0) continue;
            if (entry.input().test(stack)) return true;
        }
        return false;
    }

    /** Port of the original {@code item_secret} family (ModItems, red chamber). */
    private static Set<Item> secretItems() {
        Set<Item> secrets = new HashSet<>();
        secrets.add(ModItems.ITEM_SECRET_CANISTER.get());
        secrets.add(ModItems.ITEM_SECRET_CONTROLLER.get());
        secrets.add(ModItems.ITEM_SECRET_SELENIUM_STEEL.get());
        secrets.add(ModItems.ITEM_SECRET_ABERRATOR.get());
        secrets.add(ModItems.ITEM_SECRET_FOLLY.get());
        return secrets;
    }

    /** Original NEIUniversalHandler (:299-300,317-318,348-349): secret items in input or output. */
    private static boolean containsSecret(Entry entry, Set<Item> secrets) {
        for (ItemStack stack : entry.inputs()) {
            if (!stack.isEmpty() && secrets.contains(stack.getItem())) return true;
        }
        for (ItemStack stack : entry.outputs()) {
            if (!stack.isEmpty() && secrets.contains(stack.getItem())) return true;
        }
        return false;
    }

    // ═══════════════════════════ Layout ═══════════════════════════

    @Override
    protected int getInputCount(Entry recipe) {
        return 1;
    }

    @Override
    protected int getOutputCount(Entry recipe) {
        return Math.min(recipe.outputs().size(), MAX_OUTPUT_SLOTS);
    }

    @Override
    protected boolean hasBlueprintTemplate(Entry recipe) {
        return false;
    }

    @Override
    protected void addInputSlots(IRecipeLayoutBuilder builder, Entry recipe, int inputXOffset) {
        // Original NEIUniversalHandler.getInputCoords(1) = {48, 24} (Slot-Rahmen auf (47, 23)).
        int[][] positions = JeiNeiLayout.getUniversalInputCoords(1);
        addItemSlot(builder, RecipeIngredientRole.INPUT,
                positions[0][0] + inputXOffset, positions[0][1])
                .addItemStacks(recipe.inputs());
    }

    @Override
    protected void addOutputSlots(IRecipeLayoutBuilder builder, Entry recipe, int outputXOffset) {
        // 1:1 NEIUniversalHandler.getOutputCoords: 1-3 outputs in a row; the fluid portion
        // appears as an ItemScraps stack with the amount in NBT as in the original.
        int count = getOutputCount(recipe);
        int[][] positions = JeiNeiLayout.getUniversalOutputCoords(count);
        for (int i = 0; i < count && i < recipe.outputs().size(); i++) {
            addItemSlot(builder, RecipeIngredientRole.OUTPUT,
                    positions[i][0] + outputXOffset, positions[i][1])
                    .addItemStack(recipe.outputs().get(i));
        }
    }

    @Override
    protected void addBlueprintSlot(IRecipeLayoutBuilder builder, Entry recipe, int machineXOffset) {
        // No blueprint slot for Arc Furnace recipes.
    }

    // No drawRecipeExtras: the original NEIUniversalHandler draws no duration/consumption text
    // other than the slot frames and the machine frame.
}
