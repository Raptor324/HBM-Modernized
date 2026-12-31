package com.hbm_m.world.lod;

import com.hbm_m.block.UniversalMachinePartBlock;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Compact 8-byte packing for distant multiblock machine LOD entries grouped in 256x256 regions.
 *
 * <p>Bit layout of a packed 64-bit entry:
 * <ul>
 *   <li>bits  0.. 7 (8b): {@code rx = x & 0xFF}</li>
 *   <li>bits  8..15 (8b): {@code rz = z & 0xFF}</li>
 *   <li>bits 16..27 (12b): {@code (y + 2048) & 0xFFF} (supports Y in [-2048, +2047])</li>
 *   <li>bits 28..43 (16b): {@code paletteIndex} (index into region/packet block-ID palette)</li>
 *   <li>bits 44..45 (2b): {@code facing2D} ({@link Direction#get2DDataValue()})</li>
 *   <li>bits 46..49 (4b): {@code skyLight} (0..15)</li>
 * </ul>
 */
public final class MachineLodPacking {

    public static final int REGION_SHIFT = 8; // 256x256 blocks per region
    public static final int REGION_SIZE = 1 << REGION_SHIFT;
    private static final int Y_BIAS = 2048;

    private MachineLodPacking() {}

    public static long regionKey(int blockX, int blockZ) {
        return regionKeyFromCoords(blockX >> REGION_SHIFT, blockZ >> REGION_SHIFT);
    }

    public static long regionKeyFromCoords(int regionX, int regionZ) {
        return (((long) regionX) << 32) | (regionZ & 0xFFFFFFFFL);
    }

    public static int regionX(long regionKey) {
        return (int) (regionKey >> 32);
    }

    public static int regionZ(long regionKey) {
        return (int) regionKey;
    }

    /** 28-bit local position key uniquely identifying a block inside its 256x256 region. */
    public static int localPosKey(int blockX, int blockY, int blockZ) {
        int rx = blockX & 0xFF;
        int rz = blockZ & 0xFF;
        int yb = (blockY + Y_BIAS) & 0xFFF;
        return rx | (rz << 8) | (yb << 16);
    }

    public static int localPosKey(BlockPos pos) {
        return localPosKey(pos.getX(), pos.getY(), pos.getZ());
    }

    public static long pack(int blockX, int blockY, int blockZ, int paletteIndex, Direction facing, int skyLight) {
        long local = localPosKey(blockX, blockY, blockZ) & 0x0FFFFFFFL;
        long pal = (paletteIndex & 0xFFFFL) << 28;
        long dir = ((facing != null ? facing.get2DDataValue() : 0) & 0x3L) << 44;
        long light = (Math.max(0, Math.min(15, skyLight)) & 0xFL) << 46;
        return local | pal | dir | light;
    }

    public static int unpackLocalPosKey(long packed) {
        return (int) (packed & 0x0FFFFFFFL);
    }

    public static int unpackWorldX(long regionKey, long packed) {
        return (regionX(regionKey) << REGION_SHIFT) | (int) (packed & 0xFFL);
    }

    public static int unpackWorldZ(long regionKey, long packed) {
        return (regionZ(regionKey) << REGION_SHIFT) | (int) ((packed >>> 8) & 0xFFL);
    }

    public static int unpackWorldY(long packed) {
        return (int) ((packed >>> 16) & 0xFFFL) - Y_BIAS;
    }

    public static int unpackPaletteIndex(long packed) {
        return (int) ((packed >>> 28) & 0xFFFFL);
    }

    public static Direction unpackFacing(long packed) {
        return Direction.from2DDataValue((int) ((packed >>> 44) & 0x3L));
    }

    public static int unpackSkyLight(long packed) {
        return (int) ((packed >>> 46) & 0xFL);
    }

    /** Returns a copy of {@code packed} with its 4-bit skyLight field replaced. */
    public static long withSkyLight(long packed, int skyLight) {
        long cleared = packed & ~(0xFL << 46);
        return cleared | ((Math.max(0, Math.min(15, skyLight)) & 0xFL) << 46);
    }

    /**
     * Samples ambient sky light above a multiblock machine's own structure instead of
     * {@code pos.above()} (which is usually an opaque {@link UniversalMachinePartBlock}
     * where {@code LightLayer.SKY} is 0, causing pitch-black distant machines).
     */
    public static int sampleAmbientSkyLight(Level level, BlockPos pos, BlockState state) {
        if (level == null || pos == null) return 15;
        int startOffsetY = 1;
        if (state != null && state.getBlock() instanceof IMultiblockController ctrl) {
            MultiblockStructureHelper helper = ctrl.getStructureHelper();
            if (helper != null) {
                Direction facing = state.hasProperty(HorizontalDirectionalBlock.FACING)
                        ? state.getValue(HorizontalDirectionalBlock.FACING)
                        : Direction.NORTH;
                AABB bb = helper.getLocalRenderBoundingBox(facing);
                if (bb != null && Double.isFinite(bb.maxY)) {
                    startOffsetY = Math.max(1, Math.min(40, (int) Math.ceil(bb.maxY)));
                }
            }
        }
        BlockPos.MutableBlockPos probe = pos.mutable().move(0, startOffsetY, 0);
        int steps = 24;
        while (steps-- > 0) {
            BlockState ps = level.getBlockState(probe);
            if (ps.getBlock() instanceof UniversalMachinePartBlock
                    || ps.getBlock() instanceof IMultiblockController) {
                probe.move(Direction.UP);
            } else {
                break;
            }
        }
        int sky = 15;
        try {
            sky = level.getBrightness(LightLayer.SKY, probe);
        } catch (Throwable ignored) {}
        if (sky <= 0) {
            try {
                // If the probe sits at/above the surface heightmap, the machine has open sky
                // (guards against unlit client chunks on initial chunk load).
                int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
                if (probe.getY() >= surfY) {
                    return 15;
                }
            } catch (Throwable ignored) {}
        }
        return Math.max(0, Math.min(15, sky));
    }
}
