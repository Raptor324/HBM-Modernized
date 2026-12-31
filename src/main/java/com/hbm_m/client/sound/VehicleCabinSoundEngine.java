package com.hbm_m.client.sound;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTEfx;

import com.hbm_m.compat.sbw.SbwCompat;
import com.hbm_m.mixin.client.ChannelAccessor;
import com.mojang.blaze3d.audio.Channel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * OpenAL EFX low-pass &amp; metallic cabin reverb acoustic engine for the BRDM-2 armored cabin in 1st-person view.
 * <p>
 * Must NEVER import SuperbWarfare classes directly; uses {@link SbwCompat#isRidingBrdm(Entity)}.
 */
public final class VehicleCabinSoundEngine {

    public enum AcousticZone {
        INTERIOR(1.0F, 1.0F, false),
        OWN_ENGINE(0.88F, 0.24F, true),
        RAIN_ROOF(0.82F, 0.34F, true),
        WHEELS(1.00F, 0.30F, true),
        CHAINS(0.82F, 0.45F, false),
        OWN_WEAPON_1P(0.92F, 0.52F, true),
        OWN_WEAPON_3P(0.76F, 0.32F, true),
        SEMI_EXTERIOR(0.70F, 0.28F, true),
        WEATHER_EXTERIOR(0.22F, 0.09F, false),
        EXTERIOR(0.42F, 0.13F, false);

        final float gain;
        final float gainHF;
        final boolean useCabinReverb;

        AcousticZone(float gain, float gainHF, boolean useCabinReverb) {
            this.gain = gain;
            this.gainHF = gainHF;
            this.useCabinReverb = useCabinReverb;
        }
    }

    private static final class SourceState {
        AcousticZone zone;
        float factor;

        SourceState(AcousticZone zone, float factor) {
            this.zone = zone;
            this.factor = factor;
        }
    }

    private static final float RAMP_STEP_PER_TICK = 0.25F;
    private static final float ACTIVE_EPSILON = 0.001F;
    private static final AcousticZone[] FILTERED_ZONES = {
            AcousticZone.OWN_ENGINE,
            AcousticZone.RAIN_ROOF,
            AcousticZone.WHEELS,
            AcousticZone.CHAINS,
            AcousticZone.OWN_WEAPON_1P,
            AcousticZone.OWN_WEAPON_3P,
            AcousticZone.SEMI_EXTERIOR,
            AcousticZone.WEATHER_EXTERIOR,
            AcousticZone.EXTERIOR
    };

    private static volatile float cabinFactor = 0.0F;
    private static float prevCabinFactor = 0.0F;
    private static volatile int soundEngineGeneration = 0;
    private static WeakReference<Entity> lastBrdmRef = new WeakReference<>(null);

    // Audio-thread only state
    private static boolean efxInitialized = false;
    private static volatile boolean efxSupported = true;
    private static boolean reverbSupported = false;
    private static final int[] zoneFilters = new int[AcousticZone.values().length];
    private static int auxEffectSlot = 0;
    private static int reverbEffect = 0;
    private static float lastUpdatedFilterFactor = -1.0F;
    private static final Map<Integer, SourceState> managedSources = new HashMap<>();

    private VehicleCabinSoundEngine() { }

    @Nullable
    private static Entity getActiveBrdmInFirstPerson() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return null;
        }
        if (!mc.options.getCameraType().isFirstPerson()) {
            return null;
        }
        if (!SbwCompat.isRidingBrdm(mc.player)) {
            return null;
        }
        Entity vehicle = mc.player.getVehicle();
        if (vehicle == null || vehicle.isRemoved()) {
            return null;
        }
        return vehicle;
    }

    public static AcousticZone classify(SoundInstance sound, Entity brdm) {
        SoundSource source = sound.getSource();
        if (source == SoundSource.MUSIC || source == SoundSource.MASTER) {
            return AcousticZone.INTERIOR;
        }
        ResourceLocation loc = sound.getLocation();
        String path = loc != null ? loc.getPath() : "";

        if ((source == SoundSource.WEATHER || source == SoundSource.AMBIENT)
                && path.equals("vehicle.brdm_roof_rain")) {
            return AcousticZone.RAIN_ROOF;
        }
        if (source == SoundSource.WEATHER) {
            return AcousticZone.WEATHER_EXTERIOR;
        }

        double dx = sound.getX() - brdm.getX();
        double dy = sound.getY() - (brdm.getY() + 1.2);
        double dz = sound.getZ() - brdm.getZ();
        double distSq = dx * dx + dy * dy + dz * dz;

        if (source == SoundSource.AMBIENT && distSq <= 16.0) {
            if (path.equals("vehicle.brdm_chains")) return AcousticZone.CHAINS;
            if (path.equals("vehicle.brdm_skid")) return AcousticZone.WHEELS;
        }

        if (loc != null && "superbwarfare".equals(loc.getNamespace()) && path.equals("hit")
                && sound.getPitch() > 1.3F && distSq < 18.0) return AcousticZone.INTERIOR;

        if (path.endsWith("_1p") || path.contains("_fire_1p")) {
            if (sound.isRelative() || distSq <= 25.0) {
                return AcousticZone.OWN_WEAPON_1P;
            }
        }
        if ((path.contains("_fire_3p") || path.endsWith("_3p")) && !path.contains("far")) {
            if (distSq <= 30.25) {
                return AcousticZone.OWN_WEAPON_3P;
            }
        }
        if (path.contains("_far") || path.contains("veryfar")) {
            return AcousticZone.EXTERIOR;
        }

        if (distSq <= 9.0 || sound.isRelative()) {
            if (path.contains("engine") && (sound.isRelative() || distSq <= 6.25)) {
                return AcousticZone.OWN_ENGINE;
            }
            if (path.contains("into_")
                    || path.contains("turret")
                    || path.contains("reload")
                    || path.contains("switch")
                    || path.contains("change")
                    || path.contains("hitmarker")
                    || path.contains("kill")
                    || path.contains("lock")
                    || path.contains("beep")
                    || path.contains("geiger")) {
                return AcousticZone.INTERIOR;
            }
        }

        if (distSq <= 16.0
                && (path.contains("horn")
                || path.contains("vehicle_swim")
                || path.contains("vehicle_skip")
                || path.contains("vehicle_step")
                || path.contains("whirlpool")
                || path.contains("boat_paddle_water"))) {
            return AcousticZone.SEMI_EXTERIOR;
        }

        if (sound.isRelative()) {
            return AcousticZone.INTERIOR;
        }

        if (source == SoundSource.PLAYERS) {
            double rdx = sound.getX() - brdm.getX();
            double rdy = sound.getY() - brdm.getY();
            double rdz = sound.getZ() - brdm.getZ();
            float yawRad = (float) Math.toRadians(-brdm.getYRot());
            float cos = Mth.cos(yawRad);
            float sin = Mth.sin(yawRad);
            double lx = rdx * cos - rdz * sin;
            double lz = rdx * sin + rdz * cos;
            if (Math.abs(lx) <= 1.25 && rdy >= 0.2 && rdy <= 2.35 && lz >= -1.2 && lz <= 2.6) {
                return AcousticZone.INTERIOR;
            }
        }

        return AcousticZone.EXTERIOR;
    }

    public static void onSoundPlayed(SoundInstance sound, @Nullable ChannelAccess.ChannelHandle handle) {
        if (handle == null) {
            return;
        }
        float factor = cabinFactor;
        if (factor <= ACTIVE_EPSILON) {
            return;
        }
        Entity brdm = getActiveBrdmInFirstPerson();
        if (brdm == null) {
            brdm = lastBrdmRef.get();
        }
        if (brdm == null) {
            return;
        }
        AcousticZone zone = classify(sound, brdm);
        handle.execute(ch -> applyZoneOnAudioThread(ch, zone, factor));
    }

    public static void onSoundEngineTick(Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel) {
        Entity brdm = getActiveBrdmInFirstPerson();
        if (brdm != null) {
            lastBrdmRef = new WeakReference<>(brdm);
        }
        float target = brdm != null ? 1.0F : 0.0F;
        prevCabinFactor = cabinFactor;
        if (cabinFactor < target) {
            cabinFactor = Math.min(target, cabinFactor + RAMP_STEP_PER_TICK);
        } else if (cabinFactor > target) {
            cabinFactor = Math.max(target, cabinFactor - RAMP_STEP_PER_TICK);
        }

        float factor = cabinFactor;
        if (factor == 0.0F && prevCabinFactor == 0.0F) {
            lastBrdmRef.clear();
            return;
        }

        boolean factorChanged = Math.abs(factor - prevCabinFactor) > 0.0001F;
        boolean detaching = factor <= ACTIVE_EPSILON;
        Entity refBrdm = brdm != null ? brdm : lastBrdmRef.get();

        for (Map.Entry<SoundInstance, ChannelAccess.ChannelHandle> entry : instanceToChannel.entrySet()) {
            ChannelAccess.ChannelHandle handle = entry.getValue();
            if (handle == null) {
                continue;
            }
            SoundInstance sound = entry.getKey();
            if (detaching) {
                handle.execute(VehicleCabinSoundEngine::detachIfManaged);
            } else if (refBrdm != null && (factorChanged || sound instanceof TickableSoundInstance)) {
                AcousticZone zone = classify(sound, refBrdm);
                handle.execute(ch -> applyZoneOnAudioThread(ch, zone, factor));
            }
        }
        if (detaching) {
            lastBrdmRef.clear();
        }
    }

    public static void onChannelDestroy(int sourceId) {
        if (sourceId != 0) {
            managedSources.remove(sourceId);
        }
    }

    public static int getSoundEngineGeneration() {
        return soundEngineGeneration;
    }

    public static void onSoundEngineDestroy() {
        soundEngineGeneration++;
        efxInitialized = false;
        efxSupported = true;
        reverbSupported = false;
        java.util.Arrays.fill(zoneFilters, 0);
        auxEffectSlot = 0;
        reverbEffect = 0;
        lastUpdatedFilterFactor = -1.0F;
        managedSources.clear();
        cabinFactor = 0.0F;
        prevCabinFactor = 0.0F;
        lastBrdmRef.clear();
    }

    public static float getFallbackVolumeMultiplier(SoundInstance sound) {
        if (efxSupported) {
            return 1.0F;
        }
        float factor = cabinFactor;
        if (factor <= ACTIVE_EPSILON) {
            return 1.0F;
        }
        Entity brdm = getActiveBrdmInFirstPerson();
        if (brdm == null) {
            brdm = lastBrdmRef.get();
        }
        if (brdm == null) {
            return 1.0F;
        }
        AcousticZone zone = classify(sound, brdm);
        return Mth.lerp(factor, 1.0F, zone.gain);
    }

    private static boolean ensureEfxInitialized() {
        if (efxInitialized) {
            return efxSupported;
        }
        efxInitialized = true;
        long ctx = ALC10.alcGetCurrentContext();
        if (ctx == 0L) {
            efxSupported = false;
            return false;
        }
        long dev = ALC10.alcGetContextsDevice(ctx);
        if (dev == 0L || !ALC10.alcIsExtensionPresent(dev, "ALC_EXT_EFX")) {
            efxSupported = false;
            return false;
        }

        AL10.alGetError();
        int[] filters = new int[FILTERED_ZONES.length];
        EXTEfx.alGenFilters(filters);
        if (AL10.alGetError() != AL10.AL_NO_ERROR) {
            deleteFiltersSafe(filters);
            efxSupported = false;
            return false;
        }

        for (int i = 0; i < FILTERED_ZONES.length; i++) {
            int f = filters[i];
            EXTEfx.alFilteri(f, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
            if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                deleteFiltersSafe(filters);
                efxSupported = false;
                return false;
            }
            zoneFilters[FILTERED_ZONES[i].ordinal()] = f;
        }

        initCabinReverb(dev);
        lastUpdatedFilterFactor = -1.0F;
        efxSupported = true;
        return true;
    }

    private static void initCabinReverb(long dev) {
        reverbSupported = false;
        int maxSends = ALC10.alcGetInteger(dev, EXTEfx.ALC_MAX_AUXILIARY_SENDS);
        if (maxSends < 1) {
            return;
        }

        AL10.alGetError();
        int slot = EXTEfx.alGenAuxiliaryEffectSlots();
        int eff = EXTEfx.alGenEffects();
        if (AL10.alGetError() != AL10.AL_NO_ERROR || slot == 0 || eff == 0) {
            if (slot != 0) EXTEfx.alDeleteAuxiliaryEffectSlots(slot);
            if (eff != 0) EXTEfx.alDeleteEffects(eff);
            return;
        }

        boolean configured = false;
        EXTEfx.alEffecti(eff, EXTEfx.AL_EFFECT_TYPE, EXTEfx.AL_EFFECT_EAXREVERB);
        if (AL10.alGetError() == AL10.AL_NO_ERROR) {
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_DENSITY, 0.75F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_DIFFUSION, 0.65F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_GAIN, 0.36F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_GAINHF, 0.52F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_GAINLF, 0.85F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_DECAY_TIME, 0.24F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_DECAY_HFRATIO, 0.65F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_REFLECTIONS_GAIN, 0.85F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_REFLECTIONS_DELAY, 0.008F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_LATE_REVERB_GAIN, 0.32F);
            EXTEfx.alEffectf(eff, EXTEfx.AL_EAXREVERB_LATE_REVERB_DELAY, 0.014F);
            configured = (AL10.alGetError() == AL10.AL_NO_ERROR);
        }

        if (!configured) {
            EXTEfx.alEffecti(eff, EXTEfx.AL_EFFECT_TYPE, EXTEfx.AL_EFFECT_REVERB);
            if (AL10.alGetError() == AL10.AL_NO_ERROR) {
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_DENSITY, 0.75F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_DIFFUSION, 0.65F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_GAIN, 0.36F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_GAINHF, 0.52F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_DECAY_TIME, 0.24F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_DECAY_HFRATIO, 0.65F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_REFLECTIONS_GAIN, 0.85F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_REFLECTIONS_DELAY, 0.008F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_LATE_REVERB_GAIN, 0.32F);
                EXTEfx.alEffectf(eff, EXTEfx.AL_REVERB_LATE_REVERB_DELAY, 0.014F);
                configured = (AL10.alGetError() == AL10.AL_NO_ERROR);
            }
        }

        if (!configured) {
            EXTEfx.alDeleteEffects(eff);
            EXTEfx.alDeleteAuxiliaryEffectSlots(slot);
            return;
        }

        EXTEfx.alAuxiliaryEffectSloti(slot, EXTEfx.AL_EFFECTSLOT_EFFECT, eff);
        if (AL10.alGetError() != AL10.AL_NO_ERROR) {
            EXTEfx.alDeleteEffects(eff);
            EXTEfx.alDeleteAuxiliaryEffectSlots(slot);
            return;
        }

        auxEffectSlot = slot;
        reverbEffect = eff;
        reverbSupported = true;
    }

    private static void deleteFiltersSafe(int[] filters) {
        for (int f : filters) {
            if (f != 0) {
                EXTEfx.alDeleteFilters(f);
            }
        }
    }

    private static void updateFilterParameters(float factor) {
        if (Math.abs(factor - lastUpdatedFilterFactor) <= 0.0001F) {
            return;
        }
        lastUpdatedFilterFactor = factor;
        for (AcousticZone z : FILTERED_ZONES) {
            int filterId = zoneFilters[z.ordinal()];
            if (filterId != 0) {
                float gain = Mth.clamp(Mth.lerp(factor, 1.0F, z.gain), 0.0F, 1.0F);
                float gainHF = Mth.clamp(Mth.lerp(factor, 1.0F, z.gainHF), 0.0F, 1.0F);
                EXTEfx.alFilterf(filterId, EXTEfx.AL_LOWPASS_GAIN, gain);
                EXTEfx.alFilterf(filterId, EXTEfx.AL_LOWPASS_GAINHF, gainHF);
            }
        }
        if (reverbSupported && auxEffectSlot != 0) {
            EXTEfx.alAuxiliaryEffectSlotf(auxEffectSlot, EXTEfx.AL_EFFECTSLOT_GAIN, Mth.clamp(factor * 0.85F, 0.0F, 1.0F));
        }
    }

    private static void applyZoneOnAudioThread(Channel channel, AcousticZone zone, float factor) {
        if (!ensureEfxInitialized()) {
            return;
        }
        int sourceId = ((ChannelAccessor) channel).hbm_m$getSource();
        if (sourceId == 0) {
            return;
        }
        if (zone == AcousticZone.INTERIOR || factor <= ACTIVE_EPSILON) {
            detachSource(sourceId);
            return;
        }
        SourceState state = managedSources.get(sourceId);
        if (state != null && state.zone == zone && Math.abs(state.factor - factor) <= 0.0001F) {
            return;
        }
        updateFilterParameters(factor);
        int filterId = zoneFilters[zone.ordinal()];
        if (filterId != 0) {
            AL10.alSourcei(sourceId, EXTEfx.AL_DIRECT_FILTER, filterId);
            if (reverbSupported && auxEffectSlot != 0) {
                int slot = zone.useCabinReverb ? auxEffectSlot : EXTEfx.AL_EFFECTSLOT_NULL;
                AL11.alSource3i(sourceId, EXTEfx.AL_AUXILIARY_SEND_FILTER, slot, 0, EXTEfx.AL_FILTER_NULL);
            }
            if (state == null) {
                managedSources.put(sourceId, new SourceState(zone, factor));
            } else {
                state.zone = zone;
                state.factor = factor;
            }
        }
    }

    private static void detachIfManaged(Channel channel) {
        int sourceId = ((ChannelAccessor) channel).hbm_m$getSource();
        if (sourceId != 0) {
            detachSource(sourceId);
        }
    }

    private static void detachSource(int sourceId) {
        if (managedSources.remove(sourceId) != null) {
            AL10.alSourcei(sourceId, EXTEfx.AL_DIRECT_FILTER, EXTEfx.AL_FILTER_NULL);
            if (reverbSupported) {
                AL11.alSource3i(sourceId, EXTEfx.AL_AUXILIARY_SEND_FILTER, EXTEfx.AL_EFFECTSLOT_NULL, 0, EXTEfx.AL_FILTER_NULL);
            }
        }
    }
}
