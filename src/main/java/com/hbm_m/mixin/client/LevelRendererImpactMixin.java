package com.hbm_m.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.hbm_m.handler.ImpactWorldHandler;
import com.hbm_m.client.compat.sbw.BrdmRainRoof;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.levelgen.Heightmap;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.Level;

/**
 * Original {@code RenderNTMSkyboxImpact}: Sonne, Mond und Sterne werden nach dem Einschlag mit
 * {@code max(1 - dust * 2, 0) * (1 - rain)} statt nur {@code (1 - rain)} gezeichnet. Vanilla nimmt dafuer genau den
 * Regenwert aus {@code getRainLevel} in {@code renderSky}; der wird hier entsprechend umgerechnet.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererImpactMixin {
    @Unique private BrdmRainRoof hbm_m$rainRoof;

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"))
    private void hbm_m$prepareRoof(LightTexture light, float partialTick, double x, double y, double z, CallbackInfo ci) {
        hbm_m$rainRoof = BrdmRainRoof.current(partialTick);
    }

    @Redirect(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int hbm_m$clipWeather(Level level, Heightmap.Types type, int x, int z) {
        int ground = level.getHeight(type, x, z);
        return hbm_m$rainRoof == null ? ground : hbm_m$rainRoof.clip(x, z, ground);
    }

    @Redirect(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"), require = 0)
    private float hbm_m$impactRain(ClientLevel level, float partialTick) {
        float rain = level.getRainLevel(partialTick);
        // Original: der Impact-Himmel wird nur mit 1.31_enableSkyboxes eingesetzt
        if (!com.hbm_m.config.GeneralConfig.enableSkyboxes) return rain;
        if (level.dimension() != Level.OVERWORLD) return rain;
        if (com.hbm_m.api.space.SpaceApi.overridesSky(level)) return rain; // Space-Addon zeichnet den Himmel selbst
        float atmosphericDust = ImpactWorldHandler.getDustForClient(level);
        float fire = ImpactWorldHandler.getFireForClient(level);
        if (atmosphericDust <= 0 && fire <= 0) return rain;
        float dust = Math.max((1.0F - (atmosphericDust * 2)), 0);
        return 1.0F - dust * (1.0F - rain);
    }

    /**
     * {@code RenderNTMSkyboxImpact.render} zeichnet kein Morgen-/Abendrot - solange Staub oder Feuer in der Luft
     * liegen, faellt es am Himmel weg (der Nebel nutzt weiter {@code getSunriseColor} mit {@code (1 - dust)}).
     */
    @Redirect(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F"), require = 0)
    private float[] hbm_m$impactSunrise(net.minecraft.client.renderer.DimensionSpecialEffects effects, float timeOfDay, float partialTick) {
        ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (com.hbm_m.config.GeneralConfig.enableSkyboxes && level != null && level.dimension() == Level.OVERWORLD
                && !com.hbm_m.api.space.SpaceApi.overridesSky(level)
                && (ImpactWorldHandler.getDustForClient(level) > 0 || ImpactWorldHandler.getFireForClient(level) > 0)) {
            return null;
        }
        return effects.getSunriseColor(timeOfDay, partialTick);
    }
}
