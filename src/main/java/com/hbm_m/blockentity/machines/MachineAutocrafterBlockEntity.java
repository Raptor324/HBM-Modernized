package com.hbm_m.blockentity.machines;

import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.MachineAutocrafterMenu;
import com.hbm_m.util.SimpleCraftingContainer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Autocrafter - port of {@code TileEntityMachineAutocrafter} (1.7.10 original). Continuously crafts
 * any registered VANILLA 3x3 recipe (shaped/shapeless) once the 9 grid slots match
 * and enough power is available - matches via this port's real {@link RecipeType#CRAFTING}
 * recipe system (no custom recipe format), analogous to the original searching {@code
 * CraftingManager.getRecipeList()}.
 * <p>
 * <p><b>Two grids, not one.</b> On top is the <b>template</b> (slots 0-8): you place
 * a pattern there that is never consumed. Below is the <b>work grid</b> (10-18), into which
 * pipes and hoppers push the actual ingredients. That is the difference from a crafting
 * table: the machine knows what to craft even when no ingredients are present.</p>
 *
 * <p>Each template slot has its own <b>filter mode</b> - exact, wildcard, or via
 * a material group ({@link com.hbm_m.inventory.filter.ModulePatternMatcher}). Right-clicking
 * the slot cycles it. This lets you require, for example, "any plank" instead of
 * "specifically oak planks".</p>
 *
 * <p>If multiple recipes match the same template, right-clicking the preview slot
 * (slot 9) cycles through them.</p>
 */
public class MachineAutocrafterBlockEntity extends BaseMachineBlockEntity {

    /** Original: slots 0-8 are the template - they are never consumed. */
    public static final int TEMPLATE_START = 0;
    public static final int GRID_SIZE = 9;
    /** Original: slot 9 shows what the template would produce. */
    public static final int SLOT_TEMPLATE_RESULT = 9;
    /** Original: slots 10-18 are the work grid. */
    public static final int RECIPE_START = 10;
    /** Original: slot 19 is the output. */
    public static final int SLOT_OUTPUT = 19;
    /** Original: slot 20 is the battery. */
    public static final int SLOT_BATTERY = 20;
    private static final int SLOT_COUNT = 21;

    private static final long MAX_POWER = 10_000L;
    private static final long CONSUMPTION = 100L;

    /** Original: {@code matcher = new ModulePatternMatcher(9)}. */
    private final com.hbm_m.inventory.filter.ModulePatternMatcher matcher =
            new com.hbm_m.inventory.filter.ModulePatternMatcher(GRID_SIZE);

    /** All recipes matching the current template - {@code recipes} in the original. */
    private java.util.List<CraftingRecipe> recipes = new java.util.ArrayList<>();
    /** Which one of them is crafted - {@code recipeIndex} in the original. */
    private int recipeIndex = 0;

    public MachineAutocrafterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUTOCRAFTER_BE.get(), pos, state, SLOT_COUNT, MAX_POWER, MAX_POWER);
    }

    public com.hbm_m.inventory.filter.ModulePatternMatcher getMatcher() { return matcher; }
    public int getRecipeIndex() { return recipeIndex; }
    public int getRecipeCount() { return level != null && level.isClientSide ? recipeCountClient : recipes.size(); }

    /** 1:1 port of {@code nextMode}: a right-click cycles this slot's filter. */
    public void nextMode(int index) {
        if (index < 0 || index >= GRID_SIZE) return;
        matcher.nextMode(index, inventory.getStackInSlot(index));
        setChanged();
        sendUpdateToClient();
    }

    /** 1:1 port of {@code nextTemplate}: the next matching recipe. */
    public void nextTemplate() {
        if (level == null || level.isClientSide()) return;

        recipeIndex++;
        if (recipeIndex >= recipes.size()) recipeIndex = 0;

        updateTemplateResult();
        setChanged();
        sendUpdateToClient();
    }

    /**
     * 1:1 port of {@code updateTemplateGrid}: after every template change, re-searches
     * which recipes match it.
     */
    public void updateTemplateGrid() {
        if (level == null || level.isClientSide()) return;

        recipes = com.hbm_m.platform.recipe.RecipeHooks.getAllCraftingRecipesFor(level, buildGrid(TEMPLATE_START));
        recipeIndex = 0;
        updateTemplateResult();
    }

    private void updateTemplateResult() {
        if (level == null) return;

        if (recipes.isEmpty()) {
            inventory.setStackInSlot(SLOT_TEMPLATE_RESULT, ItemStack.EMPTY);
            return;
        }

        CraftingRecipe recipe = recipes.get(Math.min(recipeIndex, recipes.size() - 1));
        inventory.setStackInSlot(SLOT_TEMPLATE_RESULT,
                com.hbm_m.platform.recipe.RecipeHooks.assembleCrafting(recipe, buildGrid(TEMPLATE_START), level));
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineAutocrafterBlockEntity be) {
        if (level.isClientSide()) return;
        be.serverTick(level);
    }

    /** Original {@code readFromNBT}: after loading, re-search matching recipes while keeping the index. */
    private boolean recipesLoaded = false;
    private int recipeCountClient = 0;

    /** Re-searches all recipes matching the template - unlike {@link #updateTemplateGrid()}, the selected {@code recipeIndex} is preserved. */
    private void reloadRecipes() {
        int keep = recipeIndex;
        recipes = com.hbm_m.platform.recipe.RecipeHooks.getAllCraftingRecipesFor(level, buildGrid(TEMPLATE_START));
        recipeIndex = recipes.isEmpty() ? 0 : Math.min(keep, recipes.size() - 1);
        updateTemplateResult();
    }

    private void serverTick(Level level) {
        if (!recipesLoaded) {
            reloadRecipes();
            recipesLoaded = true;
        }
        chargeFromBatterySlot(SLOT_BATTERY);
        if (getEnergyStored() < CONSUMPTION) return;
        if (recipes.isEmpty()) return;

        // 1:1: only the selected recipe is crafted - not just any recipe that matches.
        CraftingRecipe recipe = recipes.get(Math.min(recipeIndex, recipes.size() - 1));
        SimpleCraftingContainer grid = buildGrid(RECIPE_START);

        if (!com.hbm_m.platform.recipe.RecipeHooks.craftingMatches(recipe, grid, level)) return;

        ItemStack result = com.hbm_m.platform.recipe.RecipeHooks.assembleCrafting(recipe, grid, level);
        if (result.isEmpty()) return;

        ItemStack outSlot = inventory.getStackInSlot(SLOT_OUTPUT);
        if (!outSlot.isEmpty()) {
            if (!com.hbm_m.platform.StackNbt.sameItemSameTags(outSlot, result)) return;
            if (outSlot.getCount() + result.getCount() > outSlot.getMaxStackSize()) return;
        }

        NonNullList<ItemStack> remaining =
                com.hbm_m.platform.recipe.RecipeHooks.getRemainingItemsCrafting(recipe, grid);
        for (int i = 0; i < GRID_SIZE; i++) {
            inventory.getStackInSlot(RECIPE_START + i).shrink(1);

            ItemStack leftover = remaining.get(i);
            if (!leftover.isEmpty()) {
                ItemStack slotStack = inventory.getStackInSlot(RECIPE_START + i);
                if (slotStack.isEmpty()) {
                    inventory.setStackInSlot(RECIPE_START + i, leftover);
                } else if (level != null) {
                    net.minecraft.world.level.block.Block.popResource(level, worldPosition, leftover);
                }
            }
        }

        if (outSlot.isEmpty()) {
            inventory.setStackInSlot(SLOT_OUTPUT, result);
        } else {
            outSlot.grow(result.getCount());
        }

        setEnergyStored(getEnergyStored() - CONSUMPTION);
        setChanged();
        sendUpdateToClient();
    }

    /** The 3x3 grid starting at a given slot - once for the template, once for work. */
    private SimpleCraftingContainer buildGrid(int start) {
        NonNullList<ItemStack> items = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
        for (int i = 0; i < GRID_SIZE; i++) {
            items.set(i, inventory.getStackInSlot(start + i));
        }
        return new SimpleCraftingContainer(items, 3, 3);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.autocrafter");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    /**
     * 1:1 port of {@code isItemValidForSlot}: items may only be inserted into the work grid,
     * and only if allowed by the filter of the corresponding template slot above.
     */
    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_BATTERY) return isEnergyProviderItem(stack);

        // Original: only the nine crafting slots accept items.
        if (slot < RECIPE_START || slot >= RECIPE_START + GRID_SIZE) return false;

        int filterIndex = slot - RECIPE_START;
        ItemStack filter = inventory.getStackInSlot(TEMPLATE_START + filterIndex);

        // Nothing goes in without a template at this position.
        if (filter.isEmpty()) return false;

        // Original: never allow stacked container items
        if (stack.getCount() > 1 && stack.hasCraftingRemainingItem()) return false;

        // Original: at most four items per slot - the autocrafter is not storage.
        ItemStack present = inventory.getStackInSlot(slot);
        if (!present.isEmpty() && present.getCount() + stack.getCount() > 4) return false;
        if (stack.getCount() > 4) return false;

        // Original: collect all slots where the item would fit
        java.util.List<Integer> validSlots = new java.util.ArrayList<>();
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack f = inventory.getStackInSlot(TEMPLATE_START + i);
            if (f.isEmpty() || matcher.getMode(i) == null || matcher.getMode(i).isEmpty()) continue;

            if (matcher.isValidForFilter(f, i, stack)) {
                validSlots.add(i + RECIPE_START);
                // empty matching slot: immediately yes
                if (i + RECIPE_START == slot && present.isEmpty()) return true;
            }
        }

        if (!validSlots.contains(slot)) return false;

        int size = present.getCount();

        // Original: another slot that needs the same item more urgently takes priority
        for (Integer i : validSlots) {
            ItemStack valid = inventory.getStackInSlot(i);
            if (valid.isEmpty()) return false;
            if (valid.getItem() != stack.getItem()) continue;
            if (valid.getCount() < size) return false;
        }

        // Original: do not stack container items
        return !stack.hasCraftingRemainingItem();
    }

    /** Original {@code breakBlock}: only the real slots from 10 onward drop, the template is a ghost grid. */
    @Override
    public void dropInventoryContents() {
        if (level == null) return;
        if (com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()) return;
        for (int i = RECIPE_START; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack.copy());
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    /** The template only changes via the UI - re-search must run afterwards. */
    @Override
    public void setChanged() {
        super.setChanged();
    }

    @Override
    protected void writeNbtData(net.minecraft.nbt.CompoundTag tag,
                                net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        matcher.writeToNBT(tag);
        tag.putInt("recipeIndex", recipeIndex);
        tag.putInt("recipeCount", recipes.size());
    }

    @Override
    protected void readNbtData(net.minecraft.nbt.CompoundTag tag,
                               net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        matcher.readFromNBT(tag);
        recipeIndex = tag.getInt("recipeIndex");
        recipeCountClient = tag.getInt("recipeCount");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineAutocrafterMenu(containerId, playerInventory, this);
    }

    /** Original {@code ISidedInventory}: slots {10-19}; ingredients matching template in, output and non-matching ingredients out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(10, 19); }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return isItemValidForSlot(slot, stack); }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { if (slot == 19) return true;
                if (slot > 9 && slot < 19) {
                    net.minecraft.world.item.ItemStack filter = inventory.getStackInSlot(slot - 10);
                    if (filter.isEmpty() || matcher.getMode(slot - 10) == null || matcher.getMode(slot - 10).isEmpty()) return true;
                    return !matcher.isValidForFilter(filter, slot - 10, stack);
                }
                return false; }
        };
    }
}
