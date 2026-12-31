package com.hbm_m.api.space;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Facade of the Space interface of NTM Modernized.
 *
 * <p>Without an addon, {@link #env()} returns Earth ({@link #EARTH}); HBM then behaves identically to without this API.
 * An addon (e.g. Space Modernized) sets its implementation once in the mod constructor via
 * {@link #setEnvironment(SpaceEnvironment)}. NTM Modernized has no dependency on the addon.
 *
 * <p>The static shorthands ({@link #breatheAir}, {@link #gravity}, ...) are the call sites in HBM - they
 * catch {@code level == null} and return the Earth value.
 */
public final class SpaceApi {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Default Earth environment (all methods = default values from {@link SpaceEnvironment}). */
    public static final SpaceEnvironment EARTH = new SpaceEnvironment() { };

    private static volatile SpaceEnvironment environment = EARTH;
    private static volatile boolean installed = false;
    private static final List<NuclearDetonation.Listener> NUKE_LISTENERS = new CopyOnWriteArrayList<>();

    private SpaceApi() {}

    // ───────────────────────────── Registration ─────────────────────────────

    /** Active environment, never null. */
    public static SpaceEnvironment env() {
        return environment;
    }

    /** true once an addon has set an environment. Used at sites whose Space version also differs on Earth. */
    public static boolean isInstalled() {
        return installed;
    }

    private static volatile SatelliteHooks satelliteHooks = SatelliteHooks.DEFAULT;

    /** W-R6C-2: set addon satellite hooks (once, mod constructor). */
    public static void setSatelliteHooks(SatelliteHooks hooks) {
        satelliteHooks = hooks == null ? SatelliteHooks.DEFAULT : hooks;
    }

    private static volatile Lpw2Hooks lpw2Hooks = Lpw2Hooks.DEFAULT;

    /**
     * W-R6B-1: LPW-2 as station thruster. <b>Set only in the addon mod constructor</b> (before block registration).
     */
    public static void setLpw2Hooks(Lpw2Hooks hooks) {
        lpw2Hooks = hooks == null ? Lpw2Hooks.DEFAULT : hooks;
    }

    /** Current LPW-2 hooks (never null). */
    public static Lpw2Hooks lpw2() {
        return lpw2Hooks;
    }

    private static volatile BedrockOreHooks bedrockOreHooks = BedrockOreHooks.DEFAULT;

    /** W-R8B-1: addon bedrock ore hooks (mod constructor, client + server). */
    public static void setBedrockOreHooks(BedrockOreHooks hooks) {
        bedrockOreHooks = hooks == null ? BedrockOreHooks.DEFAULT : hooks;
    }

    /** Current bedrock ore hooks (never null, {@link BedrockOreHooks#DEFAULT} without addon). */
    public static BedrockOreHooks bedrockOres() {
        return bedrockOreHooks;
    }

    private static volatile ForkRules forkRules = ForkRules.MASTER;

    /** E1-E17: addon fork rules (once, mod constructor). null = Master. */
    public static void setForkRules(ForkRules rules) {
        forkRules = rules == null ? ForkRules.MASTER : rules;
    }

    /** Current fork rules (never null, {@link ForkRules#MASTER} without addon). */
    public static ForkRules fork() {
        return forkRules;
    }

    /** Shorthand: {@code fork().active()} - true only with an addon that enables fork deviations. */
    public static boolean forkActive() {
        return forkRules.active();
    }

    private static volatile WandDHook wandDHook = WandDHook.DEFAULT;

    /** Debug wand {@code wand_d}: addon's Space version (once, mod constructor). null = HBM. */
    public static void setWandDHook(WandDHook hook) {
        wandDHook = hook == null ? WandDHook.DEFAULT : hook;
    }

    /** Current {@code wand_d} hook (never null, {@link WandDHook#DEFAULT} without addon). */
    public static WandDHook wandD() {
        return wandDHook;
    }

    /** Current satellite hooks (never null, {@link SatelliteHooks#DEFAULT} without addon). */
    public static SatelliteHooks satellites() {
        return satelliteHooks;
    }

    /**
     * Sets the environment (once, in the addon's mod constructor). A second call replaces the first environment and
     * is logged as a warning (two space addons simultaneously are not intended).
     */
    public static synchronized void setEnvironment(SpaceEnvironment env) {
        Objects.requireNonNull(env, "env");
        if (installed && env != environment) {
            LOGGER.warn("[hbm_m] SpaceApi.setEnvironment called twice: {} replaces {}", env.getClass().getName(),
                    environment.getClass().getName());
        }
        environment = env;
        installed = env != EARTH;
    }

    /** For tests only: reset back to Earth. */
    public static synchronized void resetToEarth() {
        environment = EARTH;
        installed = false;
        satelliteHooks = SatelliteHooks.DEFAULT;
        lpw2Hooks = Lpw2Hooks.DEFAULT;
        bedrockOreHooks = BedrockOreHooks.DEFAULT;
        forkRules = ForkRules.MASTER;
        wandDHook = WandDHook.DEFAULT;
    }

    // ───────────────────────────── Nukleare Detonationen ─────────────────────────────

    /** Registers a listener for nuclear detonations (original {@code CelestialNukeShockHandler}). */
    public static void onNuclearDetonation(NuclearDetonation.Listener listener) {
        NUKE_LISTENERS.add(Objects.requireNonNull(listener, "listener"));
    }

    public static void removeNuclearDetonationListener(NuclearDetonation.Listener listener) {
        NUKE_LISTENERS.remove(listener);
    }

    /** Called from HBM (e.g., {@code ExplosionNukeSmall}); server-side only, listener errors do not disrupt HBM. */
    public static void fireNuclearDetonation(Level level, double x, double y, double z, float blastRadius, NuclearDetonation.Kind kind) {
        if (level == null || level.isClientSide || NUKE_LISTENERS.isEmpty()) return;
        NuclearDetonation d = new NuclearDetonation(level, x, y, z, blastRadius, kind);
        for (NuclearDetonation.Listener l : NUKE_LISTENERS) {
            try {
                l.onDetonation(d);
            } catch (RuntimeException e) {
                LOGGER.error("[hbm_m] nuclear detonation listener {} failed", l, e);
            }
        }
    }

    // ───────────────────────────── Shorthand helpers for HBM call sites ─────────────────────────────

    /** {@link SpaceEnvironment#consumeOxygen}; Original {@code TileEntityMachineBase.breatheAir}. */
    public static boolean breatheAir(@Nullable Level level, BlockPos pos, int amount) {
        if (level == null) return true;
        return environment.consumeOxygen(level, pos, amount);
    }

    /** {@link SpaceEnvironment#gravity(LivingEntity)} in NTM units. */
    public static float gravity(LivingEntity entity) {
        if (entity == null || entity.level() == null) return SpaceEnvironment.STANDARD_GRAVITY;
        return environment.gravity(entity);
    }

    /** {@link SpaceEnvironment#inOrbit}. */
    public static boolean inOrbit(@Nullable Level level) {
        return level != null && environment.inOrbit(level);
    }

    /** {@link SpaceEnvironment#overridesSky}. */
    public static boolean overridesSky(@Nullable Level level) {
        return level != null && environment.overridesSky(level);
    }

    /** {@link SpaceEnvironment#solarIntensity}. */
    public static float solarIntensity(@Nullable Level level, BlockPos pos) {
        if (level == null) return 1.0F;
        return environment.solarIntensity(level, pos);
    }

    /** {@link SpaceEnvironment#emitGas}. */
    public static void emitGas(@Nullable Level level, BlockPos pos, ResourceLocation fluid, int mb) {
        if (level == null || mb <= 0) return;
        environment.emitGas(level, pos, fluid, mb);
    }

    /** {@link SpaceEnvironment#pressure}. */
    public static double pressure(@Nullable Level level, BlockPos pos) {
        if (level == null) return SpaceEnvironment.STANDARD_PRESSURE;
        return environment.pressure(level, pos);
    }

    /** {@link SpaceEnvironment#bodyPressure}. */
    public static double bodyPressure(@Nullable Level level) {
        if (level == null) return SpaceEnvironment.STANDARD_PRESSURE;
        return environment.bodyPressure(level);
    }

    /** {@link SpaceEnvironment#drawAtmosphere} (Ansaugstutzen). */
    public static boolean drawAtmosphere(@Nullable Level level, BlockPos pos, int mb) {
        if (level == null) return true;
        return environment.drawAtmosphere(level, pos, Math.max(0, mb));
    }

    /**
     * Original {@code TileEntityCondenser.updateEntity} (NTM Space): true = steam <b>and</b> water evaporate instead
     * of condensing (Tom firestorm under open sky, or without {@code vacuumOptimised} in vacuum/orbit or
     * below 0.01 atm). Always false without addon - the firestorm part is also Space-fork-specific (Master 5771 lacks
     * it) and therefore remains bound to {@link #isInstalled()}.
     */
    public static boolean condenserEvaporates(@Nullable Level level, BlockPos pos, boolean vacuumOptimised) {
        if (level == null || !installed || level.isClientSide) return false;
        int light = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
        boolean evaporate = light > 7 && com.hbm_m.saveddata.TomSaveData.forWorld(level).fire > 1e-5;
        if (!evaporate && !vacuumOptimised) {
            evaporate = environment.inOrbit(level) || environment.bodyPressure(level) < 0.01D;
        }
        return evaporate;
    }

    /** Client-Overlay "REQUIRES ATMOSPHERE" (Original {@code MachineCondenser/MachineTower*.printHook}). */
    public static boolean condenserNeedsAtmosphere(@Nullable Level level, boolean vacuumOptimised) {
        if (level == null || vacuumOptimised) return false;
        return environment.inOrbit(level) || environment.bodyPressure(level) < 0.01D;
    }

    /**
     * Blinking overlay line {@code "! ! ! REQUIRES ATMOSPHERE ! ! !"} (original {@code "&[" + (getBlink() ? 0xff0000 :
     * 0xffff00) + "&]! ! ! " + atmosphere.noVacuum + " ! ! !"}). The language key comes from the addon (Space-Lang),
     * fallback = original English text.
     */
    public static net.minecraft.network.chat.Component noVacuumWarning() {
        int color = com.hbm_m.util.BobMathUtil.getBlink() ? 0xff0000 : 0xffff00;
        return net.minecraft.network.chat.Component.literal("! ! ! ")
                .append(net.minecraft.network.chat.Component.translatableWithFallback("atmosphere.noVacuum", "REQUIRES ATMOSPHERE"))
                .append(" ! ! !")
                .withStyle(s -> s.withColor(net.minecraft.network.chat.TextColor.fromRgb(color)));
    }

    /** {@link SpaceEnvironment#onLivingTick} (server-only). */
    public static void livingTick(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) return;
        environment.onLivingTick(entity);
    }

    /** {@link SpaceEnvironment#onDecontaminate} (server-only). */
    public static void decontaminate(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) return;
        environment.onDecontaminate(entity);
    }

    /** {@link SpaceEnvironment#ambientRadiation}. */
    public static float ambientRadiation(@Nullable Level level, BlockPos pos) {
        if (level == null) return 0.0F;
        return environment.ambientRadiation(level, pos);
    }

    /** {@link SpaceEnvironment#body}. */
    public static ResourceLocation body(@Nullable Level level) {
        if (level == null) return SpaceEnvironment.EARTH;
        return environment.body(level);
    }

    /**
     * Water table as fluid; {@code null} = no water table or in orbit (original {@code TileEntityMachinePumpBase}:
     * {@code WorldProviderOrbit -> false}, {@code CBT_Water == null -> false}). Earth: {@code defaultWater}.
     */
    @Nullable
    public static Fluid waterTableFluid(@Nullable Level level, Fluid defaultWater) {
        if (level == null) return defaultWater;
        if (environment.inOrbit(level)) return null;
        ResourceLocation id = environment.waterTableFluid(level);
        if (id == null) return null;
        if (SpaceEnvironment.HBM_WATER.equals(id)) return defaultWater;
        Fluid f = BuiltInRegistries.FLUID.get(id);
        return f == null || f == Fluids.EMPTY ? null : f;
    }
}
