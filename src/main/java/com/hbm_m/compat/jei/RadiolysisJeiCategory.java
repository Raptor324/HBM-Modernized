package com.hbm_m.compat.jei;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.compat.jei.NeiUniversalJeiCategory.Slot;
import com.hbm_m.item.ModItems;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.recipe.CrackingTowerRecipe;
import com.hbm_m.recipe.RadiolysisRecipe;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 1:1 port of the 1.7.10 {@code RadiolysisRecipeHandler} (custom {@code TemplateRecipeHandler},
 * not a {@code NEIGenericRecipeHandler} descendant).
 *
 * <p>Dedicated texture {@code textures/gui/nei/gui_nei_radiolysis.png} (256x256, panel 166x65 at
 * u=5, v=11): input at (34, 25), both outputs stacked at (118, 16) and (118, 34) -
 * the slot frames are baked into the texture. {@code drawExtras} draws
 * {@code drawProgressBar(52, 19, 5, 87, 64, 28, 60, 0)} - the 64x28 wave fill from the
 * same texture, 60-tick cycle, filling from the left.</p>
 *
 * <p>Recipe set matches {@code RadiolysisRecipes.getRecipesForNEI()}: its own water entry
 * ({@link RadiolysisRecipe}, 100mB water &rarr; 80mB peroxide + 20mB hydrogen) followed by
 * all cracking recipes ({@link CrackingTowerRecipe}) - the machine falls back to those
 * ({@code MachineRadiolysisBlockEntity}); the steam columns from the Cracking Tower category
 * do not exist here, just as in the original. A missing second output ({@code Fluids.NONE}, kerosene)
 * appears as a {@code nothing} item, as in the original.</p>
 */
@OnlyIn(Dist.CLIENT)
public class RadiolysisJeiCategory implements IRecipeCategory<RadiolysisJeiCategory.Entry> {

    /** A Radiolysis recipe: input fluid and the two original NEI outputs. */
    public record Entry(Slot input, Slot outputA, Slot outputB) {

        /** Custom entry from {@code hbm_m:radiolysis} (original: {@code RadiolysisRecipes}). */
        public static Entry own(RadiolysisRecipe recipe) {
            return new Entry(
                    Slot.fluid(recipe.getInputFluid(), recipe.getInputMb()),
                    Slot.fluid(recipe.getOutputA(), recipe.getOutputAMb()),
                    recipe.hasOutputB() ? Slot.fluid(recipe.getOutputB(), recipe.getOutputBMb())
                            : Slot.of(new ItemStack(ModItems.NOTHING.get())));
        }

        /** Cracking-Eintrag aus {@code hbm_m:cracking_tower} (Original: {@code CrackingRecipes}-Map). */
        public static Entry crack(CrackingTowerRecipe recipe) {
            return new Entry(
                    Slot.fluid(recipe.getInputFluid(), recipe.getInputMb()),
                    Slot.fluid(recipe.getOutputA(), recipe.getOutputAMb()),
                    recipe.hasOutputB() ? Slot.fluid(recipe.getOutputB(), recipe.getOutputBMb())
                            : Slot.of(new ItemStack(ModItems.NOTHING.get())));
        }
    }

    public static final RecipeType<Entry> RECIPE_TYPE =
            RecipeType.create(RefStrings.MODID, "radiolysis", Entry.class);

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/nei/gui_nei_radiolysis.png");

    public static final int RECIPE_WIDTH = 166;
    public static final int RECIPE_HEIGHT = 65;

    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawableAnimated progress;

    public RadiolysisJeiCategory(IGuiHelper guiHelper) {
        // TemplateRecipeHandler.drawBackground: drawTexturedModalRect(0, 0, 5, 11, 166, 65)
        this.background = guiHelper.drawableBuilder(TEXTURE, 5, 11, RECIPE_WIDTH, RECIPE_HEIGHT)
                .setTextureSize(256, 256).build();
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(ModBlocks.RADIOLYSIS.get()));
        // drawProgressBar(52, 19, 5, 87, 64, 28, 60, 0): direction 0 = filling from the left
        this.progress = guiHelper.drawableBuilder(TEXTURE, 5, 87, 64, 28).setTextureSize(256, 256)
                .buildAnimated(60, IDrawableAnimated.StartDirection.LEFT, false);
    }

    /** {@code RadiolysisRecipes.getRecipesForNEI()}: water entry first, followed by all cracking recipes. */
    public static List<Entry> recipes(Level level) {
        List<Entry> list = new ArrayList<>();
        for (RadiolysisRecipe recipe : RecipeHooks.getAllRecipes(level, RadiolysisRecipe.Type.INSTANCE)) list.add(Entry.own(recipe));
        for (CrackingTowerRecipe recipe : RecipeHooks.getAllRecipes(level, CrackingTowerRecipe.Type.INSTANCE)) list.add(Entry.crack(recipe));
        return list;
    }

    @Override
    public RecipeType<Entry> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatableWithFallback("jei.hbm_m.radiolysis", "Radiolysis");
    }

    @Override
    @SuppressWarnings("removal")
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return RECIPE_WIDTH;
    }

    @Override
    public int getHeight() {
        return RECIPE_HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Entry recipe, IFocusGroup focuses) {
        // RecipeSet: input (34, 25), output1 (118, 16), output2 (118, 34); frames are baked into the texture.
        NeiUniversalJeiCategory.addSlot(builder, RecipeIngredientRole.INPUT, 34, 25, recipe.input(), null);
        NeiUniversalJeiCategory.addSlot(builder, RecipeIngredientRole.OUTPUT, 118, 16, recipe.outputA(), null);
        NeiUniversalJeiCategory.addSlot(builder, RecipeIngredientRole.OUTPUT, 118, 34, recipe.outputB(), null);
    }

    @Override
    public void draw(Entry recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        progress.draw(guiGraphics, 52, 19);
    }
}
