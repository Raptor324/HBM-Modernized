package com.hbm_m.client.sound;

import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity;
import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity.SoyuzStatus;
import com.hbm_m.client.weapon.OrchestrasClient;
import com.hbm_m.client.weapon.OrchestrasClient.LoopSound;
import com.hbm_m.entity.missile.SoyuzEntity;
import com.hbm_m.sound.HbmSoundsNT;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Clientteil von {@code TileEntityLaunchpadSoyuz#updateEntity}: Dampf an der betankten Rakete, Druckwelle beim
 * Abheben und die Schleifentoene von Countdown, Transportwagen und Rotor samt Stopp-Geraeuschen.
 */
public final class LaunchpadSoyuzClient {

    private LaunchpadSoyuzClient() {}

    public static void tick(LaunchpadSoyuzBlockEntity pad) {
        Level world = pad.getLevel();
        Minecraft mc = Minecraft.getInstance();
        if (world == null || mc.player == null) return;
        BlockPos pos = pad.getBlockPos();

        Vec3 c = pad.padCenter();
        double x = c.x, z = c.z;

        if ((pad.soyuzStatus == SoyuzStatus.FUELING || pad.soyuzStatus == SoyuzStatus.READY || pad.soyuzStatus == SoyuzStatus.LAUNCHING)
                && pad.hasOxidizer() && mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5) <= 100 * 100) {
            CompoundTag data = new CompoundTag();
            data.putString("type", "tower");
            data.putFloat("lift", 0F);
            data.putFloat("base", 0.5F);
            data.putFloat("max", 2F);
            data.putInt("life", 70 + world.random.nextInt(30));
            data.putDouble("posX", x + world.random.nextGaussian() * 0.75);
            data.putDouble("posZ", z + world.random.nextGaussian() * 0.75);
            data.putDouble("posY", pos.getY() + 4);
            data.putBoolean("noWind", true);
            data.putFloat("alpha", 2F);
            data.putFloat("strafe", 0.075F);
            for (int i = 0; i < 3; i++) com.hbm_m.particle.helper.ParticleEffectClient.effectNT(data);
        }

        boolean rocketNear = !world.getEntitiesOfClass(SoyuzEntity.class, new AABB(x - 1, pos.getY() + 4, z - 1, x + 1, pos.getY() + 14, z + 1)).isEmpty();
        if (rocketNear || (pad.soyuzStatus == SoyuzStatus.LAUNCHING && pad.countdown <= 20)) {
            CompoundTag data = new CompoundTag();
            data.putString("type", "smoke");
            data.putString("mode", "shockRand");
            data.putInt("count", 50);
            data.putDouble("strength", world.random.nextGaussian() * 3 + 6);
            data.putDouble("posX", x);
            data.putDouble("posY", pos.getY() + 1);
            data.putDouble("posZ", z);
            com.hbm_m.particle.helper.ParticleEffectClient.effectNT(data);
        }

        boolean powered = pad.getEnergyStored() >= LaunchpadSoyuzBlockEntity.CONSUMPTION;
        float carriage = pad.positions[LaunchpadSoyuzBlockEntity.INDEX_CARRIAGE];
        float rotor = pad.positions[LaunchpadSoyuzBlockEntity.INDEX_ROTOR];
        handleSound(pad, 0, pad.soyuzStatus == SoyuzStatus.LAUNCHING);
        handleSound(pad, 1, powered && carriage > 0 && carriage < 1);
        handleSound(pad, 2, powered && rotor > 0 && rotor < 1);
    }

    private static void handleSound(LaunchpadSoyuzBlockEntity pad, int index, boolean isRunning) {
        Vec3 pos = soundPos(pad, index);

        if (isRunning) {
            LoopSound audio = (LoopSound) pad.audios[index];
            if (audio == null) {
                audio = createSound(index, pos);
                pad.audios[index] = audio;
                audio.startSound();
            } else if (!audio.isPlaying()) {
                audio.stopSound();
                audio = createSound(index, pos);
                pad.audios[index] = audio;
                audio.startSound();
            }
            audio.keepAlive();
            audio.updatePosition((float) pos.x, (float) pos.y, (float) pos.z);

        } else if (pad.audios[index] != null) {
            ((LoopSound) pad.audios[index]).stopSound();
            pad.audios[index] = null;

            Level world = pad.getLevel();
            if (index == 1) play(world, pos.x, pos.y, pos.z, "hbm:door.garage_stop", 35F, 1F);
            if (index == 2) play(world, pos.x, pos.y, pos.z, "hbm:door.wgh_big_stop", 35F, 0.75F);
        }
    }

    private static LoopSound createSound(int index, Vec3 pos) {
        float x = (float) pos.x, y = (float) pos.y, z = (float) pos.z;
        return switch (index) {
            case 0 -> OrchestrasClient.getLoopedSound("hbm:block.soyuzReady", x, y, z, 2.0F, 100F, 1.0F, 10);
            case 1 -> OrchestrasClient.getLoopedSound("hbm:door.garage_move", x, y, z, 2.0F, 35F, 1.0F, 10);
            default -> OrchestrasClient.getLoopedSound("hbm:door.wgh_big_start", x, y, z, 2.0F, 50F, 0.75F, 10);
        };
    }

    /** Original {@code getSoundPosition}: Rampenmitte, Wagen und Rotor wandern mit dem Wagen auf den Schienen. */
    private static Vec3 soundPos(LaunchpadSoyuzBlockEntity pad, int index) {
        Vec3 c = pad.padCenter();
        Direction rot = pad.facing().getClockWise();
        double x = c.x, z = c.z;
        if (index == 1 || index == 2) {
            double dist = (index == 1 ? 24 : 18) + 20.5 * (1 - pad.positions[LaunchpadSoyuzBlockEntity.INDEX_CARRIAGE]);
            x -= rot.getStepX() * dist;
            z -= rot.getStepZ() * dist;
        }
        return new Vec3(x, pad.getBlockPos().getY() + 4, z);
    }

    /** Original {@code playSoundClient(x, y, z, sound, volume, pitch)}; die Lautstaerke steht dort fuer die Reichweite. */
    private static void play(Level world, double x, double y, double z, String sound, float volume, float pitch) {
        world.playLocalSound(x, y, z, HbmSoundsNT.get(sound), SoundSource.BLOCKS, volume, pitch, false);
    }
}
