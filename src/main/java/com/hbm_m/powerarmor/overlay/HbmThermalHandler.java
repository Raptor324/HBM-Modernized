package com.hbm_m.powerarmor.overlay;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.powerarmor.PowerArmorClientState;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * Тепловизор (FULL_SHADER): общий обработчик состояния/шейдера.
 * Реальный двухпроходный LWIR-рендер выполняется в {@link com.hbm_m.client.render.shader.RawThermalVision}.
 */
public class HbmThermalHandler implements ResourceManagerReloadListener {

    public static final HbmThermalHandler INSTANCE = new HbmThermalHandler();

    private HbmThermalHandler() {}

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        cleanup();
    }

    public static void cleanup() {
        com.hbm_m.client.render.shader.RawThermalVision.destroy();
    }

    public static boolean isThermalShaderModeActive() {
        return PowerArmorClientState.isThermalActive()
            && ModClothConfig.get().graphicEffects.thermalRenderMode == ModClothConfig.ThermalRenderMode.FULL_SHADER;
    }

    /** Вызывать после рендера сущностей (аналог AFTER_ENTITIES). */
    public static void onAfterEntities(PoseStack poseStack, float partialTick) {
        if (!isThermalShaderModeActive()) return;
        com.hbm_m.client.render.shader.RawThermalVision.collectEntities(partialTick);
    }

    /** Вызывать после рендера мира (аналог AFTER_LEVEL). */
    public static void onAfterLevel(float partialTick) {
        // Driven by RawThermalVision.drawIfReady() in Iris TAIL & Vanilla AFTER_WEATHER/AFTER_LEVEL.
    }

    //? if forge {
    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.hbm_m.lib.RefStrings.MODID, value = net.minecraftforge.api.distmarker.Dist.CLIENT, bus = net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeHooks {
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onRenderLevel(net.minecraftforge.client.event.RenderLevelStageEvent event) {
            if (!HbmThermalHandler.isThermalShaderModeActive()) return;
            if (event.getStage() == net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                HbmThermalHandler.onAfterEntities(event.getPoseStack(), event.getPartialTick());
            } else if (event.getStage() == net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                HbmThermalHandler.onAfterLevel(event.getPartialTick());
            }
        }
    }
    //?} elif neoforge {
    /*@SuppressWarnings("removal")
    @net.neoforged.fml.common.EventBusSubscriber(modid = com.hbm_m.lib.RefStrings.MODID, value = net.minecraftforge.api.distmarker.Dist.CLIENT)
    public static final class NeoForgeHooks {
        @net.neoforged.bus.api.SubscribeEvent
        public static void onRenderLevel(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
            if (!HbmThermalHandler.isThermalShaderModeActive()) return;
            if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                HbmThermalHandler.onAfterEntities(event.getPoseStack(), event.getPartialTick().getGameTimeDeltaPartialTick(true));
            } else if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                HbmThermalHandler.onAfterLevel(event.getPartialTick().getGameTimeDeltaPartialTick(true));
            }
        }
    }
    *///?}
}
