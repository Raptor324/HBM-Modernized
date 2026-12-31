package com.hbm_m.item.machine;

import com.hbm_m.platform.StackNbt;

import com.hbm_m.item.ITooltipProvider;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 1:1 port of {@code ItemPileRodMK2} (1.7.10): fuel rods for the Chicago Pile reactor.
 *
 * <p>Each rod has three parameters. The <b>reactivity</b> defines how strongly it responds to incoming
 * neutrons - not linearly, but via the original's square-root curve
 * {@link #squirt(double)}, so a rod adds less and less output at high flux.
 * The <b>lifespan</b> is the amount of neutrons it can endure before turning into the next
 * rod in the chain. The <b>heat factor</b> determines how much heat per generated neutron remains in
 * the channel.</p>
 *
 * <p>The two sources ({@code RA226BE}, {@code PO210BE}) do not react at all, instead emitting
 * a flat one neutron per tick - without them, the pile never starts. Zirconium is a pure
 * placeholder with no effect.</p>
 *
 * <p>Depletion is stored as {@code depletion} in the stack's NBT and cleared when ejected from the
 * channel so rods can stack again in storage.</p>
 */
public class ItemPileRodMK2 extends Item implements ITooltipProvider {

    /** Original: {@code KEY_NBT_DEPLETION}. */
    public static final String KEY_NBT_DEPLETION = "depletion";

    /**
     * Original: {@code EnumPileRod}. The order matches the original's metadata because
     * {@link #turnsInto} indexes directly into it.
     */
    public enum EnumPileRod {
        /* 0 */ RA226BE(1D),
        /* 1 */ PO210BE(1D),
        /* 2 */ ZR(0D, 0D, 0D, 2),
        /* 3 */ NU(1D, 25_000D, 0.25D, 4),
        /* 4 */ PU239(1D, 500D, 0.5D, 5),
        /* 5 */ RGP(1D, 1_000D, 0.5D, 6),
        /* 6 */ WASTE(1D, 0D, 1.5D, 6),
        /* 7 */ THORIUM(1D, 35_000D, 0.25D, 8),
        /* 8 */ THORIUM_FUEL(1D, 2_000D, 0.5D, 6);

        public final double reactionMult;
        public final double life;
        public final double heatMult;
        public final double neutronSource;
        /** Index of the rod this rod turns into once its lifespan is exhausted. */
        public final int turnsInto;

        /** Neutron source: does not react, only emits. */
        EnumPileRod(double neutronSource) {
            this.neutronSource = neutronSource;
            this.reactionMult = 0D;
            this.life = 0D;
            this.heatMult = 0D;
            this.turnsInto = 0;
        }

        EnumPileRod(double reaction, double life, double heat, int turnsInto) {
            this.reactionMult = reaction;
            this.life = life;
            this.heatMult = heat;
            this.turnsInto = turnsInto;
            this.neutronSource = 0D;
        }

        public String getName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final EnumPileRod rod;

    public ItemPileRodMK2(Properties properties, EnumPileRod rod) {
        super(properties);
        this.rod = rod;
    }

    public EnumPileRod getRod() {
        return rod;
    }

    /**
     * Original: {@code BobMathUtil.squirt} - a damped square-root curve passing through zero at zero
     * and flattening as flux grows. It ensures a pile does not
     * run away indefinitely, instead reaching saturation.
     */
    public static double squirt(double x) {
        return Math.sqrt(x + 1D / ((x + 2D) * (x + 2D))) - 1D / (x + 2D);
    }

    // ── Abbrand ─────────────────────────────────────────────────────────────

    public static double getDepletion(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        return tag == null ? 0D : tag.getDouble(KEY_NBT_DEPLETION);
    }

    public static void setDepletion(ItemStack stack, double depletion) {
        StackNbt.orCreate(stack).putDouble(KEY_NBT_DEPLETION, depletion);
    }

    /** Original: {@code getDepletionPercent}. Returns 0 if the rod does not deplete. */
    public static double getDepletionPercent(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0D;
        EnumPileRod rod = rodOf(stack);
        if (rod == null || rod.life <= 0D) return 0D;
        return (getDepletion(stack) / rod.life) * 100D;
    }

    @Nullable
    public static EnumPileRod rodOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return stack.getItem() instanceof ItemPileRodMK2 pileRod ? pileRod.rod : null;
    }

    // ── Reaktion ────────────────────────────────────────────────────────────

    /** Original: {@code getReactivity} - source term plus damped response to incoming flux. */
    public static double getReactivity(ItemStack stack, double inFlux) {
        EnumPileRod rod = rodOf(stack);
        if (rod == null) return 0D;

        double outFlux = rod.neutronSource;
        if (rod.reactionMult > 0D) {
            outFlux += squirt(inFlux) * rod.reactionMult;
        }
        return outFlux;
    }

    public static double getHeatPerNeutron(ItemStack stack) {
        EnumPileRod rod = rodOf(stack);
        return rod == null ? 0D : rod.heatMult;
    }

    /**
     * Original: {@code react} - increments depletion and returns the successor rod once
     * lifespan is exhausted.
     */
    public static ItemStack react(ItemStack stack, double inFlux) {
        EnumPileRod rod = rodOf(stack);
        if (rod == null || rod.life <= 0D) return stack;

        double depletion = getDepletion(stack) + inFlux;

        if (depletion < rod.life) {
            setDepletion(stack, depletion);
            return stack;
        }

        EnumPileRod next = EnumPileRod.values()[rod.turnsInto];
        return new ItemStack(ModPileRods.of(next));
    }

    // ── Anzeige ─────────────────────────────────────────────────────────────

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getDepletionPercent(stack) > 0D;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        // Full bar for a fresh rod, empty when depleted - matching the durability bar.
        double left = 1D - getDepletionPercent(stack) / 100D;
        return (int) Math.round(13D * Math.max(0D, Math.min(1D, left)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x33CC33;
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (rod.life > 0D) {
            tooltip.add(Component.translatable("tooltip.hbm_m.pile_rod.lifetime", (int) Math.round(rod.life))
                    .withStyle(ChatFormatting.GRAY));

            double depletion = getDepletionPercent(stack);
            if (depletion > 0D) {
                tooltip.add(Component.translatable("tooltip.hbm_m.pile_rod.depletion", (int) Math.round(depletion))
                        .withStyle(ChatFormatting.GRAY));
            }
        }

        String descKey = this.getDescriptionId() + ".desc";
        if (dev.architectury.platform.Platform.getEnvironment() == dev.architectury.utils.Env.CLIENT) {
            ClientDescHelper.addWrapped(tooltip, descKey);
        } else {
            tooltip.add(Component.translatable(descKey).withStyle(ChatFormatting.YELLOW));
        }
    }

    private static final class ClientDescHelper {
        private static void addWrapped(List<Component> tooltip, String descKey) {
            String desc = net.minecraft.locale.Language.getInstance().getOrDefault(descKey);
            for (net.minecraft.network.chat.FormattedText line : net.minecraft.client.Minecraft.getInstance().font.getSplitter()
                    .splitLines(desc, 225, net.minecraft.network.chat.Style.EMPTY)) {
                tooltip.add(Component.literal(line.getString()).withStyle(ChatFormatting.YELLOW));
            }
        }
    }
}
