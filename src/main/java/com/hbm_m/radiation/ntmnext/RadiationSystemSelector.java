// Port-specific class (NTM Modernized): selection between Raptor's radiation system and the
// NTM-Next port as well as lifecycle integration of the NTM-Next system.

package com.hbm_m.radiation.ntmnext;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.radiation.ChunkRadiationHandler;
import com.hbm_m.radiation.ChunkRadiationHandlerSimple;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.TickEvent;

/**
 * Selects the world radiation system at server startup ({@link ModClothConfig#radiationSystem}).
 *
 * <p>The mode is only applied in {@code SERVER_BEFORE_START}, so switching it in the config only
 * takes effect after the next world restart. {@code ChunkRadiationManager.getProxy()} queries
 * {@link #needsNewProxy} and recreates the handler at most once per server start.
 */
public final class RadiationSystemSelector {

    private static volatile ModClothConfig.RadiationSystemMode activeMode =
            ModClothConfig.RadiationSystemMode.RAPTOR;
    private static boolean registered;

    private RadiationSystemSelector() {}

    /** Call from MainRegistry (shared initialization). */
    public static void init() {
        if (registered) return;
        registered = true;

        LifecycleEvent.SERVER_BEFORE_START.register(
                server -> {
                    activeMode = ModClothConfig.get().radiationSystem;
                    if (activeMode == null) activeMode = ModClothConfig.RadiationSystemMode.RAPTOR;
                    MainRegistry.LOGGER.info("[NtmRadiation] world radiation system: {}", activeMode);
                    if (isAdvanced()) {
                        NtmRadiationSystem.serverStopping = false;
                        NtmRadiationSystem.ticks = 0L;
                        NtmRadiationSystem.radiationFuture = NtmRadiationSystem.COMPLETED;
                        NtmRadiationSystem.worldMap.clear();
                        NtmRadiationSystem.nearFields.clear();
                        NtmRadiationDataLoader.load(server);
                        NtmRadiationSystem.onLoadComplete();
                    }
                });

        TickEvent.SERVER_POST.register(
                server -> {
                    if (isAdvanced()) NtmRadiationSystem.tickSim(server);
                });

        LifecycleEvent.SERVER_LEVEL_SAVE.register(
                level -> {
                    if (isAdvanced()) NtmRadiationSystem.onLevelSave(level);
                });

        LifecycleEvent.SERVER_STOPPING.register(
                server -> {
                    if (isAdvanced()) NtmRadiationSystem.onServerStopping(server);
                });
    }

    /** Active mode of this server run. */
    public static ModClothConfig.RadiationSystemMode activeMode() {
        return activeMode;
    }

    public static boolean isAdvanced() {
        return activeMode == ModClothConfig.RadiationSystemMode.ADVANCED;
    }

    /** Does the existing handler no longer match the mode of this server run? */
    public static boolean needsNewProxy(ChunkRadiationHandler current) {
        return (current instanceof ChunkRadiationHandlerNTMNext) != isAdvanced();
    }

    /** Creates the handler for the active mode. */
    public static ChunkRadiationHandler createProxy() {
        return isAdvanced() ? new ChunkRadiationHandlerNTMNext() : new ChunkRadiationHandlerSimple();
    }
}
