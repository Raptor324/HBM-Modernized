package com.hbm_m.client.compat.sbw;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.hbm_m.client.sound.VehicleCabinSoundEngine;
import com.hbm_m.compat.sbw.Brdm2Entity;
import com.hbm_m.compat.sbw.Brdm2Skin;
import com.hbm_m.compat.sbw.SbwCompat;
import com.hbm_m.sound.ModSounds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side looping sounds for the BRDM-2.
 */
public final class Brdm2WaterSoundInstance {

    private static final Map<Integer, HullSwimLoop> SWIM_LOOPS = new HashMap<>();
    private static final Map<Integer, WaterjetLoop> JET_LOOPS = new HashMap<>();
    private static CabinRainRoofLoop activeRainLoop;
    private static final Map<Brdm2Entity, WeakReference<WheelLoop>> WHEEL_LOOPS = new WeakHashMap<>();
    private static final Map<Brdm2Entity, ChainCadence> CHAIN_SOUNDS = new WeakHashMap<>();
    private static final Map<Brdm2Entity, Integer> ENGINE_SOUND_GEN = new WeakHashMap<>();
    private static final Map<Brdm2Entity, Boolean> ENGINE_SOUND_MUTED = new WeakHashMap<>();

    private Brdm2WaterSoundInstance() { }

    public static void tickClientWaterSounds(Brdm2Entity brdm) {
        tickEngineSoundRecovery(brdm);
        tickCabinRainSound(brdm);
        tickWheelSound(brdm);
        if (brdm.isRemoved() || brdm.isWreck() || brdm.isAirdropping() || !brdm.isInWater()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.getSoundSourceVolume(SoundSource.AMBIENT) <= 0F) {
            return;
        }
        var manager = mc.getSoundManager();
        int id = brdm.getId();
        HullSwimLoop swim = SWIM_LOOPS.get(id);
        if (swim == null || swim.isStopped() || !manager.isActive(swim)) {
            swim = new HullSwimLoop(brdm);
            SWIM_LOOPS.put(id, swim);
            manager.play(swim);
        }
        if (brdm.engineRunning() && brdm.getWaterAnim(1.0F) > 0.4F) {
            WaterjetLoop jet = JET_LOOPS.get(id);
            if (jet == null || jet.isStopped() || !manager.isActive(jet)) {
                jet = new WaterjetLoop(brdm);
                JET_LOOPS.put(id, jet);
                manager.play(jet);
            }
        }
    }

    /**
     * SuperbWarfare only starts {@code VehicleSoundInstance.EngineSound} on the {@code !wasEngineRunning -> engineRunning}
     * edge. On resource reload (F3+T) or when {@link SoundSource#AMBIENT} transitions from 0 to audible, SoundEngine drops
     * the loop without flipping {@code engineRunning()}, so re-trigger it here.
     */
    private static void tickEngineSoundRecovery(Brdm2Entity brdm) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || brdm.isRemoved() || brdm.isWreck() || !brdm.engineRunning()) {
            ENGINE_SOUND_GEN.remove(brdm);
            ENGINE_SOUND_MUTED.remove(brdm);
            return;
        }
        boolean ambientAudible = mc.options.getSoundSourceVolume(SoundSource.AMBIENT) > 0F;
        int gen = VehicleCabinSoundEngine.getSoundEngineGeneration();
        Integer prevGen = ENGINE_SOUND_GEN.put(brdm, gen);
        Boolean wasMuted = ENGINE_SOUND_MUTED.put(brdm, !ambientAudible);
        if (ambientAudible && ((prevGen != null && prevGen != gen) || Boolean.TRUE.equals(wasMuted))) {
            VehicleEntity.playEngineSound.accept(brdm);
        }
    }

    private static boolean wheelsRolling(Brdm2Entity brdm) {
        return brdm.onGround() && !brdm.isRemoved() && !brdm.isWreck() && !brdm.isAirdropping()
                && !brdm.isInWater() && !brdm.isInLava() && brdm.getDeltaMovement().horizontalDistanceSqr() > 0.0009;
    }

    private static void tickWheelSound(Brdm2Entity brdm) {
        boolean chains = brdm.getSkin() == Brdm2Skin.WINTER.getId();
        if ((!chains && brdm.getIceSkid() < 0.04F) || !wheelsRolling(brdm)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.distanceToSqr(brdm) > 16 * 16) return;
        var manager = mc.getSoundManager();
        if (mc.options.getSoundSourceVolume(SoundSource.AMBIENT) <= 0F) return;
        if (chains) {
            CHAIN_SOUNDS.computeIfAbsent(brdm, key -> new ChainCadence()).tick(brdm);
            return;
        }
        var ref = WHEEL_LOOPS.get(brdm);
        WheelLoop loop = ref == null ? null : ref.get();
        if (loop == null || loop.isStopped() || !manager.isActive(loop)) {
            loop = new WheelLoop(brdm);
            WHEEL_LOOPS.put(brdm, new WeakReference<>(loop));
            manager.play(loop);
        }
    }

    private static final class ChainCadence {
        private double phase;
        private int contact;
        private int lastTick = -2;

        void tick(Brdm2Entity brdm) {
            float speed = Math.min(1F, (float) brdm.getDeltaMovement().horizontalDistance());
            // Overlap the short chain attacks. Carry fractional ticks across speed changes.
            if (lastTick != brdm.tickCount - 1) phase = 1.0;
            else phase += (7.0 + 11.0 * speed) / 20.0;
            lastTick = brdm.tickCount;
            if (phase < 1.0) return;
            phase -= 1.0;
            var random = brdm.level().getRandom();
            float gain = (0.12F + 0.10F * speed) * (0.94F + random.nextFloat() * 0.06F);
            // Alternate wheel contacts without building a model matrix for each click.
            int wheel = contact++ & 3;
            double side = (wheel & 1) == 0 ? 1.25 : -1.25;
            double forward = wheel < 2 ? 1.79 : -2.19;
            float yaw = brdm.getYRot() * Mth.DEG_TO_RAD;
            float sin = Mth.sin(yaw), cos = Mth.cos(yaw);
            brdm.level().playLocalSound(brdm.getX() + side * cos - forward * sin, brdm.getY() + 0.31,
                    brdm.getZ() + side * sin + forward * cos, ModSounds.BRDM_CHAINS.get(),
                    SoundSource.AMBIENT, gain, 0.94F + random.nextFloat() * 0.06F, false);
        }
    }

    private static final class WheelLoop extends AbstractTickableSoundInstance {
        private final Brdm2Entity brdm;

        WheelLoop(Brdm2Entity brdm) {
            super(ModSounds.BRDM_SKID.get(), SoundSource.AMBIENT, brdm.level().getRandom());
            this.brdm = brdm;
            looping = true;
            volume = 0.01F;
            tick();
        }

        @Override
        public void tick() {
            var player = Minecraft.getInstance().player;
            boolean rolling = player != null && player.distanceToSqr(brdm) < 18 * 18 && wheelsRolling(brdm)
                    && brdm.getSkin() != Brdm2Skin.WINTER.getId();
            float speed = Mth.clamp((float) brdm.getDeltaMovement().horizontalDistance(), 0F, 1F);
            float gain = brdm.upInputDown() ? 2.60F : 1.70F;
            float target = rolling ? gain * brdm.getIceSkid() : 0F;
            volume = Mth.lerp(target > volume ? 0.68F : 0.32F, volume, target);
            pitch = 0.62F + speed * 0.20F;
            x = brdm.getX();
            y = brdm.getY() + 0.35;
            z = brdm.getZ();
            if (target == 0F && volume < 0.005F) stop();
        }
    }

    private static void tickCabinRainSound(Brdm2Entity brdm) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getVehicle() != brdm || !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (mc.options.getSoundSourceVolume(SoundSource.WEATHER) <= 0F || !isRainHittingRoof(brdm)) {
            return;
        }
        var manager = mc.getSoundManager();
        if (activeRainLoop == null || activeRainLoop.isStopped()
                || activeRainLoop.brdm != brdm || !manager.isActive(activeRainLoop)) {
            activeRainLoop = new CabinRainRoofLoop(brdm);
            manager.play(activeRainLoop);
        }
    }

    private static boolean isRainHittingRoof(Brdm2Entity brdm) {
        if (brdm.isRemoved() || brdm.isWreck() || brdm.isAirdropping()) {
            return false;
        }
        net.minecraft.world.level.Level level = brdm.level();
        if (!level.isRaining()) {
            return false;
        }
        net.minecraft.core.BlockPos roofPos = brdm.blockPosition().above(2);
        return level.canSeeSky(roofPos)
                && level.getBiome(roofPos).value().getPrecipitationAt(roofPos)
                == net.minecraft.world.level.biome.Biome.Precipitation.RAIN;
    }

    private static SoundEvent resolveSwimSound() {
        return BuiltInRegistries.SOUND_EVENT
                .getOptional(ResourceLocation.fromNamespaceAndPath(SbwCompat.SBW_MOD_ID, "vehicle_swim"))
                .orElse(SoundEvents.BOAT_PADDLE_WATER);
    }

    private static final class HullSwimLoop extends AbstractTickableSoundInstance {

        private final Brdm2Entity brdm;
        private int fade = 0;

        HullSwimLoop(Brdm2Entity brdm) {
            super(resolveSwimSound(), SoundSource.AMBIENT, brdm.level().getRandom());
            this.brdm = brdm;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.x = brdm.getX();
            this.y = brdm.getY() + 0.8D;
            this.z = brdm.getZ();
        }

        @Override
        public void tick() {
            boolean active = !brdm.isRemoved() && !brdm.isWreck() && !brdm.isAirdropping() && brdm.isInWater();
            if (active) {
                if (fade < 10) fade++;
            } else {
                if (fade > 0) fade--;
                if (fade <= 0) {
                    SWIM_LOOPS.remove(brdm.getId(), this);
                    this.stop();
                    return;
                }
            }
            this.x = brdm.getX();
            this.y = brdm.getY() + 0.8D;
            this.z = brdm.getZ();
            float speed = (float) brdm.getDeltaMovement().horizontalDistance();
            float t = Mth.clamp(speed * 2.5F, 0.0F, 1.0F);
            this.volume = (0.18F + 0.77F * t) * (fade / 10.0F);
            this.pitch = 0.85F + 0.30F * t;
        }
    }

    private static final class WaterjetLoop extends AbstractTickableSoundInstance {

        private final Brdm2Entity brdm;
        private int fade = 0;

        WaterjetLoop(Brdm2Entity brdm) {
            super(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, SoundSource.AMBIENT, brdm.level().getRandom());
            this.brdm = brdm;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            Vec3 nozzle = brdm.modelToWorld(0.0D, 1.05D, -2.85D);
            this.x = nozzle.x;
            this.y = nozzle.y;
            this.z = nozzle.z;
        }

        @Override
        public void tick() {
            boolean active = !brdm.isRemoved() && !brdm.isWreck() && !brdm.isAirdropping()
                    && brdm.isInWater() && brdm.engineRunning() && brdm.getWaterAnim(1.0F) > 0.35F;
            if (active) {
                if (fade < 8) fade++;
            } else {
                if (fade > 0) fade--;
                if (fade <= 0) {
                    JET_LOOPS.remove(brdm.getId(), this);
                    this.stop();
                    return;
                }
            }
            Vec3 nozzle = brdm.modelToWorld(0.0D, 1.05D, -2.85D);
            this.x = nozzle.x;
            this.y = nozzle.y;
            this.z = nozzle.z;
            float jp = brdm.getWaterjetPower();
            this.volume = (0.16F + 0.68F * jp) * (fade / 8.0F);
            this.pitch = 0.88F + 0.62F * jp;
        }
    }

    private static final class CabinRainRoofLoop extends AbstractTickableSoundInstance {

        final Brdm2Entity brdm;
        private int fade = 0;

        CabinRainRoofLoop(Brdm2Entity brdm) {
            super(ModSounds.BRDM_ROOF_RAIN.get(), SoundSource.WEATHER, brdm.level().getRandom());
            this.brdm = brdm;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            // Stereo roof impacts stay fixed around the listener as the vehicle moves.
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.pitch = 0.97F + random.nextFloat() * 0.06F;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            boolean active = mc.player != null
                    && mc.player.getVehicle() == brdm
                    && mc.options.getCameraType().isFirstPerson()
                    && isRainHittingRoof(brdm);
            if (active) {
                if (fade < 8) fade++;
            } else {
                fade = Math.max(0, fade - 2);
                if (fade <= 0) {
                    if (activeRainLoop == this) {
                        activeRainLoop = null;
                    }
                    this.stop();
                    return;
                }
            }
            float thunder = brdm.level().getThunderLevel(1.0F);
            this.volume = (0.4F + 0.2F * thunder) * (fade / 8.0F);
        }
    }
}
