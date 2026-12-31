package com.hbm_m.multiblock;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Translates the 1.7.10 original's multiblock specification
 * ({@code BlockDummyable#getAllDimensions()} + {@code makeExtra(...)}) 1:1 into a
 * {@link MultiblockStructureHelper}.
 *
 * <h3>Coordinate Systems</h3>
 * <p>In the original, the reference orientation is {@code ForgeDirection.SOUTH} - only there does
 * {@code MultiblockHandlerXR.rotate} return the dimensions unchanged. A box is described as
 * {@code {U, D, N, S, W, E}}, i.e. as extents in the six directions around the core;
 * individual values may be negative (then the box lies entirely on one side).</p>
 *
 * <p>By contrast, {@link MultiblockStructureHelper} uses {@code NORTH} as its reference
 * ({@link MultiblockStructureHelper#rotate}). Thus the two systems differ by 180 degrees,
 * which is why this builder mirrors X and Z:</p>
 * <pre>
 *   local.x = -canonical.x   ->  x in [-E, +W]
 *   local.y =  canonical.y   ->  y in [-D, +U]
 *   local.z = -canonical.z   ->  z in [-S, +N]
 * </pre>
 *
 * <p>In the original, {@code makeExtra} is computed with {@code dir} (facing, canonical +Z) and
 * {@code rot = dir.getRotation(UP)} (canonical -X). {@link #extra(int, int, int)}
 * takes those exact three factors.</p>
 *
 * <p>The placement offset ({@code BlockDummyable#getOffset()}) is derived automatically by the helper
 * from the minimum local Z - that corresponds to the cell the player clicks.
 * If that does not fit a machine (because the original sets a different offset), it can be
 * set explicitly via {@link #placementOffset(int)}.</p>
 */
public final class DummyableStructureBuilder {

    /** Regular dummy block without its own connection (original: meta 0-5). */
    private static final char SYMBOL_PART = 'O';
    /** Anschlusszelle aus {@code makeExtra} (Original: Meta 6-11, {@code TileEntityProxyCombo}). */
    private static final char SYMBOL_PORT = 'B';
    /** Energy-only port cell ({@code TileEntityProxyEnergy}). */
    private static final char SYMBOL_ENERGY = 'E';
    /** Fluid+item port cell without energy ({@code TileEntityProxyCombo().inventory().fluid()}). */
    private static final char SYMBOL_FLUID_ITEM = 'F';
    /** Der Kern selbst (Original: Meta 12+). */
    private static final char SYMBOL_CORE = 'C';

    private final Set<BlockPos> parts = new HashSet<>();
    private final Set<BlockPos> ports = new HashSet<>();
    private final Set<BlockPos> energyPorts = new HashSet<>();
    private final Set<BlockPos> fluidItemPorts = new HashSet<>();
    private final Map<BlockPos, Set<Direction>> energySides = new HashMap<>();
    private final Map<BlockPos, Set<Direction>> fluidSides = new HashMap<>();
    private Integer forcedPlacementOffset = null;

    private DummyableStructureBuilder() {}

    public static DummyableStructureBuilder create() {
        return new DummyableStructureBuilder();
    }

    /**
     * A box from the original's {@code getDimensions()} / {@code getAllDimensions()}.
     * Same order as there: {@code up, down, north, south, west, east}.
     */
    public DummyableStructureBuilder box(int up, int down, int north, int south, int west, int east) {
        for (int x = -east; x <= west; x++) {
            for (int y = -down; y <= up; y++) {
                for (int z = -south; z <= north; z++) {
                    parts.add(new BlockPos(x, y, z));
                }
            }
        }
        return this;
    }

    /** Convenience overload for the {@code int[]} arrays from {@code getAllDimensions()}. */
    public DummyableStructureBuilder box(int[] dim) {
        return box(dim[0], dim[1], dim[2], dim[3], dim[4], dim[5]);
    }

    /**
     * A box whose origin is not the core - in the original, a
     * {@code MultiblockHandlerXR.fillSpace(...)} with a shifted center
     * (e.g. the MHD turbine, which places a box three blocks in front of the core).
     *
     * @param forward multiple of {@code dir}
     * @param up      multiple of {@code ForgeDirection.UP}
     * @param side    multiple of {@code rot = dir.getRotation(UP)}
     */
    public DummyableStructureBuilder boxAt(int forward, int up, int side,
                                           int boxUp, int boxDown, int north, int south, int west, int east) {
        BlockPos origin = new BlockPos(side, up, -forward);
        for (int x = -east; x <= west; x++) {
            for (int y = -boxDown; y <= boxUp; y++) {
                for (int z = -south; z <= north; z++) {
                    parts.add(origin.offset(x, y, z));
                }
            }
        }
        return this;
    }

    /** A single extra dummy cell (not a port). */
    public DummyableStructureBuilder cell(int forward, int up, int side) {
        parts.add(new BlockPos(side, up, -forward));
        return this;
    }

    /**
     * A {@code makeExtra} cell from the original.
     *
     * @param forward multiple of {@code dir} (machine facing direction)
     * @param up      multiple of {@code ForgeDirection.UP}
     * @param side    multiple of {@code rot = dir.getRotation(UP)}
     */
    public DummyableStructureBuilder extra(int forward, int up, int side) {
        ports.add(new BlockPos(side, up, -forward));
        return this;
    }

    public DummyableStructureBuilder extra(int forward, int up, int side, Direction... localOutwardSides) {
        BlockPos p = new BlockPos(side, up, -forward);
        ports.add(p);
        if (localOutwardSides != null && localOutwardSides.length > 0) {
            EnumSet<Direction> set = EnumSet.noneOf(Direction.class);
            for (Direction d : localOutwardSides) set.add(d);
            energySides.put(p, set);
            fluidSides.put(p, set);
        }
        return this;
    }

    public DummyableStructureBuilder extraEnergy(int forward, int up, int side, Direction... localOutwardSides) {
        BlockPos p = new BlockPos(side, up, -forward);
        energyPorts.add(p);
        if (localOutwardSides != null && localOutwardSides.length > 0) {
            EnumSet<Direction> set = EnumSet.noneOf(Direction.class);
            for (Direction d : localOutwardSides) set.add(d);
            energySides.put(p, set);
        }
        return this;
    }

    public DummyableStructureBuilder extraFluidItem(int forward, int up, int side, Direction... localFluidSides) {
        BlockPos p = new BlockPos(side, up, -forward);
        fluidItemPorts.add(p);
        if (localFluidSides != null && localFluidSides.length > 0) {
            EnumSet<Direction> set = EnumSet.noneOf(Direction.class);
            for (Direction d : localFluidSides) set.add(d);
            fluidSides.put(p, set);
        }
        return this;
    }

    /** Sets {@code BlockDummyable#getOffset()} explicitly if the automatic calculation does not match. */
    public DummyableStructureBuilder placementOffset(int offset) {
        this.forcedPlacementOffset = offset;
        return this;
    }

    public MultiblockStructureHelper build(Supplier<BlockState> phantomBlockState) {
        Map<BlockPos, Supplier<BlockState>> structureMap = new LinkedHashMap<>();
        Map<BlockPos, Character> positionSymbolMap = new LinkedHashMap<>();
        BlockPos core = BlockPos.ZERO;

        for (BlockPos pos : parts) {
            if (pos.equals(core) || ports.contains(pos) || energyPorts.contains(pos) || fluidItemPorts.contains(pos)) continue;
            structureMap.put(pos, phantomBlockState);
            positionSymbolMap.put(pos, SYMBOL_PART);
        }

        for (BlockPos pos : ports) {
            if (pos.equals(core)) continue;
            structureMap.put(pos, phantomBlockState);
            positionSymbolMap.put(pos, SYMBOL_PORT);
        }

        for (BlockPos pos : energyPorts) {
            if (pos.equals(core)) continue;
            structureMap.put(pos, phantomBlockState);
            positionSymbolMap.put(pos, SYMBOL_ENERGY);
        }

        for (BlockPos pos : fluidItemPorts) {
            if (pos.equals(core)) continue;
            structureMap.put(pos, phantomBlockState);
            positionSymbolMap.put(pos, SYMBOL_FLUID_ITEM);
        }

        positionSymbolMap.put(core, SYMBOL_CORE);

        Map<Character, PartRole> roleMap = new HashMap<>();
        roleMap.put(SYMBOL_PART, PartRole.DEFAULT);
        roleMap.put(SYMBOL_PORT, PartRole.UNIVERSAL_CONNECTOR);
        roleMap.put(SYMBOL_ENERGY, PartRole.ENERGY_CONNECTOR);
        roleMap.put(SYMBOL_FLUID_ITEM, PartRole.FLUID_ITEM_CONNECTOR);
        roleMap.put(SYMBOL_CORE, PartRole.CONTROLLER);

        MultiblockStructureHelper helper = new MultiblockStructureHelper(
                structureMap, phantomBlockState, roleMap, positionSymbolMap, core);

        if (!energySides.isEmpty()) helper.withEnergyLocalDirections(energySides);
        if (!fluidSides.isEmpty()) helper.withFluidLocalDirections(fluidSides);
        if (forcedPlacementOffset != null) helper = helper.withPlacementOffset(forcedPlacementOffset);
        return helper;
    }
}
