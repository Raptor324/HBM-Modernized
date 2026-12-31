package com.hbm_m.api.space;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import com.hbm_m.api.fluids.HbmFluidRegistry;
import com.hbm_m.inventory.fluid.FluidContainerDefs;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.trait.FluidTrait;

import dev.architectury.registry.registries.DeferredRegister;

import net.minecraft.world.level.material.Fluid;

/**
 * Public fluid registration for addons (NTM Space: 62 new {@code Fluids}). HBM's internal registration
 * ({@code ModFluids.registerFluid/registerGas}) is private and bound to the {@code hbm_m} namespace; this facade
 * creates fluids in the <b>addon</b> DeferredRegister (Architectury, identical on both loaders) and registers them
 * in HBM's tables so HBM tanks, networks, fluid identifiers, and GUIs treat them as {@code FluidType}.
 *
 * <p>Addon workflow (mod constructor, before {@code register.register()}):
 * <pre>{@code
 * FluidEntry DUNAAIR = HbmFluidApi.registerGas(SPACE_FLUIDS, "space_m", "dunaair", 0xD8A887);
 * HbmFluidApi.insertAfter(ModFluids.OXYGEN, DUNAAIR);           // GUI order
 * // after registration (common setup): traits/temperature/hazard diamond
 * HbmFluidApi.addTraits(DUNAAIR.getSource(), new FluidTraitSimple.FT_Gaseous());
 * }</pre>
 *
 * <p>Notes: The fluid name (registry path without namespace) is globally unique across HBM ({@code FluidType.getName()}).
 * GUI texture ({@code <namespace>:textures/gui/fluids/<name>.png}), tank texture ({@code <namespace>:block/tank/tank_<name>})
 * and world icon ({@code <namespace>:gui/fluids/<name>}) are looked up in the fluid's namespace (fallback for missing
 * tank textures: {@code hbm_m:block/tank/tank_none}).
 */
public final class HbmFluidApi {

    private HbmFluidApi() {}

    /** Dichte/Viskositaet wie {@code ModFluids.registerFluid(name, color)}. */
    public static ModFluids.FluidEntry registerFluid(DeferredRegister<Fluid> register, String namespace, String name, int color) {
        return register(register, namespace, name, 1000, 1000, color);
    }

    /** Wie {@code ModFluids.registerGas}. */
    public static ModFluids.FluidEntry registerGas(DeferredRegister<Fluid> register, String namespace, String name, int color) {
        return register(register, namespace, name, -100, 100, color);
    }

    /** Wie {@code ModFluids.registerHeavyFluid}. */
    public static ModFluids.FluidEntry registerHeavyFluid(DeferredRegister<Fluid> register, String namespace, String name, int color) {
        return register(register, namespace, name, 1500, 2000, color);
    }

    /** Wie {@code ModFluids.registerPlasma}. */
    public static ModFluids.FluidEntry registerPlasma(DeferredRegister<Fluid> register, String namespace, String name, int color) {
        return register(register, namespace, name, -50, 50, color);
    }

    /**
     * Registers source + flowing forms in the addon register and adds them to {@code ModFluids.getEntry/getAllEntries/getTintColor}.
     * Without {@link #insertAfter}, the fluid does not appear in the fluid identifier.
     */
    public static ModFluids.FluidEntry register(DeferredRegister<Fluid> register, String namespace, String name,
                                                int density, int viscosity, int color) {
        ModFluids.FluidEntry e = ModFluids.createFluid(register, namespace, name, density, viscosity, color);
        ModFluids.registerExternal(name, e, color);
        return e;
    }

    /** Insert into GUI order (after {@code anchor}, null = at the end). */
    public static void insertAfter(@Nullable ModFluids.FluidEntry anchor, ModFluids.FluidEntry entry) {
        HbmFluidRegistry.insertAfter(anchor, entry);
    }

    /** Attach traits (after registration, e.g. common setup). */
    public static void addTraits(Fluid fluid, FluidTrait... traits) {
        FluidType.forFluid(fluid).addTraits(traits);
    }

    /** {@code FluidType} of the fluid (temperature, hazard diamond, traits). */
    public static FluidType type(Fluid fluid) {
        return FluidType.forFluid(fluid);
    }

    // ═════════════════════════ Containers (W-R4A-1) ═════════════════════════

    /**
     * Register a canister ({@code canister_full}) for a fluid - Original {@code FluidType.addContainers(new
     * CD_Canister(color))}. Call at the latest during common setup (before the first recipe/container query).
     */
    public static void addCanister(Fluid fluid, int color) {
        FluidContainerDefs.registerCanister(FluidType.forFluid(fluid).getName(), color);
    }

    /** Gasflasche ({@code gas_full}) - Original {@code addContainers(new CD_Gastank(bottle, label))}. */
    public static void addGastank(Fluid fluid, int bottleColor, int labelColor) {
        FluidContainerDefs.registerGastank(FluidType.forFluid(fluid).getName(), bottleColor, labelColor);
    }

    // ═════════════════════ Reihenfolge Fluid-Setup (W-R4A-2) ═════════════════════

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<Runnable> AFTER_DEFAULTS = new ArrayList<>();
    private static boolean defaultsApplied;

    /**
     * Executes {@code action} once HBM has finished its fluid bootstrap ({@code ModFluidTraitsBootstrap.registerAll}:
     * traits, temperatures, heating/cooling chains, computed fuel values, estimated hazard diamonds of all
     * {@code ModFluids} entries) - guaranteed <b>afterward</b>, so addon values are not overwritten.
     * If the bootstrap has already run, {@code action} executes immediately on the calling thread.
     * Each action runs exactly once; exceptions are logged and do not interrupt others.
     * Typically called in the addon mod constructor.
     */
    public static void afterHbmFluidDefaults(Runnable action) {
        synchronized (AFTER_DEFAULTS) {
            if (!defaultsApplied) {
                AFTER_DEFAULTS.add(action);
                return;
            }
        }
        runSafely(action);
    }

    /** true once HBM's fluid bootstrap has run. */
    public static boolean fluidDefaultsApplied() {
        synchronized (AFTER_DEFAULTS) {
            return defaultsApplied;
        }
    }

    /** HBM only: at the end of {@code ModFluidTraitsBootstrap.registerAll}. Further calls have no effect. */
    public static void fireFluidDefaultsApplied() {
        List<Runnable> pending;
        synchronized (AFTER_DEFAULTS) {
            if (defaultsApplied) return;
            defaultsApplied = true;
            pending = new ArrayList<>(AFTER_DEFAULTS);
            AFTER_DEFAULTS.clear();
        }
        for (Runnable r : pending) runSafely(r);
    }

    private static void runSafely(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            LOGGER.error("[hbm_m] afterHbmFluidDefaults action {} failed", r, e);
        }
    }
}
