package com.hbm_m.powerarmor.overlay;

import org.joml.Matrix4f;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.powerarmor.PowerArmorClientState;
import com.hbm_m.powerarmor.ModPowerArmorItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.Mod;
//?} else {
/*import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.fml.common.EventBusSubscriber;
*///?}

@OnlyIn(Dist.CLIENT)
//? if forge {
@Mod.EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
//?} else {
/*@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
*///?}
public class VATSRenderHandler {

    @SubscribeEvent
    //? if <26.1 {
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
    //?} else {
    /*public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        // 26.x: das Event trägt nur den Render-State; die Entity hängt LegacyLivingLayer an.
        LivingEntity entity = event.getRenderState().getRenderData(com.hbm_m.platform.legacy.client.entity.LegacyLivingLayer.ENTITY);
        if (entity == null) return;
    *///?}

        if (com.hbm_m.client.render.shader.RawThermalVision.isCollectingEntities()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        LocalPlayer player = mc.player;
        if (player == null || entity == player || entity.isInvisibleTo(player) || entity.isVehicle()) return;

        // VATS должен быть активен
        if (!PowerArmorClientState.isVATSActive()) return;

        // Игрок должен носить FSB броню с VATS (как у тебя в логике)
        if (!ModPowerArmorItem.hasFSBArmor(player)) return;

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof com.hbm_m.powerarmor.ModArmorFSB armorItem) || !armorItem.vats) return;

        // В радиусе
        int chunks = ModClothConfig.get().vatsRenderDistanceChunks;

        double maxDistBlocks = chunks * 16.0D;
        double maxDistSqr = maxDistBlocks * maxDistBlocks;

        if (player.distanceToSqr(entity) > maxDistSqr) return;

        // Считаем заполнение (1 полоска = 1 HP)
        float maxHp = entity.getMaxHealth();
        if (maxHp <= 0.0F) return;

        int segments = Math.min(100, Math.max(1, Mth.ceil(maxHp))); // сколько хп, столько и полосок (округление вверх, макс. 100)
        float hp = Mth.clamp(entity.getHealth(), 0.0F, maxHp);

        // сколько "полных" HP осталось -> столько красных полосок (пропорционально для >100 HP)
        int filled = Mth.clamp(Mth.ceil(hp * segments / maxHp), 0, segments);

        // Рисуем над головой как nameplate
        PoseStack ps = event.getPoseStack();
        ps.pushPose();

        ps.translate(0.0D, entity.getBbHeight() + 0.6D, 0.0D);
        ps.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        com.hbm_m.platform.RenderHooks.scaleBillboardText(ps, 0.025F);

        Matrix4f mat = ps.last().pose();
        //? if <26.1 {
        boolean seeThrough = false;
        if (ModClothConfig.get().graphicEffects.thermalRenderMode == ModClothConfig.ThermalRenderMode.ORIGINAL_FALLBACK) {
            ItemStack chestVats = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
            if (chestVats.getItem() instanceof com.hbm_m.powerarmor.ModArmorFSB fsb) {
                seeThrough = fsb.thermal;
            }
        }
        float totalW = segments * 2.0F;
        float x0 = -totalW * 0.5F;
        float xMid = x0 + filled * 2.0F;
        float x1 = x0 + totalW;
        int packedLight = event.getPackedLight();
        VertexConsumer vc = event.getMultiBufferSource().getBuffer(
                seeThrough ? RenderType.textBackgroundSeeThrough() : RenderType.textBackground());
        if (filled > 0) {
            emitBarQuad(vc, mat, x0, 0.0F, xMid, 8.0F, 255, 85, 85, 255, packedLight);
        }
        if (filled < segments) {
            emitBarQuad(vc, mat, xMid, 0.0F, x1, 8.0F, 85, 85, 85, 255, packedLight);
        }
        //?} else {
        /*Component bar = Component.literal(repeat('|', filled)).withStyle(ChatFormatting.RED)
            .append(Component.literal(repeat('|', segments - filled)).withStyle(ChatFormatting.DARK_GRAY));
        Font font = mc.font;
        float x = -font.width(bar) / 2.0F;
        font.drawInBatch(
                bar,
                x, 0.0F,
                0xFFFFFF,
                false,
                mat,
                event.getSubmitNodeCollector(),
                Font.DisplayMode.NORMAL,
                0,
                event.getRenderState().lightCoords
        );
        *///?}

        ps.popPose();
    }

    //? if <26.1 {
    private static void emitBarQuad(VertexConsumer vc, Matrix4f mat,
                                    float x0, float y0, float x1, float y1,
                                    int r, int g, int b, int a, int light) {
        //? if < 1.21.1 {
        vc.vertex(mat, x0, y0, 0.0F).color(r, g, b, a).uv2(light).endVertex();
        vc.vertex(mat, x0, y1, 0.0F).color(r, g, b, a).uv2(light).endVertex();
        vc.vertex(mat, x1, y1, 0.0F).color(r, g, b, a).uv2(light).endVertex();
        vc.vertex(mat, x1, y0, 0.0F).color(r, g, b, a).uv2(light).endVertex();
        //?} else {
        /*vc.addVertex(mat, x0, y0, 0.0F).setColor(r, g, b, a).setLight(light);
        vc.addVertex(mat, x0, y1, 0.0F).setColor(r, g, b, a).setLight(light);
        vc.addVertex(mat, x1, y1, 0.0F).setColor(r, g, b, a).setLight(light);
        vc.addVertex(mat, x1, y0, 0.0F).setColor(r, g, b, a).setLight(light);
        *///?}
    }
    //?}

    private static String repeat(char c, int count) {
        if (count <= 0) return "";
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }
}
