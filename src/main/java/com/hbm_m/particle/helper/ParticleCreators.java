package com.hbm_m.particle.helper;

import java.util.HashMap;
import java.util.Map;

import com.hbm_m.particle.ModParticleTypes;
import com.hbm_m.particle.ParticleFoundry;
import com.hbm_m.particle.ParticleGasFlame;
import com.hbm_m.particle.nt.FleijaCloudNT;
import com.hbm_m.particle.nt.MukeFlashParticle;
import com.hbm_m.particle.nt.ParticleEngineNT;
import com.hbm_m.particle.nt.ParticleRotatingNT;
import com.hbm_m.particle.nt.ParticleSparkNT;
import com.hbm_m.particle.nt.SignalFlareNT;

/**
 * Registry of particle type string -> creator. Used by ParticleEffectClient.
 * Prefer static {@code fromPacket} method references on the particle class (or 1-line
 * lambdas for trivial effects) + {@link IParticleCreator#broadcastFar} instead of
 * single-method {@code *Creator} boilerplate classes.
 */
public final class ParticleCreators {

    private static final Map<String, IParticleCreator> CREATORS = new HashMap<>();

    static {
        CREATORS.put("nuke", new NukeTorexCreator());
        CREATORS.put("vomit", new VomitParticleCreator());
        CREATORS.put("skeleton", new SkeletonCreator());
        CREATORS.put("ashes", new AshesCreator());
        CREATORS.put("explosionLarge", new ExplosionClientCreator());
        CREATORS.put("tower", new CoolingTowerCreator());
        CREATORS.put("giblets", new GibletCreator());
        CREATORS.put("explosionSmall", new ExplosionSmallClientCreator());
        CREATORS.put("blackPowder", new BlackPowderClientCreator());

        CREATORS.put("muke", MukeFlashParticle::fromPacket);
        CREATORS.put("foundry", ParticleFoundry::fromPacket);
        CREATORS.put("gasfire", ParticleGasFlame::fromPacket);
        CREATORS.put("tau", ParticleSparkNT::fromTauPacket);
        CREATORS.put("signal_flare", SignalFlareNT::fromPacket);
        CREATORS.put("fleija_cloud", FleijaCloudNT::fromPacket);
        CREATORS.put("hadron", (level, player, rand, x, y, z, tag) ->
                level.addParticle(ModParticleTypes.HADRON.get(), x, y, z, tag.getBoolean("small") ? 1D : 0D, 0D, 0D));
        CREATORS.put("flamethrower", (level, player, rand, x, y, z, tag) ->
                ParticleEngineNT.INSTANCE.add(ParticleRotatingNT.flamethrower(level, x, y, z, tag.getInt("meta"))));
    }

    public static Map<String, IParticleCreator> particleCreators() {
        return CREATORS;
    }
}
