package com.hbm_m.client.render.effect;

import com.hbm_m.client.render.SimpleObjModel;
import com.hbm_m.entity.projectile.CogEntity;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * 1:1 port of {@code RenderSawblade}: renders the {@code Blade} part from {@code sawmill.obj},
 * oriented by facing and spinning by system time while in flight.
 */
public class SawbladeRenderer extends EntityRenderer<CogEntity> {

    public static final SimpleObjModel MODEL = new SimpleObjModel(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "models/block/machines/sawmill.obj"));
    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/block/machine/sawmill.png");

    public SawbladeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(CogEntity cog, float yaw, float partialTick, PoseStack ps, MultiBufferSource buffer, int light) {
        ps.pushPose();

        int orientation = cog.getOrientation();
        switch (orientation % 6) {
            case 3 -> ps.mulPose(Axis.YP.rotationDegrees(0));
            case 5 -> ps.mulPose(Axis.YP.rotationDegrees(90));
            case 2 -> ps.mulPose(Axis.YP.rotationDegrees(180));
            case 4 -> ps.mulPose(Axis.YP.rotationDegrees(270));
            default -> { }
        }

        ps.translate(0, 0, -1);

        if (orientation < 6) {
            ps.mulPose(Axis.ZN.rotationDegrees((float) (System.currentTimeMillis() % (360 * 5) / 3D)));
        }

        ps.translate(0, -1.375, 0);
        MODEL.renderPart("Blade", ps, buffer.getBuffer(RenderType.entityCutout(getTextureLocation(cog))), light);
        ps.popPose();
        super.render(cog, yaw, partialTick, ps, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(CogEntity cog) {
        return TEX;
    }
}
