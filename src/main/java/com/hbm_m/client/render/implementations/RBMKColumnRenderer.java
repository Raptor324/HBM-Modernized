package com.hbm_m.client.render.implementations;

import com.hbm_m.blockentity.machines.rbmk.RBMKColumnBlockEntity;
import com.hbm_m.client.model.nmesh.NMeshData;
import com.hbm_m.client.model.nmesh.NMeshLoader;
import com.hbm_m.blockentity.machines.rbmk.RBMKControlAutoBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKControlBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKControlManualBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKRodBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKColumnBlockEntity.ColumnType;
import com.hbm_m.handler.rbmk.RBMKDials;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

import java.util.*;

/**
 * Generic BESR for all RBMK column blocks.
 *
 * All columns render flat textured quads for their 4 side faces (giving the
 * tall panel look). The FUEL CHANNEL additionally loads {@code rbmk_element.obj}
 * and renders its {@code Inner} + {@code Cap} groups per section, creating the
 * characteristic hollow octagonal channel appearance visible from the top.
 */

@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
public class RBMKColumnRenderer<T extends RBMKColumnBlockEntity> implements com.hbm_m.client.render.HbmBerBounds<T> {

    // ─── Caches ──────────────────────────────────────────────────────────────

    /** OBJ geometry cache: resourcePath → (groupName → triangles). */
    private static final Map<String, Map<String, List<float[]>>> OBJ_CACHE   = new java.util.concurrent.ConcurrentHashMap<>();
    /** Texture sprite cache. */
    private static final Map<String, TextureAtlasSprite>         SPRITE_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        com.hbm_m.client.render.cache.RenderCacheManager.register(reason -> clearCaches());
    }

    /** Clears cached OBJ geometry and atlas sprites on resource/atlas reloads. */
    public static void clearCaches() {
        SPRITE_CACHE.clear();
        OBJ_CACHE.clear();
    }

    // ─── Constructor ─────────────────────────────────────────────────────────

    public RBMKColumnRenderer(BlockEntityRendererProvider.Context ctx) {}

    // ─── Sprite helpers ───────────────────────────────────────────────────────

    public static TextureAtlasSprite sprite(String ns, String path) {
        return SPRITE_CACHE.computeIfAbsent(ns + ":" + path, k ->
                Minecraft.getInstance()
                        .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                        .apply(ResourceLocation.fromNamespaceAndPath(ns, path)));
    }

    // ─── OBJ loading ─────────────────────────────────────────────────────────

    /**
     * Nmesh-backed geometry chokepoint: reads binary {@code .nmesh} via {@link NMeshLoader}
     * (raw .obj is runtime resourcepack-fallback inside NMeshLoader) and splits
     * submeshes by object/group names in the format
     * {@code groupName -> [x,y,z, u,v, nx,ny,nz] * 3} (raw V - callers invert as needed).
     * Key is objectName, falling back to groupName (matching SimpleObjModel.ensureLoaded).
     */
    public static Map<String, List<float[]>> getObj(String resourcePath) {
        return OBJ_CACHE.computeIfAbsent(resourcePath, path -> {
            NMeshData nmesh = NMeshLoader.load(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, path));
            if (nmesh == null) {
                return Map.of();
            }
            Map<String, List<float[]>> result = new LinkedHashMap<>();
            for (NMeshData.SubMesh sm : nmesh.subMeshes()) {
                String key = !sm.objectName.isEmpty() ? sm.objectName
                        : (!sm.groupName.isEmpty() ? sm.groupName : "default");
                List<float[]> tris = result.computeIfAbsent(key, k -> new ArrayList<>());
                int iCount = sm.indexCount();
                for (int i = 0; i + 2 < iCount; i += 3) {
                    float[] t = new float[24];
                    for (int c = 0; c < 3; c++) {
                        int vi = sm.index(i + c);
                        t[c * 8 + 0] = sm.posX(vi);
                        t[c * 8 + 1] = sm.posY(vi);
                        t[c * 8 + 2] = sm.posZ(vi);
                        // raw u,v: renderObjGroup applies (1 - v) on output.
                        t[c * 8 + 3] = sm.u(vi);
                        t[c * 8 + 4] = sm.v(vi);
                        t[c * 8 + 5] = sm.normX(vi);
                        t[c * 8 + 6] = sm.normY(vi);
                        t[c * 8 + 7] = sm.normZ(vi);
                    }
                    tris.add(t);
                }
            }
            return result;
        });
    }

    // ─── Render ──────────────────────────────────────────────────────────────

    /**
     * Column height is dynamic: the dialColumnHeight gamerule (clamped 2..16 minus 1, refreshed
     * per world) decides it, and the original's per-block ISBRH therefore always drew exactly the
     * placed structure. The port's drawn column always matches the physical filler stack above
     * the base, so the height derives from those fillers; without any placed fillers it falls
     * back to the dial, and to the static default only when no level is around (inventory/dialgen
     * contexts). A static height desynced the drawing from the physical column whenever the
     * gamerule was not the default.
     */
    public static int columnHeight(RBMKColumnBlockEntity be) {
        Level lvl = be.getLevel();
        if (lvl == null) return RBMKDials.COLUMN_HEIGHT + 1;
        net.minecraft.core.BlockPos base = be.getBlockPos();
        int fillers = 0;
        while (fillers < 16 && lvl.getBlockState(base.above(fillers + 1)).getBlock()
                instanceof com.hbm_m.block.machines.rbmk.RBMKColumnFillerBlock)
            fillers++;
        return fillers > 0 ? fillers + 1 : RBMKDials.getColumnHeight(lvl) + 1;
    }

    @Override
    public void render(T be, float pt, PoseStack ps, MultiBufferSource buf,
                       int packedLight, int packedOverlay) {

        boolean isFuel = be.getConsoleType() == ColumnType.FUEL || be.getConsoleType() == ColumnType.FUEL_SIM;
        String prefix  = be.getRenderTexturePrefix();
        TextureAtlasSprite sideSprite = sprite(RefStrings.MODID, "block/rbmk/" + prefix + "_side");
        // Every RBMK column type ships 3 top variants - plain (no lid), "_cover" (concrete lid)
        // and "_glass" (glass lid) - but the renderer only ever loaded the plain one, so every
        // column looked the same regardless of whether it actually had a lid on. Matches the
        // reference screenshots' distinct capped/vented tops per lid state.
        // Must gate on hasLid() && !hasOwnLid() rather than the raw getLidState() field, which
        // still defaults to 1 ("has a concrete lid") even for types that can never actually have
        // one: reading it directly sent every control rod, moderated or not, looking for a
        // "..._cover_top" texture that doesn't exist for that type, rendering as the classic
        // missing-texture magenta/black checkerboard on the whole top face.
        // The column body always wears its plain "_top". A lid is NOT a texture swap on that face -
        // it is a real 0.25-block plate drawn on top of the column further down (see the lid box
        // below), which is what the "_cover_side"/"_glass_side" textures are for: they are the
        // plate's rim, and nothing in this renderer had ever used them. Swapping only the top face
        // also left a lidded column visibly flat next to a fully-inserted control rod, whose cap
        // mesh stands 0.25 blocks proud of the column.
        TextureAtlasSprite topSprite = sprite(RefStrings.MODID, "block/rbmk/" + prefix + "_top");
        String lidSuffix = be.getLidState() == 2 ? "_glass" : "_cover";

        VertexConsumer vc = buf.getBuffer(RenderType.solid());
        int height = columnHeight(be);

        // ── For all columns: flat textured sides ──────────────────────────────
        Matrix4f m = ps.last().pose();
        for (int y = 0; y < height; y++)
            flatSides(vc, m, y, sideSprite, packedLight, packedOverlay);

        // Top face: flat for non-fuel; OBJ provides it for fuel channel
        if (!isFuel)
            flatTop(vc, m, height, topSprite, packedLight, packedOverlay);

        // Bottom face. The renderer draws the whole column itself (the block model is skipped via
        // ENTITYBLOCK_ANIMATED), so without this the column is see-through from below - visible as
        // a hollow shell when standing under a reactor. Every column type uses its plain "_top"
        // texture down here, never a lid variant, matching the original block models' "down" face.
        flatBottom(vc, m, 0, sprite(RefStrings.MODID, "block/rbmk/" + prefix + "_top"),
                packedLight, packedOverlay);

        // ── Pipe-corner stub decoration ───────────────────────────────────────
        // CE draws four small pipe stubs on top of a CONTROL/BOILER/HEATER column whenever that
        // column has no lid (RBMKControlBakedModel.buildWorldQuads: lid box, or else addPipes).
        //
        // DELIBERATE DEVIATION FROM CE, on request: the stubs are suppressed for the steam boiler
        // and for control rods, which are the two the player actually sees a lot of - a control rod
        // never has a lid, so it wore them permanently, and since columns are now placed lidless
        // the boiler grew them too. The heat exchanger keeps CE's behaviour. Flip the two flags
        // below to restore full CE parity.
        final boolean CE_STUBS_ON_CONTROL = false;
        final boolean CE_STUBS_ON_BOILER  = false;

        ColumnType consoleType = be.getConsoleType();
        boolean showsPipeStub =
                   (CE_STUBS_ON_CONTROL && consoleType == ColumnType.CONTROL)
                || (CE_STUBS_ON_BOILER  && consoleType == ColumnType.BOILER && !be.hasLid())
                || (consoleType == ColumnType.HEATER && !be.hasLid());
        if (showsPipeStub) {
            TextureAtlasSprite pipeTop  = sprite(RefStrings.MODID, "block/rbmk/" + prefix + "_pipe_top");
            TextureAtlasSprite pipeSide = sprite(RefStrings.MODID, "block/rbmk/" + prefix + "_pipe_side");
            float y0 = height, y1 = height + 0.3f;
            float s0 = 0.15f, s1 = 0.85f;
            quad(vc, m, s1,y0,s0, s0,y0,s0, s0,y1,s0, s1,y1,s0,  0, 0,-1, pipeSide, packedLight, packedOverlay, 1,1,1);
            quad(vc, m, s0,y0,s1, s1,y0,s1, s1,y1,s1, s0,y1,s1,  0, 0, 1, pipeSide, packedLight, packedOverlay, 1,1,1);
            quad(vc, m, s0,y0,s0, s0,y0,s1, s0,y1,s1, s0,y1,s0, -1, 0, 0, pipeSide, packedLight, packedOverlay, 1,1,1);
            quad(vc, m, s1,y0,s1, s1,y0,s0, s1,y1,s0, s1,y1,s1,  1, 0, 0, pipeSide, packedLight, packedOverlay, 1,1,1);
            quad(vc, m, s0,y1,s0, s0,y1,s1, s1,y1,s1, s1,y1,s0,  0, 1, 0, pipeTop,  packedLight, packedOverlay, 1,1,1);
        }

        // ── Lid: a real plate sitting on top of the column ────────────────────
        // Geometry taken from the lid's own mesh (models/rbmk/models/deb_lid.obj, the debris entity
        // that pops off when a lid is knocked loose): a full-width plate 0.25 blocks thick. Placed
        // with its underside on the column's top face, its top ends up at height + 0.25 - exactly
        // level with the top of a control rod cap at level 0, which is how the two read as one
        // continuous reactor floor.
        // hasOwnLid() types (control rods, panel devices) are logically lidded - hasLid() is true
        // for them so they do not leak neutron flux - but they ship no "_cover_*"/"_glass_*"
        // textures, so the generic plate must not be drawn on them. Their own cap mesh stands in
        // for it. Matches RBMKBase.getIcon's "if(!hasOwnLid())" guard in the original.
        if (be.hasLid() && !be.hasOwnLid()) {
            TextureAtlasSprite lidTop  = sprite(RefStrings.MODID, "block/rbmk/" + prefix + lidSuffix + "_top");
            TextureAtlasSprite lidSide = sprite(RefStrings.MODID, "block/rbmk/" + prefix + lidSuffix + "_side");
            // A glass lid has to go on RenderType.cutout(): its textures are mostly hole (191 of 256
            // pixels on the top face, 220 of 256 on the rim) with strictly binary alpha, and
            // RenderType.solid() ignores alpha outright - which drew the glass lid as an opaque
            // slab you could not see the channel through. Concrete lids are fully opaque and stay
            // on the solid layer.
            VertexConsumer lvc = be.getLidState() == 2 ? buf.getBuffer(RenderType.cutout()) : vc;
            float ly0 = height, ly1 = height + 0.25f;
            quad(lvc, m, 1,ly0,0, 0,ly0,0, 0,ly1,0, 1,ly1,0,  0, 0,-1, lidSide, packedLight, packedOverlay, 1,1,1);
            quad(lvc, m, 0,ly0,1, 1,ly0,1, 1,ly1,1, 0,ly1,1,  0, 0, 1, lidSide, packedLight, packedOverlay, 1,1,1);
            quad(lvc, m, 0,ly0,0, 0,ly0,1, 0,ly1,1, 0,ly1,0, -1, 0, 0, lidSide, packedLight, packedOverlay, 1,1,1);
            quad(lvc, m, 1,ly0,1, 1,ly0,0, 1,ly1,0, 1,ly1,1,  1, 0, 0, lidSide, packedLight, packedOverlay, 1,1,1);
            // No underside: it would be coplanar with the column's own top face and z-fight.
            quad(lvc, m, 0,ly1,0, 0,ly1,1, 1,ly1,1, 1,ly1,0,  0, 1, 0, lidTop, packedLight, packedOverlay, 1,1,1);
        }

        // ── Control rod only: animated rod-cap sliding with insertion level ───
        if (be instanceof RBMKControlBlockEntity ctrl) {
            renderControlRod(ctrl, pt, ps, buf, height, packedLight, packedOverlay);
        }

        // ── Fuel channel only: OBJ inner geometry (hollow look) ───────────────
        if (isFuel) {
            TextureAtlasSprite innerSprite = sprite(RefStrings.MODID, "block/rbmk/rbmk_element_inner");
            TextureAtlasSprite capSprite   = topSprite;
            Map<String, List<float[]>> obj = getObj("models/rbmk/models/rbmk_element.obj");

            ps.pushPose();
            ps.translate(0.5, 0, 0.5); // OBJ is centered at origin
            for (int y = 0; y < height; y++) {
                Matrix4f om = ps.last().pose();
                renderObjGroup(vc, om, obj.get("Inner"), innerSprite, 1, 1, 1, packedLight, packedOverlay);
                renderObjGroup(vc, om, obj.get("Cap"),   capSprite,   1, 1, 1, packedLight, packedOverlay);
                ps.translate(0, 1, 0);
            }
            ps.popPose();

            // Fuel rod geometry (only when fuel is loaded)
            if (be instanceof RBMKRodBlockEntity rod && rod.hasRod) {
                int color = rod.rodColor;
                float r = ((color >> 16) & 0xFF) / 255f;
                float g = ((color >>  8) & 0xFF) / 255f;
                float b = ( color        & 0xFF) / 255f;
                Map<String, List<float[]>> rodsObj = getObj("models/rbmk/models/rbmk_element_rods.obj");
                TextureAtlasSprite fuelSprite = sprite(RefStrings.MODID, "block/rbmk/rbmk_element_fuel");
                // The rod mesh is one block tall (OBJ Y spans 0..1) and has to be stacked up the
                // whole channel, exactly like the "Inner"/"Cap" geometry above. It was drawn once
                // at the base instead, so a loaded fuel channel showed its rods only in the bottom
                // block and looked empty for the remaining COLUMN_HEIGHT blocks.
                ps.pushPose();
                ps.translate(0.5, 0, 0.5);
                for (int y = 0; y < height; y++) {
                    renderObjGroup(vc, ps.last().pose(), rodsObj.get("Rods"), fuelSprite, r, g, b, packedLight, packedOverlay);
                    ps.translate(0, 1, 0);
                }
                ps.popPose();

                // 1:1 with the original's RenderRBMKFuelChannel Cherenkov glow: a faint additive
                // cyan haze inside the channel once flux exceeds 5, using the rod's own last
                // published flux (the live accumulator is zeroed every tick right after use, so
                // it would almost always read 0 by the time a frame renders).
                if (rod.lastFluxQuantity > 5) {
                    renderCherenkovGlow(ps, buf, height);
                }
            }
        }
    }

    // ─── Cherenkov glow ──────────────────────────────────────────────────────

    private static void renderCherenkovGlow(PoseStack ps, MultiBufferSource buf, int height) {
        // NOT RenderType.lightning(): its WEATHER_TARGET output state makes the haze render
        // through blocks under Fabulous graphics. See CustomRenderTypes.RBMK_CHERENKOV.
        VertexConsumer vc = buf.getBuffer(
                com.hbm_m.client.ClientRenderHandler.CustomRenderTypes.RBMK_CHERENKOV);
        ps.pushPose();
        ps.translate(0.5, 0.75, 0.5);
        Matrix4f m = ps.last().pose();
        for (float j = 0; j <= height; j += 0.25f) {
            com.hbm_m.platform.RenderHooks.vertexColor(vc, m, -0.5f, j, -0.5f, 102, 230, 255, 25);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, m, -0.5f, j,  0.5f, 102, 230, 255, 25);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, m,  0.5f, j,  0.5f, 102, 230, 255, 25);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, m,  0.5f, j, -0.5f, 102, 230, 255, 25);
        }
        ps.popPose();
    }

    // ─── Control rod cap animation ───────────────────────────────────────────

    /**
     * 1:1 port of the original's {@code RenderRBMKControlRod}: the rod-cap mesh ({@code Lid}
     * group of {@code rbmk_rods.obj}, already shipped as an asset but never used by this port's
     * renderer) slides vertically with the control rod's current insertion {@code level},
     * interpolated between ticks via {@code lastLevel}/{@code level} exactly like the original's
     * {@code control.lastLevel + (control.level - control.lastLevel) * partialTick}. Without
     * this, every control rod variant (including moderated ones) rendered as a static column
     * with no visible extension/retraction at all.
     */
    private static void renderControlRod(RBMKControlBlockEntity ctrl, float pt, PoseStack ps,
                                          MultiBufferSource buf, int height, int light, int overlay) {
        Map<String, List<float[]>> obj = getObj("models/rbmk/models/rbmk_rods.obj");
        List<float[]> lid = obj.get("Lid");
        if (lid == null) return;

        String capPrefix;
        if (ctrl instanceof RBMKControlManualBlockEntity manual) capPrefix = manual.getCapTexture();
        else if (ctrl instanceof RBMKControlAutoBlockEntity)     capPrefix = "rbmk_control_auto";
        else                                                     capPrefix = "rbmk_control";

        TextureAtlasSprite capSprite = sprite(RefStrings.MODID, "block/rbmk/" + capPrefix);
        double level = Mth.lerp(pt, ctrl.lastLevel, ctrl.level);

        // Anchor = the bottom of the column's topmost block, then offset upwards by the rod's
        // insertion level - exactly the original's `glTranslated(0, offset + level, 0)`, where
        // its `offset` is the index of the top block (RBMKDials column height 3 -> a 4-block
        // column -> offset 3). Here the column spans y in [0, height) with height =
        // COLUMN_HEIGHT + 1, so that same anchor is `height - 1`.
        ps.pushPose();
        ps.translate(0.5, height + level - 1.0, 0.5);
        VertexConsumer vc = buf.getBuffer(RenderType.solid());
        renderObjGroup(vc, ps.last().pose(), lid, capSprite, 1, 1, 1, light, overlay);
        ps.popPose();
    }

    // ─── Flat geometry ────────────────────────────────────────────────────────

    private static void flatSides(VertexConsumer vc, Matrix4f m, int y,
                                   TextureAtlasSprite s, int light, int overlay) {
        float y0 = y, y1 = y + 1;
        quad(vc, m, 1,y0,0, 0,y0,0, 0,y1,0, 1,y1,0,  0, 0,-1, s, light, overlay, 1,1,1); // N
        quad(vc, m, 0,y0,1, 1,y0,1, 1,y1,1, 0,y1,1,  0, 0, 1, s, light, overlay, 1,1,1); // S
        quad(vc, m, 0,y0,0, 0,y0,1, 0,y1,1, 0,y1,0, -1, 0, 0, s, light, overlay, 1,1,1); // W
        quad(vc, m, 1,y0,1, 1,y0,0, 1,y1,0, 1,y1,1,  1, 0, 0, s, light, overlay, 1,1,1); // E
    }

    private static void flatBottom(VertexConsumer vc, Matrix4f m, int y,
                                    TextureAtlasSprite s, int light, int overlay) {
        quad(vc, m, 0,y,0, 1,y,0, 1,y,1, 0,y,1,  0, -1, 0, s, light, overlay, 1,1,1);
    }

    private static void flatTop(VertexConsumer vc, Matrix4f m, int y,
                                 TextureAtlasSprite s, int light, int overlay) {
        quad(vc, m, 0,y,0, 0,y,1, 1,y,1, 1,y,0,  0, 1, 0, s, light, overlay, 1,1,1);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                              float x0, float y0, float z0, float x1, float y1, float z1,
                              float x2, float y2, float z2, float x3, float y3, float z3,
                              float nx, float ny, float nz,
                              TextureAtlasSprite s, int light, int overlay,
                              float r, float g, float b) {
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        int ir = (int) (r * 255), ig = (int) (g * 255), ib = (int) (b * 255);
        com.hbm_m.platform.RenderHooks.vertexFull(vc, m, x0, y0, z0, ir, ig, ib, 255, u0, v1, overlay, light, nx, ny, nz);
        com.hbm_m.platform.RenderHooks.vertexFull(vc, m, x1, y1, z1, ir, ig, ib, 255, u1, v1, overlay, light, nx, ny, nz);
        com.hbm_m.platform.RenderHooks.vertexFull(vc, m, x2, y2, z2, ir, ig, ib, 255, u1, v0, overlay, light, nx, ny, nz);
        com.hbm_m.platform.RenderHooks.vertexFull(vc, m, x3, y3, z3, ir, ig, ib, 255, u0, v0, overlay, light, nx, ny, nz);
    }

    // ─── OBJ geometry rendering ───────────────────────────────────────────────

    public static void renderObjGroup(VertexConsumer vc, Matrix4f m,
                                        List<float[]> triangles, TextureAtlasSprite sprite,
                                        float r, float g, float b, int light, int overlay) {
        renderObjGroup(vc, m, triangles, sprite, r, g, b, light, overlay, 1f);
    }

    /** Pose-aware overload: transforms per-vertex normals by {@code pose.normal()}. */
    public static void renderObjGroup(VertexConsumer vc, PoseStack.Pose pose,
                                        List<float[]> triangles, TextureAtlasSprite sprite,
                                        float r, float g, float b, int light, int overlay) {
        renderObjGroup(vc, pose, triangles, sprite, r, g, b, light, overlay, 1f);
    }

    /** Pose-aware alpha overload: transforms per-vertex normals by {@code pose.normal()}. */
    public static void renderObjGroup(VertexConsumer vc, PoseStack.Pose pose,
                                        List<float[]> triangles, TextureAtlasSprite sprite,
                                        float r, float g, float b, int light, int overlay, float a) {
        if (triangles == null || sprite == null) return;
        float u0 = sprite.getU0(), u1 = sprite.getU1();
        float v0 = sprite.getV0(), v1 = sprite.getV1();
        int ir = (int) (r * 255f), ig = (int) (g * 255f), ib = (int) (b * 255f), ia = (int) (a * 255f);
        for (float[] tri : triangles) {
            for (int pass = 0; pass < 4; pass++) {  // 4th is duplicate of 3rd (degenerate quad)
                int base = Math.min(pass, 2) * 8;
                float x  = tri[base], y = tri[base+1], z = tri[base+2];
                float u  = tri[base+3], v = tri[base+4];
                float nx = tri[base+5], ny = tri[base+6], nz = tri[base+7];
                float au = u0 + u * (u1 - u0);
                float av = v0 + (1f - v) * (v1 - v0); // V flipped
                com.hbm_m.platform.RenderHooks.vertexFull(vc, pose, x, y, z, ir, ig, ib, ia, au, av, overlay, light, nx, ny, nz);
            }
        }
    }

    /** Alpha overload, for meshes drawn on a translucent layer (e.g. a fade-in overlay pass). */
    public static void renderObjGroup(VertexConsumer vc, Matrix4f m,
                                        List<float[]> triangles, TextureAtlasSprite sprite,
                                        float r, float g, float b, int light, int overlay, float a) {
        if (triangles == null || sprite == null) return;
        float u0 = sprite.getU0(), u1 = sprite.getU1();
        float v0 = sprite.getV0(), v1 = sprite.getV1();
        int ir = (int) (r * 255), ig = (int) (g * 255), ib = (int) (b * 255);
        for (float[] tri : triangles) {
            for (int pass = 0; pass < 4; pass++) {  // 4th is duplicate of 3rd (degenerate quad)
                int base = Math.min(pass, 2) * 8;
                float x  = tri[base], y = tri[base+1], z = tri[base+2];
                float u  = tri[base+3], v = tri[base+4];
                float nx = tri[base+5], ny = tri[base+6], nz = tri[base+7];
                float au = u0 + u * (u1 - u0);
                float av = v0 + (1f - v) * (v1 - v0); // V flipped
                com.hbm_m.platform.RenderHooks.vertexFull(vc, m, x, y, z, (int)(r * 255f), (int)(g * 255f), (int)(b * 255f), (int)(a * 255f), au, av, overlay, light, nx, ny, nz);
            }
        }
    }

    // ─── BakedQuad synthesis (Nucleus dynamic parts) ──────────────────────────

    /**
     * Canonical 3-byte normal packing for the BLOCK vertex format (the same
     * convention as DaeQuadBaker/PartGeometry read it back).
     */
    public static int packNormal(float nx, float ny, float nz) {
        return ((int) (nx * 127) & 0xFF) | (((int) (ny * 127) & 0xFF) << 8) | (((int) (nz * 127) & 0xFF) << 16);
    }

    /** {@link #packNormal(float, float, float)} for a cardinal direction. */
    public static int packNormal(net.minecraft.core.Direction dir) {
        return packNormal(dir.getStepX(), dir.getStepY(), dir.getStepZ());
    }

    /**
     * One BLOCK-format quad over four explicit corners, with the flat-quad UV
     * convention the legacy renderer used for every hand-emitted quad
     * (v0→[u0,v1], v1→[u1,v1], v2→[u1,v0], v3→[u0,v0]). Per-vertex color and
     * light are not carried by the part VBO layout (pos/normal/uv/bone only) -
     * lighting travels per instance in the record, so they are zeroed here.
     */
    public static BakedQuad flatQuad(
            TextureAtlasSprite s, net.minecraft.core.Direction dir,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3) {
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        int n = packNormal(dir);
        int[] data = new int[32];
        putQuadVertex(data, 0, x0, y0, z0, u0, v1, n);
        putQuadVertex(data, 1, x1, y1, z1, u1, v1, n);
        putQuadVertex(data, 2, x2, y2, z2, u1, v0, n);
        putQuadVertex(data, 3, x3, y3, z3, u0, v0, n);
        return new BakedQuad(data, -1, dir, s, false);
    }

    /** Sub-region variant of {@link #flatQuad} with normalized sprite UV bounds in [0, 1]. */
    public static BakedQuad flatSubQuad(
            TextureAtlasSprite s, net.minecraft.core.Direction dir,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            float u0Frac, float v0Frac, float u1Frac, float v1Frac) {
        float u0 = s.getU0() + u0Frac * (s.getU1() - s.getU0());
        float u1 = s.getU0() + u1Frac * (s.getU1() - s.getU0());
        float v0 = s.getV0() + v0Frac * (s.getV1() - s.getV0());
        float v1 = s.getV0() + v1Frac * (s.getV1() - s.getV0());
        int n = packNormal(dir);
        int[] data = new int[32];
        putQuadVertex(data, 0, x0, y0, z0, u0, v1, n);
        putQuadVertex(data, 1, x1, y1, z1, u1, v1, n);
        putQuadVertex(data, 2, x2, y2, z2, u1, v0, n);
        putQuadVertex(data, 3, x3, y3, z3, u0, v0, n);
        return new BakedQuad(data, -1, dir, s, false);
    }

    /** Up-facing sub-region quad matching 1.7.10 RenderBlocks.renderFaceYPos UV mapping (x -> u, z -> v). */
    public static BakedQuad flatTopSubQuad(
            TextureAtlasSprite s, float x0, float y, float z0, float x1, float z1) {
        float u0 = s.getU0() + x0 * (s.getU1() - s.getU0());
        float u1 = s.getU0() + x1 * (s.getU1() - s.getU0());
        float v0 = s.getV0() + z0 * (s.getV1() - s.getV0());
        float v1 = s.getV0() + z1 * (s.getV1() - s.getV0());
        int n = packNormal(net.minecraft.core.Direction.UP);
        int[] data = new int[32];
        putQuadVertex(data, 0, x0, y, z0, u0, v0, n);
        putQuadVertex(data, 1, x0, y, z1, u0, v1, n);
        putQuadVertex(data, 2, x1, y, z1, u1, v1, n);
        putQuadVertex(data, 3, x1, y, z0, u1, v0, n);
        return new BakedQuad(data, -1, net.minecraft.core.Direction.UP, s, false);
    }

    private static void putQuadVertex(int[] data, int i, float x, float y, float z,
                                      float u, float v, int normalPacked) {
        int off = i * 8;
        data[off]     = Float.floatToRawIntBits(x);
        data[off + 1] = Float.floatToRawIntBits(y);
        data[off + 2] = Float.floatToRawIntBits(z);
        data[off + 3] = 0xFFFFFFFF;
        data[off + 4] = Float.floatToRawIntBits(u);
        data[off + 5] = Float.floatToRawIntBits(v);
        data[off + 6] = 0;
        data[off + 7] = normalPacked;
    }

    /**
     * {@code getObj} triangles (the raw {@code [x,y,z, u,v, nx,ny,nz] * 3}
     * submesh format) converted to BLOCK-format quads for a Nucleus dynamic
     * part: atlas UV with the V flip {@code renderObjGroup} applies, real
     * per-vertex normals (the part VBO path shades from them), and a nearest
     * cardinal quad direction for the immediate fallback's terrain shade.
     * One quad per triangle with the 4th vertex duplicating the 3rd (the VBO
     * builder drops that degenerate second triangle, exactly like the legacy
     * path's pass-3 duplicate). Positions are offset by (ox, oy, oz).
     */
    public static List<BakedQuad> objGroupQuads(
            List<float[]> triangles, TextureAtlasSprite sprite, float ox, float oy, float oz) {
        if (triangles == null || triangles.isEmpty() || sprite == null) return List.of();
        float u0 = sprite.getU0(), u1 = sprite.getU1();
        float v0 = sprite.getV0(), v1 = sprite.getV1();
        List<BakedQuad> out = new ArrayList<>(triangles.size());
        for (float[] tri : triangles) {
            int[] data = new int[32];
            net.minecraft.core.Direction dir = null;
            for (int pass = 0; pass < 4; pass++) {
                int base = Math.min(pass, 2) * 8;
                float x = tri[base] + ox, y = tri[base + 1] + oy, z = tri[base + 2] + oz;
                float au = u0 + tri[base + 3] * (u1 - u0);
                float av = v0 + (1f - tri[base + 4]) * (v1 - v0); // V flipped
                float nx = tri[base + 5], ny = tri[base + 6], nz = tri[base + 7];
                if (pass == 0) {
                    // Nearest cardinal only as the quad's Direction (the immediate
                    // fallback shades by it); the vertices themselves carry the real
                    // per-vertex normals, so the part VBO path shades slanted faces
                    // (octagonal channel facets) like the original's ObjUtil did.
                    dir = net.minecraft.core.Direction.getNearest(nx, ny, nz);
                }
                putQuadVertex(data, pass, x, y, z, au, av, packNormal(nx, ny, nz));
            }
            out.add(new BakedQuad(data, -1, dir, sprite, false));
        }
        return out;
    }

    // ─── Culling ─────────────────────────────────────────────────────────────

    // RBMKColumnBlockEntity.getRenderBoundingBox() already expands the AABB to cover the
    // full column height, so vanilla frustum culling against that box is correct on its own -
    // forcing shouldRenderOffScreen(true) with a 96-block view distance defeated all culling
    // and made every column in a large reactor render its full geometry every frame regardless
    // of whether it was on-screen or in range, causing severe lag on big reactors. Falling back
    // to the BlockEntityRenderer defaults (frustum-culled, 64-block view distance) fixes that.
}
