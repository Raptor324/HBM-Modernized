package com.hbm_m.world.gen;

import java.util.Optional;

import com.hbm_m.world.gen.nbt.NBTStructureGen;
import com.hbm_m.worldgen.ModWorldGen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
//? if <26.1
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/**
 * {@code hbm_m:hbm_spread}: wie {@code minecraft:random_spread}, haelt aber Abstand zu anderen Strukturen (Issue #254).
 *
 * <p>Jedes Vanilla-Structure-Set kennt nur seinen eigenen Abstand; die ~55 einzelnen HBM-Sets sind voneinander
 * unabhaengig und landen deshalb ineinander oder in Vanilla-Doerfern. Ein Kandidaten-Chunk dieses Sets wird
 * verworfen, wenn ein Set mit hoeherem Vorrang innerhalb von {@code avoid_range} Chunks einen eigenen Strukturchunk hat.</p>
 *
 * <p>Vorrang (hoch -> niedrig): fremde/Vanilla-Sets mit Zufallsstreuung, das NTM-Gitter ({@code hbm_m:ntm_grid}),
 * dann HBM-Sets nach groesserem {@code spacing} (seltene, meist grosse Bauwerke zuerst), bei Gleichstand nach Salt.
 * Die Ordnung ist streng, also gibt bei zwei Kandidaten immer genau einer nach - deterministisch und unabhaengig von
 * der Generierungsreihenfolge. Andere {@code hbm_spread}-Sets werden nur mit ihrer Grundstreuung geprueft (ohne ihre
 * eigene Ausweichregel), damit sich die Pruefungen nicht kaskadieren.</p>
 *
 * <p>Sets, deren Raster nicht groesser ist als der Ausweichbereich (z.B. vergrabene Schaetze und Minen mit spacing 1),
 * zaehlen nicht: sie haben fast ueberall einen Kandidaten in Reichweite und wuerden HBM-Strukturen ganz verhindern.</p>
 */
public class HbmSpreadPlacement extends RandomSpreadStructurePlacement {

    public static final int DEFAULT_AVOID_RANGE = 4;

    /** Streuungsfelder als ein Unter-Codec (der Builder kann an placementCodec nur ein weiteres Feld haengen). */
    public record Spread(int spacing, int separation, RandomSpreadType spreadType, int avoidRange) {
        public static final com.mojang.serialization.MapCodec<Spread> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(0, 4096).fieldOf("spacing").forGetter(Spread::spacing),
                Codec.intRange(0, 4096).fieldOf("separation").forGetter(Spread::separation),
                RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR).forGetter(Spread::spreadType),
                Codec.intRange(0, 32).optionalFieldOf("avoid_range", DEFAULT_AVOID_RANGE).forGetter(Spread::avoidRange)
        ).apply(i, Spread::new));
    }

    //? if < 1.21.1 {
    public static final Codec<HbmSpreadPlacement> CODEC = RecordCodecBuilder.create(instance ->
    //?} else {
    /*public static final com.mojang.serialization.MapCodec<HbmSpreadPlacement> CODEC = RecordCodecBuilder.mapCodec(instance ->
    *///?}
            placementCodec(instance)
                    .and(Spread.MAP_CODEC.forGetter(HbmSpreadPlacement::spread))
                    .apply(instance, HbmSpreadPlacement::new));

    private final int avoidRange;

    public HbmSpreadPlacement(Vec3i locateOffset, FrequencyReductionMethod method, float frequency, int salt,
                              Optional<ExclusionZone> exclusionZone, Spread spread) {
        super(locateOffset, method, frequency, salt, exclusionZone, spread.spacing(), spread.separation(), spread.spreadType());
        if (spread.spacing() <= spread.separation()) {
            throw new IllegalArgumentException("hbm_m:hbm_spread: spacing has to be larger than separation");
        }
        this.avoidRange = spread.avoidRange();
    }

    private Spread spread() {
        return new Spread(spacing(), separation(), spreadType(), avoidRange);
    }

    public int avoidRange() {
        return avoidRange;
    }

    /** Grundstreuung ohne Ausweichregel (fuer die Pruefung durch andere hbm_spread-Sets). */
    boolean isBaseCandidate(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        return super.isPlacementChunk(state, chunkX, chunkZ);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        if (!super.isPlacementChunk(state, chunkX, chunkZ)) return false;
        if (avoidRange <= 0) return true;

        for (Holder<StructureSet> holder : state.possibleStructureSets()) {
            StructurePlacement other = holder.value().placement();
            if (other == this) continue;
            if (!(other instanceof RandomSpreadStructurePlacement spread)) continue; // z.B. Festungsringe
            if (spread.spacing() <= 2 * avoidRange) continue; // zu dichtes Raster, Ausweichen unmoeglich
            if (!outranks(spread)) continue;
            if (hasCandidateInRange(state, spread, chunkX, chunkZ)) return false;
        }
        return true;
    }

    /** true, wenn {@code other} Vorrang vor diesem Set hat. */
    private boolean outranks(RandomSpreadStructurePlacement other) {
        int mine = rank(this);
        int theirs = rank(other);
        if (theirs != mine) return theirs > mine;
        // beide hbm_spread
        HbmSpreadPlacement o = (HbmSpreadPlacement) other;
        if (o.spacing() != this.spacing()) return o.spacing() > this.spacing();
        return o.salt() > this.salt();
    }

    private static int rank(RandomSpreadStructurePlacement p) {
        if (p instanceof HbmSpreadPlacement) return 0;
        if (p instanceof NBTStructureGen.GridPlacement) return 1;
        return 2; // Vanilla und andere Mods
    }

    /** Hat {@code other} innerhalb von {@code avoidRange} Chunks um (x, z) einen Strukturchunk? */
    private boolean hasCandidateInRange(ChunkGeneratorStructureState state, RandomSpreadStructurePlacement other, int x, int z) {
        long seed = state.getLevelSeed();
        int spacing = Math.max(1, other.spacing());
        int minCellX = Math.floorDiv(x - avoidRange, spacing);
        int maxCellX = Math.floorDiv(x + avoidRange, spacing);
        int minCellZ = Math.floorDiv(z - avoidRange, spacing);
        int maxCellZ = Math.floorDiv(z + avoidRange, spacing);

        for (int cx = minCellX; cx <= maxCellX; cx++) {
            for (int cz = minCellZ; cz <= maxCellZ; cz++) {
                ChunkPos candidate = other.getPotentialStructureChunk(seed, cx * spacing, cz * spacing);
                // getMinBlockX() >> 4 statt candidate.x: ChunkPos.x/z sind in 26.x privat
                int candX = candidate.getMinBlockX() >> 4;
                int candZ = candidate.getMinBlockZ() >> 4;
                if (Math.abs(candX - x) > avoidRange || Math.abs(candZ - z) > avoidRange) continue;
                boolean real = other instanceof HbmSpreadPlacement hbm
                        ? hbm.isBaseCandidate(state, candX, candZ)
                        : other.isStructureChunk(state, candX, candZ);
                if (real) return true;
            }
        }
        return false;
    }

    //? if <26.1 {
    @Override
    public StructurePlacementType<?> type() {
        return ModWorldGen.HBM_SPREAD_PLACEMENT.get();
    }

    /** Registriereintrag fuer {@link StructurePlacementType}. */
    public static StructurePlacementType<HbmSpreadPlacement> placementType() {
        return () -> CODEC;
    }
    //?} else {
    /*// unchecked: CODEC ist MapCodec<HbmSpreadPlacement>
    @Override
    public com.mojang.serialization.MapCodec<RandomSpreadStructurePlacement> codec() {
        return (com.mojang.serialization.MapCodec) CODEC;
    }
    *///?}
}
