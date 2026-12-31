package com.hbm_m.item.fekal_electric;

import com.hbm_m.item.ITooltipProvider;
import com.hbm_m.platform.PlatformHooks;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import com.hbm_m.platform.StackNbt;

public class MachineBatteryBlockItem extends BlockItem implements ITooltipProvider {

    private final long maxPower; // Меняем int на long

    public MachineBatteryBlockItem(Block pBlock, Properties pProperties, long maxPower) {
        super(pBlock, pProperties);
        this.maxPower = maxPower;
    }

    @Override
    public void appendHbmTooltip(ItemStack pStack, @Nullable Level pLevel, List<Component> pTooltip, TooltipFlag pFlag) {
        String maxStr = com.hbm_m.util.EnergyFormatter.format(maxPower);
        pTooltip.add(Component.translatable("tooltip.hbm_m.machine_battery.capacity", maxStr).withStyle(ChatFormatting.GOLD));
        pTooltip.add(Component.translatable("tooltip.hbm_m.machine_battery.charge_speed", com.hbm_m.util.EnergyFormatter.format(maxPower / 200)).withStyle(ChatFormatting.GOLD));
        pTooltip.add(Component.translatable("tooltip.hbm_m.machine_battery.discharge_speed", com.hbm_m.util.EnergyFormatter.format(maxPower / 600)).withStyle(ChatFormatting.GOLD));

        long energy = 0;
        if (StackNbt.has(pStack)) {
            //? if < 1.21.1 {
            CompoundTag blockEntityTag = pStack.getTagElement("BlockEntityTag");
            //?} else {
            /*CompoundTag custom = StackNbt.read(pStack);
            CompoundTag blockEntityTag = custom != null && custom.contains("BlockEntityTag")
                    ? custom.getCompound("BlockEntityTag") : null;
            *///?}
            if (blockEntityTag != null) {
                if (blockEntityTag.contains("energy")) {
                    energy = blockEntityTag.getLong("energy");
                } else if (blockEntityTag.contains("Energy")) {
                    energy = blockEntityTag.getLong("Energy");
                }
            }
        }
        pTooltip.add(Component.translatable("tooltip.hbm_m.machine_battery.stored",
                com.hbm_m.util.EnergyFormatter.format(energy), maxStr).withStyle(ChatFormatting.YELLOW));
    }
}