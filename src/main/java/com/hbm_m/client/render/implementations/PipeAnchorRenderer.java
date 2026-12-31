package com.hbm_m.client.render.implementations;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

import com.hbm_m.api.fluids.HbmFluidRegistry;
import com.hbm_m.api.fluids.IPipelineBase;
import com.hbm_m.blockentity.network.PipeAnchorBlockEntity;
import com.hbm_m.client.render.HbmBerBounds;
import com.hbm_m.client.render.SimpleObjModel;
import com.hbm_m.client.render.culling.OcclusionCullingHelper;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 1:1 port of {@code RenderPipeAnchor}: anchor rotated to attachment side, with cable/pipe (tinted
 * toward fluid color) emitted only from the dominant anchor.
 *
 * <p>Caches per-anchor segment poses/colors (invalidated only by connection list, fluid, or peer
 * chunk load state) and applies frustum/occlusion culling instead of infinite render bounds.
 */
public class PipeAnchorRenderer<T extends BlockEntity & IPipelineBase> implements HbmBerBounds<T> {

    public static final SimpleObjModel MODEL = new SimpleObjModel(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "models/network/pipe_anchor.obj"));
    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/block/pipe_anchor_model.png");
    public static final ResourceLocation TEX_EXHAUST = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/block/pipe_anchor_exhaust_model.png");
    public static final ResourceLocation TEX_PNEUMATIC = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/block/pipe_anchor_pneumatic_model.png");

    private final ResourceLocation texture;

    public PipeAnchorRenderer(BlockEntityRendererProvider.Context ctx) { this(ctx, TEX); }

    public PipeAnchorRenderer(BlockEntityRendererProvider.Context ctx, ResourceLocation texture) { this.texture = texture; }

    /** Rendered span: precomputed pose, tint, and world-space AABB for frustum culling. */
    private static final class Segment {
        final float rotY, rotX;
        final double length;
        final float r, g, b;
        final AABB bounds;

        Segment(float rotY, float rotX, double length, float r, float g, float b, AABB bounds) {
            this.rotY = rotY; this.rotX = rotX;
            this.length = length; this.r = r; this.g = g; this.b = b; this.bounds = bounds;
        }
    }

    private static final BlockPos[] NO_CONNECTIONS = {};
    private static final boolean[] NO_RESOLVED = {};

    private static final class SegmentCache {
        BlockPos[] connections = NO_CONNECTIONS;
        boolean[] resolved = NO_RESOLVED; // Peer loaded + same network (dominance resolved on rebuild)
        Fluid fluid;
        final List<Segment> segments = new ArrayList<>();
    }

    private final WeakHashMap<T, SegmentCache> caches = new WeakHashMap<>();

    @Override
    public void render(T te, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(texture));
        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);

        AABB bodyBounds = bodyBounds(te.getBlockPos());
        // Always frustum-cull; occlusion culling is CPU-only and cached per anchor by the helper.
        if (OcclusionCullingHelper.passesFrustum(bodyBounds) && OcclusionCullingHelper.shouldRender(te, bodyBounds)) {
            ps.pushPose();
            switch (te.getBlockState().getValue(BlockStateProperties.FACING)) {
                case DOWN -> ps.mulPose(Axis.XP.rotationDegrees(180));
                case UP -> { }
                case NORTH -> { ps.mulPose(Axis.XP.rotationDegrees(90)); ps.mulPose(Axis.ZP.rotationDegrees(180)); }
                case SOUTH -> ps.mulPose(Axis.XP.rotationDegrees(90));
                case WEST -> { ps.mulPose(Axis.XP.rotationDegrees(90)); ps.mulPose(Axis.ZP.rotationDegrees(90)); }
                case EAST -> { ps.mulPose(Axis.XP.rotationDegrees(90)); ps.mulPose(Axis.ZP.rotationDegrees(270)); }
            }
            ps.translate(0, -0.5F, 0);
            MODEL.renderPart("Anchor", ps, vc, light);
            ps.popPose();
        }

        SegmentCache cache = caches.computeIfAbsent(te, k -> new SegmentCache());
        if (!matches(te, cache)) rebuild(te, cache);

        for (Segment s : cache.segments) {
            // Frustum only: an occlusion query keyed by the anchor's BlockPos would collide with the
            // anchor body's test (same BlockPos, different AABB -> stale cached visibility).
            if (!OcclusionCullingHelper.passesFrustum(s.bounds)) continue;

            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(s.rotY));
            ps.mulPose(Axis.XP.rotationDegrees(s.rotX));

            ps.pushPose();
            ps.scale(1, (float) s.length, 1);
            ps.translate(0, -0.5, 0);
            MODEL.renderPartTinted("Pipe", ps, vc, light, s.r, s.g, s.b);
            ps.popPose();

            ps.pushPose();
            ps.translate(0, s.length / 2D - 1.5, 0);
            MODEL.renderPart("Ring", ps, vc, light);
            ps.popPose();

            ps.popPose();
        }
        ps.popPose();
    }

    /** Checks whether cached geometry is still valid for the current connections, peer state, and fluid. */
    private boolean matches(T te, SegmentCache cache) {
        List<BlockPos> con = te.getConnected();
        if (cache.connections.length != con.size() || cache.fluid != te.getPipelineFluid()) return false;
        var level = te.getLevel();
        for (int i = 0; i < con.size(); i++) {
            BlockPos p = con.get(i);
            if (!cache.connections[i].equals(p)) return false;
            BlockEntity tile = level == null ? null : level.getBlockEntity(p);
            boolean ok = tile instanceof IPipelineBase ip && ip.getNetworkType() == te.getNetworkType();
            if (ok != cache.resolved[i]) return false;
        }
        return true;
    }

    private void rebuild(T te, SegmentCache cache) {
        List<BlockPos> con = te.getConnected();
        cache.connections = con.toArray(new BlockPos[0]);
        cache.resolved = new boolean[con.size()];
        cache.fluid = te.getPipelineFluid();
        var level = te.getLevel();
        cache.segments.clear();

        for (int i = 0; i < con.size(); i++) {
            BlockPos p = con.get(i);
            BlockEntity tile = level == null ? null : level.getBlockEntity(p);
            if (!(tile instanceof IPipelineBase other) || other.getNetworkType() != te.getNetworkType()) {
                cache.resolved[i] = false;
                continue;
            }
            cache.resolved[i] = true;
            Vec3 a = te.getConnectionPoint(), b = other.getConnectionPoint();
            if (!isDominant(a, b)) continue;
            double dX = b.x - a.x, dY = b.y - a.y, dZ = b.z - a.z;
            double hyp = Math.sqrt(dX * dX + dZ * dZ);
            float rotY = (float) Math.toDegrees(Math.atan2(dX, dZ));
            float rotX = (float) (90 - Math.toDegrees(Math.atan2(dY, hyp)));
            double length = Math.sqrt(dX * dX + dY * dY + dZ * dZ);

            // Legacy: only fluid pipe anchors tint the span; all other anchor types stay white
            Fluid f = te instanceof PipeAnchorBlockEntity fa ? (fa.getFluidType() == Fluids.EMPTY ? ModFluids.NONE.getSource() : fa.getFluidType()) : null;
            int c = f == null ? 0xFFFFFF : HbmFluidRegistry.getTintColor(f);
            float r = (c >> 16 & 255) / 255F, g = (c >> 8 & 255) / 255F, bl = (c & 255) / 255F;
            if (f != null) {
                r = (float) (r + (1 - r) * 0.25D);
                g = (float) (g + (1 - g) * 0.25D);
                bl = (float) (bl + (1 - bl) * 0.25D);
            }
            cache.segments.add(new Segment(rotY, rotX, length, r, g, bl,
                    new AABB(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z),
                             Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)).inflate(0.75)));
        }
    }

    private static AABB bodyBounds(BlockPos pos) {
        // Anchor body protrudes slightly outside its block when rotated; keep bounds generous yet local.
        return new AABB(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1,
                        pos.getX() + 2, pos.getY() + 2, pos.getZ() + 2);
    }

    /** {@code isDominant}: ensures only one endpoint of a connected pair draws the span. */
    public static boolean isDominant(Vec3 first, Vec3 second) {
        if (first.x < second.x) return true;
        if (first.x > second.x) return false;
        if (first.y < second.y) return true;
        if (first.y > second.y) return false;
        if (first.z < second.z) return true;
        return false;
    }

    @Override public boolean shouldRenderOffScreen(T te) { return true; }
    @Override public int getViewDistance() { return 256; }
}
