package com.hbm_m.client.render.mob;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.client.render.SimpleObjModel;
import com.hbm_m.entity.mob.EntityMass;
import com.hbm_m.entity.mob.EntityMass.MassFragment;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 1:1 port of {@code com.hbm.render.entity.mob.RenderMass} (1.7.10).
 */
public class MassRenderer extends EntityRenderer<EntityMass> {

    public static final SimpleObjModel MODEL = new SimpleObjModel(
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "models/mobs/mass.obj"));
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID,
            "textures/entity/mass.png");

    public MassRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowStrength = 0.0F;
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(@NotNull EntityMass entity, float entityYaw, float partialTick,
            @NotNull PoseStack ps, @NotNull MultiBufferSource buffers, int light) {
        ps.pushPose();
        ps.translate(0.0D, 1.5D, 0.0D);

        var vc = buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(entity)));
        float scale = 0.75F;

        for (MassFragment frag : entity.frags) {
            ps.pushPose();

            double posX = frag.prevX + (frag.posX - frag.prevX) * partialTick;
            double posY = frag.prevY + (frag.posY - frag.prevY) * partialTick;
            double posZ = frag.prevZ + (frag.posZ - frag.prevZ) * partialTick;
            ps.translate(posX, posY, posZ);

            float yaw = (float) (frag.prevYaw + (frag.yaw - frag.prevYaw) * partialTick);
            float pitch = (float) (frag.prevPitch + (frag.pitch - frag.prevPitch) * partialTick);
            float roll = (float) (frag.prevRoll + (frag.roll - frag.prevRoll) * partialTick);

            ps.mulPose(Axis.ZP.rotationDegrees(pitch));
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.mulPose(Axis.XP.rotationDegrees(roll));

            ps.scale(scale, scale, scale);
            MODEL.renderPartEntity(frag.type.model, ps, vc, light, OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
            ps.popPose();
        }

        ps.popPose();
        super.render(entity, entityYaw, partialTick, ps, buffers, light);
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull EntityMass entity) {
        return TEXTURE;
    }
}
