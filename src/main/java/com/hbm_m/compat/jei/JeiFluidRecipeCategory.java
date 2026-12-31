package com.hbm_m.compat.jei;

import java.util.List;

import dev.architectury.fluid.FluidStack;
//? if forge {
import dev.architectury.hooks.fluid.forge.FluidStackHooksForge;
//?}
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.world.item.ItemStack;


/**
 * Common base for all JEI categories that primarily work with fluids -
 * Reformer, Coker, Fractionating Tower, Hydrotreater, Vacuum Distillation, Breeding Reactor,
 * Liquefactor, Solidifier, and Pyrolysis Oven.
 *
 * <p>They all look the same: a few inputs on the left, a few outputs on the right, with
 * the machine block in between. Subclasses only specify <b>what</b> goes in and comes out;
 * slot rendering lives here once. Fluids and solids can be freely mixed -
 * for instance, the Pyrolysis Oven takes both and outputs both.</p>
 *
 * <p>The structure is the same as in {@code CrackingTowerJeiCategory}, just without its
 * special handling for steam.</p>
 */
public abstract class JeiFluidRecipeCategory<R> extends JeiGenericRecipeCategory<R> {

    /** How full the fluid slot is drawn - purely visual. */
    private static final int FLUID_RENDERER_CAPACITY = 24_000;

    protected JeiFluidRecipeCategory(IGuiHelper guiHelper, ItemStack[] machines) {
        super(guiHelper, machines);
    }

    /** The input fluids of the recipe, in display order. */
    protected abstract List<FluidStack> getInputFluids(R recipe);

    /** The output fluids of the recipe, in display order. */
    protected abstract List<FluidStack> getOutputFluids(R recipe);

    /** Solid inputs - e.g., for the Breeder, Liquefactor, and Pyrolysis Oven. */
    protected List<net.minecraft.world.item.crafting.Ingredient> getInputItems(R recipe) {
        return List.of();
    }

    /** Solid outputs - e.g., for the Coker and Solidifier. */
    protected List<ItemStack> getOutputItems(R recipe) {
        return List.of();
    }

    @Override
    protected int getInputCount(R recipe) {
        return getInputFluids(recipe).size() + getInputItems(recipe).size();
    }

    @Override
    protected int getOutputCount(R recipe) {
        return getOutputFluids(recipe).size() + getOutputItems(recipe).size();
    }

    @Override
    protected boolean hasBlueprintTemplate(R recipe) {
        return false;
    }

    @Override
    protected void addInputSlots(IRecipeLayoutBuilder builder, R recipe, int inputXOffset) {
        List<FluidStack> fluids = getInputFluids(recipe);
        List<net.minecraft.world.item.crafting.Ingredient> items = getInputItems(recipe);

        int[][] positions = JeiNeiLayout.getGenericInputSlotPositions(fluids.size() + items.size());
        int slot = 0;

        for (FluidStack fluid : fluids) {
            addFluidSlot(builder, RecipeIngredientRole.INPUT,
                    positions[slot][0] + inputXOffset, positions[slot][1], fluid);
            slot++;
        }

        for (net.minecraft.world.item.crafting.Ingredient ingredient : items) {
            addItemSlot(builder, RecipeIngredientRole.INPUT,
                    positions[slot][0] + inputXOffset, positions[slot][1])
                    .addItemStacks(java.util.Arrays.asList(ingredient.getItems()));
            slot++;
        }
    }

    @Override
    protected void addOutputSlots(IRecipeLayoutBuilder builder, R recipe, int outputXOffset) {
        List<FluidStack> fluids = getOutputFluids(recipe);
        List<ItemStack> items = getOutputItems(recipe);

        int[][] positions = JeiNeiLayout.getGenericOutputSlotPositions(fluids.size() + items.size());
        int slot = 0;

        for (FluidStack fluid : fluids) {
            addFluidSlot(builder, RecipeIngredientRole.OUTPUT,
                    positions[slot][0] + outputXOffset, positions[slot][1], fluid);
            slot++;
        }

        for (ItemStack stack : items) {
            addItemSlot(builder, RecipeIngredientRole.OUTPUT,
                    positions[slot][0] + outputXOffset, positions[slot][1])
                    .addItemStack(stack);
            slot++;
        }
    }

    protected void addFluidSlot(IRecipeLayoutBuilder builder, RecipeIngredientRole role,
                                int x, int y, FluidStack fluid) {
        addItemSlot(builder, role, x, y)
                .setFluidRenderer(FLUID_RENDERER_CAPACITY, false, 16, 16)
                //? if forge {
                .setCustomRenderer(JeiTypes.FLUID, new HbmFluidJeiRenderer(16, 16))
                .addIngredient(JeiTypes.FLUID, FluidStackHooksForge.toForge(fluid));
                //?} elif neoforge {
                /*.setCustomRenderer(JeiTypes.FLUID, new HbmFluidJeiRenderer(16, 16))
                .addIngredient(JeiTypes.FLUID, new net.minecraftforge.fluids.FluidStack(fluid.getFluid(), (int) fluid.getAmount()));
                *///?}
    }

    @Override
    protected void addBlueprintSlot(IRecipeLayoutBuilder builder, R recipe, int machineXOffset) {
        // These machines do not use blueprints.
    }
}

