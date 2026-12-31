package com.hbm_m.inventory.menu;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.block.machines.crates.CrateSlot;
import com.hbm_m.block.machines.crates.CrateType;
import com.hbm_m.blockentity.crates.BaseCrateBlockEntity;
import com.hbm_m.inventory.ModItemStackHandlerContainer;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import com.hbm_m.platform.ModItemStackHandler;

/**
 * Базовое меню для всех ящиков HBM.
 * Содержит общую логику: CrateSlot с валидацией, ProtectedSlot для хотбара,
 * quickMoveStack и стандартное расположение слотов.
 */
public abstract class BaseCrateMenu extends AbstractContainerMenu {

    protected final BaseCrateBlockEntity blockEntity;
    protected final Level level;
    protected final CrateType crateType;
    private final ModItemStackHandlerContainer crateContainer;

    private final int crateSlots;
    private final int playerInvStart;
    private final int totalSlots;

    protected BaseCrateMenu(MenuType<?> menuType, int containerId, Inventory inv,
                            BaseCrateBlockEntity blockEntity, CrateType crateType) {
        super(menuType, containerId);
        this.blockEntity = blockEntity;
        this.level = inv.player.level();
        this.crateType = crateType;
        this.crateContainer = new ModItemStackHandlerContainer(blockEntity.getItemHandler(), () -> {
            blockEntity.setChanged();
            // Original InventoryCrate.markDirty: aus der Hand geoeffnet -> sofort ins Item schreiben
            if (heldCrate != null && !level.isClientSide) com.hbm_m.item.crates.HeldCrate.markDirty(blockEntity, heldCrate);
        });
        this.crateSlots = crateType.getSlotCount();
        this.playerInvStart = crateSlots;
        this.totalSlots = crateSlots + 36;

        addCrateSlots();
        addPlayerInventory(inv);
        addPlayerHotbar(inv);
    }

    private void addCrateSlots() {
        int startX = crateType.getCrateSlotStartX();
        int startY = crateType.getCrateSlotStartY();

        for (int row = 0; row < crateType.getRows(); row++) {
            for (int col = 0; col < crateType.getCols(); col++) {
                int index = row * crateType.getCols() + col;
                this.addSlot(new CrateSlot(
                        crateContainer,
                        index,
                        startX + col * 18,
                        startY + row * 18
                ));
            }
        }
    }

    private void addPlayerInventory(Inventory playerInventory) {
        int startX = crateType.getPlayerInvStartX();
        int startY = crateType.getPlayerInvStartY();

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(
                        playerInventory,
                        col + row * 9 + 9,
                        startX + col * 18,
                        startY + row * 18
                ));
            }
        }
    }

    private void addPlayerHotbar(Inventory playerInventory) {
        int startX = crateType.getPlayerInvStartX();
        int startY = crateType.getHotbarStartY();

        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(
                    playerInventory,
                    col,
                    startX + col * 18,
                    startY
            ));
        }
    }

    /** Блок, к которому привязано меню (для stillValid). */
    protected abstract Block getBlock();

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        Slot sourceSlot = slots.get(index);
        if (!sourceSlot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack sourceStack = sourceSlot.getItem();
        ItemStack copy = sourceStack.copy();

        if (index < crateSlots) {
            if (!this.moveItemStackTo(sourceStack, playerInvStart, totalSlots, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!this.moveItemStackTo(sourceStack, 0, crateSlots, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (sourceStack.isEmpty()) {
            sourceSlot.set(ItemStack.EMPTY);
        } else {
            sourceSlot.setChanged();
        }

        sourceSlot.onTake(player, sourceStack);
        return copy;
    }

    /** Original {@code ItemBlockStorageCrate.InventoryCrate}: die Kiste in der Hand, falls so geoeffnet. */
    private ItemStack heldCrate;

    public void bindHeldCrate(ItemStack stack) {
        this.heldCrate = stack;
    }

    /**
     * Original {@code ContainerCrateBase}: die aus der Hand geoeffnete Kiste ist im eigenen Inventar
     * gesperrt. Sonst laesst sie sich per Shift-Klick/Ziehen/Zifferntaste in sich selbst legen und
     * loescht dabei Kiste und Inhalt (Issue #240).
     */
    @Override
    public void clicked(int slotId, int button, @NotNull net.minecraft.world.inventory.ClickType clickType, @NotNull Player player) {
        if (heldCrate != null) {
            if (slotId >= 0 && slotId < slots.size() && slots.get(slotId).getItem() == heldCrate) return;
            if (clickType == net.minecraft.world.inventory.ClickType.SWAP
                    && button >= 0 && button < player.getInventory().getContainerSize()
                    && player.getInventory().getItem(button) == heldCrate) return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public void removed(@NotNull Player player) {
        super.removed(player);
        // InventoryCrate.closeInventory
        if (heldCrate != null && !player.level().isClientSide) {
            com.hbm_m.item.crates.HeldCrate.closeInventory(blockEntity, heldCrate, player);
            // ItemInventory.closeInventory: Schliessen am Spieler, Tonhoehe 0.8
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    com.hbm_m.sound.ModSounds.CRATE_CLOSE.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.8F);
        } else if (!player.level().isClientSide && blockEntity.getLevel() != null) {
            // TileEntityCrateBase.closeInventory (ContainerCrateBase.onContainerClosed)
            net.minecraft.core.BlockPos p = blockEntity.getBlockPos();
            player.level().playSound(null, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5,
                    com.hbm_m.sound.ModSounds.CRATE_CLOSE.get(), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        }
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // InventoryCrate.isUseableByPlayer: genau dieser Stapel muss in der Hand bleiben
        if (heldCrate != null) {
            return player.getMainHandItem() == heldCrate;
        }
        // тайл может отсутствовать на клиенте (реплей Flashback): подменный тайл не привязан к миру
        if (blockEntity.getLevel() == null) {
            return false;
        }
        return stillValid(
                ContainerLevelAccess.create(level, blockEntity.getBlockPos()),
                player,
                getBlock()
        );
    }

    public BaseCrateBlockEntity getBlockEntity() {
        return blockEntity;
    }
}
