package com.hbm_m.inventory.menu;

import com.hbm_m.api.item.IDesignatorItem;
import com.hbm_m.blockentity.machines.LaunchPadRustedBlockEntity;
import com.hbm_m.lib.RefStrings;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.hbm_m.platform.ModItemStackHandler;

/**
 * Меню для ржавой пусковой площадки.
 *
 * Порт старого LaunchPadRustedMenu:
 * - слот 0 - выход (ракета)
 * - слот 1 - launch codes
 * - слот 2 - launch key
 * - слот 3 - дизайнатор
 * - инвентарь игрока (3*9 + хотбар).
 */
public class LaunchPadRustedMenu extends AbstractContainerMenu {

    private static final int SLOT_OUTPUT = 0;
    private static final int SLOT_CODES = 1;
    private static final int SLOT_KEY = 2;
    private static final int SLOT_DESIGNATOR = 3;
    private static final int MACHINE_SLOTS = 4;

    private final LaunchPadRustedBlockEntity blockEntity;

    public LaunchPadRustedMenu(int id, Inventory inv, FriendlyByteBuf extraData) {
        this(id, inv, getBlockEntity(inv, extraData));
    }

    public LaunchPadRustedMenu(int id, Inventory inv, LaunchPadRustedBlockEntity blockEntity) {
        super(getMenuType(), id);
        this.blockEntity = blockEntity;

        // На клиенте тайл может отсутствовать (реплей Flashback) — подставляем пустую заглушку,
        // чтобы конструктор дошёл до конца и пакет открытия меню не уронил клиент
        Container machineContainer = new HandlerContainer(blockEntity != null
                ? blockEntity.getInventory()
                : new ModItemStackHandler.Dummy(MACHINE_SLOTS));

        // Слот ракеты: только вывод (1.7.10 ContainerLaunchPadRusted: SlotCraftingOutput).
        this.addSlot(new Slot(machineContainer, SLOT_OUTPUT, 26, 72) {
            @Override
            public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
                return false;
            }
        });
        // Launch codes
        this.addSlot(new Slot(machineContainer, SLOT_CODES, 116, 45) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(com.hbm_m.item.ModItems.LAUNCH_CODE.get());
            }
        });
        // Launch key
        this.addSlot(new Slot(machineContainer, SLOT_KEY, 134, 45) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(com.hbm_m.item.ModItems.LAUNCH_KEY.get());
            }
        });
        // Designator (only IDesignatorItem)
        this.addSlot(new Slot(machineContainer, SLOT_DESIGNATOR, 26, 99) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof IDesignatorItem;
            }
        });

        // Инвентарь игрока
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inv, col + row * 9 + 9,
                        8 + col * 18,
                        154 + row * 18));
            }
        }

        // Хотбар
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inv, col, 8 + col * 18, 212));
        }
    }

    private static LaunchPadRustedBlockEntity getBlockEntity(Inventory inv, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof LaunchPadRustedBlockEntity rusted) {
            return rusted;
        }
        // На клиенте тайл может отсутствовать (реплей Flashback) — не крашим пакет, возвращаем null.
        // На сервере отсутствие тайла — реальный баг, поэтому там падаем как раньше.
        if (inv.player.level().isClientSide) {
            return null;
        }
        throw new MenuBlockEntityMissingException("No LaunchPadRustedBlockEntity found at " + pos + " for menu " + RefStrings.MODID + ":launch_pad_rusted_menu");
    }

    private static MenuType<?> getMenuType() {
        return ModMenuTypes.LAUNCH_PAD_RUSTED_MENU.get();
    }

    public LaunchPadRustedBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity);
    }

    /** Tries each machine slot that actually accepts the stack, in order. */
    private boolean moveIntoMachineSlots(net.minecraft.world.item.ItemStack stack) {
        for (int i = 0; i < MACHINE_SLOTS; i++) {
            if (!this.slots.get(i).mayPlace(stack)) continue;
            if (this.moveItemStackTo(stack, i, i + 1, false)) return true;
        }
        return false;
    }

    @Override
    public net.minecraft.world.item.ItemStack quickMoveStack(Player player, int index) {
        net.minecraft.world.item.ItemStack originalStack = net.minecraft.world.item.ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            net.minecraft.world.item.ItemStack stack = slot.getItem();
            originalStack = stack.copy();

            if (index < MACHINE_SLOTS) {
                if (!this.moveItemStackTo(stack, MACHINE_SLOTS, this.slots.size(), true)) {
                    return net.minecraft.world.item.ItemStack.EMPTY;
                }
            } else {
                // Per-slot with mayPlace: vanilla moveItemStackTo skips mayPlace when it merges onto
                // an existing stack, so a whole-range move could land in a take-only output.
                if (!moveIntoMachineSlots(stack)) {
                    return net.minecraft.world.item.ItemStack.EMPTY;
                }
            }

            if (stack.isEmpty()) {
                slot.set(net.minecraft.world.item.ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }

        return originalStack;
    }

    /**
     * Ванильный Container-адаптер поверх {@link ModItemStackHandler}.
     * Нужен, чтобы меню не зависело от Forge `IItemHandler`/`SlotItemHandler`.
     */
    private static final class HandlerContainer implements Container {
        private final ModItemStackHandler handler;

        private HandlerContainer(ModItemStackHandler handler) {
            this.handler = handler;
        }

        @Override
        public int getContainerSize() {
            return handler.getSlots();
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < handler.getSlots(); i++) {
                if (!handler.getStackInSlot(i).isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return handler.getStackInSlot(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return handler.extractItem(slot, amount, false);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack cur = handler.getStackInSlot(slot);
            if (cur.isEmpty()) return ItemStack.EMPTY;
            handler.setStackInSlot(slot, ItemStack.EMPTY);
            return cur;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            handler.setStackInSlot(slot, stack);
        }

        @Override
        public void setChanged() {
            // изменения трекаются в ModItemStackHandler.onContentsChanged()
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < handler.getSlots(); i++) {
                handler.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }
}