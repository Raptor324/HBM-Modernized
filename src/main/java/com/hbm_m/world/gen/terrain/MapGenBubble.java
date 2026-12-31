package com.hbm_m.world.gen.terrain;

import java.util.function.Function;
import java.util.function.Predicate;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.config.WorldConfig;
import com.hbm_m.util.ForgeDirection;
import com.hbm_m.world.gen.LegacyBiome;
import com.hbm_m.world.gen.legacy.MB;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;

/**
 * 1:1 {@code com.hbm.world.gen.terrain.MapGenBubble}: flattened oil bubbles (3 x 1 x 3), wider than a
 * chunk, plus surface stains with borehole. Two variants as in {@code HbmWorld.registerNTMTerrain}:
 * rock ({@code oilSpawn}, r 8-16) and oil sand (1/200, warm dry biomes only, y 56-71, r 16-48, fuzzy).
 */
public class MapGenBubble extends LegacyMapGenCarver {

    private final boolean sand;

    private int frequency;
    private int minSize = 8;
    private int maxSize = 64;

    public int minY = 15;
    public int rangeY = 25;

    public boolean fuzzy;

    public BlockState block;
    public Predicate<BlockState> replace = s -> s.is(Blocks.STONE);

    public Predicate<LegacyBiome> canSpawn;

    private volatile boolean ready;

    // Both oil variants sample the start chunk at exactly (16*x, 64, 16*z).
    // Up to 17x17 target chunks repeat that sample. Never retain a world or its
    // RandomState, and publish the coordinates and value together across workers.
    private record Sample(java.lang.ref.WeakReference<Object> scope, int x, int z, LegacyBiome biome) {}
    private static final java.util.concurrent.atomic.AtomicReferenceArray<Sample> SAMPLES =
            new java.util.concurrent.atomic.AtomicReferenceArray<>(128 * 128);
    private static final boolean CACHE = !Boolean.getBoolean("hbm.disableOilBiomeCache");

    private static LegacyBiome startBiome(Object scope, Function<BlockPos, Holder<Biome>> source, int x, int z) {
        if (!CACHE || scope == null) return biomeAt(source, x * 16, z * 16);
        int slot = ((z & 127) << 7) | (x & 127);
        Sample hit = SAMPLES.get(slot);
        if (hit != null && hit.x == x && hit.z == z && hit.scope.refersTo(scope)) return hit.biome;
        LegacyBiome biome = biomeAt(source, x * 16, z * 16);
        SAMPLES.set(slot, new Sample(new java.lang.ref.WeakReference<>(scope), x, z, biome));
        return biome;
    }

    public MapGenBubble(Codec<CarverConfiguration> codec, boolean sand) {
        super(codec);
        this.sand = sand;
    }

    //? if >=26.1 {
    /*@Override
    protected long seedSalt() {
        return super.seedSalt() + (sand ? 1 : 0);
    }
    *///?}

    private synchronized void setup() {
        if (ready) return;
        if (!sand) {
            // oilBubble
            this.frequency = WorldConfig.oilSpawn;
            this.block = ModBlocks.ORE_OIL.get().defaultBlockState();
            // 1.20: granite/diorite/andesite/deepslate belong to the "stone" of the 1.7.10 world
            this.replace = s -> s.is(BlockTags.STONE_ORE_REPLACEABLES) || s.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES);
            setSize(8, 16);
        } else {
            // sandOilBubble
            this.frequency = 200;
            this.replace = s -> s.is(Blocks.SAND) || s.is(Blocks.RED_SAND);
            this.block = ModBlocks.ORE_OIL_SAND.get().defaultBlockState();
            this.canSpawn = biome -> !biome.canSpawnLightningBolt() && biome.temperature >= 1.5F;
            this.minY = 56;
            this.rangeY = 16;
            setSize(16, 48);
            this.fuzzy = true;
        }
        ready = true;
    }

    public void setSize(int minSize, int maxSize) {
        this.minSize = minSize;
        this.maxSize = maxSize;
    }

    @Override
    protected void generate(ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomeAccessor, RandomSource rand, int offsetX, int offsetZ, int chunkX, int chunkZ, Object biomeScope) {
        if (!ready) setup();
        if (frequency <= 0) return;

        int effecFreq = frequency;
        LegacyBiome biome = startBiome(biomeScope, biomeAccessor, offsetX, offsetZ);
        if (biome.temperature >= 2 && biome.rainfall < 0.1) effecFreq /= 3;
        if (effecFreq <= 0) effecFreq = 1;

        if (rand.nextInt(effecFreq) == effecFreq - 1 && (canSpawn == null || canSpawn.test(biome))) {
            int xCoord = (chunkX - offsetX) * 16 + rand.nextInt(16);
            int zCoord = (chunkZ - offsetZ) * 16 + rand.nextInt(16);

            int yCoord = rand.nextInt(rangeY) + minY;

            double radius = rand.nextInt(maxSize - minSize) + minSize;
            double radiusSqr = (radius * radius) / 2; // the first OilBubble version already divided the square by 2

            int yMin = Math.max(1, Mth.floor(yCoord - radius));
            int yMax = Math.min(127, Mth.ceil(yCoord + radius));

            for (int bx = 15; bx >= 0; bx--) // bx, bz: coordinate of the modified block relative to the chunk origin
            for (int bz = 15; bz >= 0; bz--)
            for (int by = yMin; by < yMax; by++) {
                if (replace.test(get(chunk, bx, by, bz))) {
                    // x, z: coordinates relative to the origin of the virtual target chunk
                    int x = xCoord + bx;
                    int z = zCoord + bz;
                    int y = yCoord - by;

                    double rSqr = x * x + z * z + y * y * 3;
                    if (fuzzy) rSqr -= rand.nextDouble() * radiusSqr / 3;
                    if (rSqr < radiusSqr) {
                        set(chunk, bx, by, bz, block);
                    }
                }
            }

            if (rand.nextInt(1) == 0) {
                addSurfaceSpot(chunk, rand, xCoord, zCoord);
            }
        }
    }

    protected void addSurfaceSpot(ChunkAccess chunk, RandomSource rand, int xCoord, int zCoord) {

        int deadMetaCount = 5; // EnumDeadPlantType
        int spotCount = 150;
        int spotWidth = 7;

        // Oil stain damage
        for (int i = 0; i < spotCount; i++) {
            int offX = (int) (rand.nextGaussian() * spotWidth);
            int offZ = (int) (rand.nextGaussian() * spotWidth);
            int rx = offX - xCoord;
            int rz = offZ - zCoord;

            if (rx >= 0 && rx < 16 && rz >= 0 && rz < 16) {
                // Bodenhoehe suchen
                for (int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, rx, rz) + 1; y >= chunk.getMinBuildHeight(); y--) {
                    BlockState top = get(chunk, rx, y, rz);

                    if (present(top) && opaque(top)) {
                        for (int oy = 1; oy > -3; oy--) {
                            int subY = y + oy;
                            BlockState sub = get(chunk, rx, subY, rz);

                            int distSq = offX * offX + offZ * offZ;
                            boolean inner = distSq < (spotWidth / 2) * (spotWidth / 2);

                            if (sub.is(Blocks.GRASS_BLOCK) || sub.is(Blocks.DIRT)) {
                                set(chunk, rx, subY, rz, inner ? MB.dirt_oily.state(0) : MB.dirt_dead.state(0));

                                // happens BEFORE decoration, so there are no plants yet - place new ones instead
                                if (!inner && oy == 0 && rand.nextInt(20) == 0) {
                                    set(chunk, rx, subY + 1, rz, MB.plant_dead.state(rand.nextInt(deadMetaCount)));
                                }

                                break;
                            } else if (sub.is(Blocks.SAND) || sub.is(Blocks.RED_SAND) || sub.is(ModBlocks.ORE_OIL_SAND.get())) {
                                if (sub.is(Blocks.RED_SAND)) {
                                    set(chunk, rx, subY, rz, MB.sand_dirty_red.state(0));
                                } else {
                                    set(chunk, rx, subY, rz, MB.sand_dirty.state(0));
                                }
                                break;
                            } else if (sub.is(Blocks.STONE)) {
                                set(chunk, rx, subY, rz, MB.stone_cracked.state(0));
                                break;
                            }
                        }

                        break;
                    }
                }
            }
        }

        // and now the hole(tm)
        for (int i = 1; i < 6; i++) {
            ForgeDirection dir = ForgeDirection.getOrientation(i);
            int x = dir.offsetX - xCoord;
            int z = dir.offsetZ - zCoord;

            if (x >= 0 && x < 16 && z >= 0 && z < 16) {
                int solids = 0;

                for (int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) + 1; y >= chunk.getMinBuildHeight(); y--) {
                    BlockState b = get(chunk, x, y, z);
                    if (!present(b)) continue;

                    if (!b.getFluidState().isEmpty()) break;

                    if (opaque(b)) {
                        solids++;

                        // breaks a bit on holes and uneven ground, but that's fine
                        if (i > 1) {
                            set(chunk, x, y, z, MB.stone_cracked.state(0));
                            if (solids >= 4) break;
                        } else {
                            if (solids < 3) set(chunk, x, y, z, Blocks.AIR.defaultBlockState());
                            if (solids == 3) set(chunk, x, y, z, MB.oil_spill.state(0));
                            if (solids > 3 && solids < 7) set(chunk, x, y, z, MB.stone_cracked.state(0));
                            if (solids >= 7) break;
                        }
                    }
                }
            }
        }
    }
}
