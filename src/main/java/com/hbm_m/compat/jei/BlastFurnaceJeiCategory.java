package com.hbm_m.compat.jei;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.MachineBlastFurnaceBlockEntity;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.recipe.BlastFurnaceRecipe;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * JEI category for blast furnace recipes (two items -> output).
 * Port of {@code BlastFurnaceHandler}: only NT recipes ({@code BlastFurnaceRecipesNT}, {@code isNT()}),
 * machine {@code machine_blast_furnace}; the legacy {@code blast_furnace} block (orig. MachineDifurnace)
 * uses the alloy furnace recipe set and is NOT part of this category.
 */
public class BlastFurnaceJeiCategory extends JeiGenericRecipeCategory<BlastFurnaceRecipe> {

    public static final RecipeType<BlastFurnaceRecipe> RECIPE_TYPE =
            RecipeType.create(RefStrings.MODID, "blast_furnace", BlastFurnaceRecipe.class);

    public BlastFurnaceJeiCategory(IGuiHelper guiHelper) {
        super(guiHelper, new ItemStack[]{
                new ItemStack(ModBlocks.MACHINE_BLAST_FURNACE.get())
        });
    }

    @Override
    public RecipeType<BlastFurnaceRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.hbm_m.machine_blast_furnace");
    }

    @Override
    protected int getInputCount(BlastFurnaceRecipe recipe) {
        return recipe.getIngredients().size();
    }

    @Override
    protected int getOutputCount(BlastFurnaceRecipe recipe) {
        return (recipe.hasSecondaryOutput() ? 2 : 1) + 1;
    }

    @Override
    protected boolean hasBlueprintTemplate(BlastFurnaceRecipe recipe) {
        return false;
    }

    @Override
    protected void addInputSlots(IRecipeLayoutBuilder builder, BlastFurnaceRecipe recipe, int inputXOffset) {
        var ingredients = recipe.getIngredients();
        int[][] positions = JeiNeiLayout.getGenericInputSlotPositions(ingredients.size());

        for (int i = 0; i < ingredients.size() && i < positions.length; i++) {
            Ingredient ingredient = ingredients.get(i);
            var slot = addItemSlot(builder, RecipeIngredientRole.INPUT, positions[i][0] + inputXOffset, positions[i][1]);
            // Show ingredient counts (BlastFurnaceRecipesNT: e.g. 2x iron + 1x coal) as in the original
            JeiIngredientSlots.addCountedIngredient(slot, ingredient, recipe.getCount(i));
        }
    }

    @Override
    protected void addOutputSlots(IRecipeLayoutBuilder builder, BlastFurnaceRecipe recipe, int outputXOffset) {
        int count = getOutputCount(recipe);
        int[][] positions = JeiNeiLayout.getGenericOutputSlotPositions(count);
        int slot = 0;
        addItemSlot(builder, RecipeIngredientRole.OUTPUT, positions[slot][0] + outputXOffset, positions[slot][1])
                .addItemStack(recipe.getResultItemSafe());
        slot++;
        if (recipe.hasSecondaryOutput()) {
            addItemSlot(builder, RecipeIngredientRole.OUTPUT, positions[slot][0] + outputXOffset, positions[slot][1])
                    .addItemStack(recipe.getSecondaryOutputSafe());
            slot++;
        }
        int flueMb = Math.max(1, MachineBlastFurnaceBlockEntity.FLUE_GAS * recipe.getDuration());
        var flueSlot = addItemSlot(builder, RecipeIngredientRole.OUTPUT, positions[slot][0] + outputXOffset, positions[slot][1]);
        JeiFluidSlots.addFluid(flueSlot, ModFluids.FLUE.getSource(), flueMb, MachineBlastFurnaceBlockEntity.FLUE_CAPACITY_MB);
    }

    @Override
    protected void addBlueprintSlot(IRecipeLayoutBuilder builder, BlastFurnaceRecipe recipe, int machineXOffset) {
        // No blueprint slot for blast furnace recipes.
    }

    /** Original drawExtras -> GenericRecipe.printNEIExtras: duration + power (GenericRecipeNoPower = 0 HE/t). */
    @Override
    protected void drawRecipeExtras(BlastFurnaceRecipe recipe, GuiGraphics graphics) {
        JeiNeiRendering.drawGenericRecipeExtras(graphics, recipe.getDuration(), 0);
    }
}
