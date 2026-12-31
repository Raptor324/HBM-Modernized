package com.hbm_m.sound;

import java.util.Random;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Permanent loop sound of the broadcaster while the block exists.
 * Lifecycle is managed externally via ClientSoundManager/ClientSoundBootstrap.
 * <p>
 * Track selection and volume per NEXT/original (TileEntityBroadcaster.createAudioLoop):
 * exactly ONE of the 3 tracks, deterministic per block position (stable across chunk reload
 * and relogin), audible up to CONFUSION_RADIUS = 25 blocks.
 */
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
@OnlyIn(Dist.CLIENT)
public class BroadcastSoundInstance extends AbstractTickableSoundInstance {

    private final BlockPos origin;

    /**
     * Original: {@code new Random(xCoord + yCoord + zCoord)},
     * {@code "hbm:block.broadcast" + (nextInt(3) + 1)} — seeded per position.
     */
    private static SoundEvent trackFor(BlockPos pos) {
        return switch (new Random(pos.getX() + pos.getY() + pos.getZ()).nextInt(3)) {
            case 0 -> ModSounds.BROADCAST1.get();
            case 1 -> ModSounds.BROADCAST2.get();
            default -> ModSounds.BROADCAST3.get();
        };
    }

    public BroadcastSoundInstance(BlockPos pos) {
        // Volume mapping: Vanilla clamps gain to 1.0 (SoundEngine#calculateVolume),
        // but the linear rolloff radius is Math.max(volume, 1) * 16 — volume 25/16
        // makes the loop go silent at exactly 25 blocks (NEXT plays with literal
        // volume 25 and its own 25-block falloff, also clamped at gain 1.0).
        super(trackFor(pos), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.volume = 25.0F / 16.0F;
        this.looping = true;
        this.delay = 0;
        this.relative = false;
        this.attenuation = Attenuation.LINEAR;
        this.origin = pos;
        updatePosition();
    }

    // Sable ships move - re-anchor in world space every tick (raw plot-grid
    // coords are millions of blocks out and vanilla mutes the loop).
    private void updatePosition() {
        net.minecraft.world.phys.Vec3 world = SableSoundPosition.project(origin, 0.5D);
        this.x = world.x;
        this.y = world.y;
        this.z = world.z;
    }

    @Override
    public void tick() {
        updatePosition();
    }
}
