package com.hbm_m.world.gen.nbt;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.function.Predicate;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.world.gen.LegacyBiome;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

/** 1:1 {@code com.hbm.world.gen.nbt.SpawnCondition}: conditions and layout of a worldgen structure. */
public class SpawnCondition {

    public final String name;

    /** If set: a single jigsaw piece (single structures). */
    public JigsawPiece structure;

    /** Set: a component-based structure without .nbt (original {@code StructureStart} factory). */
    public Function<StartContext, List<? extends StructurePiece>> start;

    /** Set: replaces normal placement search (fixed coordinates or special rules). */
    public Predicate<WorldCoordinate> checkCoordinates;

    /** Allowed to spawn in the current biome. */
    public Predicate<LegacyBiome> canSpawn;

    /** Frequency relative to the other structures. */
    public int spawnWeight = 1;

    /** Named jigsaw pools referenced by the structure's jigsaw blocks. */
    public Map<String, JigsawPool> pools;

    /** Name of the start pool (must exist in {@link #pools}). */
    public String startPool;

    /**
     * Maximum number of pieces; only fallback pieces afterward.
     * Hard limit of 1024 pieces to prevent infinite generation, even for required pieces!
     */
    public int sizeLimit = 8;

    /** How far the structure may extend horizontally from its center, at most 128. */
    public int rangeLimit = 128;

    /** Height limits for the start (submarines underwater, bunkers underground ...). */
    public int minHeight = 1;

    /** @see #minHeight */
    public int maxHeight = 128;

    /** If true, the structure is discarded whenever its footprint hits water or sea level. */
    public boolean requireDryGround = false;

    protected SpawnCondition(int weight, Predicate<LegacyBiome> predicate) {
        name = null;
        spawnWeight = weight;
        canSpawn = predicate;
    }

    public SpawnCondition(String name) {
        this.name = name;
    }

    // Allowed to spawn in the current biome
    protected boolean isValid(LegacyBiome biome) {
        if (canSpawn == null) return true;
        return canSpawn.test(biome);
    }

    public JigsawPool getPool(String name) {
        JigsawPool pool = pools.get(name);
        return pool != null ? pool.copy() : null;
    }

    /** Builds all pools in rows (only with structure debug, never during generation). */
    public void buildAll(Level world, int x, int y, int z) {
        if (!ModClothConfig.get().structureDebug) return;

        int padding = 5;
        int oz = 0;

        for (JigsawPool pool : pools.values()) {
            int highestWidth = 0;
            int ox = 0;

            for (JigsawPool.Entry entry : pool.pieces) {
                NBTStructure structure = entry.piece().structure;
                structure.build(world, x + ox + (structure.getSizeX() / 2), y, z + oz + (structure.getSizeZ() / 2));

                ox += structure.getSizeX() + padding;
                highestWidth = Math.max(highestWidth, structure.getSizeZ());
            }

            oz += highestWidth + padding;
        }
    }

    /** Information about the current structure chunk; use the included RNG for consistent seeding! */
    public static class WorldCoordinate {

        public final Structure.GenerationContext context;
        public final ChunkPos coords;
        public final Random rand;

        protected WorldCoordinate(Structure.GenerationContext context, ChunkPos coords, Random rand) {
            this.context = context;
            this.coords = coords;
            this.rand = rand;
        }
    }

    /** Argumente der {@link #start}-Fabrik (Original {@code Quartet<World, Random, chunkX, chunkZ>}). */
    public record StartContext(Structure.GenerationContext context, Random rand, int chunkX, int chunkZ) { }
}
