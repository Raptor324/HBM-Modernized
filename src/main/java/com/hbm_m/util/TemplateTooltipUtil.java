package com.hbm_m.util;


import java.util.ArrayList;
import com.hbm_m.item.liquids.ItemFluidTank;
import dev.architectury.fluid.FluidStack;
import java.util.List;
import java.util.Optional;

import com.hbm_m.item.industrial.ItemAssemblyTemplate;
import com.hbm_m.recipe.AssemblerRecipe;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import com.hbm_m.platform.recipe.RecipeHooks;
import net.minecraft.world.level.Level;
import com.hbm_m.platform.StackNbt;

public class TemplateTooltipUtil {

    public static void buildTemplateTooltip(ItemStack stack, Level level, List<Component> tooltip) {
        if (level == null) return;
        ItemStack output = ItemAssemblyTemplate.getRecipeOutput(stack);
        if (output.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.hbm_m.template_broken").withStyle(ChatFormatting.RED));
            return;
        }

        Optional<AssemblerRecipe> recipeOpt = RecipeHooks.getAllRecipes(level, AssemblerRecipe.Type.INSTANCE)
                .stream()
                .filter(r -> StackNbt.sameItemSameTags(r.getResultItemSafe(), output))
                .findFirst();
        if (recipeOpt.isEmpty()) {
            return;
        }

        AssemblerRecipe recipe = recipeOpt.get();
        tooltip.add(Component.translatable("tooltip.hbm_m.created_with_template_folder").withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.empty());
        addRecipeDetails(recipe, output, tooltip);
    }

    public static void buildRecipeTooltip(AssemblerRecipe recipe, List<Component> tooltip) {
        if (recipe == null) return;
        ItemStack output = recipe.getResultItemSafe();
        if (output.isEmpty()) return;
        addRecipeDetails(recipe, output, tooltip);
    }

    private static void addFluids(List<FluidStack> fluids, List<Component> tooltip) {
        for (FluidStack fluid : fluids) {
            tooltip.add(Component.literal("  " + fluid.getAmount() + " mB ").withStyle(ChatFormatting.BLUE)
                    .append(ItemFluidTank.fluidName(fluid.getFluid())));
        }
    }

    private static void addRecipeDetails(AssemblerRecipe recipe, ItemStack output, List<Component> tooltip) {
        tooltip.add(Component.translatable("tooltip.hbm_m.output").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD));
        tooltip.add(Component.literal("  " + output.getCount() + "x ").withStyle(ChatFormatting.WHITE)
                .append(output.getHoverName()));
        addFluids(recipe.getFluidOutputs(), tooltip);
        
        tooltip.add(Component.translatable("tooltip.hbm_m.input").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD));
        List<ItemStack> inputs = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            ItemStack[] variants = ingredient.getItems();
            if (variants.length == 0) continue;
            // Some ingredient displays expose only the base item after recipe sync.
            ItemStack first = variants[0];
            ItemStack stack = first.is(com.hbm_m.item.ModItems.FLUID_PACK_FULL.get())
                    && recipe.getFluidOutputs().size() == 1
                    && ItemFluidTank.getFluid(first) == com.hbm_m.inventory.fluid.ModFluids.NONE.getSource()
                    ? ItemFluidTank.make(first.getItem(), recipe.getFluidOutputs().get(0).getFluid(), first.getCount())
                    : first;
            ItemStack existing = inputs.stream().filter(s -> StackNbt.sameItemSameTags(s, stack)).findFirst().orElse(null);
            if (existing == null) inputs.add(stack.copy());
            else existing.grow(stack.getCount());
        }
        for (ItemStack stack : inputs) {
            tooltip.add(Component.literal("  " + stack.getCount() + "x ").withStyle(ChatFormatting.WHITE)
                    .append(stack.getHoverName()));
        }
        addFluids(recipe.getFluidInputs(), tooltip);

        tooltip.add(Component.translatable("tooltip.hbm_m.production_time").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD));
        int timeInTicks = recipe.getDuration();
        float timeInSeconds = timeInTicks / 20.0f;
        String formattedTime = String.format("%.1f", timeInSeconds);
        tooltip.add(Component.literal("  " + formattedTime + " ")
                .withStyle(ChatFormatting.WHITE)
                .append(Component.translatable("tooltip.hbm_m.seconds")));
        
        tooltip.add(Component.translatable("tooltip.hbm_m.energy_consumption").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD));
        int powerConsumption = recipe.getPowerConsumption();
        tooltip.add(Component.literal("  " + formatEnergy(powerConsumption) + " HE/t")
                .withStyle(ChatFormatting.YELLOW));
    }
    
    private static String formatEnergy(int energy) {
        if (energy >= 1_000_000) {
            return String.format("%.1fM", energy / 1_000_000.0);
        } else if (energy >= 1_000) {
            return String.format("%.1fK", energy / 1_000.0);
        } else {
            return String.valueOf(energy);
        }
    }
}
