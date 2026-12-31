package com.hbm_m.client.render.implementations;

import com.hbm_m.blockentity.machines.MachineRadarBlockEntity;
import com.hbm_m.blockentity.machines.MachineRadarScreenBlockEntity;
import com.hbm_m.platform.RenderHooks;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * BER for the radar screen (port of {@code RenderRadarScreen} from 1.7.10).
 *
 * <p>Draws:
 * <ol>
 *   <li>BODY - 2x2x1 OBJ frame (port of {@code ResourceManager.radar_screen.renderAll()}),
 *       taken from {@link MachineRadarScreenBakedModel} (part {@code Plane}) and rendered
 *       via a VertexConsumer at the controller position with FACING rotation.</li>
 *   <li>OVERLAY - on the front face:
 *       <ul>
 *         <li>linked to a radar - moving green sweep bar + target blips
 *             (UVs as in the GUI: 216/256, blipLevel*8);</li>
 *         <li>not linked - static "noise" from the gui_radar_nt texture.</li>
 *       </ul></li>
 * </ol>
 *
 * <p>The block uses {@code RenderShape.INVISIBLE}, so the vanilla block model is
 * not drawn - the BER draws the whole body.
 */

@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
public class MachineRadarScreenRenderer implements com.hbm_m.client.render.HbmBerBounds<MachineRadarScreenBlockEntity> {

    private static final ResourceLocation RADAR_TEX =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/machine/gui_radar_nt.png");

    private static final RandomSource RAND = RandomSource.create(42L);
    private static final int MAX_MAP_CACHE = 32;

    private static final class ScreenMapCache {
        DynamicTexture texture;
        ResourceLocation location;
        int entityIdentity;
        int lastRevision = -1;
    }

    private static final java.util.Map<net.minecraft.core.BlockPos, ScreenMapCache> MAP_CACHE =
            new java.util.LinkedHashMap<>(16, 0.75F, true);

    static {
        com.hbm_m.client.render.cache.RenderCacheManager.register(reason -> {
            var tm = Minecraft.getInstance().getTextureManager();
            for (ScreenMapCache cache : MAP_CACHE.values()) {
                if (cache.location != null) {
                    tm.release(cache.location);
                }
            }
            MAP_CACHE.clear();
        });
    }

    public MachineRadarScreenRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(MachineRadarScreenBlockEntity screen, float partialTick, PoseStack pose,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        // 1. BODY - OBJ frame (port of ResourceManager.radar_screen.renderAll()).
        // radar_screen.json has origin:corner rotation [0, 90, 0], which NMeshPartBakedModel.rebaseCenterToCorner
        // wraps around (0.5, 0.5, 0.5): (x, y, z) -> (z, y, 1 - x). Translating by (0.5, 0, 0.5) centers the
        // controller cell, and translating the body by (0, 0, -1) compensates for the +1 Z shift from rebasing
        // so the 2x2x1 body aligns with both MultiblockStructureHelper and the overlay.
        pose.pushPose();
        pose.translate(0.5D, 0.0D, 0.5D);
        applyFacingRotation(screen.getBlockState(), pose);
        // Draw body into a private immediate buffer and flush immediately so depth is ALWAYS written
        // before the overlay draws (even when bufferSource is wrapped by Iris/OutlineBufferSource).
        MultiBufferSource.BufferSource bodyImmediate = RenderHooks.PrivateBuffer.RADAR_BODY.get();
        pose.pushPose();
        pose.translate(0.0D, 0.0D, -1.0D);
        renderBody(pose, bodyImmediate, packedLight, packedOverlay, screen.getBlockState());
        pose.popPose();
        bodyImmediate.endBatch();

        long time = screen.getLevel() != null ? screen.getLevel().getGameTime() : 0L;

        // Overlay coords (x = 0.38, z = -0.375..1.375) are in unrotated radar_screen.obj space;
        // rotate 90 deg around corner (0, 0, 0) to match radar_screen.json's baked transform.
        pose.pushPose();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90F));

        // 1.7.10 RenderRadarScreen disables GL_CULL_FACE because overlay quads face -X in obj space.
        // Enable depth test unconditionally (including renderNoise) so the screen never shines through the body.
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try {
            if (screen.linked || screen.showMap || !screen.entries.isEmpty()) {
                RenderSystem.depthMask(false);
                try {
                    if (screen.showMap) {
                        renderHeightMap(screen, pose);
                    }
                    renderSweep(pose, time, partialTick);
                    renderBlips(screen, pose, bufferSource);
                } finally {
                    RenderSystem.depthMask(true);
                }
            } else {
                renderNoise(pose, bufferSource, time);
            }
        } finally {
            RenderSystem.enableCull();
            pose.popPose();
        }
        pose.popPose();
    }

    /**
     * Renders the OBJ body (the {@code forge:obj} model from {@code radar_screen.json}).
     * Port of {@code bindTexture(radar_screen_tex); radar_screen.renderAll();} -
     * geometry and UVs are baked into a standard BakedModel; render all quads.
     */
    private void renderBody(PoseStack pose, MultiBufferSource bufferSource,
                            int packedLight, int packedOverlay, BlockState state) {
        BlockState northState = state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getBlock().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH)
                : state;
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(northState);
        model = com.hbm_m.client.render.AbstractPartBasedRenderer.unwrapFabricForwardingModels(model);
        if (model == null) {
            return;
        }
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.cutout());
        PoseStack.Pose matrix = pose.last();
        for (Direction dir : Direction.values()) {
            List<BakedQuad> quads = model.getQuads(null, dir, RAND);
            if (quads == null || quads.isEmpty()) {
                continue;
            }
            for (BakedQuad quad : quads) {
                putQuad(consumer, matrix, quad, packedLight, packedOverlay);
            }
        }
        List<BakedQuad> general = model.getQuads(null, null, RAND);
        if (general != null) {
            for (BakedQuad quad : general) {
                putQuad(consumer, matrix, quad, packedLight, packedOverlay);
            }
        }
    }

    private static void putQuad(VertexConsumer consumer, PoseStack.Pose matrix, BakedQuad quad,
                                int packedLight, int packedOverlay) {
        RenderHooks.putBulkData(consumer, matrix, quad, 1F, 1F, 1F, 1F, packedLight, packedOverlay, false);
    }

    private void renderHeightMap(MachineRadarScreenBlockEntity screen, PoseStack pose) {
        if (screen.heightMap == null || screen.heightMap.length < MachineRadarBlockEntity.MAP_LENGTH) {
            return;
        }
        net.minecraft.core.BlockPos key = screen.getBlockPos();
        ScreenMapCache cache = MAP_CACHE.get(key);
        if (cache == null) {
            if (MAP_CACHE.size() >= MAX_MAP_CACHE) {
                var it = MAP_CACHE.entrySet().iterator();
                if (it.hasNext()) {
                    ScreenMapCache oldest = it.next().getValue();
                    if (oldest.location != null) {
                        Minecraft.getInstance().getTextureManager().release(oldest.location);
                    }
                    it.remove();
                }
            }
            cache = new ScreenMapCache();
            cache.texture = new DynamicTexture(new NativeImage(
                    MachineRadarBlockEntity.MAP_DIM, MachineRadarBlockEntity.MAP_DIM, true));
            String texKey = "hbm_m_radar_screen_map_" + Long.toHexString(key.asLong());
            //? if <26.1 {
            cache.location = Minecraft.getInstance().getTextureManager().register(texKey, cache.texture);
            //?} else {
            /*cache.location = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "dynamic/" + texKey);
            Minecraft.getInstance().getTextureManager().register(cache.location, cache.texture);
            *///?}
            MAP_CACHE.put(key, cache);
        }

        int identity = System.identityHashCode(screen);
        if (cache.entityIdentity != identity || cache.lastRevision != screen.mapRevision) {
            NativeImage image = cache.texture.getPixels();
            for (int i = 0; i < MachineRadarBlockEntity.MAP_LENGTH; i++) {
                int height = Byte.toUnsignedInt(screen.heightMap[i]);
                int mapX = i % MachineRadarBlockEntity.MAP_DIM;
                int mapZ = i / MachineRadarBlockEntity.MAP_DIM;
                if (height == 0) {
                    image.setPixelRGBA(mapX, mapZ, 0x00000000);
                } else {
                    int green = net.minecraft.util.Mth.clamp((height - 50) * 255 / 78, 0, 255);
                    image.setPixelRGBA(mapX, mapZ, 0xFF000000 | green << 8);
                }
            }
            cache.texture.upload();
            cache.entityIdentity = identity;
            cache.lastRevision = screen.mapRevision;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShaderTexture(0, cache.location);

        org.joml.Matrix4f matrix = pose.last().pose();
        BufferBuilder buffer = RenderHooks.beginTesselator(Tesselator.getInstance(), VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float x = 0.381F;
        float yTop = 1.875F;
        float yBottom = 0.125F;
        float zLeft = -0.375F;
        float zRight = 1.375F;
        
        RenderHooks.vertexPosTexColor(buffer, matrix, x, yTop, zRight, 0F, 0F, 255, 255, 255, 255);
        RenderHooks.vertexPosTexColor(buffer, matrix, x, yTop, zLeft, 1F, 0F, 255, 255, 255, 255);
        RenderHooks.vertexPosTexColor(buffer, matrix, x, yBottom, zLeft, 1F, 1F, 255, 255, 255, 255);
        RenderHooks.vertexPosTexColor(buffer, matrix, x, yBottom, zRight, 0F, 1F, 255, 255, 255, 255);
        
        RenderHooks.drawWithShader(buffer);
        RenderSystem.disableBlend();
    }

    private void renderSweep(PoseStack pose, long time, float partialTick) {
        double offset = ((time % 56) + partialTick) / 30D;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        org.joml.Matrix4f matrix = pose.last().pose();
        
        float x = 0.38F;
        float yTop = (float) (2D - offset);
        float yBottom = (float) (2D - offset - 0.125D);

        BufferBuilder buffer = RenderHooks.beginTesselator(Tesselator.getInstance(), VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        RenderHooks.vertexColor(buffer, matrix, x, yTop, 1.375F, 0, 255, 0, 0);
        RenderHooks.vertexColor(buffer, matrix, x, yTop, -0.375F, 0, 255, 0, 0);
        RenderHooks.vertexColor(buffer, matrix, x, yBottom, -0.375F, 0, 255, 0, 50);
        RenderHooks.vertexColor(buffer, matrix, x, yBottom, 1.375F, 0, 255, 0, 50);

        RenderHooks.drawWithShader(buffer);
        RenderSystem.disableBlend();
    }

    private void renderBlips(MachineRadarScreenBlockEntity screen, PoseStack pose, MultiBufferSource bufferSource) {
        if (screen.entries.isEmpty() || screen.range <= 0) {
            return;
        }
        bindRadarTexture();
        org.joml.Matrix4f matrix = pose.last().pose();
        BufferBuilder buffer = RenderHooks.beginTesselator(Tesselator.getInstance(), VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

        float x = 0.38F;
        double denom = screen.range + 1;
        double size = 0.0625D;

        for (int[] e : screen.entries) {
            if (e == null || e.length < 5) continue;
            double sX = (e[0] - screen.refX) / denom * 0.875D;
            double sZ = (e[2] - screen.refZ) / denom * 0.875D;
            int blip = Math.max(0, e[4]);
            float u0 = 216F / 256F;
            float u1 = 224F / 256F;
            float v0 = blip * 8F / 256F;
            float v1 = (blip * 8F + 8F) / 256F;

            float cy = (float) (1D - sZ);
            float cz = (float) (0.5D - sX);
            RenderHooks.vertexPosTexColor(buffer, matrix, x, cy + (float) size, cz + (float) size, u0, v1, 255, 255, 255, 255);
            RenderHooks.vertexPosTexColor(buffer, matrix, x, cy + (float) size, cz - (float) size, u1, v1, 255, 255, 255, 255);
            RenderHooks.vertexPosTexColor(buffer, matrix, x, cy - (float) size, cz - (float) size, u1, v0, 255, 255, 255, 255);
            RenderHooks.vertexPosTexColor(buffer, matrix, x, cy - (float) size, cz + (float) size, u0, v0, 255, 255, 255, 255);
        }
        RenderHooks.drawWithShader(buffer);
    }

    private void renderNoise(PoseStack pose, MultiBufferSource bufferSource, long time) {
        bindRadarTexture();
        org.joml.Matrix4f matrix = pose.last().pose();
        int offset = 118 + RAND.nextInt(81);
        float u0 = 216F / 256F;
        float u1 = 256F / 256F;
        float v0 = offset / 256F;
        float v1 = (offset + 40F) / 256F;
        float x = 0.38F;
        
        BufferBuilder buffer = RenderHooks.beginTesselator(Tesselator.getInstance(), VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        RenderHooks.vertexPosTexColor(buffer, matrix, x, 1.875F, 1.375F, u0, v1, 255, 255, 255, 255);
        RenderHooks.vertexPosTexColor(buffer, matrix, x, 1.875F, -0.375F, u1, v1, 255, 255, 255, 255);
        RenderHooks.vertexPosTexColor(buffer, matrix, x, 0.125F, -0.375F, u1, v0, 255, 255, 255, 255);
        RenderHooks.vertexPosTexColor(buffer, matrix, x, 0.125F, 1.375F, u0, v0, 255, 255, 255, 255);
        RenderHooks.drawWithShader(buffer);
    }

    private static void bindRadarTexture() {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShaderTexture(0, RADAR_TEX);
    }

    private static void applyFacingRotation(BlockState state, PoseStack pose) {
        if (!state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return;
        }
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        float rot = switch (facing) {
            case SOUTH -> 180F;
            case EAST -> 270F;
            case WEST -> 90F;
            default -> 0F;
        };
        if (rot != 0F) {
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(rot));
        }
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public boolean shouldRenderOffScreen(MachineRadarScreenBlockEntity be) {
        return true;
    }
}