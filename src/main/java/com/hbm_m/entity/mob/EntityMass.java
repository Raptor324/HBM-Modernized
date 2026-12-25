package com.hbm_m.entity.mob;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.damagesource.ModDamageSources;
import com.hbm_m.damagesource.ModDamageTypes;
import com.hbm_m.interfaces.IResistanceProvider;
import com.hbm_m.sound.HbmSoundsNT;
import com.hbm_m.sound.ModSounds;
import com.hbm_m.util.EntityDamageUtil;
import com.hbm_m.util.confetti.ConfettiUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 1:1 port of {@code com.hbm.entity.mob.EntityMass} (1.7.10).
 * Second {@link IResistanceProvider} mob alongside {@code EntityGlyphid}.
 */
public class EntityMass extends PathfinderMob implements Enemy, IResistanceProvider {

    public int homeX;
    public int homeY = -1;
    public int homeZ;
    private boolean hasHome = false;

    public int moveTimer;
    @Nullable
    public Direction moveDir = null;

    public final List<MassFragment> frags = new ArrayList<>();

    public EntityMass(EntityType<? extends EntityMass> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;

        Random javaRand = new Random(this.random.nextLong());
        MassFragmentType[] types = MassFragmentType.values();
        for (int i = 0; i < 250; i++) {
            MassFragmentType fragType = types[javaRand.nextInt(types.length)];
            frags.add(new MassFragment(fragType, javaRand));
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes();
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public void lookAt(Entity entity, float maxYawIncrease, float maxPitchIncrease) {
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void die(DamageSource source) {
    }

    @Override
    public void travel(Vec3 travelVector) {
        this.move(MoverType.SELF, this.getDeltaMovement());
        this.setDeltaMovement(this.getDeltaMovement().scale(0.9D));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player && !this.level().isClientSide) {
            this.discard(); // debug
        }
        return false;
    }

    @Override
    protected void doPush(Entity touching) {
        touching.push(this);

        if (!this.level().isClientSide && touching instanceof LivingEntity living && living.isAlive()) {
            EntityDamageUtil.attackEntityFromNT(
                    living,
                    ModDamageSources.create(this.level(), ModDamageTypes.BLENDER),
                    1_000F,
                    true,
                    false,
                    0F,
                    1_000F,
                    2F);
            if (!living.isAlive()) {
                ConfettiUtil.gib(living);
            }
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();

        if (this.level().isClientSide) {
            for (MassFragment frag : this.frags) {
                frag.updateMovement();
            }

            if (this.random.nextInt(40) == 0) {
                BlockParticleOption opt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
                for (int i = 0; i < 5; i++) {
                    double px = this.getX() + (this.random.nextDouble() - 0.5D) * this.getBbWidth();
                    double py = this.getY() + this.random.nextDouble() * this.getBbHeight();
                    double pz = this.getZ() + (this.random.nextDouble() - 0.5D) * this.getBbWidth();
                    this.level().addParticle(opt, px, py, pz, 0D, 0D, 0D);
                }
            }
        } else {
            // Target refresh (1.7.10 updateEntityActionState)
            LivingEntity target = this.getTarget();
            if (target != null) {
                if (this.distanceToSqr(target) > 150D * 150D || !target.isAlive()) {
                    this.setTarget(null);
                    target = null;
                }
            }

            if (this.tickCount % 20 == 0 && target == null) {
                List<Player> players = this.level().getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(150D, 150D, 150D));
                for (Player player : players) {
                    if (this.getSensing().hasLineOfSight(player)) {
                        this.setTarget(player);
                        target = player;
                        break;
                    }
                }
            }

            // Entity following
            if (target != null) {
                Vec3 vec = new Vec3(target.getX() - this.getX(), target.getY() - this.getY(), target.getZ() - this.getZ());
                if (vec.length() > 1D) {
                    vec = vec.normalize().scale(0.25D);
                    this.setDeltaMovement(vec);
                }
            } else {
                // Patrol
                this.moveTimer--;

                if (this.moveTimer <= 0) {
                    Direction[] dirs = Direction.values();
                    Direction newDir = dirs[this.random.nextInt(dirs.length)];
                    if (this.moveDir == null || newDir != this.moveDir.getOpposite()) {
                        this.moveDir = newDir;
                        this.moveTimer = 100 + this.random.nextInt(200);
                    }

                    int surfaceY = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(this.getX()), Mth.floor(this.getZ()));
                    if (this.random.nextInt(3) == 0 && surfaceY < this.getY() - 2D) {
                        this.moveDir = Direction.DOWN;
                    }
                }

                if (!this.hasHome) {
                    this.homeX = Mth.floor(this.getX());
                    this.homeY = Mth.floor(this.getY());
                    this.homeZ = Mth.floor(this.getZ());
                    this.hasHome = true;
                }

                int range = 50;
                if (this.getY() > this.homeY + range) this.moveDir = Direction.DOWN;
                else if (this.getY() < this.homeY - range) this.moveDir = Direction.UP;
                else if (this.getX() > this.homeX + range) this.moveDir = Direction.WEST;
                else if (this.getX() < this.homeX - range) this.moveDir = Direction.EAST;
                else if (this.getZ() > this.homeZ + range) this.moveDir = Direction.NORTH;
                else if (this.getZ() < this.homeZ - range) this.moveDir = Direction.SOUTH;

                if (this.getY() < this.level().getMinBuildHeight()) this.moveDir = Direction.UP;

                if (this.moveDir != null) {
                    this.setDeltaMovement(this.moveDir.getStepX() * 0.2D, this.moveDir.getStepY() * 0.2D, this.moveDir.getStepZ() * 0.2D);
                }

                // Break intersecting blocks
                if ((this.tickCount + this.getId()) % 10 == 0) {
                    int x = Mth.floor(this.getX());
                    int y = Mth.floor(this.getY() + 1.5D);
                    int z = Mth.floor(this.getZ());
                    int minY = this.level().getMinBuildHeight();
                    BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

                    for (int i = x - 1; i <= x + 1; i++) {
                        for (int j = y - 1; j <= y + 1; j++) {
                            for (int k = z - 1; k <= z + 1; k++) {
                                if (j > minY) {
                                    mpos.set(i, j, k);
                                    this.level().destroyBlock(mpos, false);
                                }
                            }
                        }
                    }
                }
            }

            // Ambient sounds
            if ((this.tickCount + this.getId()) % 100 == 0) {
                this.level().playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.MASS_SCREAM.get(), SoundSource.HOSTILE, 10F, 1F);
            }
            if (this.random.nextInt(2) == 0) {
                SoundEvent strike = HbmSoundsNT.get("hbm:block.assemblerStrike");
                if (strike != null) {
                    this.level().playSound(null, this.getX(), this.getY(), this.getZ(), strike, SoundSource.HOSTILE, 1F, 0.5F + this.random.nextFloat() * 0.25F);
                }
            }
            if (this.random.nextInt(20) == 0) {
                SoundEvent crate = HbmSoundsNT.get("hbm:block.crateBreak");
                if (crate != null) {
                    this.level().playSound(null, this.getX(), this.getY(), this.getZ(), crate, SoundSource.HOSTILE, 1F, 0.5F + this.random.nextFloat() * 0.25F);
                }
            }
        }
    }

    @Override
    public float[] getCurrentDTDR(DamageSource damage, float amount, float pierceDT, float pierce) {
        return new float[] { 10_000F, 5F };
    }

    @Override
    public void onDamageDealt(DamageSource damage, float amount) {
    }

    public static class MassFragment {

        public MassFragmentType type;
        public double posX;
        public double posY;
        public double posZ;
        public double prevX;
        public double prevY;
        public double prevZ;
        public double targetX;
        public double targetY;
        public double targetZ;
        public Random rand;
        public double yaw;
        public double pitch;
        public double roll;
        public double prevYaw;
        public double prevPitch;
        public double prevRoll;
        public double yawSpeed;
        public double pitchSpeed;
        public double rollSpeed;

        public static final double SPEED = 0.05D;
        public static final double LIMIT = 1.25D;

        public MassFragment(MassFragmentType type, Random rand) {
            this.type = type;
            this.rand = rand;
            this.setDefaultPos(rand);
        }

        public MassFragment setPos(double x, double y, double z) {
            this.posX = this.prevX = this.targetX = x;
            this.posY = this.prevY = this.targetY = y;
            this.posZ = this.prevZ = this.targetZ = z;
            return this;
        }

        public MassFragment setDefaultPos(Random rand) {
            double x = rand.nextDouble() * LIMIT * 2D - LIMIT;
            double y = rand.nextDouble() * LIMIT * 2D - LIMIT;
            double z = rand.nextDouble() * LIMIT * 2D - LIMIT;
            if (rand.nextInt(3) != 0) {
                if (rand.nextInt(3) == 0) {
                    x = 1D;
                } else if (rand.nextBoolean()) {
                    y = 1D;
                } else {
                    z = 1D;
                }
                if (rand.nextBoolean()) {
                    x *= -1D;
                    y *= -1D;
                    z *= -1D;
                }
            }
            return setPos(x, y, z);
        }

        public void updateMovement() {
            this.prevX = this.posX;
            this.prevY = this.posY;
            this.prevZ = this.posZ;
            this.prevYaw = this.yaw;
            this.prevPitch = this.pitch;
            this.prevRoll = this.roll;

            if (Math.abs(posX - targetX) < SPEED && Math.abs(posY - targetY) < SPEED && Math.abs(posZ - targetZ) < SPEED) {
                if (rand.nextInt(3) == 0) {
                    this.targetX = rand.nextDouble() * LIMIT * 2D - LIMIT;
                } else if (rand.nextBoolean()) {
                    this.targetY = rand.nextDouble() * LIMIT * 2D - LIMIT;
                } else {
                    this.targetZ = rand.nextDouble() * LIMIT * 2D - LIMIT;
                }
            } else {
                if (Math.abs(posX - targetX) >= SPEED) {
                    if (posX < targetX) posX += SPEED; else posX -= SPEED;
                }
                if (Math.abs(posY - targetY) >= SPEED) {
                    if (posY < targetY) posY += SPEED; else posY -= SPEED;
                }
                if (Math.abs(posZ - targetZ) >= SPEED) {
                    if (posZ < targetZ) posZ += SPEED; else posZ -= SPEED;
                }
            }

            double speedVariation = 5D;
            if (rand.nextInt(20) == 0) this.yawSpeed += rand.nextGaussian() * speedVariation;
            if (rand.nextInt(20) == 0) this.pitchSpeed += rand.nextGaussian() * speedVariation;
            if (rand.nextInt(20) == 0) this.rollSpeed += rand.nextGaussian() * speedVariation;

            double angularVelocityLimit = 15D;
            this.yawSpeed = Mth.clamp(yawSpeed, -angularVelocityLimit, angularVelocityLimit);
            this.pitchSpeed = Mth.clamp(pitchSpeed, -angularVelocityLimit, angularVelocityLimit);
            this.rollSpeed = Mth.clamp(rollSpeed, -angularVelocityLimit, angularVelocityLimit);

            this.yaw += this.yawSpeed;
            this.pitch += this.pitchSpeed;
            this.roll += this.rollSpeed;

            if (this.yaw >= 360D) { this.yaw -= 360D; this.prevYaw -= 360D; }
            if (this.yaw < 0D) { this.yaw += 360D; this.prevYaw += 360D; }
            if (this.pitch >= 360D) { this.pitch -= 360D; this.prevPitch -= 360D; }
            if (this.pitch < 0D) { this.pitch += 360D; this.prevPitch += 360D; }
            if (this.roll >= 360D) { this.roll -= 360D; this.prevRoll -= 360D; }
            if (this.roll < 0D) { this.roll += 360D; this.prevRoll += 360D; }
        }
    }

    public enum MassFragmentType {
        GEAR("Gear"),
        BEAM("Beam"),
        PANEL("Panel"),
        BAR("Bar"),
        ANGLE("Angle"),
        PIPE("Pipe"),
        DRILL("Drill");

        public final String model;

        MassFragmentType(String model) {
            this.model = model;
        }
    }
}
