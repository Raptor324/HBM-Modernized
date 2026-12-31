package com.hbm_m.block.machines.custom;

import com.hbm_m.platform.StackNbt;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.config.CustomMachineConfigJSON;
import com.hbm_m.config.CustomMachineConfigJSON.MachineConfiguration;
import com.hbm_m.item.ModItems;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * 1:1 {@code ItemCustomMachine}: the controller as an item; the machine type is stored as {@code machineType} in NBT
 * (original: meta {@code 100 + Index}). Name from the configuration in the player's language, otherwise
 * {@code "INVALID MACHINE CONTROLLER"}.
 */
public class ItemCustomMachine extends BlockItem {

    public ItemCustomMachine(Block block, Properties props) {
        super(block, props);
    }

    public static ItemStack make(String machineType) {
        ItemStack stack = new ItemStack(ModItems.CUSTOM_MACHINE.get());
        StackNbt.orCreate(stack).putString("machineType", machineType);
        return stack;
    }

    @Nullable
    public static String machineType(ItemStack stack) {
        return StackNbt.has(stack) && StackNbt.read(stack).contains("machineType") ? StackNbt.read(stack).getString("machineType") : null;
    }

    @Override
    public Component getName(ItemStack stack) {
        String type = machineType(stack);
        MachineConfiguration conf = type != null ? CustomMachineConfigJSON.customMachines.get(type) : null;
        if (conf != null) return Component.literal(conf.displayName(CustomMachineConfigJSON.languageCode()));
        return Component.literal("INVALID MACHINE CONTROLLER");
    }
}
