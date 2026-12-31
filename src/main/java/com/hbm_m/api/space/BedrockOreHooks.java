package com.hbm_m.api.space;

import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/**
 * W-R8B-1: body-bound bedrock ores (NTM Space {@code CelestialBedrockOre}) at the HBM sites that generate,
 * describe, slurry-wash, and scan raw bedrock ore ({@code hbm_m:bedrock_ore_base}). All methods have a
 * "not applicable" default with which HBM exhibits the exact previous behavior. Register via:
 * {@link SpaceApi#setBedrockOreHooks} (mod constructor, client and server).
 *
 * <p>Further processing (centrifuge, crystallizer, electrolysis, arc furnace, pyrolysis, combination furnace) runs via
 * the items returned by {@link #slopperOutput} - the addon registers their recipes itself (dedicated items per type).
 */
public interface BedrockOreHooks {

    BedrockOreHooks DEFAULT = new BedrockOreHooks() { };

    /**
     * Original {@code ItemBedrockOreBase.setOreAmount(world, stack, x, z, mult)} (excavator): write body + amounts per
     * type into item NBT. {@code true} = handled, HBM writes nothing; {@code false} = HBM default.
     */
    default boolean setOreAmount(ServerLevel level, ItemStack stack, int x, int z, double mult) {
        return false;
    }

    /**
     * Original {@code ItemBedrockOreBase.addInformation} ("Mined on: Body" + body's ore types). {@code true} =
     * addon appended the lines, HBM adds none of its own. Runs on the client.
     */
    default boolean appendBaseOreTooltip(ItemStack stack, List<Component> tooltip) {
        return false;
    }

    /**
     * Ore sludger: amounts per type of the input (original {@code getOreBody} + {@code getOreAmount} per type of the
     * body), order = output order (original {@code type.index}). {@code null} = HBM default.
     */
    @Nullable
    default Map<ResourceLocation, Double> oreAmounts(ItemStack stack) {
        return null;
    }

    /** Ore slopper output of an addon type (Original {@code ItemBedrockOreNew.make(BASE, type)}), empty = none. */
    default ItemStack slopperOutput(ResourceLocation oreType) {
        return ItemStack.EMPTY;
    }

    /** One line of the ore density scanner: type name, density, info line index (Original {@code 777 + type.index}). */
    record ScanLine(Component name, double level, int index) { }

    /**
     * Original {@code ItemOreDensityScanner.onUpdate}: body ore types at x/z. {@code null} = HBM default (six
     * Earth types).
     */
    @Nullable
    default List<ScanLine> scan(ServerLevel level, int x, int z) {
        return null;
    }

    /** Index of the total line (Original {@code 777 + getTotalTypeCount()}), only when {@link #scan} returns non-null. */
    default int scanSummaryIndex() {
        return 6;
    }

    /** Drilling fluid with amount (Original {@code FluidStack}). */
    record BoreFluid(Fluid fluid, int amountMb) { }

    /**
     * Original {@code WorldProviderCelestial.getBedrockAcid()}: replaces the tier's drilling fluid in the ore
     * density scanner (including tier 1). null = default.
     */
    @Nullable
    default BoreFluid bedrockAcid(Level level) {
        return null;
    }
}
