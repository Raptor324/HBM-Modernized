package com.hbm_m.module.machine;

import com.hbm_m.platform.PlatformHooks;

import com.hbm_m.interfaces.IEnergyReceiver;
import com.hbm_m.recipe.AssemblerRecipe;
import com.hbm_m.platform.recipe.RecipeHooks;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;
import java.util.List;
import com.hbm_m.platform.ModItemStackHandler;
import com.hbm_m.recipe.index.ModRecipeIndex;
import com.hbm_m.platform.StackNbt;

public class MachineModuleAdvancedAssembler extends MachineModuleBase<AssemblerRecipe> {

    public MachineModuleAdvancedAssembler(int moduleIndex, IEnergyReceiver energyStorage,
                                          ModItemStackHandler itemHandler, Level level) {
        super(moduleIndex, energyStorage, itemHandler, level);

        this.inputSlots = new int[12];
        for (int i = 0; i < 12; i++) {
            this.inputSlots[i] = 4 + i;
        }
        this.outputSlots = new int[] { 16 };
    }

    // ========== BUILDER METHODS ==========

    /** Original ModuleMachineAssembler: ein Eingangs- und ein Ausgangstank fuer inputFluid/outputFluid. */
    @Nullable private com.hbm_m.inventory.fluid.tank.FluidTank inputTank;
    @Nullable private com.hbm_m.inventory.fluid.tank.FluidTank outputTank;

    public MachineModuleAdvancedAssembler setFluidTanks(com.hbm_m.inventory.fluid.tank.FluidTank in,
                                                         com.hbm_m.inventory.fluid.tank.FluidTank out) {
        this.inputTank = in;
        this.outputTank = out;
        return this;
    }

    /**
     * 1:1 {@code ModuleMachineBase.setupTanks} + {@code ModuleMachineAssembler.setupTanks}:
     * configures input/output tank types and sizes to match the selected recipe (even before solid items arrive).
     */
    public void setupTanks(@Nullable AssemblerRecipe recipe) {
        if (recipe == null) return;
        if (inputTank != null) {
            if (!recipe.getFluidInputs().isEmpty()) {
                var fs = recipe.getFluidInputs().get(0);
                if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(inputTank.getTankType(), fs.getFluid())) {
                    inputTank.conform(fs.getFluid());
                }
                int desiredSize = Math.max(Math.max(inputTank.getFill(), (int) fs.getAmount() * 2), 4_000);
                if (inputTank.getMaxFill() != desiredSize) {
                    inputTank.changeTankSize(desiredSize);
                }
            } else if (inputTank.getFill() > 0 || !com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(inputTank.getTankType(), com.hbm_m.inventory.fluid.ModFluids.NONE.getSource())) {
                inputTank.resetTank();
            }
        }
        if (outputTank != null) {
            if (!recipe.getFluidOutputs().isEmpty()) {
                var fs = recipe.getFluidOutputs().get(0);
                if (!com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(outputTank.getTankType(), fs.getFluid())) {
                    outputTank.conform(fs.getFluid());
                }
                int desiredSize = Math.max(Math.max(outputTank.getFill(), (int) fs.getAmount() * 2), 4_000);
                if (outputTank.getMaxFill() != desiredSize) {
                    outputTank.changeTankSize(desiredSize);
                }
            } else if (outputTank.getFill() > 0 || !com.hbm_m.api.fluids.VanillaFluidEquivalence.sameSubstance(outputTank.getTankType(), com.hbm_m.inventory.fluid.ModFluids.NONE.getSource())) {
                outputTank.resetTank();
            }
        }
    }

    @Override
    protected void onRecipeChanged(@Nullable AssemblerRecipe previous, @Nullable AssemblerRecipe current) {
        setupTanks(current);
    }

    /** setupTanks + Mengenpruefung des Originals (nur fuer Rezepte mit Fluessigkeiten). */
    private boolean fluidsAllow(AssemblerRecipe recipe) {
        setupTanks(recipe);
        if (!recipe.getFluidInputs().isEmpty()) {
            if (inputTank == null) return false;
            var fs = recipe.getFluidInputs().get(0);
            if (inputTank.getFill() < fs.getAmount()) return false;
        }
        if (!recipe.getFluidOutputs().isEmpty()) {
            if (outputTank == null) return false;
            var fs = recipe.getFluidOutputs().get(0);
            if (outputTank.getFill() + fs.getAmount() > outputTank.getMaxFill()) return false;
        }
        return true;
    }

    public MachineModuleAdvancedAssembler setInputSlots(int startSlot, int count) {
        this.inputSlots = new int[count];
        for (int i = 0; i < count; i++) {
            this.inputSlots[i] = startSlot + i;
        }
        return this;
    }

    public MachineModuleAdvancedAssembler setOutputSlot(int slot) {
        this.outputSlots = new int[] { slot };
        return this;
    }

    @Override
    protected AssemblerRecipe.Type getRecipeType() {
        return AssemblerRecipe.Type.INSTANCE;
    }

    @Override
    @Nullable
    public AssemblerRecipe findRecipeForInputs() {
        if (level == null) return null;

        ItemStack blueprint = itemHandler.getStackInSlot(1);
        // Candidate subset from the byIngredient index (dynamic-ingredient recipes always
        // included; full-list fallback when the union is empty — see ModRecipeIndex).
        List<ItemStack> inputs = new java.util.ArrayList<>(inputSlots.length);
        for (int slot : inputSlots) {
            ItemStack s = itemHandler.getStackInSlot(slot);
            if (!s.isEmpty()) inputs.add(s);
        }
        for (AssemblerRecipe recipe : ModRecipeIndex.of(level.getRecipeManager())
                .getCandidatesContaining(getRecipeType(), inputs)) {
            if (matchesRecipe(recipe) && isRecipeAllowedByBlueprint(recipe, blueprint)) return recipe;
        }
        return null;
    }

    private boolean matchesRecipe(AssemblerRecipe recipe) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();

        ItemStack[] inputCopy = new ItemStack[inputSlots.length];
        for (int i = 0; i < inputSlots.length; i++) {
            inputCopy[i] = itemHandler.getStackInSlot(inputSlots[i]).copy();
        }

        for (Ingredient ingredient : ingredients) {
            boolean found = false;
            for (int i = 0; i < inputCopy.length; i++) {
                if (!inputCopy[i].isEmpty() && ingredient.test(inputCopy[i])) {
                    inputCopy[i].shrink(1);
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }

        return true;
    }

    /**
     * API used by BE/GUI: prefer a specific recipe (or clear preference).
     * Stored as ID, resolved via {@link ModRecipeIndex} when needed.
     */
    public void setPreferredRecipe(@Nullable AssemblerRecipe recipe) {
        setPreferredRecipeId(recipe != null ? RecipeHooks.recipeId(level.getRecipeManager(), getRecipeType(), recipe) : null);
    }

    @Nullable
    public AssemblerRecipe getPreferredRecipe() {
        return preferredRecipeId != null ? getRecipeByIdCached(getRecipeType(), preferredRecipeId) : null;
    }

    @Override
    protected boolean matchesCurrentRecipe(AssemblerRecipe recipe) {
        return matchesRecipe(recipe);
    }

    @Override
    public boolean canProcess(AssemblerRecipe recipe) {
        if (recipe == null) return false;

        if (!matchesRecipe(recipe)) return false;
        if (!fluidsAllow(recipe)) return false;

        ItemStack outputSlot = itemHandler.getStackInSlot(outputSlots[0]);

        // Zufallsausgabe (Original ChanceOutputMulti, ass.nitra): was herausrollt, steht vor dem
        // Craft noch nicht fest — es darf nur gestartet werden, wenn ALLE Varianten in den
        // Ausgangsslot passen (konservativ; im Original blockiert der volle Ausgangsslot ebenso).
        if (!recipe.getChanceOutputs().isEmpty()) {
            if (outputSlot.isEmpty()) return true;
            for (ItemStack possible : recipe.getPossibleOutputs()) {
                if (!canMergeOutput(outputSlot, possible)) return false;
            }
            return true;
        }

        ItemStack result = recipe.getResultItem(level.registryAccess());

        if (outputSlot.isEmpty()) return true;

        //? if < 1.21.1 {
        if (!StackNbt.sameItemSameTags(outputSlot, result)) return false;
        //?} else {
        /*if (!ItemStack.isSameItemSameComponents(outputSlot, result)) return false;
        *///?}

        return outputSlot.getCount() + result.getCount() <= outputSlot.getMaxStackSize();
    }

    /** Output-Slot kann den Stack komplett aufnehmen (leer oder gleiche Ware mit Platz). */
    private static boolean canMergeOutput(ItemStack outputSlot, ItemStack result) {
        if (result.isEmpty()) return true;
        //? if < 1.21.1 {
        if (!StackNbt.sameItemSameTags(outputSlot, result)) return false;
        //?} else {
        /*if (!ItemStack.isSameItemSameComponents(outputSlot, result)) return false;
        *///?}
        return outputSlot.getCount() + result.getCount() <= outputSlot.getMaxStackSize();
    }

    @Override
    protected void processCraft(AssemblerRecipe recipe) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();

        for (Ingredient ingredient : ingredients) {
            for (int slot : inputSlots) {
                ItemStack stack = itemHandler.getStackInSlot(slot);
                if (!stack.isEmpty() && ingredient.test(stack)) {
                    itemHandler.extractItem(slot, 1, false);
                    break;
                }
            }
        }

        // Zufallsausgabe: aus jeder Gruppe eine Variante nach Gewicht ziehen
        // (Original ChanceOutputMulti.collapse).
        if (!recipe.getChanceOutputs().isEmpty()) {
            for (ItemStack rolled : recipe.rollChanceOutputs(level.random)) {
                insertOutput(rolled);
            }
        } else {
            insertOutput(recipe.getResultItem(level.registryAccess()).copy());
        }

        // FFA: consume input fluid / produce output fluid for fluid recipes.
        if (!recipe.getFluidInputs().isEmpty() && inputTank != null) {
            inputTank.setFill(inputTank.getFill() - (int) recipe.getFluidInputs().get(0).getAmount());
        }
        if (!recipe.getFluidOutputs().isEmpty() && outputTank != null) {
            var fs = recipe.getFluidOutputs().get(0);
            outputTank.conform(fs.getFluid());
            outputTank.setFill(outputTank.getFill() + (int) fs.getAmount());
        }
    }

    /**
     * insertItem goes through isItemValid, and the assembler's isItemValidForSlot returns false
     * for output slots (so hoppers cannot push into them). That refused every craft result and
     * dropped it on the floor of the JVM while the ingredients had already been consumed.
     * Internal writes have to bypass the filter, exactly as MachineModuleBase.OutputPlacement
     * does. canProcess has already checked that the result fits.
     */
    private void insertOutput(ItemStack result) {
        int out = outputSlots[0];
        ItemStack current = itemHandler.getStackInSlot(out);
        if (current.isEmpty()) {
            itemHandler.setStackInSlot(out, result);
        } else {
            ItemStack merged = current.copy();
            merged.grow(result.getCount());
            itemHandler.setStackInSlot(out, merged);
        }
    }

    @Override
    protected int getRecipeDuration(AssemblerRecipe recipe) {
        return recipe.getDuration();
    }

    @Override
    protected long getRecipeEnergyCost(AssemblerRecipe recipe) {
        return recipe.getPowerConsumption();
    }

    @Override
    @Nullable
    protected AssemblerRecipe findRecipeForItem(ItemStack stack) {
        if (level == null || stack == null || stack.isEmpty()) return null;

        for (AssemblerRecipe recipe : ModRecipeIndex.of(level.getRecipeManager())
                .getCandidatesContaining(getRecipeType(), java.util.List.of(stack))) {
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.test(stack)) {
                    return recipe;
                }
            }
        }

        return null;
    }

    @Override
    protected boolean isRecipeAllowedByBlueprint(AssemblerRecipe recipe, @Nullable ItemStack blueprint) {
        return isBlueprintAllowedForPool(recipe.getBlueprintPool(), blueprint);
    }
}
