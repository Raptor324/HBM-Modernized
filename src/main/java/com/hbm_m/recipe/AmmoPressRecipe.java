package com.hbm_m.recipe;

import org.jetbrains.annotations.NotNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.recipe.PlatformRecipe;
import com.hbm_m.platform.recipe.PlatformRecipeSerializer;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.platform.recipe.RecipeInputWrapper;

import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Datapack-facing recipe shape ({@code hbm_m:ammo_press}) - port of {@code AmmoPressRecipes}
 * (1.7.10 original, {@code TileEntityMachineAmmoPress}). Unlike a vanilla shaped recipe, the
 * original does NOT match shifted within the 3x3 grid, but at the exact same position (GUI slots
 * 0-8 = indices 0-8 here) - functionally identical to a 3x3 shaped recipe that fills the entire
 * grid (where no shifting is possible due to full width/height anyway). Therefore implemented here
 * as a separate, simpler recipe type with 9 fixed {@link Ingredient} slots instead of vanilla
 * pattern-key syntax.
 *
 * <p>Наследуется от {@link PlatformRecipe} (кросс-версионная база: {@code Recipe<Container>} на 1.20.1,
 * {@code Recipe<RecipeInput>} на 1.21.1). Сериализатор наследуется от {@link PlatformRecipeSerializer},
 * который предоставляет {@code codec()}/{@code streamCodec()} для 1.21.1.</p>
 */
public class AmmoPressRecipe extends PlatformRecipe {

    public static final int GRID_SIZE = 9;

    private final NonNullList<Ingredient> inputs;
    /** Original {@code AStack.stacksize}: this many items per slot are required and consumed. */
    private final int[] counts;
    private final ItemStack output;

    public AmmoPressRecipe(ResourceLocation id, NonNullList<Ingredient> inputs, ItemStack output) {
        this(id, inputs, null, output);
    }

    public AmmoPressRecipe(ResourceLocation id, NonNullList<Ingredient> inputs, int[] counts, ItemStack output) {
        super(id);
        this.inputs = inputs;
        this.counts = new int[GRID_SIZE];
        for (int i = 0; i < GRID_SIZE; i++) this.counts[i] = counts != null && i < counts.length ? Math.max(1, counts[i]) : 1;
        this.output = output;
    }

    public int getCount(int slot) {
        return counts[slot];
    }

    public NonNullList<Ingredient> getInputs() {
        return inputs;
    }

    public ItemStack getOutput() {
        return output.copy();
    }

    /** Checks whether the 9 GUI input slots match this recipe exactly (non-shiftable). */
    public boolean matchesGrid(NonNullList<ItemStack> grid) {
        for (int i = 0; i < GRID_SIZE; i++) {
            Ingredient in = inputs.get(i);
            ItemStack s = grid.get(i);
            // Original hasIngredients: empty recipe slots must be empty, filled ones must have enough material
            if (in.isEmpty() && s.isEmpty()) continue;
            if (in.isEmpty() || s.isEmpty()) return false;
            if (!in.test(s) || s.getCount() < counts[i]) return false;
        }
        return true;
    }

    // =====================================================================================
    //  PlatformRecipe: кросс-версионные контракты.
    //  matches/assemble/getResultItem на обеих версиях делегируют сюда (см. PlatformRecipe).
    // =====================================================================================

    @Override
    public boolean matchesRecipe(RecipeInputWrapper input, Level level) {
        for (int i = 0; i < GRID_SIZE; i++) {
            if (!inputs.get(i).test(input.getItem(i))) return false;
        }
        return true;
    }

    @Override
    public ItemStack assembleSafe() {
        return getOutput();
    }

    @Override
    public ItemStack getResultItemSafe() {
        return getOutput();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= GRID_SIZE;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return inputs;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return Serializer.INSTANCE;
    }

    @Override
    public RecipeType<?> getType() {
        return Type.INSTANCE;
    }

    public static class Type implements RecipeType<AmmoPressRecipe> {
        public static final Type INSTANCE = new Type();
        public static final String ID = "ammo_press";
    }

    public static class Serializer extends PlatformRecipeSerializer<AmmoPressRecipe> {
        public static final Serializer INSTANCE = new Serializer();
        public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "ammo_press");

        @Override
        public AmmoPressRecipe readJson(ResourceLocation recipeId, JsonObject json) {
            JsonArray ingredientsArray = GsonHelper.getAsJsonArray(json, "ingredients");
            NonNullList<Ingredient> inputs = NonNullList.withSize(AmmoPressRecipe.GRID_SIZE, Ingredient.EMPTY);
            for (int i = 0; i < AmmoPressRecipe.GRID_SIZE && i < ingredientsArray.size(); i++) {
                // empty slots are stored as JSON null in the recipe (datagen) -> Ingredient.EMPTY
                JsonElement el = ingredientsArray.get(i);
                inputs.set(i, el == null || el.isJsonNull() ? Ingredient.EMPTY : RecipeHooks.ingredientFromJson(el));
            }

            int[] counts = new int[AmmoPressRecipe.GRID_SIZE];
            java.util.Arrays.fill(counts, 1);
            if (json.has("counts")) {
                JsonArray ca = GsonHelper.getAsJsonArray(json, "counts");
                for (int i = 0; i < AmmoPressRecipe.GRID_SIZE && i < ca.size(); i++) counts[i] = ca.get(i).getAsInt();
            }

            ItemStack output = RecipeHooks.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result"));

            return new AmmoPressRecipe(recipeId, inputs, counts, output);
        }

        @Override
        public AmmoPressRecipe readNetwork(ResourceLocation recipeId, FriendlyByteBuf buf) {
            NonNullList<Ingredient> inputs = NonNullList.withSize(AmmoPressRecipe.GRID_SIZE, Ingredient.EMPTY);
            for (int i = 0; i < AmmoPressRecipe.GRID_SIZE; i++) {
                inputs.set(i, RecipeHooks.readIngredient(buf));
            }
            int[] counts = new int[AmmoPressRecipe.GRID_SIZE];
            for (int i = 0; i < AmmoPressRecipe.GRID_SIZE; i++) counts[i] = buf.readVarInt();
            ItemStack output = RecipeHooks.readItem(buf);
            return new AmmoPressRecipe(recipeId, inputs, counts, output);
        }

        @Override
        public void writeNetwork(FriendlyByteBuf buf, AmmoPressRecipe recipe) {
            for (int i = 0; i < AmmoPressRecipe.GRID_SIZE; i++) {
                RecipeHooks.writeIngredient(buf, recipe.inputs.get(i));
            }
            for (int i = 0; i < AmmoPressRecipe.GRID_SIZE; i++) buf.writeVarInt(recipe.counts[i]);
            RecipeHooks.writeItem(buf, recipe.output);
        }
    }
}
