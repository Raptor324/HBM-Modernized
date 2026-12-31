package com.hbm_m.client.particle;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.client.missile.track.MissileTrackWorldRender;
import com.hbm_m.particle.nt.ParticleEngineNT;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.systems.RenderSystem;

import com.hbm_m.client.ClientTickDispatcher;
import dev.architectury.event.events.client.ClientPlayerEvent;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

//? if forge {
import net.minecraftforge.fml.common.Mod;

@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
@Mod.EventBusSubscriber(modid = RefStrings.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
//?} elif neoforge {
/*import net.neoforged.fml.common.EventBusSubscriber;

@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
*///?}
public class EngineHandler {

    private static boolean initialized = false;

    /**
     * Единая регистрация на Architectury-событиях вместо дублированных loader-обработчиков:
     * CLIENT_PLAYER_QUIT заменяет ClientPlayerNetworkEvent.LoggingOut, CLIENT_PRE —
     * TickEvent.ClientTickEvent(START)/ClientTickEvent.Pre. Вызывается из ClientSetup.initClient().
     * Loader-обработчики кадра (RenderLevelStage/RenderTick) остаются на шинах лоадеров:
     * на NeoForge 1.21.1 render-tick-события нет, эта пара осознанно разводится гейтом.
     */
    public static void init() {
        if (initialized) return;
        initialized = true;
        com.hbm_m.client.render.far.LongRangePipeline.ensureDefaultsRegistered();
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> {
            ParticleEngineNT.INSTANCE.clear();
            com.hbm_m.client.compat.dh.DhTerrainHeight.clearCache();
            if (com.hbm_m.world.lod.MachineLod.ENABLED) {
                com.hbm_m.client.render.lod.MachineLodClientRegistry.clear();
                com.hbm_m.client.render.lod.MachineLodGpuCache.clear();
                com.hbm_m.client.render.lod.NucleusFarLodPass.clear();
            }
        });
        ClientTickDispatcher.registerPre(client -> {
            if (com.hbm_m.world.lod.MachineLod.ENABLED) {
                com.hbm_m.client.render.lod.MachineLodClientRegistry.onClientTick();
            }
            handleFlashbackExportTransition();
            // Гейт паузы + /tick freeze — общий с треками ракет (ClientWorldFreeze).
            if (com.hbm_m.client.ClientWorldFreeze.worldRunsNormally()) {
                doParticleTick(true);
            }
        });
    }

    /** true = идёт экспорт Flashback (состояние на прошлом клиентском тике). */
    private static boolean flashbackExportActive = false;

    /**
     * Граница старта/конца экспорта Flashback (переход флага isExporting).
     * Экспорт переигрывает запись с чистого листа: на старте гасим всё, что
     * дожило из сессии просмотрщика (после скраббинга таймлайна движок держит
     * эффекты от чужих позиций плейхеда — без очистки они наслаивались бы на
     * пересобранные), дальше движок детерминированно восстанавливается из
     * пере-доставленных payload, ReplaceOnRespawn гасит наложение.
     */
    private static void handleFlashbackExportTransition() {
        boolean exporting = com.hbm_m.client.ClientWorldFreeze.isFlashbackExporting();
        if (exporting == flashbackExportActive) {
            return;
        }
        flashbackExportActive = exporting;
        if (exporting) {
            int ghosted = ParticleEngineNT.INSTANCE.countParticles();
            ParticleEngineNT.INSTANCE.clearForExport();
            ghosted -= ParticleEngineNT.INSTANCE.countParticles();
            if (com.hbm_m.world.lod.MachineLod.ENABLED) {
                com.hbm_m.client.render.lod.MachineLodClientRegistry.clear();
                com.hbm_m.client.render.lod.MachineLodGpuCache.clear();
                com.hbm_m.client.render.lod.NucleusFarLodPass.clear();
            }
            com.hbm_m.main.MainRegistry.LOGGER.info(
                    "[Flashback export] start: cleared {} live NT particle(s) and LOD caches carried over from the viewer session, rewind purge suppressed for the export run",
                    ghosted);
        } else {
            com.hbm_m.main.MainRegistry.LOGGER.info("[Flashback export] end: rewind purge re-enabled");
        }
    }

    //? if forge {
    @SubscribeEvent
    public static void onRenderTickEnd(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        // КОНЕЦ кадра: инвалидируем статический lastProgramId, чтобы первый
        // apply() следующего кадра (небо!) сделал честный glUseProgram независимо
        // от клоббера Oculus _glUseProgram(0) в beginLevelRendering.
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END) {
            com.hbm_m.client.render.shader.ShaderBindResync.invalidateStaticProgramCache();
            // NOTE: invalidateBlendModeCache здесь НЕ вызываем — сброс на
            // границе кадров заставлял первые ванильные apply() кадра делать
            // полную установку с disableBlend, ломая небо/spyglass. Достаточно
            // прицельного сброса в конце AFTER_WEATHER-прохода.
        }
    }
    //?} elif neoforge {
    /*@SubscribeEvent
    public static void onRenderTickEnd(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        com.hbm_m.client.render.shader.ShaderBindResync.invalidateStaticProgramCache();
    }
    *///?}

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            com.hbm_m.client.render.shader.HeadlampMobLayer.beginFrame();
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            com.hbm_m.client.render.shader.HeadlampMobLayer.endCapture();
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            // Fabulous (useShaderTransparency): transparencyChain.process()
            // композитит weather/particle таргеты в main только ПОСЛЕ
            // AFTER_WEATHER — RawScreenSpaceLight рисуем на AFTER_LEVEL.
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                onAfterLevelFabulous();
            }
            return;
        }

        // Snapshot terrain matrices before extending depth for the particle pass.
        org.joml.Matrix4f vanillaProj = new org.joml.Matrix4f(event.getProjectionMatrix());
        //? if < 1.21.1 {
        org.joml.Matrix4f vanillaMv = new org.joml.Matrix4f(event.getPoseStack().last().pose());
        //?} else {
        /*org.joml.Matrix4f vanillaMv = new org.joml.Matrix4f(event.getModelViewMatrix());
        *///?}
        com.hbm_m.client.render.shader.RawScreenSpaceLight.captureVanillaFrameMatrices(vanillaProj, vanillaMv);
        com.hbm_m.client.render.shader.RawHeadlampLight.captureVanillaFrameMatrices(vanillaProj, vanillaMv);
        com.hbm_m.client.render.shader.RawThermalVision.captureVanillaFrameMatrices(vanillaProj, vanillaMv);

        com.hbm_m.platform.RenderHooks.pushLevelModelView(vanillaMv);
        try {
            renderAfterWeather(event, vanillaProj);
        } finally {
            com.hbm_m.platform.RenderHooks.popLevelModelView();
        }

        // Vanilla-путь (сценарии A/B, Fast/Fancy): под Iris/Oculus вызов делал
        // бы двойной дро — MixinIrisRenderingPipelinePreComposite зовёт
        // drawIfReady() на TAIL finalizeLevelRendering. Fabulous уходит в
        // AFTER_LEVEL (композит погоды/частиц в main там ещё не отработал).
        if (!com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()
                && !Minecraft.useShaderTransparency()) {
            // [26.x] Diese Stufe laeuft dort vor dem Zeichnen der Welt -> Screen-Space-Pässe erst in AFTER_LEVEL.
            //? if < 26.1 {
            com.hbm_m.client.render.shader.RawScreenSpaceLight.drawIfReady();
            com.hbm_m.client.render.shader.RawHeadlampLight.drawIfReady();
            //?}
            com.hbm_m.client.render.shader.RawThermalVision.drawIfReady();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        }
    }

    /**
     * Fabulous (vanilla "Fabulous!" graphics): {@code transparencyChain.process()}
     * композитит weather/particle таргеты в mainRenderTarget только на
     * AFTER_LEVEL — здесь RawScreenSpaceLight видит финальный кадр и единый
     * main depth. Вызов только без внешнего шейдерпака (под паком дро делает
     * MixinIrisRenderingPipelinePreComposite на TAIL finalizeLevelRendering).
     */
    private static void onAfterLevelFabulous() {
        //? if < 26.1 {
        if (!Minecraft.useShaderTransparency()) {
            return;
        }
        //?}
        if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()) {
            return;
        }
        com.hbm_m.client.render.shader.RawScreenSpaceLight.drawIfReady();
        com.hbm_m.client.render.shader.RawHeadlampLight.drawIfReady();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    private static void renderAfterWeather(RenderLevelStageEvent event, org.joml.Matrix4f frameProjection) {
        // Use getPartialTick() (getGameTimeDeltaPartialTick(false) on 1.21.1+): when /tick freeze
        // or Flashback replay pause freezes tickRateManager, raw partialTick keeps oscillating
        // 0..1 at 20 Hz and causes frozen NT particles and missile tracks to jitter back and forth.
        float partialTick = com.hbm_m.platform.RenderHooks.getPartialTick();
        com.hbm_m.client.render.far.LongRangePipeline.renderAfterWeather(
                event.getCamera(), event.getPoseStack(), frameProjection, partialTick);
    }

    /**
     * Общий тик NT-частиц (forge- и neoforge-ветки onClientTick).
     *
     * 1) Откат назад: клиентский gameTime УМЕНЬШИЛСЯ (реплеер вроде Flashback
     *    отмотал таймлайн) — движок вычисляет границу отката и удаляет только
     *    частицы «из будущего» (шлейф ракеты после точки перемотки), история
     *    до точки остаётся. См. ParticleEngineNT.onWorldGameTime.
     * 2) worldRunsNormally=false (1.21.1 /tick freeze — гейт в ClientWorldFreeze):
     *    частицы замораживаются вместе с миром, как ванильные.
     */
    private static void doParticleTick(boolean worldRunsNormally) {
        // Ленивая привязка DH-моста (DI-реестр DH может очиститься при его
        // инициализации). Класс DhRenderBridge наследует DH-класс — грузить
        // его можно только при наличии DH (guard строго до упоминания).
        if (com.hbm_m.compat.dh.DhCompat.isModPresent()) {
            com.hbm_m.client.compat.dh.DhRenderBridge.tryRegister();
        }
        if (!worldRunsNormally) return;
        ParticleEngineNT engine = ParticleEngineNT.INSTANCE;
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            // Экспорт Flashback: rewind-purge гасим на весь его прогон —
            // отмотки setup/кейфреймов понижают gameTime (SetTime из снапшота
            // чанка), а поток окно переигрывает ВПЕРЁД, так что зачищенные
            // эффекты без повторной доставки пропали бы до конца рендера.
            engine.onWorldGameTime(level.getGameTime(),
                    !com.hbm_m.client.ClientWorldFreeze.isFlashbackExporting());
        }
        engine.tick();
    }
}
