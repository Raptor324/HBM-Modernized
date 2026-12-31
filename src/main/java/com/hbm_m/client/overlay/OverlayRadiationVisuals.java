package com.hbm_m.client.overlay;

// Оверлей для визуальных эффектов радиации (пиксели на экране).
// Пиксели появляются с вероятностью, зависящей от уровня радиации в окружающей среде.
// Использует IGuiOverlay из Forge для интеграции с GUI игры.
import com.hbm_m.config.ModClothConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
//? if forge {
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
//?}

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
@OnlyIn(Dist.CLIENT)
public class OverlayRadiationVisuals {
    private static final RandomSource random = RandomSource.create();
    private static final List<RadiationPixel> activePixels = new ArrayList<>();

    private static class RadiationPixel {
        int x, y, color;
        int timeToLive;

        public RadiationPixel(int x, int y, int color, int timeToLive) {
            this.x = x;
            this.y = y;
            this.color = color;
            this.timeToLive = timeToLive;
        }

        public boolean tick() {
            this.timeToLive--;
            return this.timeToLive > 0;
        }
    }

    public static void render(GuiGraphics guiGraphics, float partialTick, int width, int height) {
        ModClothConfig config = ModClothConfig.get();
        var player = Minecraft.getInstance().player;
        
        activePixels.removeIf(pixel -> !pixel.tick());

        if (!config.radiationPixelEffect.enableRadiationPixelEffect || player == null || player.isCreative() || player.isSpectator()) {
        } else {
            float incomingRadiation = OverlayGeiger.clientTotalEnvironmentRadiation;
            if (com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(player)) {
                incomingRadiation *= com.hbm_m.util.ContaminationUtil.calculateRadiationMod(player);
            }
            float threshold = config.radiationPixelEffect.radiationPixelEffectThreshold; 

            if (incomingRadiation >= threshold) {
                int maxDots = config.radiationPixelEffect.radiationPixelEffectMaxDots;
                float maxIntensityRad = config.radiationPixelEffect.radiationPixelMaxIntensityRad;

                float intensity = Mth.clamp(Mth.inverseLerp(incomingRadiation, threshold, maxIntensityRad), 0.0f, 1.0f);

                // 1. Вычисляем желаемое количество НОВЫХ пикселей как float, не отбрасывая дробную часть.
                float desiredNewPixels = maxDots * intensity * 0.1f;

                // 2. Целая часть - это количество пикселей, которые мы спавним гарантированно.
                int guaranteedPixels = (int) desiredNewPixels;
                
                // 3. Дробная часть - это шанс заспавнить еще один дополнительный пиксель.
                float chanceForExtraPixel = desiredNewPixels - guaranteedPixels;

                // 4. Спавним гарантированные пиксели
                for (int i = 0; i < guaranteedPixels; i++) {
                    spawnRandomPixel(width, height, config);
                }

                // 5. Проверяем шанс на спавн дополнительного пикселя
                if (random.nextFloat() < chanceForExtraPixel) {
                    spawnRandomPixel(width, height, config);
                }
            }
        }
        
        for (RadiationPixel pixel : activePixels) {
            guiGraphics.fill(pixel.x, pixel.y, pixel.x + 1, pixel.y + 1, pixel.color);
        }
    }

    // neo-pendant: ClientSetup.onRegisterGuiOverlays (neoforge-Zweig)
    //? if forge {
    public static final IGuiOverlay RADIATION_PIXELS_OVERLAY = (gui, guiGraphics, partialTick, width, height) ->
            render(guiGraphics, partialTick, width, height);
    //?}

    /**
     * Вспомогательный метод, чтобы не дублировать код создания пикселя.
     */
    private static void spawnRandomPixel(int width, int height, ModClothConfig config) {
        int x = random.nextInt(width);
        int y = random.nextInt(height);

        int color;
        if (random.nextFloat() < config.radiationPixelEffect.radiationPixelEffectGreenChance) {
            color = new Color(100, 255, 100, 180).getRGB();
        } else {
            color = new Color(255, 255, 255, 180).getRGB();
        }
        
        int lifetime = Mth.nextInt(random, config.radiationPixelEffect.radiationPixelMinLifetime, config.radiationPixelEffect.radiationPixelMaxLifetime);

        activePixels.add(new RadiationPixel(x, y, color, lifetime));
    }
}