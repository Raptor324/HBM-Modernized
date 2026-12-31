package com.hbm_m.client.render.far;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.client.compat.dh.DistantHorizonsBackend;
import com.hbm_m.client.compat.voxy.VoxyBackend;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Registry of {@link FarTerrainBackend} implementations.
 * Queries backends in registration order and returns the first active one for the current frame.
 */
@OnlyIn(Dist.CLIENT)
public final class FarTerrainBackends {

    private static final List<FarTerrainBackend> BACKENDS = new ArrayList<>();
    private static boolean defaultsRegistered = false;

    private FarTerrainBackends() {}

    /** Registers a far-terrain backend (idempotent by {@link FarTerrainBackend#id()}). */
    public static synchronized void register(FarTerrainBackend backend) {
        ensureDefaultsRegistered();
        registerInternal(backend);
    }

    private static void registerInternal(FarTerrainBackend backend) {
        if (backend == null) return;
        for (int i = 0, n = BACKENDS.size(); i < n; i++) {
            if (BACKENDS.get(i).id().equals(backend.id())) {
                return;
            }
        }
        BACKENDS.add(backend);
    }

    /** Registers built-in backends (Distant Horizons, Voxy). */
    public static synchronized void ensureDefaultsRegistered() {
        if (defaultsRegistered) return;
        defaultsRegistered = true;
        registerInternal(new DistantHorizonsBackend());
        registerInternal(new VoxyBackend());
    }

    /** Returns the first backend active for the current frame, or {@code null} for vanilla-only mode. */
    @Nullable
    public static FarTerrainBackend active() {
        ensureDefaultsRegistered();
        for (int i = 0, n = BACKENDS.size(); i < n; i++) {
            FarTerrainBackend backend = BACKENDS.get(i);
            if (backend.isActive()) {
                return backend;
            }
        }
        return null;
    }

    /** Returns {@code true} if any far-terrain backend is active this frame. */
    public static boolean isAnyActive() {
        return active() != null;
    }

    /**
     * Returns {@code true} if machine LOD is enabled and a supported provider mod (Distant Horizons
     * or Voxy) is present in this pack. Used to skip LOD asset baking and layer registration
     * completely when no LOD mod is installed.
     */
    public static boolean machineLodEnabled() {
        return com.hbm_m.world.lod.MachineLod.ENABLED
                && (com.hbm_m.compat.dh.DhCompat.isModPresent()
                || com.hbm_m.compat.voxy.VoxyCompat.isModPresent());
    }
}
