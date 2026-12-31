package com.hbm_m.datagen.recipes.custom;
//? if forge {
import java.util.function.Consumer;

import com.hbm_m.item.ModItems;

import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

/**
 * Port of {@code ParticleAcceleratorRecipes.register()} (1.7.10).
 *
 * <p>Eleven of the twelve original recipes. The missing one ({@code item_expensive} gold dust plus
 * schrabidium ingot to degenerate matter) depends on the {@code item_expensive} system, which this
 * port does not have.</p>
 */
public final class ParticleAcceleratorRecipeGenerator {

    private ParticleAcceleratorRecipeGenerator() {}

    public static void generate(Consumer<FinishedRecipe> writer) {
        pa(writer, "amat",       ModItems.PARTICLE_HYDROGEN.get(),   ModItems.PARTICLE_COPPER.get(),      300,    ModItems.PARTICLE_AMAT.get());
        pa(writer, "aschrab",    ModItems.PARTICLE_AMAT.get(),       ModItems.PARTICLE_AMAT.get(),        400,    ModItems.PARTICLE_ASCHRAB.get());
        pa(writer, "dark",       ModItems.PARTICLE_ASCHRAB.get(),    ModItems.PARTICLE_ASCHRAB.get(),     10_000, ModItems.PARTICLE_DARK.get());
        pa(writer, "muon",       ModItems.PARTICLE_HYDROGEN.get(),   ModItems.PARTICLE_AMAT.get(),        2_500,  ModItems.PARTICLE_MUON.get());
        pa(writer, "higgs",      ModItems.PARTICLE_HYDROGEN.get(),   ModItems.PARTICLE_LEAD.get(),        6_500,  ModItems.PARTICLE_HIGGS.get());
        pa(writer, "tachyon",    ModItems.PARTICLE_MUON.get(),       ModItems.PARTICLE_HIGGS.get(),       5_000,  ModItems.PARTICLE_TACHYON.get());
        pa(writer, "strange",    ModItems.PARTICLE_MUON.get(),       ModItems.PARTICLE_DARK.get(),        12_500, ModItems.PARTICLE_STRANGE.get());
        pa(writer, "digamma",    ModItems.PARTICLE_SPARKTICLE.get(), ModItems.PARTICLE_HIGGS.get(),       70_000, ModItems.PARTICLE_DIGAMMA.get());

        // Original: item_expensive GOLD_DUST + Schrabidat-Barren -> DEGENERATE_MATTER
        ParticleAcceleratorRecipeBuilder
                .paRecipe(Ingredient.of(OreDictIngredients.item("hbm_m:item_expensive_gold_dust")),
                          OreDictIngredients.ore("oredict/ingot/schrabidate"),
                          10_000,
                          OreDictIngredients.stack("hbm_m:item_expensive_degenerate_matter", 1))
                .save(writer, "particle_accelerator/degenerate_matter");

        // Original: additionally yields dust.
        ParticleAcceleratorRecipeBuilder
                .paRecipe(Ingredient.of(ModItems.PARTICLE_STRANGE.get()),
                          Ingredient.of(ModItems.POWDER_MAGIC.get()),
                          12_500,
                          new ItemStack(ModItems.PARTICLE_SPARKTICLE.get()))
                .secondResult(new ItemStack(ModItems.DUST.get()))
                .save(writer, "particle_accelerator/sparkticle");

        // Original: the chicken recipe, yields two nuggets.
        ParticleAcceleratorRecipeBuilder
                .paRecipe(Ingredient.of(Items.CHICKEN), Ingredient.of(Items.CHICKEN), 100,
                          new ItemStack(ModItems.NUGGET.get()))
                .secondResult(new ItemStack(ModItems.NUGGET.get()))
                .save(writer, "particle_accelerator/chicken");
    }

    private static void pa(Consumer<FinishedRecipe> writer, String name,
                           ItemLike inputA, ItemLike inputB, int momentum, ItemLike output) {
        ParticleAcceleratorRecipeBuilder
                .paRecipe(Ingredient.of(inputA), Ingredient.of(inputB), momentum, new ItemStack(output))
                .save(writer, "particle_accelerator/" + name);
    }
}
//?}
