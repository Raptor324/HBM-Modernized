package com.hbm_m.worldgen;

import com.hbm_m.config.WorldConfig;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.*;

import java.util.function.IntSupplier;
import java.util.stream.Stream;

/** Resolve the count when decorating a chunk, independently of datagen's local server settings. */
public final class OreCountPlacement
        //? if >=26.1 {
        /*implements PlacementModifier
        *///?} else {
        extends PlacementModifier
        //?}
{
    //? if >=1.21 {
    /*public static final com.mojang.serialization.MapCodec<OreCountPlacement> CODEC =
            Codec.STRING.fieldOf("ore").xmap(OreCountPlacement::new, placement -> placement.ore);
    *///?} else {
    public static final Codec<OreCountPlacement> CODEC =
            Codec.STRING.fieldOf("ore").xmap(OreCountPlacement::new, placement -> placement.ore).codec();
    //?}

    private final String ore;
    private final IntSupplier count;

    public OreCountPlacement(String ore) {
        this.ore = ore;
        this.count = switch (ore) {
            case "uranium_ore" -> () -> WorldConfig.uraniumSpawn;
            case "thorium_ore" -> () -> WorldConfig.thoriumSpawn;
            case "titanium_ore" -> () -> WorldConfig.titaniumSpawn;
            case "sulfur_ore" -> () -> WorldConfig.sulfurSpawn;
            case "aluminum_ore" -> () -> WorldConfig.aluminiumSpawn;
            case "fluorite_ore" -> () -> WorldConfig.fluoriteSpawn;
            case "niter_ore" -> () -> WorldConfig.niterSpawn;
            case "tungsten_ore" -> () -> WorldConfig.tungstenSpawn;
            case "lead_ore" -> () -> WorldConfig.leadSpawn;
            case "beryllium_ore" -> () -> WorldConfig.berylliumSpawn;
            case "rareground_ore" -> () -> WorldConfig.rareSpawn;
            case "lignite_ore" -> () -> WorldConfig.ligniteSpawn;
            case "asbestos_ore" -> () -> WorldConfig.asbestosSpawn;
            case "cinnabar_ore" -> () -> WorldConfig.cinnebarSpawn;
            case "cobalt_ore" -> () -> WorldConfig.cobaltSpawn;
            default -> throw new IllegalArgumentException("Unknown configurable ore " + ore);
        };
    }

    //? if >=26.1 {
    /*@Override
    public void modify(PlacementContext context, RandomSource random, BlockPos pos, java.util.function.Consumer<BlockPos> output) {
        if (!WorldConfig.overworldOre) return;
        for (int i = count.getAsInt(); i > 0; i--) output.accept(pos);
    }

    @Override
    public com.mojang.serialization.MapCodec<OreCountPlacement> codec() {
        return CODEC;
    }
    *///?} else {
    @Override
    public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
        return WorldConfig.overworldOre ? Stream.generate(() -> pos).limit(Math.max(0, count.getAsInt())) : Stream.empty();
    }

    @Override
    public PlacementModifierType<?> type() {
        return ModWorldGen.ORE_COUNT.get();
    }
    //?}
}
