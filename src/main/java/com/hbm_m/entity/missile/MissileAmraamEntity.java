package com.hbm_m.entity.missile;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** AIM-120 AMRAAM: Abfangrakete von NASAMS-3, Radar-Kommandofahrzeug und Su-47. Lenkung wie die 57E6. */
public class MissileAmraamEntity extends MissilePantsirEntity {

    public MissileAmraamEntity(EntityType<? extends MissileAmraamEntity> type, Level level) {
        super(type, level);
    }
}
