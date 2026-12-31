// Port-specific class (NTM Modernized): binds the ported NTM-Next radiation system to Raptor's
// interface com.hbm_m.radiation.ChunkRadiationHandler. Raptor's code remains unchanged;
// ChunkRadiationManager.getProxy() returns this handler when radiationSystem = ADVANCED.

package com.hbm_m.radiation.ntmnext;

import com.hbm_m.radiation.ChunkRadiationHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

//? if forge {
import net.minecraftforge.event.level.ChunkEvent;
//?}

/**
 * Adapter Raptor API -> NTM-Next field.
 *
 * <p>Mapping:
 * <ul>
 *   <li>getRadiation -> weighted sum of species fields + near-field at the position (>= 0,
 *       without background; Nether background is still provided by EntityEffectHandler).</li>
 *   <li>incrementRad / decrementRad -> additive entry (+/-), species mix from the block at the
 *       position (SourceMixTable), takes effect on the next step.</li>
 *   <li>setRadiation -> set density of the pocket.</li>
 *   <li>updateSystem / handleWorldDestruction -> empty; the solver runs every tick via
 *       {@link RadiationSystemSelector} (dedicated SERVER_POST hook), world destruction included.</li>
 *   <li>clearSystem -> during gameplay, discard all dimension data (/ntmrad clear);
 *       on shutdown, only save and release.</li>
 * </ul>
 */
public class ChunkRadiationHandlerNTMNext extends ChunkRadiationHandler {

    @Override
    public void updateSystem() {
        // Intentionally empty: step runs in NtmRadiationSystem.tickSim (every server tick).
    }

    @Override
    public float getRadiation(Level level, int x, int y, int z) {
        if (!(level instanceof ServerLevel server)) return 0F;
        // Stage 2: weighted sum gamma + neutron + beta incl. near-field (RAD/s, HBM scale).
        double field = NtmRadiationSystem.totalAt(server, new BlockPos(x, y, z), true);
        return field > 0.0D ? (float) Math.min(field, Float.MAX_VALUE) : 0F;
    }

    @Override
    public void setRadiation(Level level, int x, int y, int z, float rad) {
        if (!(level instanceof ServerLevel server)) return;
        NtmRadiationSystem.setRadForCoord(server, new BlockPos(x, y, z), rad);
    }

    @Override
    public void incrementRad(Level level, int x, int y, int z, float rad) {
        if (!(level instanceof ServerLevel server)) return;
        // Stufe 3: Luft-/Einmal-Emissionen (Fallout, Explosion, Lecks) teils als Kontamination.
        NtmRadiationSystem.incrementRadClassified(server, new BlockPos(x, y, z), rad);
    }

    @Override
    public void decrementRad(Level level, int x, int y, int z, float rad) {
        if (!(level instanceof ServerLevel server)) return;
        BlockPos pos = new BlockPos(x, y, z);
        if (rad < 0.0F) {
            // Some callers increase via negative decrementRad.
            NtmRadiationSystem.incrementRadClassified(server, pos, -rad);
            return;
        }
        // Stage 3: absorbers/decon additionally reduce contamination.
        NtmRadiationSystem.decontaminateAmount(server, pos, rad * NtmRadiationConfig.deconFactor);
        // Lower bound 0 (or -background) is enforced by the solver via minBound.
        NtmRadiationSystem.incrementRad(server, pos, -rad);
    }

    @Override
    public void clearSystem(Level level) {
        if (!(level instanceof ServerLevel server)) return;
        if (NtmRadiationSystem.serverStopping || !server.getServer().isRunning()) {
            NtmRadiationSystem.onLevelUnload(server);
        } else {
            NtmRadiationSystem.jettisonData(server);
        }
    }

    @Override
    public void onBlockUpdated(Level level, BlockPos pos) {
        // Block changes are already captured via mixin (LevelChunk#setBlockState).
        NtmRadiationSystem.markSectionForRebuild(level, pos);
    }

    @Override
    public void recalculateChunkRadiation(LevelChunk chunk) {
        if (chunk.getLevel() instanceof ServerLevel server) {
            NtmRadiationSystem.markChunkForRebuild(server, chunk);
        }
    }

    @Override
    public void receiveChunkLoad(LevelChunk chunk) {
        if (chunk.getLevel() instanceof ServerLevel server) {
            NtmRadiationSystem.onChunkLoad(server, chunk);
        }
    }

    //? if forge {
    @Override
    public void receiveChunkUnload(ChunkEvent.Unload event) {
        if (event.getChunk() instanceof LevelChunk chunk
                && chunk.getLevel() instanceof ServerLevel server) {
            NtmRadiationSystem.onChunkUnload(server, chunk);
        }
    }
    //?} else {
    /*// Fabric/NeoForge: ChunkRadiationManager.onChunkUnload dispatcht an Simple und NTMNext.
    public void receiveChunkUnload(LevelChunk chunk) {
        if (chunk.getLevel() instanceof ServerLevel server) {
            NtmRadiationSystem.onChunkUnload(server, chunk);
        }
    }
    *///?}

    @Override
    public void handleWorldDestruction() {
        // Intentionally empty: destruction and fog run in NtmRadiationSystem.runWorldEffects.
    }
}
