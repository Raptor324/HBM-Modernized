package com.hbm_m.client.render.effect;

import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.entity.effect.EntityCloudFleija;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
/**
 * Port of {@code com.hbm.render.entity.effect.RenderCloudFleija} - textureless sphere with additive blending.
 */
public class RenderCloudFleija extends EntityRenderer<EntityCloudFleija> {

    public RenderCloudFleija(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EntityCloudFleija cloud, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        // Rendered seamlessly from 0 m to multi-km by FleijaCloudNT in ParticleEngineNT / LongRangePipeline
        // (supports Distant Horizons / Voxy depth occlusion, Iris/Oculus, and non-LOD virtualization).
    }

    @Override
    public ResourceLocation getTextureLocation(EntityCloudFleija entity) {
        return null;
    }

    @Override
    public boolean shouldRender(EntityCloudFleija entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    protected int getBlockLightLevel(EntityCloudFleija entity, net.minecraft.core.BlockPos pos) {
        return 15;
    }
}
