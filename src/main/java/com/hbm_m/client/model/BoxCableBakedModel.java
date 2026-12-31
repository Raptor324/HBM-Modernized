package com.hbm_m.client.model;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import com.hbm_m.api.energy.WireBlock;
import com.hbm_m.block.network.BoxCableBlock;
import com.hbm_m.platform.RenderHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/**
 * 1.7.10 {@code RenderBoxDuct} port for {@code PowerCableBox}: emits a core box plus per-connection
 * arm boxes (not a single stretched box), selecting sprites from the 6-bit connection mask and
 * applying legacy {@code uvRotate} angles (1 = 90 deg, 2 = 270 deg, 3 = 180 deg).
 * Faces are strictly bucketed by {@code side}; returns empty for {@code side == null} when a
 * world {@link BlockState} is present to prevent duplicate rendering.
 */
@OnlyIn(Dist.CLIENT)
public class BoxCableBakedModel implements BakedModel {

    private static final ResourceLocation TEX_STRAIGHT = rl("boxduct_cable_straight");
    private static final ResourceLocation TEX_JUNCTION = rl("boxduct_cable_junction");
    private static final ResourceLocation[] TEX_END = {
            rl("boxduct_cable_end_0"), rl("boxduct_cable_end_1"), rl("boxduct_cable_end_2"),
            rl("boxduct_cable_end_3"), rl("boxduct_cable_end_4")
    };
    private static final ResourceLocation TEX_CURVE_TL = rl("boxduct_cable_curve_tl");
    private static final ResourceLocation TEX_CURVE_TR = rl("boxduct_cable_curve_tr");
    private static final ResourceLocation TEX_CURVE_BL = rl("boxduct_cable_curve_bl");
    private static final ResourceLocation TEX_CURVE_BR = rl("boxduct_cable_curve_br");

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath("hbm_m", "block/" + path);
    }

    private final int size;
    private final ItemTransforms transforms;
    private TextureAtlasSprite straight;
    private TextureAtlasSprite junction;
    private final TextureAtlasSprite[] ends = new TextureAtlasSprite[5];
    private TextureAtlasSprite curveTL, curveTR, curveBL, curveBR;
    private TextureAtlasSprite particle;
    private volatile boolean spritesReady;

    public BoxCableBakedModel(int size, ItemTransforms transforms) {
        this.size = size;
        this.transforms = transforms;
    }

    private boolean ensureSprites() {
        if (spritesReady) return true;
        if (Minecraft.getInstance() == null) return false;
        straight = RenderHooks.blockAtlasSprite(TEX_STRAIGHT);
        junction = RenderHooks.blockAtlasSprite(TEX_JUNCTION);
        curveTL = RenderHooks.blockAtlasSprite(TEX_CURVE_TL);
        curveTR = RenderHooks.blockAtlasSprite(TEX_CURVE_TR);
        curveBL = RenderHooks.blockAtlasSprite(TEX_CURVE_BL);
        curveBR = RenderHooks.blockAtlasSprite(TEX_CURVE_BR);
        for (int i = 0; i < 5; i++) ends[i] = RenderHooks.blockAtlasSprite(TEX_END[i]);
        particle = straight;
        spritesReady = straight != null && junction != null;
        return spritesReady;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        if (!ensureSprites()) return List.of();

        List<BakedQuad> out = new ArrayList<>(12);
        double lower = boundsLower(), upper = 1 - lower;

        if (state == null || !state.hasProperty(BoxCableBlock.SIZE)) {
            if (side != null) return List.of();
            // Inventory view (RenderBoxDuct.renderInventoryBlock): Z-aligned run with end[size] caps.
            // Note: 1.7.10 RenderBlocks uvRotate field names do not match face names:
            // uvRotateNorth rotates WEST (XNeg), uvRotateSouth rotates EAST (XPos),
            // uvRotateEast rotates NORTH (ZNeg), uvRotateWest rotates SOUTH (ZPos).
            // Original: uvRotateNorth=1, uvRotateSouth=2 -> WEST=90 deg, EAST=270 deg.
            box(out, lower, lower, 0, upper, upper, 1, side, state, 0, 0, 270, 90, 0, 0,
                    (d, st) -> (d == Direction.NORTH || d == Direction.SOUTH) ? ends[size] : straight);
            return out;
        }

        boolean nX = state.getValue(WireBlock.WEST), pX = state.getValue(WireBlock.EAST);
        boolean nY = state.getValue(WireBlock.DOWN), pY = state.getValue(WireBlock.UP);
        boolean nZ = state.getValue(WireBlock.NORTH), pZ = state.getValue(WireBlock.SOUTH);
        int mask = BoxCableBlock.connectionMask(state);
        int count = (pX ? 1 : 0) + (nX ? 1 : 0) + (pY ? 1 : 0) + (nY ? 1 : 0) + (pZ ? 1 : 0) + (nZ ? 1 : 0);

        // Matches RenderBoxDuct.renderWorldBlock: axis cases + uvRotate (1=90 deg, 2=270 deg, 3=180 deg)
        if ((mask & 0b001111) == 0 && mask > 0) {
            // Straight along X: 90 deg rotation aligns long faces (top/bottom/N/S) with wire; E/W caps use end (east=2, west=1).
            box(out, 0, lower, lower, 1, upper, upper, side, state, 90, 90, 270, 90, 90, 90, this::iconFor);
        } else if ((mask & 0b111100) == 0 && mask > 0) {
            // Straight along Z: E/W long faces rotated 90 deg, N/S caps use end (north=1, south=2)
            box(out, lower, lower, 0, upper, upper, 1, side, state, 0, 0, 270, 90, 0, 0, this::iconFor);
        } else if ((mask & 0b110011) == 0 && mask > 0) {
            // Straight along Y
            box(out, lower, 0, lower, upper, 1, upper, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
        } else if (count == 2) {
            // Curve: core + full arm boxes (non-coplanar with core faces; only share edges).
            // Face rotations depend on the bend axes and apply to both core and arms.
            int rotTop = 0, rotBottom = 0, rotN = 0, rotS = 0, rotE = 0, rotW = 0;
            if ((nY || pY) && (pX || nX)) {
                rotTop = 90;
                rotBottom = 90;
            } else if (!nY && !pY) {
                rotN = 90;
                rotS = 270;
                rotE = 270;
                rotW = 90;
            }
            box(out, lower, lower, lower, upper, upper, upper, side, state, rotTop, rotBottom, rotE, rotW, rotN, rotS, this::iconFor);
            if (nY) box(out, lower, 0, lower, upper, lower, upper, side, state, rotTop, rotBottom, rotE, rotW, rotN, rotS, this::iconFor);
            if (pY) box(out, lower, upper, lower, upper, 1, upper, side, state, rotTop, rotBottom, rotE, rotW, rotN, rotS, this::iconFor);
            if (nX) box(out, 0, lower, lower, lower, upper, upper, side, state, rotTop, rotBottom, rotE, rotW, rotN, rotS, this::iconFor);
            if (pX) box(out, upper, lower, lower, 1, upper, upper, side, state, rotTop, rotBottom, rotE, rotW, rotN, rotS, this::iconFor);
            if (nZ) box(out, lower, lower, 0, upper, upper, lower, side, state, rotTop, rotBottom, rotE, rotW, rotN, rotS, this::iconFor);
            if (pZ) box(out, lower, lower, upper, upper, upper, 1, side, state, rotTop, rotBottom, rotE, rotW, rotN, rotS, this::iconFor);
        } else {
            // Junction: core + arms
            box(out, lower, lower, lower, upper, upper, upper, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
            if (nY) box(out, lower, 0, lower, upper, lower, upper, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
            if (pY) box(out, lower, upper, lower, upper, 1, upper, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
            if (nX) box(out, 0, lower, lower, lower, upper, upper, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
            if (pX) box(out, upper, lower, lower, 1, upper, upper, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
            if (nZ) box(out, lower, lower, 0, upper, upper, lower, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
            if (pZ) box(out, lower, lower, upper, upper, upper, 1, side, state, 0, 0, 0, 0, 0, 0, this::iconFor);
        }
        return out;
    }

    private interface IconFn {
        TextureAtlasSprite get(Direction dir, BlockState state);
    }

    private double boundsLower() {
        return 0.125D + 0.0625D * size;
    }

    /** Emits quads for one box on {@code side} (or all faces when {@code side == null} in inventory), with per-face UV rotation in degrees. */
    private void box(List<BakedQuad> out, double x0, double y0, double z0, double x1, double y1, double z1,
                     @Nullable Direction side, @Nullable BlockState state,
                     int rotTop, int rotBottom, int rotEast, int rotWest, int rotNorth, int rotSouth,
                     IconFn icons) {
        box(out, x0, y0, z0, x1, y1, z1, side, state, rotTop, rotBottom, rotEast, rotWest, rotNorth, rotSouth, null, icons);
    }

    /** Same as above, restricted to faces in {@code draw} when non-null (used to omit faces coplanar with the core). */
    private void box(List<BakedQuad> out, double x0, double y0, double z0, double x1, double y1, double z1,
                     @Nullable Direction side, @Nullable BlockState state,
                     int rotTop, int rotBottom, int rotEast, int rotWest, int rotNorth, int rotSouth,
                     @Nullable java.util.Set<Direction> draw, IconFn icons) {
        if (side == null) {
            for (Direction d : Direction.values()) {
                if (draw != null && !draw.contains(d)) continue;
                // In world rendering (state != null), faces on the outer 0.0/1.0 block boundary are
                // emitted under side == d so chunk culling can hide them against solid neighbors.
                // Inset faces (0 < coord < 1) must be emitted under side == null so adjacent blocks
                // do not cull the thin cable's side walls.
                if (state != null && isBoundaryFace(d, x0, y0, z0, x1, y1, z1)) continue;
                face(out, d, x0, y0, z0, x1, y1, z1, rotationFor(d, rotTop, rotBottom, rotEast, rotWest, rotNorth, rotSouth), icons.get(d, state));
            }
            return;
        }
        if (draw != null && !draw.contains(side)) return;
        if (state != null && !isBoundaryFace(side, x0, y0, z0, x1, y1, z1)) return;
        face(out, side, x0, y0, z0, x1, y1, z1, rotationFor(side, rotTop, rotBottom, rotEast, rotWest, rotNorth, rotSouth), icons.get(side, state));
    }

    private static boolean isBoundaryFace(Direction d, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (d) {
            case DOWN -> y0 <= 1e-4;
            case UP -> y1 >= 1.0 - 1e-4;
            case NORTH -> z0 <= 1e-4;
            case SOUTH -> z1 >= 1.0 - 1e-4;
            case WEST -> x0 <= 1e-4;
            case EAST -> x1 >= 1.0 - 1e-4;
        };
    }

    private static int rotationFor(Direction d, int rotTop, int rotBottom, int rotEast, int rotWest, int rotNorth, int rotSouth) {
        return switch (d) {
            case UP -> rotTop;
            case DOWN -> rotBottom;
            case EAST -> rotEast;
            case WEST -> rotWest;
            case NORTH -> rotNorth;
            case SOUTH -> rotSouth;
        };
    }

    /** Exact port of {@code PowerCableBox.getIcon} (1.7.10 side ordinals: 0=down, 1=up, 2=north, 3=south, 4=west, 5=east). */
    private TextureAtlasSprite iconFor(Direction dir, BlockState state) {
        boolean nX = state.getValue(WireBlock.WEST), pX = state.getValue(WireBlock.EAST);
        boolean nY = state.getValue(WireBlock.DOWN), pY = state.getValue(WireBlock.UP);
        boolean nZ = state.getValue(WireBlock.NORTH), pZ = state.getValue(WireBlock.SOUTH);
        int mask = BoxCableBlock.connectionMask(state);
        int count = (pX ? 1 : 0) + (nX ? 1 : 0) + (pY ? 1 : 0) + (nY ? 1 : 0) + (pZ ? 1 : 0) + (nZ ? 1 : 0);
        int side = dir.ordinal();
        TextureAtlasSprite end = ends[size];

        if ((mask & 0b001111) == 0 && mask > 0) {
            return (side == 4 || side == 5) ? end : straight;
        } else if ((mask & 0b111100) == 0 && mask > 0) {
            return (side == 2 || side == 3) ? end : straight;
        } else if ((mask & 0b110011) == 0 && mask > 0) {
            return (side == 0 || side == 1) ? end : straight;
        }

        if (side == 0 && nY || side == 1 && pY || side == 2 && nZ || side == 3 && pZ || side == 4 && nX || side == 5 && pX)
            return end;

        if (count == 2) {
            if (side == 1 && nY || side == 0 && pY || side == 3 && nZ || side == 2 && pZ || side == 5 && nX || side == 4 && pX)
                return straight;

            if (nY && pZ) return side == 4 ? curveBR : curveBL;
            if (nY && nZ) return side == 5 ? curveBR : curveBL;
            if (nY && pX) return side == 3 ? curveBR : curveBL;
            if (nY && nX) return side == 2 ? curveBR : curveBL;
            if (pY && pZ) return side == 4 ? curveTR : curveTL;
            if (pY && nZ) return side == 5 ? curveTR : curveTL;
            if (pY && pX) return side == 3 ? curveTR : curveTL;
            if (pY && nX) return side == 2 ? curveTR : curveTL;

            if (pX && nZ) return curveTR;
            if (pX && pZ) return curveBR;
            if (nX && nZ) return curveTL;
            if (nX && pZ) return curveBL;
        }

        return junction;
    }

    // --- Quads: corner convention from ConnectedDecoBlockBakedModel (FTL/FTR/FBL/FBR per face) ---

    private void face(List<BakedQuad> out, Direction dir,
                      double x0, double y0, double z0, double x1, double y1, double z1,
                      int rotation, TextureAtlasSprite sprite) {
        Vector3f[] c = corners(dir, (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1);
        float su0 = sprite.getU0(), su1 = sprite.getU1(), sv0 = sprite.getV0(), sv1 = sprite.getV1();

        // 1:1 with 1.7.10 RenderBlocks: texture spans the full 0..16 texel block face, and uvRotate
        // rotates around the block-face center (8, 8) rather than the sub-box window center, preserving
        // correct UVs on non-square arm faces.
        float[][] uv = new float[4][2];
        for (int i = 0; i < 4; i++) {
            Vector3f p = c[i];
            float u, v;
            switch (dir) {
                case SOUTH -> { u = p.x * 16; v = 16 - p.y * 16; }
                case NORTH -> { u = 16 - p.x * 16; v = 16 - p.y * 16; }
                case EAST -> { u = 16 - p.z * 16; v = 16 - p.y * 16; }
                case WEST -> { u = p.z * 16; v = 16 - p.y * 16; }
                case UP -> { u = p.x * 16; v = p.z * 16; }
                default -> { u = p.x * 16; v = 16 - p.z * 16; } // DOWN
            }
            // uvRotate (1.7.10): 90/270/180 deg rotation around (8, 8)
            float ru = u, rv = v;
            switch (rotation) {
                case 90 -> { ru = v; rv = 16 - u; }
                case 270 -> { ru = 16 - v; rv = u; }
                case 180 -> { ru = 16 - u; rv = 16 - v; }
            }
            uv[i][0] = net.minecraft.util.Mth.lerp(ru / 16f, su0, su1);
            uv[i][1] = net.minecraft.util.Mth.lerp(rv / 16f, sv0, sv1);
        }

        int[] data = new int[32];
        putVertex(data, 0, c[1], uv[1][0], uv[1][1], dir); // FTR
        putVertex(data, 1, c[0], uv[0][0], uv[0][1], dir); // FTL
        putVertex(data, 2, c[2], uv[2][0], uv[2][1], dir); // FBL
        putVertex(data, 3, c[3], uv[3][0], uv[3][1], dir); // FBR
        out.add(new BakedQuad(data, -1, dir, sprite, true));

        // Inner backface (reversed winding): box textures have alpha cutouts, so interior walls must
        // remain visible through the cutouts rather than seeing void/sky.
        int[] rev = new int[32];
        int[] perm = {0, 3, 2, 1};
        for (int vi = 0; vi < 4; vi++) {
            System.arraycopy(data, perm[vi] * 8, rev, vi * 8, 8);
        }
        out.add(new BakedQuad(rev, -1, dir, sprite, true));
    }

    private static Vector3f[] corners(Direction face, float x0, float y0, float z0, float x1, float y1, float z1) {
        return switch (face) {
            case SOUTH -> new Vector3f[] {
                    new Vector3f(x0, y1, z1), new Vector3f(x1, y1, z1),
                    new Vector3f(x0, y0, z1), new Vector3f(x1, y0, z1)
            };
            case NORTH -> new Vector3f[] {
                    new Vector3f(x1, y1, z0), new Vector3f(x0, y1, z0),
                    new Vector3f(x1, y0, z0), new Vector3f(x0, y0, z0)
            };
            case EAST -> new Vector3f[] {
                    new Vector3f(x1, y1, z1), new Vector3f(x1, y1, z0),
                    new Vector3f(x1, y0, z1), new Vector3f(x1, y0, z0)
            };
            case WEST -> new Vector3f[] {
                    new Vector3f(x0, y1, z0), new Vector3f(x0, y1, z1),
                    new Vector3f(x0, y0, z0), new Vector3f(x0, y0, z1)
            };
            case UP -> new Vector3f[] {
                    new Vector3f(x0, y1, z0), new Vector3f(x1, y1, z0),
                    new Vector3f(x0, y1, z1), new Vector3f(x1, y1, z1)
            };
            case DOWN -> new Vector3f[] {
                    new Vector3f(x0, y0, z1), new Vector3f(x1, y0, z1),
                    new Vector3f(x0, y0, z0), new Vector3f(x1, y0, z0)
            };
        };
    }

    private static void putVertex(int[] data, int vertexIndex, Vector3f p, float u, float v, Direction dir) {
        int i = vertexIndex * 8;
        data[i] = Float.floatToRawIntBits(p.x);
        data[i + 1] = Float.floatToRawIntBits(p.y);
        data[i + 2] = Float.floatToRawIntBits(p.z);
        data[i + 3] = -1; // Color (white/opaque)
        data[i + 4] = Float.floatToRawIntBits(u);
        data[i + 5] = Float.floatToRawIntBits(v);
        data[i + 6] = 0; // UV2
        int nx = (byte) (dir.getStepX() * 127) & 0xFF;
        int ny = (byte) (dir.getStepY() * 127) & 0xFF;
        int nz = (byte) (dir.getStepZ() * 127) & 0xFF;
        data[i + 7] = nx | (ny << 8) | (nz << 16);
    }

    @Override
    public boolean useAmbientOcclusion() {
        // Legacy RenderBoxDuct uses flat brightness without AO; AO causes dark seams on concave core/arm joints.
        return false;
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        ensureSprites();
        return particle;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        return getParticleIcon();
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }

    @Override
    public ItemTransforms getTransforms() {
        return transforms != null ? transforms : ItemTransforms.NO_TRANSFORMS;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        // CUTOUT: duct textures have transparent cutouts; reversed inner quads fill the backing walls.
        return ChunkRenderTypeSet.of(RenderType.cutout());
    }
}
