package com.hbm_m.blockentity.machines;

import java.util.List;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.entity.conveyor.MovingConveyorItemEntity;
import com.hbm_m.recipe.PressRecipe;
import com.hbm_m.sound.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Conveyor Press - port of {@code TileEntityConveyorPress} (1.7.10 original), the third
 * member of the press family (see {@link MachinePressBlockEntity}/{@link MachineEPressBlockEntity}
 * for stamp+material -&gt; output via the same {@link PressRecipe} table). Unlike the
 * other two, the original has NO GUI - only a stamp slot, filled via right-click
 * (original: {@code onBlockActivated}/{@code onScrew}), and automatically pulls its material from
 * conveyor item entities hovering over the block instead of a manual material slot;
 * the output is spawned again as a conveyor item entity at the same position.
 * <p>
 * <p>As in the original, it stands <b>three blocks tall</b> ({@code getDimensions {2,0,0,0,0,0}}), and
 * its top surface is itself a conveyor belt: items pass across the top and are pressed as they
 * go by. So you place it inline on a conveyor belt instead of feeding it manually -
 * that is exactly what it is for.
 */
public class MachineConveyorPressBlockEntity extends BaseMachineBlockEntity {

    public static final int SLOT_STAMP = 0;
    private static final int SLOT_COUNT = 1;

    private final com.hbm_m.recipe.index.CachedRecipeResolver<PressRecipe> recipeResolver =
            new com.hbm_m.recipe.index.CachedRecipeResolver<>();

    /** Original: {@code maxPower = 50000}, {@code usage = 100} HE per stroke tick, {@code speed = 0.125} per tick. */
    private static final long MAX_POWER = 50_000L;
    private static final long POWER_PER_OPERATION = 100L;
    private static final double SPEED = 0.125;

    /** Original: piston position 0..1, direction, and pause between direction reversals. */
    public double press;
    public boolean isRetracting = false;
    private int delay;
    // Client: approach interpolation as in the original
    public double renderPress;
    public double lastPress;
    private double syncPress;
    private int turnProgress;

    public MachineConveyorPressBlockEntity(BlockPos pos, BlockState state) {
        super(com.hbm_m.blockentity.ModBlockEntities.CONVEYOR_PRESS_BE.get(), pos, state, SLOT_COUNT, MAX_POWER, MAX_POWER);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineConveyorPressBlockEntity be) {
        if (level.isClientSide()) {
            be.lastPress = be.renderPress;
            if (be.turnProgress > 0) {
                be.renderPress = be.renderPress + ((be.syncPress - be.renderPress) / (double) be.turnProgress);
                --be.turnProgress;
            } else {
                be.renderPress = be.syncPress;
            }
            return;
        }
        be.serverTick(level, pos);
    }

    /** 1:1 Original {@code updateEntity}: ausfahren bis 1, pressen, 5 Ticks Pause, einfahren bis 0. */
    private void serverTick(Level level, BlockPos pos) {
        ensureNetworkInitialized();
        double prev = press;
        long prevEnergy = getEnergyStored();

        if (delay <= 0) {
            if (isRetracting) {
                if (getEnergyStored() >= POWER_PER_OPERATION) {
                    press -= SPEED;
                    setEnergyStored(getEnergyStored() - POWER_PER_OPERATION);
                    if (press <= 0) {
                        press = 0;
                        isRetracting = false;
                        delay = 0;
                    }
                }
            } else {
                if (canExtend(level, pos)) {
                    press += SPEED;
                    setEnergyStored(getEnergyStored() - POWER_PER_OPERATION);
                    if (press >= 1) {
                        press = 1;
                        isRetracting = true;
                        delay = 5;
                        process(level, pos);
                    }
                }
            }
        } else {
            delay--;
        }

        if (prev != press || prevEnergy != getEnergyStored()) {
            setChanged();
            sendUpdateToClient();
        }
    }

    private List<MovingConveyorItemEntity> itemsOnTop(Level level, BlockPos pos) {
        AABB area = new AABB(pos.getX(), pos.getY() + 1, pos.getZ(), pos.getX() + 1, pos.getY() + 1.5, pos.getZ() + 1);
        return level.getEntitiesOfClass(MovingConveyorItemEntity.class, area);
    }

    /** Original {@code canExtend}: power, stamp, and a matching single item on top; centered items are aligned. */
    private boolean canExtend(Level level, BlockPos pos) {
        if (getEnergyStored() < POWER_PER_OPERATION) return false;
        ItemStack stamp = inventory.getStackInSlot(SLOT_STAMP);
        if (stamp.isEmpty()) return false;

        for (MovingConveyorItemEntity item : itemsOnTop(level, pos)) {
            ItemStack stack = item.getItem();
            if (stack.getCount() == 1 && findRecipe(level, stamp, stack).isPresent()) {
                double d0 = 0.35;
                double d1 = 0.65;
                if (item.getX() > pos.getX() + d0 && item.getX() < pos.getX() + d1
                        && item.getZ() > pos.getZ() + d0 && item.getZ() < pos.getZ() + d1) {
                    item.setPos(pos.getX() + 0.5, item.getY(), pos.getZ() + 0.5);
                }
                return true;
            }
        }
        return false;
    }

    /** Original {@code process}: all matching single items on top are pressed; the stamp wears down. */
    private void process(Level level, BlockPos pos) {
        ItemStack stamp = inventory.getStackInSlot(SLOT_STAMP);
        if (stamp.isEmpty()) return;

        for (MovingConveyorItemEntity item : itemsOnTop(level, pos)) {
            ItemStack stack = item.getItem();
            if (stack.getCount() != 1) continue;
            Optional<PressRecipe> recipe = findRecipe(level, stamp, stack);
            if (recipe.isEmpty()) continue;
            ItemStack output = recipe.get().getResultItem(level.registryAccess());
            item.discard();
            MovingConveyorItemEntity spawned = MovingConveyorItemEntity.create(level, item.getX(), item.getY(), item.getZ(), output.copy());
            level.addFreshEntity(spawned);
        }

        level.playSound(null, worldPosition, ModSounds.PRESS_OPERATE.get(), SoundSource.BLOCKS, 1.5f, 1.0f);

        // Original: stamp wears out without its own breaking sound
        if (stamp.isDamageableItem()) {
            stamp.setDamageValue(stamp.getDamageValue() + 1);
            if (stamp.getDamageValue() >= stamp.getMaxDamage()) {
                inventory.setStackInSlot(SLOT_STAMP, ItemStack.EMPTY);
            }
        }
    }

    @Override
    protected void writeNbtData(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putDouble("press", press);
        tag.putBoolean("ret", isRetracting);
        tag.putInt("delay", delay);
    }

    @Override
    protected void readNbtData(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        double p = tag.getDouble("press");
        isRetracting = tag.getBoolean("ret");
        delay = tag.getInt("delay");
        if (level != null && level.isClientSide) {
            syncPress = p;
            turnProgress = 2;
        } else {
            press = p;
        }
    }

    public double getRenderPress(float interp) {
        return lastPress + (renderPress - lastPress) * interp;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Optional<PressRecipe> findRecipe(Level level, ItemStack stamp, ItemStack material) {
        SimpleContainer container = new SimpleContainer(3);
        container.setItem(1, stamp);
        container.setItem(2, material);

        // 1.21.1: Recipe.matches требует RecipeInput, а рецепты завёрнуты в RecipeHolder —
        // используем RecipeHooks.getAllRecipes + matchesRecipe(RecipeInputWrapper).
        for (PressRecipe recipe : com.hbm_m.platform.recipe.RecipeHooks.getAllRecipes(level, (RecipeType<PressRecipe>) (RecipeType<?>) PressRecipe.Type.INSTANCE)) {
            if (recipe.matchesRecipe(new com.hbm_m.platform.recipe.RecipeInputWrapper(container), level)) {
                return Optional.of(recipe);
            }
        }
        return Optional.empty();
    }

    /** Right-click with a stamp installs it (original: {@code onBlockActivated}, no GUI). */
    public boolean tryInsertStamp(Player player, ItemStack held) {
        if (!inventory.getStackInSlot(SLOT_STAMP).isEmpty() || held.isEmpty()) return false;
        if (!(held.getItem() instanceof com.hbm_m.item.industrial.ItemStamp)) return false;
        inventory.setStackInSlot(SLOT_STAMP, held.split(1));
        // Original MachineConveyorPress.onBlockActivated: insertion sound when placing the stamp
        if (level != null && !level.isClientSide) {
            level.playSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    com.hbm_m.sound.HbmSoundsNT.get("hbm:item.upgradePlug"), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        setChanged();
        sendUpdateToClient();
        return true;
    }

    /** Screwdriver removes the stamp (original: {@code onScrew}). */
    public ItemStack removeStamp() {
        ItemStack stamp = inventory.getStackInSlot(SLOT_STAMP);
        if (!stamp.isEmpty()) {
            inventory.setStackInSlot(SLOT_STAMP, ItemStack.EMPTY);
            setChanged();
            sendUpdateToClient();
        }
        return stamp;
    }

    public ItemStack getStampStack() {
        return inventory.getStackInSlot(SLOT_STAMP);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.conveyor_press");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == SLOT_STAMP && stack.getItem() instanceof com.hbm_m.item.industrial.ItemStamp;
    }

    @Override
    protected boolean isCriticalSlot(int slot) {
        return slot == SLOT_STAMP;
    }

    @Override
    public boolean canConnectEnergy(net.minecraft.core.Direction side) {
        return side != net.minecraft.core.Direction.DOWN;
    }

    @Nullable
    @Override
    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int containerId,
            net.minecraft.world.entity.player.Inventory playerInventory, Player player) {
        return null; // No GUI in the original - pure right-click/screwdriver interaction.
    }

    /** Original {@code ISidedInventory}: slot {0}; only stamps in, nothing out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 0 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return stack.getItem() instanceof com.hbm_m.item.industrial.ItemStamp; }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return false; }
        };
    }

    /** 1:1 TileEntityConveyorPress.getRenderBoundingBox (render migration: Raptor's path culls by this box, whereas the old BER always rendered). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1, worldPosition.getX() + 2, worldPosition.getY() + 3, worldPosition.getZ() + 2);
    }

}
