package com.hbm_m.compat.jei;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.recipe.ParticleAcceleratorRecipe;

import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * JEI category for the Particle Accelerator ({@code hbm_m:particle_accelerator}).
 *
 * <p>Two inputs, two outputs. The required <b>momentum</b> is not shown in the slots,
 * but as a line below the recipe - it is the actual condition: if the particle does not
 * reach it at the detector, nothing comes out at all.</p>
 */
public class ParticleAcceleratorJeiCategory extends JeiUniversalRecipeCategory<ParticleAcceleratorRecipe> {

    public static final RecipeType<ParticleAcceleratorRecipe> RECIPE_TYPE =
            RecipeType.create(RefStrings.MODID, "particle_accelerator", ParticleAcceleratorRecipe.class);

    public ParticleAcceleratorJeiCategory(IGuiHelper guiHelper) {
        super(guiHelper, new ItemStack[]{ new ItemStack(ModBlocks.PA_DETECTOR.get()) });
    }

    @Override
    public RecipeType<ParticleAcceleratorRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("container.hbm_m.particle_accelerator");
    }

    @Override
    protected int getInputCount(ParticleAcceleratorRecipe recipe) {
        return 2;
    }

    @Override
    protected int getOutputCount(ParticleAcceleratorRecipe recipe) {
        int count = 0;
        if (!recipe.getOutputA().isEmpty()) count++;
        if (!recipe.getOutputB().isEmpty()) count++;
        return count;
    }

    @Override
    protected List<List<ItemStack>> getInputStacks(ParticleAcceleratorRecipe recipe) {
        return List.of(
                Arrays.asList(recipe.getInputA().getItems()),
                Arrays.asList(recipe.getInputB().getItems()));
    }

    @Override
    protected List<ItemStack> getOutputStacks(ParticleAcceleratorRecipe recipe) {
        List<ItemStack> outputs = new ArrayList<>();
        if (!recipe.getOutputA().isEmpty()) outputs.add(recipe.getOutputA());
        if (!recipe.getOutputB().isEmpty()) outputs.add(recipe.getOutputB());
        return outputs;
    }

    @Override
    public void draw(ParticleAcceleratorRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        super.draw(recipe, recipeSlotsView, guiGraphics, mouseX, mouseY);

        // Original drawExtras (ParticleAcceleratorHandler.java:24-36): "Momentum: %,d" at (8, 52),
        // color 0x404040, hardcoded English with US digit grouping - like the Crystallizer,
        // the original text is kept 1:1 instead of translating it.
        String momentum = Component.translatable("gui.hbm_m.pa.momentum", String.format(Locale.US, "%,d", recipe.getMomentum())).getString();
        guiGraphics.drawString(Minecraft.getInstance().font, momentum, 8, 52, 0x404040, false);
    }
}
