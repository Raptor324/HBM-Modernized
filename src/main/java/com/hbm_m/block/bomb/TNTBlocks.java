package com.hbm_m.block.bomb;

import javax.annotation.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.generic.FissureBlock;
import com.hbm_m.entity.item.EntityTNTPrimedBase;
import com.hbm_m.explosion.ExplosionNukeSmall;
import com.hbm_m.world.biome.CraterBiomes;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The four {@link BlockTNTBase} variants of the original. */
public final class TNTBlocks {

    private TNTBlocks() {}

    /** 1:1 {@code BlockDynamite}: Explosion 8. */
    public static class Dynamite extends BlockTNTBase {
        public Dynamite(Properties p) { super(p); }
        @Override public void explodeEntity(Level world, double x, double y, double z, @Nullable EntityTNTPrimedBase entity) {
            world.explode(entity, x, y, z, 8F, Level.ExplosionInteraction.TNT);
        }
    }

    /** 1:1 {@code BlockSemtex}: Explosion 12. */
    public static class Semtex extends BlockTNTBase {
        public Semtex(Properties p) { super(p); }
        @Override public void explodeEntity(Level world, double x, double y, double z, @Nullable EntityTNTPrimedBase entity) {
            world.explode(entity, x, y, z, 12F, Level.ExplosionInteraction.TNT);
        }
    }

    /** 1:1 {@code BlockC4} ({@code c4}): Explosion 15. */
    public static class C4 extends BlockTNTBase {
        public C4(Properties p) { super(p); }
        @Override public void explodeEntity(Level world, double x, double y, double z, @Nullable EntityTNTPrimedBase entity) {
            world.explode(entity, x, y, z, 15F, Level.ExplosionInteraction.TNT);
        }
    }

    /** 1:1 {@code BlockTNT} ({@code tnt_ntm}): Explosion 10. */
    public static class TNT extends BlockTNTBase {
        public TNT(Properties p) { super(p); }
        @Override public void explodeEntity(Level world, double x, double y, double z, @Nullable EntityTNTPrimedBase entity) {
            world.explode(entity, x, y, z, 10F, Level.ExplosionInteraction.TNT);
        }
    }

    /**
     * 1:1 {@code BlockFissureBomb}: medium mini-nuke explosion, then within radius 5 bedrock ore becomes {@code ore_volcano}
     * (with radioactive lava in the crater biome) and bedrock oil becomes bedrock.
     */
    public static class FissureBomb extends BlockTNTBase {
        public FissureBomb(Properties p) { super(p); }

        @Override public void explodeEntity(Level world, double x, double y, double z, @Nullable EntityTNTPrimedBase entity) {
            ExplosionNukeSmall.explode(world, x, y, z, ExplosionNukeSmall.PARAMS_MEDIUM);

            int range = 5;
            boolean crater = isCraterBiome(world, BlockPos.containing(x, y, z));
            // ore_bedrock (BlockBedrockOreTE) is registered in the port as ore_bedrock_mineral (ModBlocks.ORE_BEDROCK)
            Block oreBedrock = ModBlocks.ORE_BEDROCK.get();

            for (int i = -range; i <= range; i++) {
                for (int j = -range; j <= range; j++) {
                    for (int k = -range; k <= range; k++) {
                        BlockPos p = BlockPos.containing(Math.floor(x + i), Math.floor(y + j), Math.floor(z + k));
                        BlockState state = world.getBlockState(p);
                        if (state.is(oreBedrock)) {
                            world.setBlock(p, ModBlocks.ORE_VOLCANO.get().defaultBlockState().setValue(FissureBlock.CRATER, crater), 3);
                        } else if (state.is(ModBlocks.ORE_BEDROCK_OIL.get())) {
                            world.setBlock(p, Blocks.BEDROCK.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
    }

    /** {@code BiomeGenCraterBase}: the three crater biomes of the original ({@code crater}, {@code inner_crater}, {@code outer_crater}). */
    public static boolean isCraterBiome(Level world, BlockPos pos) {
        ResourceKey<Biome> key = world.getBiome(pos).unwrapKey().orElse(null);
        return key == CraterBiomes.CRATER_KEY || key == CraterBiomes.INNER_CRATER_KEY || key == CraterBiomes.OUTER_CRATER_KEY;
    }
}
