package com.hbm_m.item.machine;

import com.hbm_m.platform.StackNbt;

import com.hbm_m.item.ITooltipProvider;
import com.hbm_m.item.ModItems;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/**
 * 1:1 port of {@code ItemICFPellet} (1.7.10): the fuel pellet of the inertial confinement fusion reactor.
 *
 * <p>A pellet carries <b>two</b> fuels, and together they determine its behavior.
 * Both fuels' {@link EnumICFFuel#fusingDifficulty ignition difficulty} values are multiplied to yield the
 * laser power required for the pellet to ignite at all. Both fuels'
 * {@link EnumICFFuel#reactionMult reaction multiplier} values are likewise multiplied to determine
 * how much heat is produced from the incident laser power. The
 * {@link EnumICFFuel#depletionSpeed depletion speed} divides the lifespan.</p>
 *
 * <p>Heavy fuels therefore require much more laser power, but return many times more heat -
 * boron with ignition difficulty 3.5 is the most expensive ignition, hydrogen with 1.0 the cheapest.
 * A <b>muon-catalyzed</b> pellet quarters the ignition difficulty.</p>
 *
 * <p>The pellet carries the <b>blended color</b> of its two fuels: the tinted shell ring
 * underneath, with the unmodified pellet sprite on top - so you can tell what a pellet is filled with
 * right in the inventory.</p>
 */
public class ItemICFPellet extends Item implements ITooltipProvider {

    /** Original: {@code KEY_NBT} - depletion, fuels, and muon flag are stored in NBT. */
    public static final String KEY_DEPLETION = "depletion";
    public static final String KEY_TYPE_1 = "type1";
    public static final String KEY_TYPE_2 = "type2";
    public static final String KEY_MUON = "muon";

    /** Original: {@code base = 50_000_000_000L}, divided by both depletion speeds. */
    private static final long BASE_DEPLETION = 50_000_000_000L;
    /** Original: {@code base = 10_000_000L}, times both ignition difficulties. */
    private static final long BASE_DIFFICULTY = 10_000_000L;

    /** 1:1-Port von {@code EnumICFFuel}. Farbe, Reaktionsfaktor, Abbrand, Zuendaufwand. */
    public enum EnumICFFuel {
        HYDROGEN (0x4040FF, 1.00D, 0.85D, 1.00D),
        DEUTERIUM(0x2828CB, 1.25D, 1.00D, 1.00D),
        TRITIUM  (0x000092, 1.50D, 1.00D, 1.05D),
        HELIUM3  (0xFFF09F, 1.75D, 1.00D, 1.25D),
        HELIUM4  (0xFF9B60, 2.00D, 1.00D, 1.50D),
        LITHIUM  (0xE9E9E9, 1.25D, 0.85D, 2.00D),
        BERYLLIUM(0xA79D80, 2.00D, 1.00D, 2.50D),
        BORON    (0x697F89, 3.00D, 0.50D, 3.50D),
        CARBON   (0x454545, 2.00D, 1.00D, 5.00D),
        OXYGEN   (0xB4E2FF, 1.25D, 1.50D, 7.50D),
        SODIUM   (0xDFE4E7, 3.00D, 0.75D, 8.75D),
        CHLORINE (0xDAE598, 2.50D, 1.00D, 9.25D),
        CALCIUM  (0xD2C7A9, 3.00D, 1.00D, 9.75D);

        public final int color;
        public final double reactionMult;
        public final double depletionSpeed;
        public final double fusingDifficulty;

        EnumICFFuel(int color, double react, double depl, double laser) {
            this.color = color;
            this.reactionMult = react;
            this.depletionSpeed = depl;
            this.fusingDifficulty = laser;
        }

        public String getName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Original: {@code fluidMap} - maps each fluid to its corresponding fuel. */
    private static final Map<Fluid, EnumICFFuel> FLUID_MAP = new HashMap<>();
    /** Original: {@code materialMap} - same mapping for solid ingots. */
    private static final Map<Item, EnumICFFuel> ITEM_MAP = new HashMap<>();
    private static boolean initialized = false;

    /**
     * 1:1 port of {@code init}. In the original, solid fuels go through the
     * material system ({@code Mats.getMaterialsFromItem} with exactly one ingot); this port lacks
     * that system and therefore checks the item directly. Lithium is present here as a crystal instead
     * of an ingot, and sodium as a dedicated {@code ingot_sodium}.
     */
    public static void init() {
        if (initialized) return;
        initialized = true;

        FLUID_MAP.put(ModFluids.HYDROGEN.getSource(),  EnumICFFuel.HYDROGEN);
        FLUID_MAP.put(ModFluids.DEUTERIUM.getSource(), EnumICFFuel.DEUTERIUM);
        FLUID_MAP.put(ModFluids.TRITIUM.getSource(),   EnumICFFuel.TRITIUM);
        FLUID_MAP.put(ModFluids.HELIUM3.getSource(),   EnumICFFuel.HELIUM3);
        FLUID_MAP.put(ModFluids.HELIUM4.getSource(),   EnumICFFuel.HELIUM4);
        FLUID_MAP.put(ModFluids.OXYGEN.getSource(),    EnumICFFuel.OXYGEN);
        FLUID_MAP.put(ModFluids.CHLORINE.getSource(),  EnumICFFuel.CHLORINE);

        ITEM_MAP.put(ModMaterialItems.item(ModMaterials.LITHIUM, MaterialShape.CRYSTAL), EnumICFFuel.LITHIUM);
        ITEM_MAP.put(ModMaterialItems.item(ModMaterials.BERYLLIUM, MaterialShape.INGOT), EnumICFFuel.BERYLLIUM);
        ITEM_MAP.put(ModMaterialItems.item(ModMaterials.BORON, MaterialShape.INGOT), EnumICFFuel.BORON);
        ITEM_MAP.put(ModMaterialItems.item(ModMaterials.GRAPHITE, MaterialShape.INGOT), EnumICFFuel.CARBON);
        ITEM_MAP.put(ModMaterialItems.item(ModMaterials.CALCIUM, MaterialShape.INGOT), EnumICFFuel.CALCIUM);
        ITEM_MAP.put(ModItems.INGOT_SODIUM.get(), EnumICFFuel.SODIUM);
    }

    @Nullable
    public static EnumICFFuel fuelFromFluid(Fluid fluid) {
        init();
        return FLUID_MAP.get(fluid);
    }

    @Nullable
    public static EnumICFFuel fuelFromItem(ItemStack stack) {
        init();
        return stack.isEmpty() ? null : ITEM_MAP.get(stack.getItem());
    }

    public ItemICFPellet(Properties properties) {
        super(properties.stacksTo(1));
    }

    // ── Kennzahlen ──────────────────────────────────────────────────────────

    /** Original: {@code getMaxDepletion}. */
    public static long getMaxDepletion(ItemStack stack) {
        long base = BASE_DEPLETION;
        base /= getType(stack, true).depletionSpeed;
        base /= getType(stack, false).depletionSpeed;
        return base;
    }

    /** Original: {@code getFusingDifficulty} - muon catalysis quarters the difficulty. */
    public static long getFusingDifficulty(ItemStack stack) {
        long base = BASE_DIFFICULTY;
        base *= getType(stack, true).fusingDifficulty * getType(stack, false).fusingDifficulty;
        if (isMuon(stack)) base /= 4;
        return base;
    }

    public static long getDepletion(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        return tag == null ? 0L : tag.getLong(KEY_DEPLETION);
    }

    /**
     * Original: {@code react} - incident laser power is recorded as depletion and
     * converted to heat using the reaction multiplier of both fuels.
     */
    public static long react(ItemStack stack, long heat) {
        CompoundTag tag = StackNbt.orCreate(stack);
        tag.putLong(KEY_DEPLETION, tag.getLong(KEY_DEPLETION) + heat);
        return (long) (heat * getType(stack, true).reactionMult * getType(stack, false).reactionMult);
    }

    public static boolean isMuon(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        return tag != null && tag.getBoolean(KEY_MUON);
    }

    /** Original: {@code setup} - initialize a fresh pellet with both fuels. */
    public static ItemStack setup(EnumICFFuel type1, EnumICFFuel type2, boolean muon) {
        return setup(new ItemStack(ModItems.ICF_PELLET.get()), type1, type2, muon);
    }

    public static ItemStack setup(ItemStack stack, EnumICFFuel type1, EnumICFFuel type2, boolean muon) {
        CompoundTag tag = StackNbt.orCreate(stack);
        tag.putByte(KEY_TYPE_1, (byte) type1.ordinal());
        tag.putByte(KEY_TYPE_2, (byte) type2.ordinal());
        tag.putBoolean(KEY_MUON, muon);
        return stack;
    }

    /** Original: without NBT, a pellet defaults to deuterium/tritium. */
    /**
     * 1:1 port of {@code getColorFromItemStack}: the lower layer carries the average of the
     * two fuel colors - averaged per channel, not as a packed integer. That way you can tell what
     * a pellet is filled with right in the inventory.
     */
    public static int getMixedColor(ItemStack stack) {
        EnumICFFuel type1 = getType(stack, true);
        EnumICFFuel type2 = getType(stack, false);

        int r = (((type1.color & 0xff0000) >> 16) + ((type2.color & 0xff0000) >> 16)) / 2;
        int g = (((type1.color & 0x00ff00) >> 8) + ((type2.color & 0x00ff00) >> 8)) / 2;
        int b = ((type1.color & 0x0000ff) + (type2.color & 0x0000ff)) / 2;

        return r << 16 | g << 8 | b;
    }

    public static EnumICFFuel getType(ItemStack stack, boolean first) {
        CompoundTag tag = StackNbt.read(stack);
        if (tag == null) return first ? EnumICFFuel.DEUTERIUM : EnumICFFuel.TRITIUM;

        int ordinal = tag.getByte(first ? KEY_TYPE_1 : KEY_TYPE_2);
        EnumICFFuel[] values = EnumICFFuel.values();
        if (ordinal < 0 || ordinal >= values.length) return first ? EnumICFFuel.DEUTERIUM : EnumICFFuel.TRITIUM;
        return values[ordinal];
    }

    // ── Anzeige ─────────────────────────────────────────────────────────────

    private static double depletionFraction(ItemStack stack) {
        long max = getMaxDepletion(stack);
        return max <= 0 ? 0D : (double) getDepletion(stack) / (double) max;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return depletionFraction(stack) > 0D;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        double left = 1D - depletionFraction(stack);
        return (int) Math.round(13D * Math.max(0D, Math.min(1D, left)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        // Blended color of the two fuels, as in the original pouch.
        EnumICFFuel a = getType(stack, true);
        EnumICFFuel b = getType(stack, false);
        int r = (((a.color & 0xFF0000) >> 16) + ((b.color & 0xFF0000) >> 16)) / 2;
        int g = (((a.color & 0x00FF00) >> 8) + ((b.color & 0x00FF00) >> 8)) / 2;
        int bl = ((a.color & 0xFF) + (b.color & 0xFF)) / 2;
        return r << 16 | g << 8 | bl;
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hbm_m.icf_pellet.depletion",
                String.format(Locale.US, "%.1f", depletionFraction(stack) * 100D))
                .withStyle(ChatFormatting.GREEN));

        tooltip.add(Component.translatable("tooltip.hbm_m.icf_pellet.fuel",
                Component.translatable("icffuel.hbm_m." + getType(stack, true).getName()),
                Component.translatable("icffuel.hbm_m." + getType(stack, false).getName()))
                .withStyle(ChatFormatting.YELLOW));

        tooltip.add(Component.translatable("tooltip.hbm_m.icf_pellet.heat", com.hbm_m.util.BobMathUtil.getShortNumber(getFusingDifficulty(stack)))
                .withStyle(ChatFormatting.YELLOW));

        double mult = getType(stack, true).reactionMult * getType(stack, false).reactionMult;
        tooltip.add(Component.translatable("tooltip.hbm_m.icf_pellet.reactivity",
                String.valueOf((int) (mult * 100) / 100D))
                .withStyle(ChatFormatting.YELLOW));

        if (isMuon(stack)) {
            tooltip.add(Component.translatable("tooltip.hbm_m.icf_pellet.muon")
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
