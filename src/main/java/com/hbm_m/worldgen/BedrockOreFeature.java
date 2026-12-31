package com.hbm_m.worldgen;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.nature.OreBedrockBlockEntity;
import com.hbm_m.item.ModItems;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * 1:1 equivalent to {@code BedrockOre.generateAuto}/{@code generate} from the 1.7.10 original:
 * places a few {@code ore_bedrock} blocks directly on the bedrock layer (deterministic
 * density via {@link BedrockOreDensity}, see there for tier/fluid table) and fills above
 * with {@code stone_depth} so the Mining Drill finds a minable "vein".
 */
public class BedrockOreFeature extends Feature<NoneFeatureConfiguration> {

    public BedrockOreFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        // Original: only inside if(WorldConfig.overworldOre)
        if (!com.hbm_m.config.WorldConfig.overworldOre) return false;
        BlockPos origin = context.origin();
        LevelAccessor level = context.level();

        int baseY = level.getMinBuildHeight();
        int x = origin.getX();
        int z = origin.getZ();

        double density = BedrockOreDensity.getTotalDensity(x, z);
        int tier = BedrockOreDensity.getTier(density);
        var acid = BedrockOreDensity.getBoreFluid(density);
        int acidAmount = BedrockOreDensity.getBoreFluidAmountMb(density);

        BlockState oreState = ModBlocks.ORE_BEDROCK.get().defaultBlockState();
        int placed = 0;

        for (int ix = x - 1; ix <= x + 1; ix++) {
            for (int iz = z - 1; iz <= z + 1; iz++) {
                boolean isCenter = ix == x && iz == z;
                if (!isCenter && level.getRandom().nextBoolean()) continue;

                BlockPos pos = new BlockPos(ix, baseY, iz);
                BlockState existing = level.getBlockState(pos);
                if (!existing.is(net.minecraft.world.level.block.Blocks.BEDROCK)) continue; // Original: isReplaceableOreGen(bedrock)

                level.setBlock(pos, oreState, 3);
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof OreBedrockBlockEntity ore) {
                    ore.resource = new net.minecraft.world.item.ItemStack(ModItems.BEDROCK_ORE_BASE.get());
                    ore.acidType = acid;
                    ore.acidAmountMb = acidAmount;
                    ore.tier = tier;
                }
                placed++;
            }
        }

        if (placed > 0) {
            Block depthRock = ModBlocks.STONE_DEPTH.get();
            for (int ix = x - 3; ix <= x + 3; ix++) {
                for (int iz = z - 3; iz <= z + 3; iz++) {
                    for (int iy = baseY + 1; iy <= baseY + 6; iy++) {
                        BlockPos pos = new BlockPos(ix, iy, iz);
                        BlockState existing = level.getBlockState(pos);
                        if ((iy < baseY + 3 || existing.is(net.minecraft.world.level.block.Blocks.BEDROCK))
                                && (existing.is(net.minecraft.world.level.block.Blocks.BEDROCK)
                                || existing.is(net.minecraft.tags.BlockTags.STONE_ORE_REPLACEABLES)
                                || existing.is(net.minecraft.tags.BlockTags.DEEPSLATE_ORE_REPLACEABLES))) {
                            level.setBlock(pos, depthRock.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }

        return placed > 0;
    }
}
