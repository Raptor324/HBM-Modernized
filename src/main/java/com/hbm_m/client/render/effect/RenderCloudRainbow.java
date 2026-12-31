package com.hbm_m.client.render.effect;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.entity.effect.EntityCloudFleijaRainbow;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/**
 * 1:1 port of {@code RenderCloudRainbow}: sphere scaled by entity age with randomized RGB per frame,
 * surrounded by five additive shells (0.6 to 1.0 scale).
 */
public class RenderCloudRainbow extends EntityRenderer<EntityCloudFleijaRainbow> {

    public RenderCloudRainbow(EntityRendererProvider.Context context) {
        super(context);
    }

    private static float c(RandomSource rand) {
        return rand.nextInt(0x100) / 255F;
    }

    @Override
    public void render(@NotNull EntityCloudFleijaRainbow cloud, float yaw, float partialTick, PoseStack ps, MultiBufferSource buffers, int light) {
        // Rendered seamlessly from 0 m to multi-km by FleijaCloudNT in ParticleEngineNT / LongRangePipeline.
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull EntityCloudFleijaRainbow entity) {
        return null;
    }

    @Override
    public boolean shouldRender(@NotNull EntityCloudFleijaRainbow entity, @NotNull Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }
}
