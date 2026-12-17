package com.hbm_m.client.compat.dh;

import com.hbm_m.client.render.shader.ModShaders;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

import org.lwjgl.opengl.GL11;

/**
 * КОПИЯ DH-ГЛУБИНЫ В ГЛАВНЫЙ Z-BUFFER.
 *
 * Комозит DH переносит в главный FBO только ЦВЕТ LOD'ов — их DEPTH32F
 * остаётся в DH-текстуре, а главный z-buffer в тех пикселях равен небу
 * (1.0). Поэтому дальние меши (ракеты) нативным depth-тестом всегда
 * проходили против LOD-рельефа («ракета сквозь гору»).
 *
 * Этот фуллскрин-проход читает DEPTH32F текстуру DH шейдером
 * dh_depth_blit и пишет её в gl_FragDepth главного буфера с конвертацией
 * из клип-плоскостей проекции DH в окно нашей расширенной проекции
 * (near=0.05 / far=8e6). Небо DH не пишется (discard) — там остаются
 * честные 1.0. Ванильная геометрия ближе: GL_LESS сохраняет меньшую
 * (более близкую) глубину.
 */
public final class DhDepthCopy {

    private DhDepthCopy() {}

    public static void copyToMain(float dhNear, float dhFar) {
        int texId = DhOcclusionGpu.getDhActiveDepthTextureId();
        if (texId <= 0 || dhNear <= 0.0F || dhFar <= dhNear) {
            return;
        }
        ShaderInstance shader = ModShaders.getDhDepthBlitShader();
        if (shader == null) {
            return;
        }
        // Fabulous: AFTER_WEATHER выполняется внутри WEATHER_TARGET — переход
        // на main разорвал бы transparencyChain-композит. Копию глубины там
        // не делаем (полупрозрачный DH-проход и так поверх композита).
        if (Minecraft.useShaderTransparency()) {
            return;
        }
        // Внешний шейдерпак активен: копия глубины DH (энкод OutNear/OutFar)
        // поверх ванильной глубины (энкод gbufferProjection) делает главный
        // z-buffer гибридом двух проекций — RawScreenSpaceLight читает uDepthTex0
        // как единый слой и разворачивает DH-часть в неверные позиции. DH-слой
        // под паком читается напрямую (uDhDepthTex), копия здесь не нужна.
        if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        mc.getMainRenderTarget().bindWrite(false);

        // Snapshot clean vanilla depth before blitting DH depth; fall back to
        // RawScreenSpaceLight.onBeforeDhDepthBlit() only if snapshot fails.
        if (!com.hbm_m.client.render.shader.RawDhDepthCopy.snapshotBoundDepth()) {
            com.hbm_m.client.render.shader.RawScreenSpaceLight.onBeforeDhDepthBlit();
        }

        // Цвет не пишем — только глубина. DepthFunc LESS: если в пикселе уже
        // есть более близкая ванильная геометрия, её глубина сохраняется.
        GlStateManager._colorMask(false, false, false, false);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LESS);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, texId);
        var row = DhClientState.depthRow();
        shader.safeGetUniform("DhDepthRow").set(row.x(), row.y(), row.z(), row.w());
        shader.safeGetUniform("DhFar").set(dhFar);
        // Конвенция глубины DH (DH 3.3.1+ без пака = REVERSE_Z): ветка декода
        // и порог discard неба в dh_depth_blit.fsh.
        shader.safeGetUniform("DhReverseZ").set(DhClientState.dhReverseZ() ? 1.0F : 0.0F);
        // Точные плоскости нашей расширенной проекции (для честного энкода)
        shader.safeGetUniform("OutNear").set(com.hbm_m.client.compat.dh.DhClientCompat.extendedNear());
        shader.safeGetUniform("OutFar").set(com.hbm_m.client.compat.dh.DhClientCompat.extendedFar());
        // Маска dither-fade зоны DH («Fade Nearby DH LODs») — там глубина-шум
        float fadeMaskDist = DhOcclusionGpu.ditherFadeMaskDistance();
        shader.safeGetUniform("DhFadeMaskDist").set(fadeMaskDist);

        // Oculus без пака оставляет GL-программу 0 при «свежем» с точки зрения
        // ванильного кеша шейдере — без этого blit уйдёт в программу 0.
        com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(shader);

        try {
            com.hbm_m.platform.RenderHooks.drawQuad(-1.0F, -1.0F, 1.0F, 1.0F, 0.0F);
        } finally {
            GlStateManager._colorMask(true, true, true, true);
            RenderSystem.depthFunc(org.lwjgl.opengl.GL43.GL_LEQUAL);
            RenderSystem.setShaderTexture(0, 0);
        }

        // Однокадровая диагностика: сколько текселей шейдер отбросил бы
        // (небо/fade-маска) и сколько записал бы — путь отказывает молча.
        com.hbm_m.client.render.shader.DhDepthBlitDiag.onBlitRan(
                texId, dhNear, dhFar, DhClientState.dhReverseZ(), fadeMaskDist);
    }
}
