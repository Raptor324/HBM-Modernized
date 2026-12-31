package com.hbm_m.compat.jei;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.item.ModItems;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.recipe.HydrotreaterRecipe;

import dev.architectury.fluid.FluidStack;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * JEI category for the Hydrotreater (see {@link HydrotreaterRecipe}).
 *
 * <p>Input plus hydrogen yields the treated fluid and sour gas. The slot layout
 * follows the original {@code NEIUniversalHandler} ({@code HydrotreatingHandler}): the main fluid
 * is on the right in the input area (48,24), hydrogen to the left of it (30,24) - just like the
 * two outputs (102,24) and (120,24).</p>
 */
public class HydrotreaterJeiCategory extends JeiFluidRecipeCategory<HydrotreaterRecipe> {

    public static final RecipeType<HydrotreaterRecipe> RECIPE_TYPE =
            RecipeType.create(RefStrings.MODID, "hydrotreater", HydrotreaterRecipe.class);

    public HydrotreaterJeiCategory(IGuiHelper guiHelper) {
        super(guiHelper, new ItemStack[]{ new ItemStack(ModItems.HYDROTREATER.get()) });
    }

    @Override
    public RecipeType<HydrotreaterRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.hbm_m.hydrotreater");
    }

    @Override
    protected List<FluidStack> getInputFluids(HydrotreaterRecipe recipe) {
        return List.of(
                FluidStack.create(recipe.getInputFluid(), recipe.getInputMb()),
                FluidStack.create(recipe.getHydrogen().getFluid(), recipe.getHydrogenMb()));
    }

    /**
     * Original layout ({@code NEIUniversalHandler.getInputCoords(2)}): main fluid at (48,24),
     * hydrogen at (30,24). The generic base would swap both slots, hence using
     * the universal coordinates here.
     */
    @Override
    protected void addInputSlots(IRecipeLayoutBuilder builder, HydrotreaterRecipe recipe, int inputXOffset) {
        List<FluidStack> fluids = getInputFluids(recipe);
        int[][] positions = JeiNeiLayout.getUniversalInputCoords(fluids.size());
        for (int i = 0; i < fluids.size(); i++) {
            addFluidSlot(builder, RecipeIngredientRole.INPUT,
                    positions[i][0] + inputXOffset, positions[i][1], fluids.get(i));
        }
    }

    @Override
    protected List<FluidStack> getOutputFluids(HydrotreaterRecipe recipe) {
        return List.of(
                FluidStack.create(recipe.getOutput(), recipe.getOutputMb()),
                FluidStack.create(recipe.getSourGas(), recipe.getSourGasMb()));
    }
}

