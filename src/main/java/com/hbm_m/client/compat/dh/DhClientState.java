package com.hbm_m.client.compat.dh;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

import com.hbm_m.compat.dh.DhCompat;

/**
 * Frame-local DH rendering state.
 * Set by the DhRenderBridge event while DH's FBO is bound and depth contains LOD depth.
 * Used to:
 *  - skip far objects in vanilla passes (they go via DH path)
 *  - hold DH projection for the extended vanilla far pass.
 */
@OnlyIn(Dist.CLIENT)
public final class DhClientState {

    private static volatile boolean dhFboActive = false;
    private static volatile Matrix4f dhProjection = null;
    private static final org.joml.Vector4f depthRow = new org.joml.Vector4f();
    private static final Matrix4f depthProjection = new Matrix4f();

    public static org.joml.Vector4fc depthRow() { return depthRow; }
    /** Клип-плоскости проекции DH (блоки) — для линеаризации их DEPTH32F
     *  при копировании глубины в главный буфер (DhDepthCopy). */
    private static volatile float dhNear = 0.05F;
    private static volatile float dhFar = 4096.0F;
    // Depth clear convention for the active render definition.
    private static volatile boolean dhReverseZ = false;
    /** Время последнего реального DH-кадра: защита от «залипшего» флага,
     *  если DH перестал рендерить (настройка/выгрузка), пока мод установлен. */
    private static volatile long lastBridgeMs = 0;
    /** Факт DH-кадра в ТЕКУЩЕМ кадре: protection from isActive() expiry
     *  mid-frame during >500ms lag spikes between beginDhPass and AFTER_WEATHER. */
    private static volatile boolean renderedThisFrame = false;

    private DhClientState() {}

    /** Called from DhRenderBridge BEFORE applyToMcTexture (DH FBO still bound). */
    public static void beginDhPass(Matrix4f proj, float near, float far, boolean reverseDepth) {
        dhProjection = proj != null ? new Matrix4f(proj) : null;
        dhReverseZ = reverseDepth;
        depthRow.zero();
        if (proj != null && near > 0.0F && far > near) {
            dhNear = near;
            dhFar = far;
            // For either depth convention, row 3 maps (ndc, 1) to 1 / clipW.
            depthProjection.set(proj).invert().getRow(3, depthRow);
            if (!depthRow.isFinite()) depthRow.zero();
        }
        dhFboActive = true;
        renderedThisFrame = true;
        lastBridgeMs = System.currentTimeMillis();
    }

    public static void endDhPass() {
        dhFboActive = false;
    }

    /** Called at AFTER_LEVEL to age the flag. */
    public static void onAfterLevel() {
        renderedThisFrame = false;
        // If DH was not present this frame, we want isActive() to become false next frame.
        // Keep flag until next frame's start, then it will be overwritten if DH renders again.
        // For now clear after level so that if DH stops rendering for one frame, next frame's
        // vanilla pass won't incorrectly think DH is active before the bridge check.
        // However missiles use isActive() at AFTER_ENTITIES which is BEFORE AFTER_LEVEL of same frame,
        // so they need the flag set by the bridge earlier in same frame. Hence we do NOT clear here
        // synchronously for that use — we clear on next AFTER_SKY.
    }

    public static void onAfterSky() {
        // РАНЬШЕ здесь сбрасывался dhRenderedThisFrame (если !dhFboActive), но
        // endDhPass() вызывается сразу после beginDhPass() — флаг fboActive к
        // этому моменту всегда false, поэтому сброс происходил КАЖДЫЙ кадр.
        // В итоге isActive() на AFTER_WEATHER означало «мост успел выстрелить
        // раньше этой фазы», что зависело от того, рендерит ли DH до или после
        // погоды в данном кадре → dhActive мигал окнами по десятки секунд,
        // дёргая fallback-виртуализацию дальнего контента («гриб улетает»).
        // Теперь факт DH-кадра определяется ТОЛЬКО свежестью моста в isActive().
    }

    public static boolean isActive() {
        if (!DhCompat.isModPresent()) return false;
        // Свежесть: флаг ставится каждый DH-кадр; если DH перестал рендерить,
        // через 500 мс считаем его неактивным. Этого достаточно: мост стреляет
        // каждый кадр, пока DH реально рисует LOD'ы, независимо от того,
        // какая фаза ванильного кадра идёт раньше.
        return renderedThisFrame || (System.currentTimeMillis() - lastBridgeMs < 500);
    }

    public static Matrix4f dhProjection() { return dhProjection; }

    public static float dhNear() { return dhNear; }

    public static float dhFar() { return dhFar; }

    /** true — глубина DH-кадра реверсивная (близко=1, небо=0), DH 3.3.1+. */
    public static boolean dhReverseZ() { return dhReverseZ; }
}
