package com.hbm_m.item.machine;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code ItemPACoil} (1.7.10): the magnet coils of the particle accelerator.
 *
 * <p>The original is a single item with four metadata variants. Since this port does not use
 * metadata items, there are four separate items sharing the same {@link CoilType}.</p>
 *
 * <p>The four thresholds per tier limit what a quadrupole or dipole can handle:
 * below {@code quadMin}/{@code diMin} the component still operates but consumes ten times
 * the energy; above {@code quadMax}/{@code diMax} the beam loses track.</p>
 */
public class ItemPACoil extends Item {

    /** 1:1 aus {@code ItemPACoil.EnumCoilType}. */
    public enum CoilType {
        GOLD(0, 2_200, 0, 2_200, 15),
        NIOBIUM(1_500, 8_400, 1_500, 8_400, 21),
        BSCCO(7_500, 15_000, 7_500, 15_000, 27),
        CHLOROPHYTE(14_500, 75_000, 14_500, 75_000, 51);

        /** Momentum above which the quadrupole operates efficiently. */
        public final int quadMin;
        /** Momentum above which the quadrupole loses the beam. */
        public final int quadMax;
        public final int diMin;
        public final int diMax;
        /** Minimum distance since the last deflection for the dipole to operate efficiently. */
        public final int diDistMin;

        CoilType(int quadMin, int quadMax, int diMin, int diMax, int diDistMin) {
            this.quadMin = quadMin;
            this.quadMax = quadMax;
            this.diMin = diMin;
            this.diMax = diMax;
            this.diDistMin = diDistMin;
        }
    }

    private final CoilType type;

    public ItemPACoil(Properties properties, CoilType type) {
        super(properties.stacksTo(1));
        this.type = type;
    }

    public CoilType getCoilType() {
        return type;
    }

    /** Returns the coil type if the stack is a coil, or {@code null} otherwise. */
    @Nullable
    public static CoilType typeOf(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemPACoil coil ? coil.getCoilType() : null;
    }

    @Override
    //? if < 1.21.1 {
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> tooltip, TooltipFlag flag) {
    *///?}
        tooltip.add(Component.translatable("item.hbm_m.pa_coil.quad_range").withStyle(ChatFormatting.BLUE)
                .append(Component.literal(": " + String.format(java.util.Locale.US, "%,d", type.quadMin) + " - " + String.format(java.util.Locale.US, "%,d", type.quadMax)).withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.translatable("item.hbm_m.pa_coil.dipole_range").withStyle(ChatFormatting.BLUE)
                .append(Component.literal(": " + String.format(java.util.Locale.US, "%,d", type.diMin) + " - " + String.format(java.util.Locale.US, "%,d", type.diMax)).withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.translatable("item.hbm_m.pa_coil.min_side").withStyle(ChatFormatting.BLUE)
                .append(Component.literal(": " + type.diDistMin).withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.translatable("item.hbm_m.pa_coil.warn_penalty").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.hbm_m.pa_coil.warn_max").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.hbm_m.pa_coil.warn_double").withStyle(ChatFormatting.RED));
    }
}
