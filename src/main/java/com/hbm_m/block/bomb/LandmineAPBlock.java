package com.hbm_m.block.bomb;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * mine_ap with the camouflage from {@code RenderLandmine}: covered (heightmap > y + 2) uses stone, otherwise
 * snow in snowy biomes, desert when temperature >= 1.5 without precipitation, otherwise grass. The original
 * selects the texture every frame in the TESR; here it lives in the block state and is updated on placement and
 * periodically by the mine block entity.
 */
public class LandmineAPBlock extends LandmineBlock {

    public enum Camo implements StringRepresentable {
        GRASS, DESERT, SNOW, STONE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Camo> CAMO = EnumProperty.create("camo", Camo.class);

    public LandmineAPBlock(Properties properties, double range, double height) {
        super(properties, range, height);
        this.registerDefaultState(this.defaultBlockState().setValue(CAMO, Camo.GRASS));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CAMO);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(CAMO, camoAt(context.getLevel(), context.getClickedPos()));
    }

    /** Original conditions from {@code RenderLandmine.renderTileEntityAt}. */
    public static Camo camoAt(LevelReader level, BlockPos pos) {
        if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY() + 2) return Camo.STONE;
        Holder<Biome> holder = level.getBiome(pos);
        Biome biome = holder.value();
        if (biome.coldEnoughToSnow(pos)) return Camo.SNOW;
        if (biome.getBaseTemperature() >= 1.5F && !biome.hasPrecipitation()) return Camo.DESERT;
        return Camo.GRASS;
    }

    /** Called by the block entity: adapt camouflage to the current surroundings. */
    public static void updateCamo(Level level, BlockPos pos, BlockState state) {
        if (!state.hasProperty(CAMO)) return;
        Camo camo = camoAt(level, pos);
        if (state.getValue(CAMO) != camo) level.setBlock(pos, state.setValue(CAMO, camo), Block.UPDATE_CLIENTS);
    }
}
