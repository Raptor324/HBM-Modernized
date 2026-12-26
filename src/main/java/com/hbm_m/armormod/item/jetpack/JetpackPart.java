package com.hbm_m.armormod.item.jetpack;

import java.util.List;
import java.util.function.Supplier;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.armormod.util.ArmorModificationHelper;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackPart}. */
public class JetpackPart extends Item {

    public enum EnumJetpackPart {
        TANK_COALGAS(() -> ModFluids.COALGAS.getSource(), 2_000_000, 0.75D),
        TANK_KEROSENE(() -> ModFluids.KEROSENE.getSource(), 4_000_000, 1D),
        TANK_JETFUEL(() -> ModFluids.KEROSENE_REFORM.getSource(), 8_000_000, 1.25D),
        EXTENSION_TANKS(12_000_000),
        THRUSTERS(0.1D, 0.5D),
        THRUSTER_LARGE(0.3D, 2.5D),
        STABILIZER,
        WINGS(true),
        WINGS_LMG(true),
        WINGS_HMG(true),
        WINGS_LASER(true),
        WINGS_ROCKET(true),
        WINGS_BOMB(true);

        @Nullable public final Supplier<Fluid> tankType;
        /** In µB */
        public final int tankSize;
        public final double velocity;
        public final double fuelUsageMult;
        private final boolean wings;

        EnumJetpackPart() {
            this(null, 0, 0D, 1D, false);
        }

        EnumJetpackPart(int tankSize) {
            this(null, tankSize, 0D, 1D, false);
        }

        EnumJetpackPart(boolean wings) {
            this(null, 0, 0D, 1D, wings);
        }

        EnumJetpackPart(double velocity, double fuelUsageMult) {
            this(null, 0, velocity, fuelUsageMult, false);
        }

        EnumJetpackPart(Supplier<Fluid> tankType, int tankSize, double velocity) {
            this(tankType, tankSize, velocity, 1D, false);
        }

        EnumJetpackPart(@Nullable Supplier<Fluid> tankType, int tankSize, double velocity, double fuelUsageMult, boolean wings) {
            this.tankType = tankType;
            this.tankSize = tankSize;
            this.velocity = velocity;
            this.fuelUsageMult = fuelUsageMult;
            this.wings = wings;
        }

        public boolean isWings() {
            return wings;
        }
    }

    public final EnumJetpackPart part;

    public JetpackPart(EnumJetpackPart part, Properties properties) {
        super(properties);
        this.part = part;
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player player, @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (world.isClientSide) return InteractionResultHolder.pass(stack);

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean isMod = false;
        ItemStack jetpack = ItemStack.EMPTY;
        if (!chest.isEmpty()) {
            if (chest.getItem() instanceof JetpackModular) {
                jetpack = chest;
            } else {
                ItemStack mod = ArmorModificationHelper.pryMod(chest, ArmorModificationHelper.plate_only);
                if (mod != null && !mod.isEmpty() && mod.getItem() instanceof JetpackModular) {
                    jetpack = mod;
                    isMod = true;
                }
            }
        }
        if (jetpack.isEmpty()) return InteractionResultHolder.pass(stack);
        if (JetpackModular.isPartInstalled(jetpack, part)) return InteractionResultHolder.pass(stack);

        boolean installed = false;
        if (part.tankType != null) {
            EnumJetpackPart existingTank = JetpackModular.getInstalledTank(jetpack);
            JetpackModular.setFuel(jetpack, 0);
            ejectAndReplace(stack, jetpack, player, existingTank, part);
            installed = true;
        } else if (part == EnumJetpackPart.STABILIZER || part.isWings()) {
            EnumJetpackPart existingModel = JetpackModular.getInstalledFlightModel(jetpack);
            ejectAndReplace(stack, jetpack, player, existingModel, part);
            installed = true;
        } else if (part.velocity > 0) {
            EnumJetpackPart existingThruster = JetpackModular.getInstalledThruster(jetpack);
            ejectAndReplace(stack, jetpack, player, existingThruster, part);
            installed = true;
        } else if (part == EnumJetpackPart.EXTENSION_TANKS) {
            if (JetpackModular.getInstalledTank(jetpack) == null) return InteractionResultHolder.pass(stack);
            JetpackModular.togglePart(jetpack, part, true);
            stack.shrink(1);
            installed = true;
        }

        if (installed && isMod) {
            ArmorModificationHelper.updateModStack(chest, jetpack);
        }
        return installed ? InteractionResultHolder.success(stack) : InteractionResultHolder.pass(stack);
    }

    public static void ejectAndReplace(ItemStack stack, ItemStack jetpack, Player player, @Nullable EnumJetpackPart existing, EnumJetpackPart newPart) {
        JetpackModular.togglePart(jetpack, newPart, true);
        if (existing != null) {
            ejectPart(player, existing);
            JetpackModular.togglePart(jetpack, existing, false);
        }
        stack.shrink(1);
    }

    public static void ejectPart(Player player, EnumJetpackPart part) {
        if (player.getAbilities().instabuild) return;
        ItemStack drop = new ItemStack(ModItems.jetpackPart(part));
        if (!player.getInventory().add(drop)) {
            player.drop(drop, false);
        }
    }

    public static ItemStack getWornJetpack(Player player) {
        ItemStack stack = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!stack.isEmpty()) {
            if (stack.getItem() instanceof JetpackModular) return stack;
            ItemStack mod = ArmorModificationHelper.pryMod(stack, ArmorModificationHelper.plate_only);
            if (mod != null && !mod.isEmpty() && mod.getItem() instanceof JetpackModular) return mod;
        }
        return ItemStack.EMPTY;
    }

    //? if < 1.21.1 {
    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.YELLOW));
    }
    //?} else {
    /*@Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.YELLOW));
    }
    *///?}
}
