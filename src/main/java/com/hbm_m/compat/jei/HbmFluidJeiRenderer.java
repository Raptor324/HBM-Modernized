package com.hbm_m.compat.jei;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

import com.hbm_m.client.gui.FluidGuiRendering;

import net.minecraftforge.fluids.FluidStack;
import mezz.jei.api.ingredients.IIngredientRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * JEI ingredient renderer for {@code net.minecraftforge.fluids.FluidStack}.
 * <p>
 * HBM recipe slots share the machine GUI rendering path. The JEI ingredient list
 * uses the loader's fluid sprites and ARGB tint directly.
 */

@OnlyIn(Dist.CLIENT)
public class HbmFluidJeiRenderer implements IIngredientRenderer<FluidStack> {

    private final int width;
    private final int height;

    public HbmFluidJeiRenderer(int width, int height) {
        this.width = width;
        this.height = height;
    }

    @Override
    public void render(GuiGraphics guiGraphics, FluidStack ingredient) {
        if (ingredient == null || ingredient.isEmpty()) return;

        Fluid fluid = ingredient.getFluid();
        if (fluid == null || fluid == Fluids.EMPTY) return;

        dev.architectury.fluid.FluidStack fStack = dev.architectury.fluid.FluidStack.create(fluid, ingredient.getAmount());
        FluidGuiRendering.renderFluidIcon(guiGraphics, fStack, 0, 0, width, height);
    }

    @Override
    @SuppressWarnings("removal")
    public List<Component> getTooltip(FluidStack ingredient, TooltipFlag flag) {
        if (ingredient == null || ingredient.isEmpty()) return List.of();
        Fluid fluid = ingredient.getFluid();
        Component name = dev.architectury.fluid.FluidStack.create(fluid, ingredient.getAmount()).getName();
        return List.of(name, Component.literal(ingredient.getAmount() + " mB"));
    }
}
