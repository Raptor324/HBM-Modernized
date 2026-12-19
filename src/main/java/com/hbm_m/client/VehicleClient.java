package com.hbm_m.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.hbm_m.entity.vehicle.VehicleEntity;
import com.hbm_m.sound.HbmSoundsNT;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Motorsound und Fahreranzeige aller {@link VehicleEntity Fahrzeuge}. */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public final class VehicleClient {

    private static final int GREEN = 0xFF4DFF7A;
    private static final int RED = 0xFFFF4A3A;
    private static final int LINE = 11;
    private static final Map<VehicleEntity, EngineSound> SOUNDS = new WeakHashMap<>();

    private VehicleClient() {}

    public static void onEntityTick(VehicleEntity vehicle) {
        EngineSound sound = SOUNDS.get(vehicle);
        if (vehicle.isEngineRunning() && (sound == null || sound.isStopped())) {
            sound = new EngineSound(vehicle);
            SOUNDS.put(vehicle, sound);
            Minecraft.getInstance().getSoundManager().play(sound);
        }
    }

    public static void renderHud(GuiGraphics g) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || !(player.getVehicle() instanceof VehicleEntity vehicle)) {
            return;
        }
        Font font = minecraft.font;
        int rows = 3 + vehicle.weapons().size() + (vehicle.statusLine().isEmpty() ? 0 : 1);
        int x = 12;
        int y = g.guiHeight() - 8 - rows * LINE;
        g.drawString(font, vehicle.speedLine(), x, y, GREEN, false);
        y += LINE;
        if (!vehicle.statusLine().isEmpty()) {
            g.drawString(font, vehicle.statusLine(), x, y, GREEN, false);
            y += LINE;
        }
        for (int i = 0; i < vehicle.weapons().size(); i++) {
            int rounds = vehicle.getAmmo(i);
            g.drawString(font, vehicle.weapons().get(i).label() + " " + rounds, x, y, rounds > 0 ? GREEN : RED, false);
            y += LINE;
        }
        g.drawString(font, "FUEL " + Math.round(vehicle.getFuelFraction() * 100.0F) + "%", x, y,
                vehicle.getFuelFraction() > 0.15F ? GREEN : RED, false);
        y += LINE;
        g.drawString(font, "HP " + Math.round(vehicle.getHealthFraction() * 100.0F) + "%", x, y,
                vehicle.getHealthFraction() > 0.35F ? GREEN : RED, false);
    }

    /** Motorton, der dem Fahrzeug folgt und mit der Last hoeher wird. */
    private static final class EngineSound extends AbstractTickableSoundInstance {

        private final VehicleEntity vehicle;

        EngineSound(VehicleEntity vehicle) {
            super(HbmSoundsNT.get(vehicle.engineSound()), SoundSource.NEUTRAL, RandomSource.create());
            this.vehicle = vehicle;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.1F;
            this.attenuation = Attenuation.LINEAR;
            tick();
        }

        @Override
        public void tick() {
            if (this.vehicle.isRemoved() || !this.vehicle.isEngineRunning()) {
                stop();
                return;
            }
            float load = this.vehicle.engineLoad();
            this.x = this.vehicle.getX();
            this.y = this.vehicle.getY();
            this.z = this.vehicle.getZ();
            this.volume = 2.0F + load * 1.6F;
            this.pitch = 0.5F + load * 0.5F;
        }
    }
}
