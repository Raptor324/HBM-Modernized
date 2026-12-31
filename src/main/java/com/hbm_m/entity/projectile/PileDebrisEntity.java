package com.hbm_m.entity.projectile;

import com.hbm_m.entity.ModEntities;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 1:1 port of {@code TileEntityPileCore.pile_debris}: the burning graphite chunk flung into
 * the air when a runaway uranium pile bursts apart.
 *
 * <p>In the original this is not its own class, but a {@code BulletConfig} on
 * {@code EntityBulletBaseMK4} - that projectile system does not exist in this port, so the values are
 * hardcoded here: {@code setLife(200).setVel(1F).setGrav(0.1D)}, plus the
 * impact damage 100 and hit radius 0.35 from the call in {@code handleMeltdown}.</p>
 *
 * <p>Fifteen of these rise from the center of the fuel channels. Each burns in flight
 * ({@code LAMBDA_FIRE}) and blasts a five-block crater on impact
 * ({@code LAMBDA_STANDARD_EXPLODE}) - which is why a melted pile leaves not just
 * a single hole, but an entire torn-up landscape.</p>
 */
public class PileDebrisEntity extends Entity {

    /** Original: {@code setLife(200)}. */
    public static final int MAX_AGE = 200;
    /** Original: {@code setGrav(0.1D)}. */
    public static final double GRAVITY = 0.1D;
    /** Original: the damage value in the constructor call. */
    public static final float DAMAGE = 100F;
    /** Original: {@code LAMBDA_STANDARD_EXPLODE} explodes with strength 5, without starting fire. */
    public static final float EXPLOSION_STRENGTH = 5F;

    /** Visual only: the chunk tumbles in flight. */
    public float rot = 0F;
    public float lastRot = 0F;

    private int age = 0;

    public PileDebrisEntity(EntityType<? extends PileDebrisEntity> type, Level level) {
        super(type, level);
        this.rot = this.random.nextFloat() * 360F;
        this.lastRot = this.rot;
    }

    public static PileDebrisEntity create(Level level, double x, double y, double z,
                                          double mX, double mY, double mZ) {
        PileDebrisEntity debris = new PileDebrisEntity(ModEntities.PILE_DEBRIS.get(), level);
        debris.setPos(x, y, z);
        debris.setDeltaMovement(mX, mY, mZ);
        return debris;
    }

    //? if < 1.21.1 {

    @Override
    protected void defineSynchedData() { }
    //?} else {
    /*@Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) { }
    *///?}

    @Override
    public void tick() {
        this.lastRot = this.rot;
        this.rot += 15F;
        if (this.rot >= 360F) {
            this.rot -= 360F;
            this.lastRot -= 360F;
        }

        Vec3 motion = getDeltaMovement();
        Vec3 start = position();
        Vec3 end = start.add(motion);

        // Original: LAMBDA_FIRE - the chunk burns as long as it flies.
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.FLAME, getX(), getY() - 0.125D, getZ(), 0D, 0D, 0D);
            level().addParticle(ParticleTypes.SMOKE, getX(), getY() - 0.125D, getZ(), 0D, 0D, 0D);
        }

        // If it hits a block, its flight ends there.
        BlockHitResult blockHit = level().clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));

        if (blockHit.getType() != HitResult.Type.MISS) end = blockHit.getLocation();

        // And every living entity along the way takes the full hundred damage.
        LivingEntity struck = firstEntityOnPath(start, end);

        setPos(end.x, end.y, end.z);

        if (struck != null) {
            struck.hurt(damageSources().explosion(this, null), DAMAGE);
            impact();
            return;
        }

        if (blockHit.getType() != HitResult.Type.MISS) {
            impact();
            return;
        }

        setDeltaMovement(motion.x, motion.y - GRAVITY, motion.z);

        if (!level().isClientSide()) {
            age++;
            if (age > MAX_AGE) discard();
        }
    }

    /** The first living entity whose hitbox intersects this tick's flight path. */
    private LivingEntity firstEntityOnPath(Vec3 start, Vec3 end) {
        AABB path = getBoundingBox().expandTowards(end.subtract(start)).inflate(0.35D);
        List<LivingEntity> candidates = level().getEntitiesOfClass(LivingEntity.class, path,
                entity -> entity.isAlive() && entity.isPickable());

        LivingEntity closest = null;
        double closestDist = Double.MAX_VALUE;

        for (LivingEntity entity : candidates) {
            double dist = entity.position().distanceToSqr(start);
            if (dist < closestDist) {
                closest = entity;
                closestDist = dist;
            }
        }
        return closest;
    }

    /** Original: {@code LAMBDA_STANDARD_EXPLODE} - strength 5, blocks break, no fire. */
    private void impact() {
        if (!level().isClientSide()) {
            level().explode(this, getX(), getY(), getZ(), EXPLOSION_STRENGTH, false,
                    Level.ExplosionInteraction.BLOCK);
        }
        discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("age", age);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
