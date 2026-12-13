package com.hbm_m.client.render.implementations;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.machines.DummyableMachineBlock;
import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity;
import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity.SoyuzStatus;
import com.hbm_m.client.model.SoyuzRocketBakedModel;
import com.hbm_m.client.render.MeshRenderCache;
import com.hbm_m.client.render.SimpleObjModel;
import com.hbm_m.client.render.SingleMeshVboRenderer;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 1:1 {@code RenderLaunchpadSoyuz}: Rampe mit fuenf Turmstreben, Transportwagen auf 16 Raedern (kippt am
 * Prellbock), Rotor mit Halterung und die Soyuz-Rakete. Die Rakete steht waehrend des Countdowns fest auf der
 * Rampe und faehrt sonst mit Wagen und Rotor mit.
 */
public class LaunchpadSoyuzRenderer implements com.hbm_m.client.render.HbmBerBounds<LaunchpadSoyuzBlockEntity> {

    public static final SimpleObjModel MODEL = new SimpleObjModel(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "models/machines/launchpad_soyuz.obj"));
    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/models/machines/launchpad_soyuz.png");
    private static final ResourceLocation ROCKET_MODEL_ID = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/deco_soyuz_rocket");

    private static final double[] WHEELS_FORWARD = { 17D, 19D, 29D, 31D };
    private static final double[] WHEELS_SIDE = { 6.75D, 5.25D, -5.25D, -6.75D };

    public LaunchpadSoyuzRenderer(BlockEntityRendererProvider.Context ctx) { }

    @Override
    public void render(LaunchpadSoyuzBlockEntity pad, float interp, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        ps.pushPose();
        ps.translate(0.5D, 0D, 0.5D);

        // Original: Metadaten 2/4/3/5 -> 90/180/270/0 Grad
        float rotation = switch (pad.getBlockState().getValue(DummyableMachineBlock.FACING)) {
            case NORTH -> 90F;
            case WEST -> 180F;
            case SOUTH -> 270F;
            default -> 0F;
        };
        ps.mulPose(Axis.YP.rotationDegrees(rotation));
        ps.translate(-4, 0, -4);

        float rotor = Mth.clamp(pad.getInterpPos(LaunchpadSoyuzBlockEntity.INDEX_ROTOR, interp) * -180F + 180F, 0F, 180F);
        float carriage = Mth.clamp(pad.getInterpPos(LaunchpadSoyuzBlockEntity.INDEX_CARRIAGE, interp) * -19.5F + 19.5F, 0F, 19.5F);
        float wheels = (float) (carriage * 360D / Math.PI);
        float tilt = pad.getInterpPos(LaunchpadSoyuzBlockEntity.INDEX_TILT, interp);

        boolean renderSoyuz = pad.loadedType >= 0 && pad.soyuzStatus != SoyuzStatus.ABSENT;
        boolean lockSoyuz = pad.soyuzStatus == SoyuzStatus.LAUNCHING;

        if (renderSoyuz && lockSoyuz) {
            ps.pushPose();
            ps.translate(0, 4, 0);
            ps.mulPose(Axis.YP.rotationDegrees(-rotation));
            renderRocket(pad, ps, buf, light);
            ps.popPose();
        }

        VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(TEX));
        MODEL.renderPart("Launchpad", ps, vc, light);

        for (int i = 1; i <= 5; i++) {
            ps.pushPose();
            float ext = i == 5 ? 3F : 4.5F;
            float strut = Mth.clamp(pad.getInterpPos(i - 1, interp) * -ext + ext, 0F, ext);
            ps.translate(0, 0, strut);
            MODEL.renderPart("Strut" + i, ps, vc, light);
            ps.popPose();
        }

        ps.pushPose();
        ps.translate(0, 0, -carriage);

        ps.translate(0, 1.5, -32);
        ps.mulPose(Axis.XP.rotationDegrees(-tilt));
        ps.translate(0, -1.5, 32);

        MODEL.renderPart("Carriage", ps, vc, light);

        for (int i = 1; i <= 4; i++) for (int j = 1; j <= 4; j++) {
            ps.pushPose();
            double v0 = WHEELS_FORWARD[i - 1];
            double v1 = WHEELS_SIDE[j - 1];
            ps.translate(v1, 0, -v0);
            ps.mulPose(Axis.YP.rotationDegrees(wheels * (j % 2 == 0 ? -1 : 1)));
            ps.translate(-v1, 0, v0);
            MODEL.renderPart("Wheel_" + i + "_" + j, ps, vc, light);
            ps.popPose();
        }

        ps.translate(0, 24.5, -18);
        ps.mulPose(Axis.XP.rotationDegrees(-rotor));
        ps.translate(0, -24.5, 18);

        MODEL.renderPart("Rotor", ps, vc, light);

        ps.translate(0, 24.5, -6);
        ps.mulPose(Axis.XP.rotationDegrees(rotor));
        ps.translate(0, -24.5, 6);

        MODEL.renderPart("Mount", ps, vc, light);

        if (renderSoyuz && !lockSoyuz) {
            ps.translate(0, 4, 0);
            ps.mulPose(Axis.YP.rotationDegrees(-rotation));
            renderRocket(pad, ps, buf, light);
        }
        ps.popPose();

        ps.popPose();
    }

    /** Original {@code SoyuzPronter.prontSoyuz}: dieselbe Rakete wie {@code deco_soyuz_rocket} und der fliegende {@code SoyuzEntity}. */
    private static void renderRocket(LaunchpadSoyuzBlockEntity pad, PoseStack ps, MultiBufferSource buf, int light) {
        BakedModel part = rocketPart();
        if (part == null) return;
        SingleMeshVboRenderer renderer = MeshRenderCache.getOrCreateRenderer("soyuz_entity", "Rocket", part);
        if (renderer == null) return;
        renderer.render(ps, light, pad.getBlockPos(), null, buf);
    }

    @Nullable
    private static BakedModel rocketPart() {
        var modelManager = Minecraft.getInstance().getModelManager();
        BakedModel model = com.hbm_m.platform.LoaderHooks.getModel(modelManager, ROCKET_MODEL_ID);
        if (model == null || model == modelManager.getMissingModel()) return null;
        if (!(model instanceof SoyuzRocketBakedModel rocketModel)) return null;
        return rocketModel.getPart(SoyuzRocketBakedModel.ROCKET);
    }

    @Override public boolean shouldRenderOffScreen(LaunchpadSoyuzBlockEntity be) { return true; }
    @Override public int getViewDistance() { return 256; }
}
