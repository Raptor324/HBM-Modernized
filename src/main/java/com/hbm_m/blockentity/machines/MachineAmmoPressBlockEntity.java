package com.hbm_m.blockentity.machines;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.MachineAmmoPressMenu;
import com.hbm_m.recipe.AmmoPressRecipe;
import com.hbm_m.recipe.ModRecipes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ammo Press - port of {@code TileEntityMachineAmmoPress} (1.7.10 original). Unlike the
 * press/E-press/conveyor press family (stamp item + raw material -> plate), this is a pure
 * 3x3-grid recipe machine without power/fuel: as soon as the 9 input slots exactly match an
 * {@link AmmoPressRecipe}, it crafts immediately (and repeatedly while material lasts)
 * - see {@link AmmoPressRecipe} for the recipe shape.
 * <p>
 * <p>As in the original, you select <b>one</b> target recipe in the GUI from a searchable list,
 * and only that one is crafted. This is not decorative: the selection tells the press which of
 * the many cartridges to make from similar ingredients, and at the same time restricts what fits
 * into the nine input slots at all. Without a selection it stays idle.</p>
 *
 * <p>After each press, the original's 40-tick animation runs (lifting, pressing, retracting,
 * lowering), rendered by {@code AmmoPressRenderer}. It presses as many times in the same tick as
 * material and output space allow.</p>
 */
public class MachineAmmoPressBlockEntity extends BaseMachineBlockEntity {

    private static final int GRID_SIZE = AmmoPressRecipe.GRID_SIZE;
    public static final int SLOT_OUTPUT = GRID_SIZE;
    private static final int SLOT_COUNT = GRID_SIZE + 1;

    /** Original {@code playAnimation}. */
    private int animTicks = 0;

    public enum AnimationState { LIFTING, PRESSING, RETRACTING, LOWERING }

    public AnimationState animState = AnimationState.LIFTING;
    public float prevLift = 0F;
    public float lift = 0F;
    public float prevPress = 0F;
    public float press = 0F;

    /**
     * Original: {@code selectedRecipe} - an index into the global recipe list there. Here the
     * recipe ID, so client and server agree even when data packs were loaded in different orders.
     */
    @Nullable
    private net.minecraft.resources.ResourceLocation selectedRecipe = null;

    /**
     * All recipes in a stable order - sorted by ID so the list in the GUI looks the same
     * every time it is opened.
     */
    public static java.util.List<java.util.Map.Entry<net.minecraft.resources.ResourceLocation, AmmoPressRecipe>>
            sortedRecipes(Level level) {
        var byId = com.hbm_m.platform.recipe.RecipeHooks.getAllRecipesById(level, AmmoPressRecipe.Type.INSTANCE);
        return byId.entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey(
                        java.util.Comparator.comparing(net.minecraft.resources.ResourceLocation::toString)))
                .toList();
    }

    public static java.util.Map<net.minecraft.resources.ResourceLocation, AmmoPressRecipe> recipesById(Level level) {
        return com.hbm_m.platform.recipe.RecipeHooks.getAllRecipesById(level, AmmoPressRecipe.Type.INSTANCE);
    }

    public MachineAmmoPressBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AMMO_PRESS_BE.get(), pos, state, SLOT_COUNT, 0L, 0L, 0L);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineAmmoPressBlockEntity be) {
        if (level.isClientSide()) {
            be.clientTick();
            return;
        }
        be.serverTick(level);
    }

    private void clientTick() {
        this.prevLift = this.lift;
        this.prevPress = this.press;

        if (animTicks > 0 || lift > 0) switch (animState) {
            case LIFTING -> {
                this.lift += 1F / 40F;
                if (this.lift >= 1F) { this.lift = 1F; this.animState = AnimationState.PRESSING; }
            }
            case PRESSING -> {
                this.press += 1F / 20F;
                if (this.press >= 1F) { this.press = 1F; this.animState = AnimationState.RETRACTING; }
            }
            case RETRACTING -> {
                this.press -= 1F / 20F;
                if (this.press <= 0F) { this.press = 0F; this.animState = AnimationState.LOWERING; }
            }
            case LOWERING -> {
                this.lift -= 1F / 40F;
                if (this.lift <= 0F) { this.lift = 0F; this.animState = AnimationState.LIFTING; }
            }
        }
    }

    private void serverTick(Level level) {
        if (animTicks > 0) animTicks--;
        // Original performRecipe: recursive, as long as possible
        while (performRecipe(level)) { }
        sendUpdateToClient();
    }

    private boolean performRecipe(Level level) {
        AmmoPressRecipe recipe = getSelectedRecipe(level);
        if (recipe == null) return false;

        ItemStack output = recipe.getOutput();
        ItemStack outSlot = inventory.getStackInSlot(SLOT_OUTPUT);
        if (!outSlot.isEmpty()) {
            if (!com.hbm_m.platform.StackNbt.sameItemSameTags(outSlot, output)) return false;
            if (outSlot.getCount() + output.getCount() > outSlot.getMaxStackSize()) return false;
        }

        if (!matchesInputs(recipe)) return false;

        for (int i = 0; i < GRID_SIZE; i++) {
            if (!recipe.getInputs().get(i).isEmpty()) {
                ItemStack s = inventory.getStackInSlot(i).copy();
                s.shrink(recipe.getCount(i));
                inventory.setStackInSlot(i, s);
            }
        }
        if (outSlot.isEmpty()) {
            inventory.setStackInSlot(SLOT_OUTPUT, output);
        } else {
            ItemStack grown = outSlot.copy();
            grown.grow(output.getCount());
            inventory.setStackInSlot(SLOT_OUTPUT, grown);
        }
        return true;
    }

    /** The selected recipe, or {@code null} if none is selected or it no longer exists. */
    @Nullable
    public AmmoPressRecipe getSelectedRecipe(Level level) {
        if (selectedRecipe == null) return null;
        return recipesById(level).get(selectedRecipe);
    }

    /** 1:1 from {@code hasIngredients}: the nine slots must match the recipe exactly. */
    private boolean matchesInputs(AmmoPressRecipe recipe) {
        NonNullList<ItemStack> grid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
        for (int i = 0; i < GRID_SIZE; i++) {
            grid.set(i, inventory.getStackInSlot(i));
        }
        return recipe.matchesGrid(grid);
    }

    @Nullable
    public net.minecraft.resources.ResourceLocation getSelectedRecipeId() {
        return selectedRecipe;
    }

    /**
     * Original: {@code receiveControl} - clicking the same selection again clears it.
     */
    public void selectRecipe(@Nullable net.minecraft.resources.ResourceLocation id) {
        selectedRecipe = java.util.Objects.equals(selectedRecipe, id) ? null : id;
        setChanged();
        sendUpdateToClient();
    }

    /** Original: 3x2x3 around the core. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1,
                worldPosition.getX() + 2, worldPosition.getY() + 2, worldPosition.getZ() + 2);
    }

    public int getAnimTicks() {
        return animTicks;
    }

    public boolean isPressing() {
        return animTicks > 0;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("anim_ticks", animTicks);
        if (selectedRecipe != null) tag.putString("recipe", selectedRecipe.toString());
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        animTicks = tag.getInt("anim_ticks");
        selectedRecipe = tag.contains("recipe")
                ? net.minecraft.resources.ResourceLocation.tryParse(tag.getString("recipe"))
                : null;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.ammo_press");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    /**
     * 1:1 from the original: only what the selected recipe needs fits into the input slots
     * - so the press can be automated without wrong ingredients getting stuck.
     */
    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_OUTPUT) return false;
        if (level == null) return true;

        AmmoPressRecipe recipe = getSelectedRecipe(level);
        if (recipe == null) return false;

        var inputs = recipe.getInputs();
        if (slot >= inputs.size()) return false;

        var ingredient = inputs.get(slot);
        return !ingredient.isEmpty() && ingredient.test(stack);
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MachineAmmoPressMenu(containerId, playerInventory, this);
    }
    /** Original {@code ISidedInventory}: slots {0-9}; ingredients matching recipe into 0-8, only the result out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot < 9 && isItemValidForSlot(slot, stack); }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot == 9; }
        };
    }
}
