package com.hbm_m.particle.helper;

import java.util.HashMap;
import java.util.Map;

/** Registry of particle type string -> creator. Used by ParticleEffectClient. */
public final class ParticleCreators {

    private static final Map<String, IParticleCreator> CREATORS = new HashMap<>();

    static {
        CREATORS.put("nuke", new NukeTorexCreator());
        CREATORS.put("muke", new MukeParticleCreator());
        CREATORS.put("vomit", new VomitParticleCreator());
        CREATORS.put("skeleton", new SkeletonCreator());
        CREATORS.put("ashes", new AshesCreator());
        CREATORS.put("explosionLarge", new ExplosionClientCreator());
        CREATORS.put("foundry", new FoundryCreator());
        CREATORS.put("tower", new CoolingTowerCreator());
        CREATORS.put("gasfire", new GasFireCreator());
        CREATORS.put("hadron", new HadronCreator());
        CREATORS.put("tau", new TauCreator());
        CREATORS.put("giblets", new GibletCreator());
        CREATORS.put("explosionSmall", new ExplosionSmallClientCreator());
        CREATORS.put("flamethrower", new FlameClientCreator());
        CREATORS.put("blackPowder", new BlackPowderClientCreator());
        CREATORS.put("signal_flare", new SignalFlareCreator());
    }

    public static Map<String, IParticleCreator> particleCreators() {
        return CREATORS;
    }
}
