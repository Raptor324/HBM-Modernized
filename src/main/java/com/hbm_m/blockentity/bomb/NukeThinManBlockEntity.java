package com.hbm_m.blockentity.bomb;

import com.hbm_m.block.bomb.ThinManCharge;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.NukeThinManMenu;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public class NukeThinManBlockEntity extends NukeBaseBlockEntity {

    public static final int SLOT_PROPELLANT = 0;
    public static final int SLOT_IGNITER = 1;
    public static final int FIRST_PLUTONIUM = 2;
    public static final int PLUTONIUM_SLOTS = 6;
    public static final int SLOT_COUNT = FIRST_PLUTONIUM + PLUTONIUM_SLOTS;

    public NukeThinManBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.NUKE_THIN_MAN_BE.get(), pos, state, SLOT_COUNT);
    }

    @Override
    public Component getDefaultName() {
        return Component.translatable("container.hbm_m.nuke_thin_man");
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_PROPELLANT -> stack.is(ModItems.BOY_PROPELLANT.get());
            case SLOT_IGNITER -> stack.is(ModItems.BOY_IGNITER.get());
            default -> ThinManCharge.pu240Share(stack) >= 0F;
        };
    }

    @Override
    public boolean isReady() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!canPlaceItem(i, slots.get(i))) return false;
        }
        return true;
    }

    /** Average Pu-240 share of the loaded plutonium, -1 if none is loaded. */
    public float getPu240Share() {
        return ThinManCharge.averageShare(slots.subList(FIRST_PLUTONIUM, SLOT_COUNT));
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new NukeThinManMenu(id, inventory, this);
    }
}
