package com.hbm_m.entity.effect;

import com.hbm_m.entity.ModEntities;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 1:1 {@code com.hbm.entity.particle.EntityFogFX} ("entity_nuclear_fog"): stationary yellow-green fog, lives 400 ticks
 * and is drawn by {@code FogRenderer} as 25 quads. The original's color/size fields (particleRed,
 * particleScale ...) are set in its constructor there, but never read anywhere - so they are omitted.
 * As in the original, motion is only damped, never applied.
 */
public class EntityFogFX extends EntityModFX {

    public EntityFogFX(EntityType<? extends EntityFogFX> type, Level world) {
        super(type, world);
    }

    public EntityFogFX(Level world) {
        this(ModEntities.FOG_FX.get(), world);
    }

    public EntityFogFX(Level world, double x, double y, double z, double mx, double my, double mz) {
        this(world, x, y, z, mx, my, mz, 1.0F);
    }

    /** In the original, the factor only scales the unused particleScale. */
    public EntityFogFX(Level world, double x, double y, double z, double mx, double my, double mz, float scale) {
        // EntityModFX(x, y, z, 0, 0, 0), then *0.1 + passed motion (done by the base constructor)
        super(ModEntities.FOG_FX.get(), world, x, y, z, mx, my, mz);
    }

    @Override
    public void tick() {
        this.xo = getX();
        this.yo = getY();
        this.zo = getZ();

        if (maxAge < 400) {
            maxAge = 400;
        }

        this.particleAge++;

        if (this.particleAge >= maxAge) {
            this.discard();
        }

        Vec3 m = getDeltaMovement().scale(0.9599999785423279D);

        if (this.onGround()) {
            m = new Vec3(m.x * 0.699999988079071D, m.y, m.z * 0.699999988079071D);
        }

        setDeltaMovement(m);
    }
}
