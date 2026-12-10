package com.hbm_m.particle.explosions.basic;

import com.hbm_m.lib.RefStrings;

import net.minecraft.client.Minecraft;
import dev.architectury.event.events.client.ClientTickEvent;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.fml.common.Mod;
//?} elif neoforge {
/*import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.fml.common.EventBusSubscriber;
*///?}

/**
 *  ОБРАБОТЧИК ТРЯСКИ КАМЕРЫ И GUI
 *
 * Управляет эффектом тряски камеры и интерфейса при воздействии ударной волны
 * Создаёт резкие импульсные толчки вместо мелкого дрожания
 */
public class CameraShakeHandler {


    // ПАРАМЕТРЫ ТРЯСКИ
    private static float shakeIntensity = 0.0F;
    private static int shakeDuration = 0;

    // Текущие смещения камеры
    private static float shakeOffsetX = 0.0F;
    private static float shakeOffsetY = 0.0F;
    private static float shakeOffsetRoll = 0.0F;

    // Целевые смещения (для плавной интерполяции)
    private static float targetOffsetX = 0.0F;
    private static float targetOffsetY = 0.0F;
    private static float targetOffsetRoll = 0.0F;

    private static final float VISUAL_MULTIPLIER = 12.0F;

    //  МНОЖИТЕЛЬ ДЛЯ GUI (меньше чем для камеры, чтобы не было слишком сильно)
    @SuppressWarnings("unused")
    private static final float GUI_MULTIPLIER = 2.5F;

    //  СКОРОСТЬ СМЕНЫ НАПРАВЛЕНИЯ: чем больше - тем быстрее меняется
    private static final float INTERPOLATION_SPEED = 0.4F; // 0.4 = быстрая смена

    //  ЧАСТОТА ОБНОВЛЕНИЯ ЦЕЛЕВЫХ ЗНАЧЕНИЙ (в тиках)
    private static int updateCounter = 0;
    private static final int UPDATE_FREQUENCY = 2; // Каждые 2 тика = 10 раз в секунду

    private static boolean INITIALIZED = false;

    /** Register client tick updates on all loaders (Architectury). */
    public static void initClient() {
        if (INITIALIZED) return;
        INITIALIZED = true;
        ClientTickEvent.CLIENT_PRE.register(client -> {
            if (Minecraft.getInstance().level != null) {
                tick();
            }
        });
    }

    /**
     *  ДОБАВИТЬ ЭФФЕКТ ТРЯСКИ
     */
    public static void addShake(float intensity, int duration) {
        if (intensity > shakeIntensity) {
            shakeIntensity = intensity;
            shakeDuration = duration;
            generateNewTarget();
        } else if (shakeDuration > 0) {
            shakeDuration = Math.max(shakeDuration, duration);
            shakeIntensity = Math.min(shakeIntensity + intensity * 0.3F, 2.0F);
        } else {
            shakeIntensity = intensity;
            shakeDuration = duration;
            generateNewTarget();
        }
    }

    /**
     *  ГЕНЕРАЦИЯ НОВОЙ ЦЕЛЕВОЙ ПОЗИЦИИ
     */
    private static void generateNewTarget() {
        targetOffsetX = (float) (Math.random() - 0.5) * 2.0F * shakeIntensity * VISUAL_MULTIPLIER;
        targetOffsetY = (float) (Math.random() - 0.5) * 2.0F * shakeIntensity * VISUAL_MULTIPLIER;
        targetOffsetRoll = (float) (Math.random() - 0.5) * shakeIntensity * VISUAL_MULTIPLIER * 0.3F;
    }

    /**
     *  ОБНОВЛЕНИЕ ТРЯСКИ
     */
    public static void tick() {
        if (shakeDuration > 0) {
            shakeDuration--;
            shakeIntensity *= 0.92F;

            updateCounter++;

            if (updateCounter >= UPDATE_FREQUENCY) {
                generateNewTarget();
                updateCounter = 0;
            }

            // Плавная интерполяция к целевой позиции
            shakeOffsetX += (targetOffsetX - shakeOffsetX) * INTERPOLATION_SPEED;
            shakeOffsetY += (targetOffsetY - shakeOffsetY) * INTERPOLATION_SPEED;
            shakeOffsetRoll += (targetOffsetRoll - shakeOffsetRoll) * INTERPOLATION_SPEED;

            if (shakeIntensity < 0.01F) {
                shakeIntensity = 0.0F;
                shakeDuration = 0;
                shakeOffsetX = 0.0F;
                shakeOffsetY = 0.0F;
                shakeOffsetRoll = 0.0F;
                targetOffsetX = 0.0F;
                targetOffsetY = 0.0F;
                targetOffsetRoll = 0.0F;
                updateCounter = 0;
            }
        } else {
            shakeIntensity = 0.0F;
            shakeOffsetX *= 0.8F;
            shakeOffsetY *= 0.8F;
            shakeOffsetRoll *= 0.8F;

            if (Math.abs(shakeOffsetX) < 0.01F && Math.abs(shakeOffsetY) < 0.01F) {
                shakeOffsetX = 0.0F;
                shakeOffsetY = 0.0F;
                shakeOffsetRoll = 0.0F;
            }
        }
    }

    // --- Loader-specific hooks ---
    //
    // Forge/NeoForge: direct camera + GUI hooks via ViewportEvent / RenderGuiEvent.

        @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//? if forge {
    @Mod.EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
    //?} elif neoforge {
    /*@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
    *///?}
    public static final class ShakeHooks {

        /** Ob {@link #onRenderGuiPre} in diesem Frame einen Pose-Push gemacht hat, den Post wieder abraeumen muss. */
        private static boolean guiPushed = false;

        /**
         * Vollbild-Overlays (Kuerbis, Gasmaske, Hazmat) liegen im selben PoseStack wie das HUD; verschoben wuerden
         * ihre Raender freie Bildstreifen zeigen (Issue #252). Dann wackelt nur die Kamera.
         */
        private static boolean hasFullscreenOverlay() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return false;
            net.minecraft.world.item.ItemStack head = mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
            return head.is(net.minecraft.world.item.Items.CARVED_PUMPKIN)
                    || head.getItem() instanceof com.hbm_m.item.gasmask.ArmorGasMaskItem
                    || head.getItem() instanceof com.hbm_m.item.hazmat.HazmatArmorItem
                    || !com.hbm_m.client.compat.curios.CuriosClientCompat.getFaceMask(mc.player).isEmpty();
        }

        /** Применяет смещения yaw/pitch/roll камеры при активной тряске. */
        @SubscribeEvent
        public static void onCameraSetup(ViewportEvent.ComputeCameraAngles event) {
            if (shakeIntensity > 0.0F || Math.abs(shakeOffsetX) > 0.01F) {
                event.setYaw(event.getYaw() + shakeOffsetX);
                event.setPitch(event.getPitch() + shakeOffsetY);
                event.setRoll(event.getRoll() + shakeOffsetRoll);
            }
        }

        /** HIGHEST: push PoseStack и сдвиг/наклон GUI до отрисовки элементов. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
            guiPushed = false;
            if ((shakeIntensity > 0.0F || Math.abs(shakeOffsetX) > 0.01F) && !hasFullscreenOverlay()) {
                guiPushed = true;
                var poseStack = event.getGuiGraphics().pose();
                poseStack.pushPose();

                float guiOffsetX = shakeOffsetX * GUI_MULTIPLIER;
                float guiOffsetY = shakeOffsetY * GUI_MULTIPLIER;

                int screenWidth = event.getGuiGraphics().guiWidth();
                int screenHeight = event.getGuiGraphics().guiHeight();
                float centerX = screenWidth / 2.0F;
                float centerY = screenHeight / 2.0F;

                poseStack.translate(centerX, centerY, 0);
                poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(shakeOffsetRoll * 0.2F));
                poseStack.translate(guiOffsetX, guiOffsetY, 0);
                poseStack.translate(-centerX, -centerY, 0);
            }
        }

        /** LOWEST: pop PoseStack после отрисовки всех элементов GUI. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void onRenderGuiPost(RenderGuiEvent.Post event) {
            if (guiPushed) {
                guiPushed = false;
                var poseStack = event.getGuiGraphics().pose();
                poseStack.popPose();
            }
        }
    }
}
