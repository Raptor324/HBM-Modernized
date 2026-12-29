package com.hbm_m.client.render.item;

import com.hbm_m.block.machines.MachineStirlingBlock;
import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.client.render.SimpleObjModel;
import com.hbm_m.client.render.implementations.AutosawRenderer;
import com.hbm_m.client.render.implementations.CompressorRenderer;
import com.hbm_m.client.render.implementations.IndustrialTurbineRenderer;
import com.hbm_m.client.render.implementations.LanternRenderer;
import com.hbm_m.client.render.implementations.PumpRenderer;
import com.hbm_m.client.render.implementations.SawmillRenderer;
import com.hbm_m.client.render.implementations.SteamEngineRenderer;
import com.hbm_m.client.render.implementations.StirlingRenderer;
import com.hbm_m.client.render.implementations.ThresherRenderer;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Items animated via system time ({@code System.currentTimeMillis()}) matching original {@code ItemRenderBase}:
 * Stirling gear, sawmill, steam engine, pumps, auto-saw, thresher, compressor, klystron, MHD turbine, torus,
 * industrial turbine, lantern, large radar.
 *
 * <p>Rendered in coordinates of the static item model (same root transform) to preserve display values across contexts;
 * GUI values in {@code item/<id>_anim.json} are calculated from the original inventory matrix chain. Subsequent parts
 * and animations match the original renderer after its initial call.</p>
 */
public class AnimatedMachineItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static AnimatedMachineItemRenderer instance;

    public static AnimatedMachineItemRenderer instance() {
        if (instance == null) instance = new AnimatedMachineItemRenderer();
        return instance;
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, path);
    }

    private static final ResourceLocation STIRLING = rl("textures/block/machine/stirling.png");
    private static final ResourceLocation STIRLING_STEEL = rl("textures/block/machine/stirling_steel.png");
    private static final ResourceLocation STIRLING_CREATIVE = rl("textures/block/machine/stirling_creative.png");
    private static SimpleObjModel KLYSTRON = new SimpleObjModel(rl("models/block/machines/klystron.obj"));
    private static SimpleObjModel MHDT = new SimpleObjModel(rl("models/block/machines/mhdt.obj"));
    private static SimpleObjModel TORUS = new SimpleObjModel(rl("models/block/machines/torus.obj"));
    private static SimpleObjModel RADAR = new SimpleObjModel(rl("models/block/machines/radar.obj"));
    private static SimpleObjModel RADAR_LARGE = new SimpleObjModel(rl("models/block/machines/radar_large.obj"));

    private AnimatedMachineItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        // RBMK crane console is a multiblock item (MultiblockBlockItem -> this renderer) but its icon
        // is drawn by RBMKColumnItemRenderer (1:1 ItemRenderLibrary rbmk_crane_console).
        if ("rbmk_crane_console".equals(id)) {
            RBMKColumnItemRenderer.INSTANCE.renderByItem(stack, ctx, ps, buf, light, overlay);
            return;
        }
        // Turrets: 1:1 ItemRenderLibrary (custom inventory chain, applied prior to display transform)
        if (TurretItemRenderer.handles(id)) {
            TurretItemRenderer.render(id, stack, ctx, ps, buf, light);
            return;
        }
        // Precision assembler: 1:1 RenderPrecAss#getRenderer — корпус + 4 манипулятора renderArm×4
        // (оригинал 1.7.10 штампует руку 4 раза с поворотом 90°, а не рисует OBJ целиком).
        if ("machine_precass".equals(id)) {
            com.hbm_m.client.render.implementations.MachinePrecAssRenderer.renderItem(stack, ctx, ps, buf, light);
            return;
        }
        double time = System.currentTimeMillis();

        ps.pushPose();
        // Display wrapper (ItemTransformHelperCompat.HbmItemDisplayWrapper) suppresses display transforms
        // for builtin/entity models prior to renderByItem -> apply explicitly here in standard ItemRenderer order
        // (T(.5) * display * T(-.5)) so inventory models are properly scaled and oriented.
        net.minecraft.client.resources.model.BakedModel displayModel = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
        boolean leftHand = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        ps.translate(0.5F, 0.5F, 0.5F);
        com.hbm_m.platform.RenderHooks.applyItemTransform(
                com.hbm_m.client.compat.itemtransformhelper.ItemTransformHelperCompat.resolveDisplayTransforms(displayModel,
                        com.hbm_m.client.compat.itemtransformhelper.ItemTransformHelperCompat.unwrapToDelegate(displayModel))
                        .getTransform(ctx), leftHand, ps);
        ps.translate(-0.5F, -0.5F, -0.5F);
        switch (id) {
            case "stirling", "stirling_steel", "stirling_creative" -> {
                // RenderStirling#renderCommonWithStack: cog = damage != 1; texture 0 normal, 1 steel, 2 creative
                boolean cog = !MachineStirlingBlock.isNoCog(stack);
                ResourceLocation tex = id.equals("stirling") ? STIRLING : id.equals("stirling_creative") ? STIRLING_CREATIVE : STIRLING_STEEL;
                ps.translate(0.5, 0, 0.5);
                StirlingRenderer.renderCommon(ps, buf.getBuffer(RenderType.entityCutout(tex)), light,
                        cog ? (float) (time % 3600 * 0.1F) : 0F, cog);
            }
            case "sawmill" -> {
                boolean blade = !(com.hbm_m.platform.StackNbt.has(stack) && com.hbm_m.platform.StackNbt.read(stack).getBoolean(com.hbm_m.block.machines.MachineSawmillBlock.NO_BLADE));
                ps.translate(0.5, 0, 0.5);
                SawmillRenderer.renderCommon(ps, buf.getBuffer(RenderType.entityCutout(SawmillRenderer.TEX)), light,
                        blade ? (float) (time % 3600 * 0.1F) : 0F, blade);
            }
            case "steam_engine" -> {
                ps.translate(0.5, 0, 0.5);
                SteamEngineRenderer.renderCommon(ps, buf.getBuffer(RenderType.entityCutout(SteamEngineRenderer.TEX)), light, time % 3600 * 0.1D);
            }
            case "pump_steam", "pump_electric" -> {
                ps.translate(0.5, 0, 0.5);
                ResourceLocation tex = id.equals("pump_steam") ? PumpRenderer.STEAM_TEX : PumpRenderer.ELECTRIC_TEX;
                PumpRenderer.renderCommon(ps, buf.getBuffer(RenderType.entityCutout(tex)), light, time % 3600 * 0.1F);
            }
            case "autosaw" -> {
                ps.translate(0.5, 0, 0.5);
                AutosawRenderer.renderCommon(ps, buf.getBuffer(RenderType.entityCutout(AutosawRenderer.TEX)), light, 0D, 80D, time % 3600 * 0.1D, 0);
            }
            case "thresher" -> {
                ps.translate(0.5, 0, 0.5);
                ThresherRenderer.renderCommon(ps, buf.getBuffer(RenderType.entityCutout(ThresherRenderer.TEX)), light, 80D, time % 3600 * 0.25D, 0);
            }
            case "compressor" -> {
                ps.translate(0.5, 0, 0.5);
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(CompressorRenderer.TEX));
                CompressorRenderer.MODEL.renderPart("Compressor", ps, vc, light);
                double lift = (time * 0.005) % 9;
                if (lift > 3) lift = 3 - (lift - 3) / 2D;
                ps.pushPose();
                ps.translate(0, -lift, 0);
                CompressorRenderer.MODEL.renderPart("Pump", ps, vc, light);
                ps.popPose();
                ps.pushPose();
                ps.translate(0, 1.5, 0);
                ps.mulPose(Axis.XP.rotationDegrees((float) ((time * 0.25) % 360D)));
                ps.translate(0, -1.5, 0);
                CompressorRenderer.MODEL.renderPart("Fan", ps, vc, light);
                ps.popPose();
            }
            case "klystron", "klystron_creative" -> {
                if (KLYSTRON == null) KLYSTRON = new SimpleObjModel(rl("models/block/machines/klystron.obj"));
                // Root of block model: (0.5, 0, 1.5), 90 degrees
                ps.translate(0.5, 0, 1.5);
                ps.mulPose(Axis.YP.rotationDegrees(90));
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(rl("textures/block/machine/" + id + ".png")));
                KLYSTRON.renderPart("Klystron", ps, vc, light);
                double rot = ((long) time / 10) % 360D;
                ps.translate(0, 2.5, 0);
                ps.mulPose(Axis.XP.rotationDegrees((float) rot));
                ps.translate(0, -2.5, 0);
                KLYSTRON.renderPart("Rotor", ps, vc, light);
            }
            case "mhdt" -> {
                if (MHDT == null) MHDT = new SimpleObjModel(rl("models/block/machines/mhdt.obj"));
                ps.translate(0.5, 0, 0.5);
                ps.mulPose(Axis.YP.rotationDegrees(90));
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(rl("textures/block/machine/mhdt.png")));
                MHDT.renderPart("Turbine", ps, vc, light);
                double rot = ((long) time / 5) % 30D;
                rot -= 15;
                ps.translate(0, 1.5, 0);
                ps.mulPose(Axis.XP.rotationDegrees((float) rot));
                ps.translate(0, -1.5, 0);
                MHDT.renderPart("Coils", ps, vc, light);
            }
            case "torus" -> {
                if (TORUS == null) TORUS = new SimpleObjModel(rl("models/block/machines/torus.obj"));
                ps.translate(0.5, 0, 0.5);
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(rl("textures/block/machine/torus.png")));
                TORUS.renderPart("Torus", ps, vc, light);
                ps.pushPose();
                double rot = ((long) time / 5 % 360);
                ps.mulPose(Axis.YP.rotationDegrees((float) rot));
                TORUS.renderPart("Magnet", ps, vc, light);
                ps.popPose();
            }
            case "industrial_turbine" -> {
                // Root of block model (forge:obj, origin at opposite corner): (0.5, 0, 2.5), 90 degrees
                ps.translate(0.5, 0, 2.5);
                ps.mulPose(Axis.YP.rotationDegrees(90));
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(IndustrialTurbineRenderer.TEX));
                IndustrialTurbineRenderer.MODEL.renderPart("Turbine", ps, vc, light);
                ps.translate(0, 1.5, 0);
                ps.mulPose(Axis.ZP.rotationDegrees(135));
                ps.translate(0, -1.5, 0);
                IndustrialTurbineRenderer.MODEL.renderPart("Gauge", ps, vc, light);
                double rot = ((long) time / 5) % 336D;
                ps.translate(0, 1.5, 0);
                ps.mulPose(Axis.ZN.rotationDegrees((float) rot));
                ps.translate(0, -1.5, 0);
                IndustrialTurbineRenderer.MODEL.renderPart("Flywheel", ps, vc, light);
            }
            case "lantern" -> {
                ps.translate(0.5, 0, 0.5);
                LanternRenderer.LANTERN.renderPart("Lantern", ps, buf.getBuffer(RenderType.entityCutoutNoCull(LanternRenderer.TEX)), light);
                float mult = (float) (Math.sin(time / 200D) / 2 + 0.5) * 0.1F + 0.9F;
                LanternRenderer.LANTERN.renderPartColor("Light", ps, buf.getBuffer(ClientRenderHandler.CustomRenderTypes.SOLID_COLOR_NOCULL), 1F * mult, 1F * mult, 0.7F * mult, 1F);
            }
            case "radar" -> {
                if (RADAR == null) RADAR = new SimpleObjModel(rl("models/block/machines/radar.obj"));
                ps.translate(0.5, 0, 0.5);
                VertexConsumer vcBase = buf.getBuffer(RenderType.entityCutoutNoCull(rl("textures/block/machine/radar_base.png")));
                RADAR.renderPart("Base", ps, vcBase, light);
                ps.mulPose(Axis.YN.rotationDegrees((float) (time % 3600 * 0.1D)));
                ps.translate(-0.125, 0, 0);
                VertexConsumer vcDish = buf.getBuffer(RenderType.entityCutoutNoCull(rl("textures/block/machine/radar_dish.png")));
                RADAR.renderPart("Dish", ps, vcDish, light);
            }
            case "large_radar" -> {
                if (RADAR_LARGE == null) RADAR_LARGE = new SimpleObjModel(rl("models/block/machines/radar_large.obj"));
                ps.translate(0.5, 0, 0.5);
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(rl("textures/block/machine/radar_large.png")));
                RADAR_LARGE.renderPart("Radar", ps, vc, light);
                ps.mulPose(Axis.YN.rotationDegrees((float) (time % 3600 * 0.1D)));
                RADAR_LARGE.renderPart("Dish", ps, vc, light);
            }
            default -> { }
        }
        ps.popPose();
    }
}
