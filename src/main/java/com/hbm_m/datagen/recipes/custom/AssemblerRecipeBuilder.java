package com.hbm_m.datagen.recipes.custom;
//? if forge {
import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hbm_m.recipe.AssemblerRecipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

public class AssemblerRecipeBuilder extends BaseRecipeBuilder<AssemblerRecipeBuilder> {

    private final ItemStack output;
    private final int duration;
    private final int power;
    private final List<CountableIngredient> ingredients = new ArrayList<>();
    private final List<dev.architectury.fluid.FluidStack> fluidInputs = new ArrayList<>();
    private final List<dev.architectury.fluid.FluidStack> fluidOutputs = new ArrayList<>();

    @Nullable
    private String blueprintPool = null;

    private AssemblerRecipeBuilder(ItemStack output, int duration, int power) {
        this.output = output;
        this.duration = duration;
        this.power = power;
    }

    public static AssemblerRecipeBuilder assemblerRecipe(ItemStack output, int duration, int power) {
        return new AssemblerRecipeBuilder(output, duration, power);
    }

    public AssemblerRecipeBuilder addIngredient(Ingredient ingredient, int count) {
        this.ingredients.add(new CountableIngredient(ingredient, count));
        return this;
    }

    public AssemblerRecipeBuilder addIngredient(Item item, int count) {
        return addIngredient(Ingredient.of(item), count);
    }

    /** Original {@code inputFluids(new FluidStack(...))}. */
    public AssemblerRecipeBuilder addFluidInput(net.minecraft.world.level.material.Fluid fluid, int amountMb) {
        this.fluidInputs.add(dev.architectury.fluid.FluidStack.create(fluid, amountMb));
        return this;
    }

    /** Original {@code outputFluids(new FluidStack(...))}. */
    public AssemblerRecipeBuilder addFluidOutput(net.minecraft.world.level.material.Fluid fluid, int amountMb) {
        this.fluidOutputs.add(dev.architectury.fluid.FluidStack.create(fluid, amountMb));
        return this;
    }

    public AssemblerRecipeBuilder withBlueprintPool(String pool) {
        this.blueprintPool = pool;
        return this;
    }

    /** Zufallsausgabe (Original ChanceOutputMulti): je Gruppe wird eine Variante nach Gewicht gezogen. */
    private final List<List<AssemblerRecipe.WeightedStack>> chanceGroups = new ArrayList<>();

    /** Original {@code outputItems(new ChanceOutputMulti(...))}, z.B. ass.nitra; ersetzt den festen Ausgang. */
    public AssemblerRecipeBuilder addChanceGroup(AssemblerRecipe.WeightedStack... variants) {
        this.chanceGroups.add(List.of(variants));
        return this;
    }

    private record CountableIngredient(Ingredient ingredient, int count) {}

    @Override
    public Item getResult() {
        return this.output.getItem();
    }

    @Override
    protected void serializeRecipeData(JsonObject json) {
        JsonArray jsonIngredients = new JsonArray();

        for (CountableIngredient countableIng : this.ingredients) {
            jsonIngredients.add(AssemblerRecipe.toCountedIngredientJson(
                    countableIng.ingredient(), countableIng.count()));
        }
        json.add("ingredients", jsonIngredients);

        JsonObject jsonOutput = new JsonObject();
        jsonOutput.addProperty("item", BuiltInRegistries.ITEM.getKey(this.output.getItem()).toString());
        if (this.output.getCount() > 1) {
            jsonOutput.addProperty("count", this.output.getCount());
        }
        // NBT der Ausgabe (z.B. Fluessigkeitspaket mit Sorte); Forge liest "nbt" im Ergebnis
        if (this.output.getTag() != null) {
            jsonOutput.addProperty("nbt", this.output.getTag().toString());
        }
        if (this.chanceGroups.isEmpty()) {
            json.add("output", jsonOutput);
        } else {
            JsonArray groups = new JsonArray();
            for (List<AssemblerRecipe.WeightedStack> group : this.chanceGroups) {
                JsonArray g = new JsonArray();
                for (AssemblerRecipe.WeightedStack ws : group) {
                    JsonObject o = new JsonObject();
                    o.addProperty("item", BuiltInRegistries.ITEM.getKey(ws.stack().getItem()).toString());
                    if (ws.stack().getCount() > 1) o.addProperty("count", ws.stack().getCount());
                    o.addProperty("weight", ws.weight());
                    g.add(o);
                }
                groups.add(g);
            }
            json.add("chance_outputs", groups);
        }

        json.addProperty("duration", this.duration);
        json.addProperty("power", this.power);

        if (this.blueprintPool != null) {
            json.addProperty("blueprint_pool", this.blueprintPool);
        }

        if (!fluidInputs.isEmpty()) {
            JsonArray arr = new JsonArray();
            for (dev.architectury.fluid.FluidStack fs : fluidInputs) arr.add(fluidStackToJson(fs));
            json.add("fluid_inputs", arr);
        }
        if (!fluidOutputs.isEmpty()) {
            JsonArray arr = new JsonArray();
            for (dev.architectury.fluid.FluidStack fs : fluidOutputs) arr.add(fluidStackToJson(fs));
            json.add("fluid_outputs", arr);
        }
    }

    @Override
    protected RecipeSerializer<?> getType() {
        return AssemblerRecipe.Serializer.INSTANCE;
    }
}
//?}