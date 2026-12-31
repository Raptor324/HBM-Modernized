package com.hbm_m.compat.sbw;

import java.util.UUID;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.hbm_m.advancement.ModAdvancements;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * BRDM-2 amphibious armored scout car backed by SuperbWarfare's {@link VehicleEntity} physics,
 * weapons, OBBs, and seating, rendered by NTM Modernized's Nucleus GPU VBO pipeline.
 */
public class Brdm2Entity extends VehicleEntity {

    private static final EntityDataAccessor<Integer> DATA_SKIN =
            SynchedEntityData.defineId(Brdm2Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_AIRDROPPING =
            SynchedEntityData.defineId(Brdm2Entity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_TURRET_ACTIVE =
            SynchedEntityData.defineId(Brdm2Entity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> DATA_LIGHTS_UNTIL =
            SynchedEntityData.defineId(Brdm2Entity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<String> DATA_FUEL_FLUID =
            SynchedEntityData.defineId(Brdm2Entity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_FUEL_AMOUNT =
            SynchedEntityData.defineId(Brdm2Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_ENGINE_HEAT =
            SynchedEntityData.defineId(Brdm2Entity.class, EntityDataSerializers.FLOAT);
    private static final int LIGHT_HOLD_TICKS = 200;
    private static final byte EVENT_SHOOT_KPVT = 61;
    private static final byte EVENT_SHOOT_PKT = 62;

    private boolean landedOnce = false;
    private int fallGraceTicks = 0;
    private final BlockPos.MutableBlockPos wheelContact = new BlockPos.MutableBlockPos();
    private float iceSkid;
    private int icyWheelsCount = 0;
    @Nullable
    private UUID callerUuid;

    private float waterAnim = 0.0F;
    private float waterAnimO = 0.0F;

    private float animLeftWheel = 0.0F;
    private float animLeftWheelO = 0.0F;
    private float animRightWheel = 0.0F;
    private float animRightWheelO = 0.0F;
    private float animRudder = 0.0F;
    private float animRudderO = 0.0F;
    private float animTurretYaw = 0.0F;
    private float animTurretYawO = 0.0F;
    private float animTurretPitch = 0.0F;
    private float animTurretPitchO = 0.0F;

    private boolean lightsTargetOn = false;
    private float lightHeat = 0.0F;
    private float lightHeatO = 0.0F;
    private float tailLightHeat = 0.0F;
    private float tailLightHeatO = 0.0F;
    private float fireRecoil = 0.0F;
    private float fireRecoilO = 0.0F;
    private float fireRecoilYaw = 0.0F;
    private float fireRecoilAge = 0.0F;
    private float fireRecoilAgeO = 0.0F;
    private float barrelKick = 0.0F;
    private float barrelKickO = 0.0F;

    private float muzzleFlash = 0.0F;
    private float muzzleFlashO = 0.0F;
    private boolean muzzleFlashPkt = false;
    private float muzzleFlashRoll = 0.0F;
    private boolean wasEngineRunningClient = false;
    private int engineStartPuffTicks = 0;

    // Client-side damped spring suspension (3-DOF hull + 4 independent wheels)
    private float suspHeave = 0.0F;
    private float suspHeaveO = 0.0F;
    private float suspHeaveVel = 0.0F;
    private float suspPitch = 0.0F;
    private float suspPitchO = 0.0F;
    private float suspPitchVel = 0.0F;
    private float suspRoll = 0.0F;
    private float suspRollO = 0.0F;
    private float suspRollVel = 0.0F;
    private final float[] wheelSusp = new float[4];
    private final float[] wheelSuspO = new float[4];
    private double prevClientFwdSpeed = 0.0D;
    private float prevClientYaw = 0.0F;
    private double prevClientY = 0.0D;
    private double prevClientVy = 0.0D;
    private boolean wasAirborneClient = false;
    private boolean suspClientInit = false;

    private boolean localTurretActive = false;
    private boolean lastSentTurretActive = false;

    private float engineHeatO = 0.0F;
    private double fuelSubMb = 0.0D;
    private boolean baseEngineCaptured = false;
    private float baseMaxFwd = 0.0F;
    private float baseMaxBack = 0.0F;
    private float baseIncrement = 0.0F;
    private int balefireOverheatTick = 0;

    public Brdm2Entity(EntityType<? extends Brdm2Entity> type, Level level) {
        super(type, level);
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_SKIN, 0);
        this.entityData.define(DATA_AIRDROPPING, false);
        this.entityData.define(DATA_TURRET_ACTIVE, false);
        this.entityData.define(DATA_LIGHTS_UNTIL, 0L);
        this.entityData.define(DATA_FUEL_FLUID, "");
        this.entityData.define(DATA_FUEL_AMOUNT, 0);
        this.entityData.define(DATA_ENGINE_HEAT, 0.0F);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKIN, 0);
        builder.define(DATA_AIRDROPPING, false);
        builder.define(DATA_TURRET_ACTIVE, false);
        builder.define(DATA_LIGHTS_UNTIL, 0L);
        builder.define(DATA_FUEL_FLUID, "");
        builder.define(DATA_FUEL_AMOUNT, 0);
        builder.define(DATA_ENGINE_HEAT, 0.0F);
    }
    *///?}

    public int getSkin() {
        return this.entityData.get(DATA_SKIN);
    }

    public void setSkin(int skin) {
        this.entityData.set(DATA_SKIN, skin);
    }

    public boolean isAirdropping() {
        return this.entityData.get(DATA_AIRDROPPING);
    }

    public void setAirdropping(boolean airdropping) {
        this.entityData.set(DATA_AIRDROPPING, airdropping);
    }

    public void setCallerUuid(@Nullable UUID uuid) {
        this.callerUuid = uuid;
    }

    public void setTurretControlActive(boolean active) {
        this.entityData.set(DATA_TURRET_ACTIVE, active);
    }

    public boolean isTurretControlActive() {
        return this.level().isClientSide ? this.localTurretActive : this.entityData.get(DATA_TURRET_ACTIVE);
    }

    @Override
    public void adjustTurretAngle() {
        if (!isTurretControlActive()) {
            return;
        }
        super.adjustTurretAngle();
    }

    @Override
    public boolean canShoot(@Nullable net.minecraft.world.entity.LivingEntity living) {
        if (!isTurretControlActive()) {
            return false;
        }
        return super.canShoot(living);
    }

    @Override
    public void vehicleShoot(@Nullable net.minecraft.world.entity.LivingEntity living, @Nullable UUID uuid, @Nullable Vec3 targetPos) {
        if (!isTurretControlActive()) {
            return;
        }
        super.vehicleShoot(living, uuid, targetPos);
    }

    @Override
    public void vehicleShoot(@Nullable net.minecraft.world.entity.LivingEntity living, String weaponName, @Nullable UUID uuid, @Nullable Vec3 targetPos) {
        if (!isTurretControlActive()) {
            return;
        }
        super.vehicleShoot(living, weaponName, uuid, targetPos);
    }

    private float lastSbwCameraYaw = Float.NaN;

    @Override
    public boolean useFixedCameraPos(net.minecraft.world.entity.Entity entity) {
        if (!isWreck()) {
            return true;
        }
        return super.useFixedCameraPos(entity);
    }

    private org.joml.Quaternionf buildFirstPersonCameraQuat(net.minecraft.world.entity.player.Player player, float partialTicks) {
        float vehYaw = this.getViewYRot(partialTicks);
        float hullPitch = this.getPitch(partialTicks) + getSmoothSuspPitch(partialTicks) * 0.80F;
        float hullRoll = this.getRoll(partialTicks) + getSmoothSuspRoll(partialTicks) * 0.80F;
        float relYaw = Mth.wrapDegrees(player.getViewYRot(partialTicks) - vehYaw);
        float relPitch = Mth.clamp(player.getViewXRot(partialTicks), -89.0F, 89.0F);
        return new org.joml.Quaternionf()
                .rotateY(-vehYaw * Mth.DEG_TO_RAD)
                .rotateX(hullPitch * Mth.DEG_TO_RAD)
                .rotateZ(hullRoll * Mth.DEG_TO_RAD)
                .rotateY(-relYaw * Mth.DEG_TO_RAD)
                .rotateX(relPitch * Mth.DEG_TO_RAD);
    }

    @Override
    public @Nullable net.minecraft.world.phys.Vec2 getCameraRotation(float partialTicks, net.minecraft.world.entity.player.Player player, boolean zoom, boolean isFirstPerson) {
        if (isFirstPerson && !zoom && !isWreck()) {
            // Capture mainCamera's yRot before CameraMixin calls setRotation: on 1.20.1 Forge,
            // SBW GameRendererMixin ran right before Camera.setup using this exact yaw to apply roll.
            dev.architectury.utils.EnvExecutor.runInEnv(dev.architectury.utils.Env.CLIENT,
                    () -> () -> this.lastSbwCameraYaw = com.hbm_m.client.compat.sbw.Brdm2ClientHelper.getMainCameraYaw());
            org.joml.Quaternionf q = buildFirstPersonCameraQuat(player, partialTicks);
            org.joml.Vector3f fwd = q.transform(new org.joml.Vector3f(0.0F, 0.0F, 1.0F));
            float horizSq = fwd.x * fwd.x + fwd.z * fwd.z;
            float camYaw = horizSq > 1.0E-6F
                    ? (float) Math.toDegrees(Math.atan2(-fwd.x, fwd.z))
                    : player.getViewYRot(partialTicks);
            float camPitch = Mth.clamp((float) Math.toDegrees(Math.asin(Mth.clamp(-fwd.y, -1.0F, 1.0F))), -89.5F, 89.5F);
            return new net.minecraft.world.phys.Vec2(camYaw, camPitch);
        }
        net.minecraft.world.phys.Vec2 rot = super.getCameraRotation(partialTicks, player, zoom, isFirstPerson);
        if (rot != null && zoom && this.fireRecoil > 0.005F) {
            float recoil = getSmoothFireRecoil(partialTicks);
            return new net.minecraft.world.phys.Vec2(rot.x, rot.y - recoil * 0.45F);
        }
        return rot;
    }

    @Override
    public @Nullable Vec3 getCameraPosition(float partialTicks, net.minecraft.world.entity.player.Player player, boolean zoom, boolean isFirstPerson) {
        if (isFirstPerson && !zoom && !isWreck()) {
            double vx = Mth.lerp(partialTicks, this.xo, this.getX());
            double vy = Mth.lerp(partialTicks, this.yo, this.getY());
            double vz = Mth.lerp(partialTicks, this.zo, this.getZ());
            float yaw = this.getViewYRot(partialTicks);
            float pitch = this.getPitch(partialTicks);
            float roll = this.getRoll(partialTicks);

            // Offset player eye height along the vehicle's tilted up axis (replaces SBW's stale
            // GameRendererMixin poseStack eye-offset shift, disabled via useFixedCameraPos).
            Vec3 feet = player.getPosition(partialTicks);
            org.joml.Matrix4f baseMat = new org.joml.Matrix4f()
                    .translate(0.0F, 1.2F * 1.30F, 0.0F)
                    .rotate(com.mojang.math.Axis.YP.rotationDegrees(-yaw))
                    .rotate(com.mojang.math.Axis.XP.rotationDegrees(pitch))
                    .rotate(com.mojang.math.Axis.ZP.rotationDegrees(roll))
                    .translate(0.0F, -1.2F * 1.30F, 0.0F);
            org.joml.Vector3f upVec = baseMat.transformDirection(0.0F, 1.0F, 0.0F, new org.joml.Vector3f());
            float eyeHeight = player.getEyeHeight();
            double eyeX = feet.x + upVec.x * eyeHeight;
            double eyeY = feet.y + upVec.y * eyeHeight;
            double eyeZ = feet.z + upVec.z * eyeHeight;

            float suspDip = getSmoothSuspHeave(partialTicks) * 0.95F;
            float suspP = getSmoothSuspPitch(partialTicks) * 0.85F;
            float suspR = getSmoothSuspRoll(partialTicks) * 0.85F;
            if (Math.abs(suspDip) < 0.0005F && Math.abs(suspP) < 0.01F && Math.abs(suspR) < 0.01F) {
                return new Vec3(eyeX, eyeY, eyeZ);
            }

            org.joml.Vector3f pivotLocal = baseMat.transformPosition(0.0F, 0.65F * 1.30F, 0.0F, new org.joml.Vector3f());
            double pivX = vx + pivotLocal.x;
            double pivY = vy + pivotLocal.y;
            double pivZ = vz + pivotLocal.z;

            org.joml.Matrix4f deltaRot = new org.joml.Matrix4f()
                    .rotate(com.mojang.math.Axis.YP.rotationDegrees(-yaw))
                    .rotate(com.mojang.math.Axis.XP.rotationDegrees(pitch + suspP))
                    .rotate(com.mojang.math.Axis.ZP.rotationDegrees(roll + suspR))
                    .rotate(com.mojang.math.Axis.ZP.rotationDegrees(-roll))
                    .rotate(com.mojang.math.Axis.XP.rotationDegrees(-pitch))
                    .rotate(com.mojang.math.Axis.YP.rotationDegrees(yaw));
            org.joml.Vector3f rel = new org.joml.Vector3f(
                    (float) (eyeX - pivX),
                    (float) (eyeY - pivY),
                    (float) (eyeZ - pivZ));
            deltaRot.transformPosition(rel);
            return new Vec3(
                    pivX + rel.x + upVec.x * suspDip * 1.30F,
                    pivY + rel.y + upVec.y * suspDip * 1.30F,
                    pivZ + rel.z + upVec.z * suspDip * 1.30F);
        }
        return super.getCameraPosition(partialTicks, player, zoom, isFirstPerson);
    }

    public float getFirstPersonCameraRoll(net.minecraft.world.entity.player.Player player, float partialTicks) {
        if (isWreck()) {
            return 0.0F;
        }
        org.joml.Quaternionf q = buildFirstPersonCameraQuat(player, partialTicks);
        org.joml.Vector3f fwd = q.transform(new org.joml.Vector3f(0.0F, 0.0F, 1.0F));
        org.joml.Vector3f up = q.transform(new org.joml.Vector3f(0.0F, 1.0F, 0.0F));
        float horizSq = fwd.x * fwd.x + fwd.z * fwd.z;
        float camYawRad = horizSq > 1.0E-6F
                ? (float) Math.atan2(-fwd.x, fwd.z)
                : player.getViewYRot(partialTicks) * Mth.DEG_TO_RAD;
        org.joml.Vector3f right0 = new org.joml.Vector3f(-Mth.cos(camYawRad), 0.0F, -Mth.sin(camYawRad));
        org.joml.Vector3f up0 = new org.joml.Vector3f(right0).cross(fwd);
        float up0Len = up0.length();
        if (up0Len > 1.0E-5F) {
            up0.div(up0Len);
        }
        float exactRoll = (float) Math.toDegrees(Math.atan2(up.dot(right0), up.dot(up0)));

        // Subtract the piecewise-linear roll already applied by SBW GameRendererMixin
        // so total roll equals exactRoll (no 1.8x double-roll and no 1-frame lag).
        float vehYaw = Mth.lerp(partialTicks, this.yRotO, this.getYRot());
        //? if forge {
        float sbwYaw = Float.isNaN(this.lastSbwCameraYaw) ? (float) Math.toDegrees(camYawRad) : this.lastSbwCameraYaw;
        //?} else {
        /*float sbwYaw = (float) Math.toDegrees(camYawRad);
        *///?}
        float a = Mth.wrapDegrees(sbwYaw - vehYaw);
        float r = (Mth.abs(a) - 90.0F) / 90.0F;
        float r2;
        if (Mth.abs(a) <= 90.0F) {
            r2 = a / 90.0F;
        } else if (a < 0.0F) {
            r2 = -(180.0F + a) / 90.0F;
        } else {
            r2 = (180.0F - a) / 90.0F;
        }
        float sbwRoll = -r * this.getRoll(partialTicks) - r2 * this.getViewXRot(partialTicks);
        return Mth.wrapDegrees(exactRoll - sbwRoll);
    }

    public float getWaterAnim(float partialTicks) {
        return Mth.lerp(partialTicks, this.waterAnimO, this.waterAnim);
    }

    public float getSmoothLeftWheel(float partialTicks) {
        return Mth.lerp(partialTicks, this.animLeftWheelO, this.animLeftWheel);
    }

    public float getSmoothRightWheel(float partialTicks) {
        return Mth.lerp(partialTicks, this.animRightWheelO, this.animRightWheel);
    }

    public float getSmoothRudder(float partialTicks) {
        return Mth.lerp(partialTicks, this.animRudderO, this.animRudder);
    }

    public float getSmoothTurretYaw(float partialTicks) {
        return Mth.rotLerp(partialTicks, this.animTurretYawO, this.animTurretYaw);
    }

    public float getSmoothTurretPitch(float partialTicks) {
        return Mth.lerp(partialTicks, this.animTurretPitchO, this.animTurretPitch);
    }

    public float getLightHeat(float partialTicks) {
        return Mth.lerp(partialTicks, this.lightHeatO, this.lightHeat);
    }

    public float getTailLightHeat(float partialTicks) {
        return Mth.lerp(partialTicks, this.tailLightHeatO, this.tailLightHeat);
    }

    public float getSmoothFireRecoil(float partialTicks) {
        return Mth.lerp(partialTicks, this.fireRecoilO, this.fireRecoil);
    }

    public float getSmoothBarrelKick(float partialTicks) {
        return Mth.lerp(partialTicks, this.barrelKickO, this.barrelKick);
    }

    public float getFireRecoilYaw() {
        return this.fireRecoilYaw;
    }

    public float getSmoothFireRecoilAge(float partialTicks) {
        return Mth.lerp(partialTicks, this.fireRecoilAgeO, this.fireRecoilAge);
    }

    public float getSmoothMuzzleFlash(float partialTicks) {
        return Mth.lerp(partialTicks, this.muzzleFlashO, this.muzzleFlash);
    }

    public boolean isMuzzleFlashPkt() {
        return this.muzzleFlashPkt;
    }

    public float getMuzzleFlashRoll() {
        return this.muzzleFlashRoll;
    }

    public float getWaterjetPower() {
        return Mth.clamp(Math.abs(this.getPower()) * 1.4F
                + (float) this.getDeltaMovement().horizontalDistance() * 2.5F, 0.0F, 1.0F);
    }

    public Vec3 modelToWorld(double mx, double my, double mz) {
        final double scale = 1.30D;
        final double rootY = 1.2D * scale;
        org.joml.Matrix4f mat = new org.joml.Matrix4f()
                .translate(0.0F, (float) rootY, 0.0F)
                .rotate(com.mojang.math.Axis.YP.rotationDegrees(-this.getYRot()))
                .rotate(com.mojang.math.Axis.XP.rotationDegrees(this.getPitch(1.0F)))
                .rotate(com.mojang.math.Axis.ZP.rotationDegrees(this.getRoll(1.0F)))
                .translate(0.0F, (float) -rootY, 0.0F)
                .scale((float) scale);
        org.joml.Vector3f p = mat.transformPosition((float) mx, (float) my, (float) mz, new org.joml.Vector3f());
        return new Vec3(this.getX() + p.x, this.getY() + p.y, this.getZ() + p.z);
    }

    public Vec3 modelDirToWorld(double dx, double dy, double dz) {
        org.joml.Matrix4f mat = new org.joml.Matrix4f()
                .rotate(com.mojang.math.Axis.YP.rotationDegrees(-this.getYRot()))
                .rotate(com.mojang.math.Axis.XP.rotationDegrees(this.getPitch(1.0F)))
                .rotate(com.mojang.math.Axis.ZP.rotationDegrees(this.getRoll(1.0F)));
        org.joml.Vector3f d = mat.transformDirection((float) dx, (float) dy, (float) dz, new org.joml.Vector3f()).normalize();
        return new Vec3(d.x, d.y, d.z);
    }

    public float getBarrelRetraction(float partialTicks) {
        float kick = getSmoothBarrelKick(partialTicks) * 0.14F;
        return kick > 0.001F ? kick : 0.0F;
    }

    // Final9 muzzle face centers, in model space before the vehicle scale.
    public static org.joml.Vector3f muzzleCenter(boolean isPkt, float retraction) {
        return isPkt
                ? new org.joml.Vector3f(-1.95F / 32, 69.55F / 32, 28.2F / 32 - retraction)
                : new org.joml.Vector3f(0.75F / 32, 70F / 32, 43.4F / 32 - retraction);
    }

    private void spawnMuzzleParticles(boolean isPkt) {
        final float scale = 1.30F;
        final float rootY = 1.2F * scale;
        org.joml.Matrix4f aimMat = new org.joml.Matrix4f()
                .translate(0.0F, rootY, 0.0F)
                .rotate(com.mojang.math.Axis.YP.rotationDegrees(-this.getYRot()))
                .rotate(com.mojang.math.Axis.XP.rotationDegrees(this.getPitch(1.0F)))
                .rotate(com.mojang.math.Axis.ZP.rotationDegrees(this.getRoll(1.0F)))
                .translate(0.0F, -rootY, 0.0F)
                .scale(scale)
                .translate(0.0F, 1.9375F, -0.3125F)
                .rotate(com.mojang.math.Axis.YP.rotationDegrees(getSmoothTurretYaw(1.0F)))
                .translate(0.0F, -1.9375F, 0.3125F)
                .translate(0.0F, 2.1875F, 0.33125F)
                .rotate(com.mojang.math.Axis.XP.rotationDegrees(getSmoothTurretPitch(1.0F)))
                .translate(0.0F, -2.1875F, -0.33125F);

        org.joml.Vector3f tipLocal = muzzleCenter(isPkt, getBarrelRetraction(1.0F));
        org.joml.Vector3f tip = aimMat.transformPosition(tipLocal);
        org.joml.Vector3f fwd = aimMat.transformDirection(new org.joml.Vector3f(0.0F, 0.0F, 1.0F)).normalize();

        double wx = this.getX() + tip.x;
        double wy = this.getY() + tip.y;
        double wz = this.getZ() + tip.z;

        if (!isPkt) {
            if (this.random.nextFloat() < 0.55F) {
                double spd = 0.18D + this.random.nextDouble() * 0.08D;
                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.FLAME,
                        wx, wy, wz,
                        fwd.x * spd + (this.random.nextDouble() - 0.5D) * 0.04D,
                        fwd.y * spd + (this.random.nextDouble() - 0.5D) * 0.04D,
                        fwd.z * spd + (this.random.nextDouble() - 0.5D) * 0.04D);
            }
            double smkSpd = 0.10D + this.random.nextDouble() * 0.06D;
            this.level().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,
                    wx, wy, wz,
                    fwd.x * smkSpd + (this.random.nextDouble() - 0.5D) * 0.05D,
                    fwd.y * smkSpd + 0.015D,
                    fwd.z * smkSpd + (this.random.nextDouble() - 0.5D) * 0.05D);
            if (this.random.nextFloat() < 0.15F) {
                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.LAVA,
                        wx, wy, wz, fwd.x * 0.10D, fwd.y * 0.10D, fwd.z * 0.10D);
            }
        } else {
            if (this.random.nextFloat() < 0.35F) {
                double spd = 0.14D + this.random.nextDouble() * 0.06D;
                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.SMALL_FLAME,
                        wx, wy, wz, fwd.x * spd, fwd.y * spd, fwd.z * spd);
            }
            if (this.random.nextFloat() < 0.45F) {
                double smkSpd = 0.07D + this.random.nextDouble() * 0.04D;
                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,
                        wx, wy, wz, fwd.x * smkSpd, fwd.y * smkSpd + 0.01D, fwd.z * smkSpd);
            }
        }
    }

    @Override
    public void afterShoot(@Nullable com.atsuishio.superbwarfare.data.gun.GunData gunData, Vec3 shootVec) {
        super.afterShoot(gunData, shootVec);
        if (!this.level().isClientSide && gunData != null) {
            double force = gunData.get(com.atsuishio.superbwarfare.data.gun.GunProp.RECOIL_FORCE);
            if (force >= 0.25D) {
                this.level().broadcastEntityEvent(this, EVENT_SHOOT_KPVT);
            } else if (force > 0.0D) {
                this.level().broadcastEntityEvent(this, EVENT_SHOOT_PKT);
            }
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SHOOT_KPVT) {
            this.fireRecoil = Math.min(1.0F, this.fireRecoil + 0.55F);
            this.fireRecoilAge = 0.0F;
            this.fireRecoilAgeO = 0.0F;
            this.barrelKick = 1.0F;
            this.fireRecoilYaw = this.getTurretYaw(0);
            this.muzzleFlash = 1.0F;
            this.muzzleFlashPkt = false;
            this.muzzleFlashRoll = this.random.nextFloat() * 360.0F;
            spawnMuzzleParticles(false);
            return;
        }
        if (id == EVENT_SHOOT_PKT) {
            this.fireRecoil = Math.min(0.28F, this.fireRecoil + 0.10F);
            this.fireRecoilAge = 0.0F;
            this.fireRecoilAgeO = 0.0F;
            this.barrelKick = Math.max(this.barrelKick, 0.22F);
            this.fireRecoilYaw = this.getTurretYaw(0);
            this.muzzleFlash = 1.0F;
            this.muzzleFlashPkt = true;
            this.muzzleFlashRoll = this.random.nextFloat() * 360.0F;
            spawnMuzzleParticles(true);
            return;
        }
        super.handleEntityEvent(id);
    }

    public float getIceSkid() {
        return iceSkid;
    }

    @Override
    public boolean vehicleSkip() {
        if (this.icyWheelsCount > 0) {
            return false;
        }
        return super.vehicleSkip();
    }

    // ==================== Liquid Fuel System ====================

    public Fluid getFuelFluid() {
        String id = this.entityData.get(DATA_FUEL_FLUID);
        if (id == null || id.isEmpty()) {
            return Fluids.EMPTY;
        }
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return Fluids.EMPTY;
        }
        Fluid f = BuiltInRegistries.FLUID.get(rl);
        return f != null ? f : Fluids.EMPTY;
    }

    public int getFuelAmount() {
        return Math.max(0, this.entityData.get(DATA_FUEL_AMOUNT));
    }

    public int getMaxFuelAmount() {
        return BrdmFuelRegistry.TANK_CAPACITY;
    }

    public float getEngineHeat() {
        return this.entityData.get(DATA_ENGINE_HEAT);
    }

    public float getSmoothEngineHeat(float partialTicks) {
        return Mth.lerp(partialTicks, this.engineHeatO, getEngineHeat());
    }

    public float getSmoothSuspHeave(float partialTicks) {
        return Mth.lerp(partialTicks, this.suspHeaveO, this.suspHeave);
    }

    public float getSmoothSuspPitch(float partialTicks) {
        return Mth.lerp(partialTicks, this.suspPitchO, this.suspPitch);
    }

    public float getSmoothSuspRoll(float partialTicks) {
        return Mth.lerp(partialTicks, this.suspRollO, this.suspRoll);
    }

    public float getSmoothWheelSusp(int wheelIndex, float partialTicks) {
        if (wheelIndex < 0 || wheelIndex >= 4) {
            return 0.0F;
        }
        return Mth.lerp(partialTicks, this.wheelSuspO[wheelIndex], this.wheelSusp[wheelIndex]);
    }

    public boolean isOverheating() {
        return getEngineHeat() > 0.85F;
    }

    public void setFuel(Fluid fluid, int amount) {
        int clamped = Mth.clamp(amount, 0, BrdmFuelRegistry.TANK_CAPACITY);
        if (clamped <= 0 || fluid == null || fluid == Fluids.EMPTY) {
            this.entityData.set(DATA_FUEL_FLUID, "");
            this.entityData.set(DATA_FUEL_AMOUNT, 0);
            this.fuelSubMb = 0.0D;
            return;
        }
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(fluid);
        this.entityData.set(DATA_FUEL_FLUID, key != null ? key.toString() : "");
        this.entityData.set(DATA_FUEL_AMOUNT, clamped);
    }

    /**
     * Read-only query: how many mB of {@code fluid} can currently be inserted without mutating state.
     */
    public int getFuelSpace(Fluid fluid, boolean allowFlushDregs) {
        BrdmFuelRegistry.Resolution res = BrdmFuelRegistry.resolve(fluid);
        if (!res.isAccepted()) {
            return 0;
        }
        Fluid current = getFuelFluid();
        int currentAmt = getFuelAmount();
        if (currentAmt > 0 && current != Fluids.EMPTY && current != fluid) {
            if (!allowFlushDregs || currentAmt >= BrdmFuelRegistry.AUTO_FLUSH_THRESHOLD) {
                return 0;
            }
            currentAmt = 0;
        }
        return Math.max(0, BrdmFuelRegistry.TANK_CAPACITY - currentAmt);
    }

    /**
     * Attempts to insert up to {@code maxAmount} mB of {@code fluid} into the BRDM-2 fuel tank.
     *
     * @param allowFlushDregs if true and the tank holds &lt; 1000 mB of a different fuel, flushes the dregs first
     * @return mB actually inserted (0 if rejected, full, or incompatible)
     */
    public int tryInsertFuel(Fluid fluid, int maxAmount, boolean allowFlushDregs) {
        if (maxAmount <= 0) {
            return 0;
        }
        int space = getFuelSpace(fluid, allowFlushDregs);
        if (space <= 0) {
            return 0;
        }
        int currentAmt = getFuelAmount();
        Fluid current = getFuelFluid();
        if (currentAmt > 0 && current != Fluids.EMPTY && current != fluid) {
            // Flush micro-dregs (< 1000 mB) so the player is not stuck without a pipette
            currentAmt = 0;
        }
        int toInsert = Math.min(space, maxAmount);
        setFuel(fluid, currentAmt + toInsert);
        return toInsert;
    }

    public int tryDrainFuel(int maxAmount) {
        if (maxAmount <= 0) {
            return 0;
        }
        int currentAmt = getFuelAmount();
        if (currentAmt <= 0) {
            return 0;
        }
        int drained = Math.min(currentAmt, maxAmount);
        setFuel(getFuelFluid(), currentAmt - drained);
        return drained;
    }

    @Override
    public boolean hasEnergyStorage() {
        return false;
    }

    @Override
    public int getEnergy() {
        return getFuelAmount() * 100;
    }

    @Override
    public int getMaxEnergy() {
        return BrdmFuelRegistry.TANK_CAPACITY * 100;
    }

    @Override
    public void setEnergy(int energy) {
        // Electricity is disabled; fuel is managed via setFuel().
    }

    @Override
    public boolean engineRunning() {
        return !isWreck() && !isAirdropping() && getFuelAmount() > 0
                && (this.getFirstPassenger() != null || Math.abs(this.getPower()) > 0.01F);
    }

    @Override
    public float getEngineSoundVolume() {
        if (!engineRunning()) {
            return 0.0F;
        }
        float baseVol = this.getEngineInfo() != null ? this.getEngineInfo().getEngineSoundVolume() : 0.65F;
        float throttle = Mth.clamp(Math.abs(this.getPower()), 0.0F, 1.0F);
        return Mth.lerp(throttle, baseVol * 0.35F, baseVol);
    }

    @Override
    public void consumeEnergy(int amount) {
        if (this.level().isClientSide || amount <= 0) {
            return;
        }
        int currentAmt = getFuelAmount();
        if (currentAmt <= 0) {
            this.fuelSubMb = 0.0D;
            return;
        }
        Fluid currentFluid = getFuelFluid();
        BrdmFuelRegistry.Resolution res = BrdmFuelRegistry.resolve(currentFluid);
        BrdmFuelRegistry.FuelProfile profile = res.isAccepted()
                ? res.profile()
                : BrdmFuelRegistry.FuelProfile.DEFAULT;
        double mbCost = amount * BrdmFuelRegistry.BASE_MB_PER_ENERGY_UNIT * profile.consumptionMult();
        this.fuelSubMb += mbCost;
        int whole = (int) Math.floor(this.fuelSubMb);
        if (whole > 0) {
            this.fuelSubMb -= whole;
            setFuel(currentFluid, currentAmt - whole);
        }
    }

    @Override
    public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
        if (player.getVehicle() == this || player.isShiftKeyDown() || this.isWreck() || this.isAirdropping() || this.getLocked()) {
            return super.interact(player, hand);
        }

        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return super.interact(player, hand);
        }

        // 1. Registered fixed-volume containers (CANISTER_FULL, FLUID_TANK_FULL, FLUID_BARREL_FULL, buckets, etc.)
        Fluid regFluid = com.hbm_m.inventory.FluidContainerRegistry.getFluidType(held);
        if (regFluid != null && regFluid != Fluids.EMPTY) {
            int vol = com.hbm_m.inventory.FluidContainerRegistry.getFluidContent(held, regFluid);
            if (vol > 0) {
                ItemStack rawEmpty = com.hbm_m.inventory.FluidContainerRegistry.getEmptyContainer(held);
                ItemStack emptyOut = rawEmpty != null ? rawEmpty : ItemStack.EMPTY;
                return handlePourFluid(player, hand, held, regFluid, vol, emptyOut, true);
            }
        }

        // 3. Variable-fill NTM items (e.g. ItemPipette)
        if (held.getItem() instanceof com.hbm_m.api.fluids.IFillableItem fillable) {
            int itemFill = fillable.getFill(held);
            if (itemFill > 0) {
                Fluid f = fillable.getFirstFluidType(held);
                if (f != null && f != Fluids.EMPTY) {
                    BrdmFuelRegistry.Resolution res = BrdmFuelRegistry.resolve(f);
                    if (!res.isAccepted()) {
                        sendRejectMessage(player, f, res.rejectReason());
                        return InteractionResult.sidedSuccess(this.level().isClientSide);
                    }
                    int accepted = tryInsertFuel(f, itemFill, true);
                    if (accepted > 0) {
                        if (!this.level().isClientSide) {
                            fillable.tryEmpty(f, accepted, held);
                            playFuelSound(true, f);
                            sendFuelStatus(player);
                        }
                    } else if (!this.level().isClientSide) {
                        sendCannotInsertReason(player, f, itemFill);
                    }
                    return InteractionResult.sidedSuccess(this.level().isClientSide);
                }
            }
            // Empty or partially filled pipette/fillable -> syphon from BRDM tank
            int tankAmt = getFuelAmount();
            Fluid tankFluid = getFuelFluid();
            if (tankAmt <= 0 || tankFluid == Fluids.EMPTY) {
                if (!this.level().isClientSide) {
                    player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_empty")
                            .withStyle(ChatFormatting.RED), true);
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            if (fillable.acceptsFluid(tankFluid, held)) {
                if (!this.level().isClientSide) {
                    int rem = fillable.tryFill(tankFluid, tankAmt, held);
                    int moved = tankAmt - rem;
                    if (moved > 0) {
                        tryDrainFuel(moved);
                        playFuelSound(false, tankFluid);
                        sendFuelStatus(player);
                    }
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
        }

        // 4. Platform capability fluid containers (modded buckets/tanks)
        com.hbm_m.platform.FluidHooks.FluidExtraction simExt =
                com.hbm_m.platform.FluidHooks.extractFluidFromItem(held, BrdmFuelRegistry.TANK_CAPACITY, true);
        if (simExt.amount() > 0 && simExt.fluid() != Fluids.EMPTY) {
            BrdmFuelRegistry.Resolution res = BrdmFuelRegistry.resolve(simExt.fluid());
            if (!res.isAccepted()) {
                sendRejectMessage(player, simExt.fluid(), res.rejectReason());
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            int space = getMaxFuelAmount() - getFuelAmount();
            boolean flushing = getFuelAmount() > 0 && getFuelFluid() != simExt.fluid()
                    && getFuelAmount() < BrdmFuelRegistry.AUTO_FLUSH_THRESHOLD;
            if (flushing) {
                space = getMaxFuelAmount();
            }
            if (space <= 0) {
                if (!this.level().isClientSide) {
                    player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_full")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            if (getFuelAmount() >= BrdmFuelRegistry.AUTO_FLUSH_THRESHOLD && getFuelFluid() != simExt.fluid()) {
                if (!this.level().isClientSide) {
                    sendCannotInsertReason(player, simExt.fluid(), simExt.amount());
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            if (!this.level().isClientSide) {
                com.hbm_m.platform.FluidHooks.FluidExtraction realExt =
                        com.hbm_m.platform.FluidHooks.extractFluidFromItem(held, space, false);
                if (realExt.amount() > 0) {
                    tryInsertFuel(realExt.fluid(), realExt.amount(), true);
                    if (!player.getAbilities().instabuild) {
                        player.setItemInHand(hand, realExt.remainder());
                    }
                    playFuelSound(true, realExt.fluid());
                    sendFuelStatus(player);
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        // 5. Empty registered containers for syphoning (CANISTER_EMPTY, FLUID_TANK_EMPTY, FLUID_BARREL_EMPTY, BUCKET)
        Fluid tankFluid = getFuelFluid();
        int tankAmt = getFuelAmount();
        if (tankAmt > 0 && tankFluid != Fluids.EMPTY) {
            ItemStack fullOut = com.hbm_m.inventory.FluidContainerRegistry.getFullContainer(held, tankFluid);
            if (fullOut != null && !fullOut.isEmpty()) {
                int needed = com.hbm_m.inventory.FluidContainerRegistry.getFluidContent(fullOut, tankFluid);
                if (needed > 0 && tankAmt >= needed) {
                    if (!this.level().isClientSide) {
                        tryDrainFuel(needed);
                        if (!player.getAbilities().instabuild) {
                            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, fullOut));
                        }
                        playFuelSound(false, tankFluid);
                        sendFuelStatus(player);
                    }
                } else if (!this.level().isClientSide) {
                    player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_too_little",
                            needed, tankAmt).withStyle(ChatFormatting.YELLOW), true);
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
        }
        if (held.is(com.hbm_m.item.ModItems.CANISTER_EMPTY.get())
                || held.is(com.hbm_m.item.ModItems.FLUID_TANK_EMPTY.get())
                || held.is(com.hbm_m.item.ModItems.FLUID_BARREL_EMPTY.get())) {
            if (!this.level().isClientSide) {
                if (tankAmt <= 0) {
                    player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_empty")
                            .withStyle(ChatFormatting.RED), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_bad_container")
                            .withStyle(ChatFormatting.RED), true);
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        return super.interact(player, hand);
    }

    private InteractionResult handlePourFluid(Player player, InteractionHand hand, ItemStack held,
                                              Fluid fluid, int volume, ItemStack emptyOut, boolean atomic) {
        BrdmFuelRegistry.Resolution res = BrdmFuelRegistry.resolve(fluid);
        if (!res.isAccepted()) {
            sendRejectMessage(player, fluid, res.rejectReason());
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        Fluid oldFluid = getFuelFluid();
        int oldAmt = getFuelAmount();
        boolean flushing = oldAmt > 0 && oldFluid != Fluids.EMPTY && oldFluid != fluid
                && oldAmt < BrdmFuelRegistry.AUTO_FLUSH_THRESHOLD;

        if (oldAmt > 0 && oldFluid != Fluids.EMPTY && oldFluid != fluid && !flushing) {
            if (!this.level().isClientSide) {
                sendCannotInsertReason(player, fluid, volume);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        int effectiveOld = flushing ? 0 : oldAmt;
        int space = BrdmFuelRegistry.TANK_CAPACITY - effectiveOld;
        if (space <= 0 || (atomic && space < volume)) {
            if (!this.level().isClientSide) {
                player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_full")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        if (!this.level().isClientSide) {
            int inserted = tryInsertFuel(fluid, volume, true);
            if (inserted > 0) {
                if (atomic && !player.getAbilities().instabuild && emptyOut != null && !emptyOut.isEmpty()) {
                    player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, emptyOut));
                }
                playFuelSound(true, fluid);
                if (flushing) {
                    player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_flushed",
                            getFluidDisplayName(oldFluid), oldAmt,
                            getFluidDisplayName(fluid), getFuelAmount(), BrdmFuelRegistry.TANK_CAPACITY)
                            .withStyle(ChatFormatting.GOLD), true);
                } else {
                    sendFuelStatus(player);
                }
            }
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    private void sendRejectMessage(Player player, Fluid fluid, @Nullable BrdmFuelRegistry.RejectReason reason) {
        if (this.level().isClientSide || reason == null) {
            return;
        }
        player.displayClientMessage(
                Component.translatable(reason.getTranslationKey(), getFluidDisplayName(fluid))
                        .withStyle(ChatFormatting.RED),
                true);
    }

    private void sendCannotInsertReason(Player player, Fluid attempted, int volume) {
        Fluid current = getFuelFluid();
        int amt = getFuelAmount();
        if (amt >= BrdmFuelRegistry.TANK_CAPACITY) {
            player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_full")
                    .withStyle(ChatFormatting.YELLOW), true);
        } else if (current != Fluids.EMPTY && current != attempted) {
            player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_mismatch",
                    getFluidDisplayName(current), amt).withStyle(ChatFormatting.RED), true);
        } else {
            player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_full")
                    .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    private void sendFuelStatus(Player player) {
        int amt = getFuelAmount();
        if (amt <= 0) {
            player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_empty")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        int pct = Math.round(amt * 100.0F / BrdmFuelRegistry.TANK_CAPACITY);
        player.displayClientMessage(Component.translatable("message.hbm_m.brdm.fuel_status",
                getFluidDisplayName(getFuelFluid()), amt, BrdmFuelRegistry.TANK_CAPACITY, pct)
                .withStyle(ChatFormatting.YELLOW), true);
    }

    private void playFuelSound(boolean pouring, Fluid fluid) {
        this.level().playSound(null, this.getX(), this.getY() + 1.0D, this.getZ(),
                pouring ? SoundEvents.BUCKET_EMPTY : SoundEvents.BUCKET_FILL,
                SoundSource.PLAYERS, 0.8F, pouring ? 0.95F : 1.05F);
    }

    public static Component getFluidDisplayName(Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            return Component.literal("Empty");
        }
        return com.hbm_m.inventory.fluid.FluidType.forFluid(fluid).getLocalizedName();
    }

    private void tickTrunkRefuel() {
        int size = this.getContainerSize();
        if (size <= 0) {
            return;
        }
        Fluid current = getFuelFluid();
        int currentAmt = getFuelAmount();
        int space = BrdmFuelRegistry.TANK_CAPACITY - currentAmt;
        if (space <= 0) {
            return;
        }
        for (int i = 0; i < size; i++) {
            ItemStack stack = this.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            Fluid f = com.hbm_m.inventory.FluidContainerRegistry.getFluidType(stack);
            if (f == null || f == Fluids.EMPTY) {
                continue;
            }
            if (currentAmt > 0 && current != Fluids.EMPTY && current != f) {
                continue;
            }
            if (!BrdmFuelRegistry.resolve(f).isAccepted()) {
                continue;
            }
            int vol = com.hbm_m.inventory.FluidContainerRegistry.getFluidContent(stack, f);
            if (vol <= 0 || space < vol) {
                continue;
            }
            ItemStack rawEmpty = com.hbm_m.inventory.FluidContainerRegistry.getEmptyContainer(stack);
            ItemStack emptyOut = rawEmpty != null ? rawEmpty : ItemStack.EMPTY;
            if (tryInsertFuel(f, vol, false) > 0) {
                if (stack.getCount() == 1) {
                    this.setItem(i, emptyOut.copy());
                } else {
                    stack.shrink(1);
                    if (!emptyOut.isEmpty()) {
                        insertIntoInventoryOrDrop(emptyOut.copy());
                    }
                }
                return;
            }
        }
    }

    private void insertIntoInventoryOrDrop(ItemStack remainder) {
        int size = this.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack slot = this.getItem(i);
            if (slot.isEmpty()) {
                this.setItem(i, remainder);
                return;
            }
            if (com.hbm_m.platform.StackNbt.sameItemSameTags(slot, remainder) && slot.getCount() < slot.getMaxStackSize()) {
                int add = Math.min(remainder.getCount(), slot.getMaxStackSize() - slot.getCount());
                slot.grow(add);
                remainder.shrink(add);
                if (remainder.isEmpty()) {
                    return;
                }
            }
        }
        if (!remainder.isEmpty()) {
            this.spawnAtLocation(remainder);
        }
    }

    private void tickClientSuspension(boolean inWaterNow) {
        this.suspHeaveO = this.suspHeave;
        this.suspPitchO = this.suspPitch;
        this.suspRollO = this.suspRoll;
        for (int i = 0; i < 4; i++) {
            this.wheelSuspO[i] = this.wheelSusp[i];
        }

        if (isWreck()) {
            this.suspHeave = 0.0F;
            this.suspPitch = 0.0F;
            this.suspRoll = 0.0F;
            for (int i = 0; i < 4; i++) {
                this.wheelSusp[i] = 0.0F;
            }
            return;
        }

        Vec3 vel = this.getDeltaMovement();
        Vec3 forwardVec = this.getViewVector(1.0F);
        double fwdSpeed = vel.x * forwardVec.x + vel.z * forwardVec.z;
        float yawNow = this.getYRot();

        if (!this.suspClientInit) {
            this.suspClientInit = true;
            this.prevClientFwdSpeed = fwdSpeed;
            this.prevClientYaw = yawNow;
            this.prevClientY = this.getY();
            this.prevClientVy = vel.y;
            this.wasAirborneClient = !this.onGround();
        }

        double fwdAccel = fwdSpeed - this.prevClientFwdSpeed;
        float yawRate = Mth.wrapDegrees(yawNow - this.prevClientYaw);
        double turnRollDeg = Mth.clamp(-fwdSpeed * yawRate * 4.5D - fwdSpeed * this.animRudder * 5.0D, -4.2D, 4.2D);
        double longLoad = Mth.clamp(fwdAccel * 0.35D, -0.05D, 0.05D);

        float yawRad = yawNow * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yawRad);
        double cos = Mth.cos(yawRad);
        int baseY = Mth.floor(this.getY());
        for (int w = 0; w < 4; w++) {
            float targetWheel;
            if (!this.onGround() || isAirdropping()) {
                targetWheel = -0.12F;
            } else if (inWaterNow) {
                targetWheel = -0.07F;
            } else {
                double side = ((w & 1) == 0 ? 0.9625D : -0.9625D) * 1.30D;
                double forward = (w < 2 ? 1.375D : -1.6875D) * 1.30D;
                int wx = Mth.floor(this.getX() + side * cos - forward * sin);
                int wz = Mth.floor(this.getZ() + side * sin + forward * cos);
                double surfaceY = probeWheelSurfaceY(wx, baseY, wz);
                double deltaY = Mth.clamp(surfaceY - this.getY(), -0.20D, 0.14D);
                double sideSign = (w & 1) == 0 ? 1.0D : -1.0D;
                double axleSign = w < 2 ? 1.0D : -1.0D;
                double loadShift = sideSign * (turnRollDeg * 0.014D) + axleSign * longLoad;
                targetWheel = (float) Mth.clamp(deltaY / 1.30D + loadShift, -0.16D, 0.12D);
            }
            this.wheelSusp[w] += (targetWheel - this.wheelSusp[w]) * 0.45F;
        }

        float terrainPitch = ((this.wheelSusp[0] + this.wheelSusp[1]) - (this.wheelSusp[2] + this.wheelSusp[3])) * 5.0F;
        float terrainRoll = ((this.wheelSusp[0] + this.wheelSusp[2]) - (this.wheelSusp[1] + this.wheelSusp[3])) * 6.0F;

        float targetHeave = 0.0F;
        float targetPitch = terrainPitch + Mth.clamp((float) (-fwdAccel * 20.0D), -3.5F, 3.5F);
        float targetRoll = terrainRoll + (float) turnRollDeg;

        if (inWaterNow && !isAirdropping()) {
            float wt = this.tickCount + (this.getId() % 97) * 0.73F;
            float moveScale = 1.0F + Mth.clamp((float) (Math.abs(fwdSpeed) * 2.2D), 0.0F, 0.55F);
            float bowTrim = Mth.clamp((float) (-fwdSpeed * 4.5D), -1.4F, 1.4F);
            targetHeave += (Mth.sin(wt * 0.075F) * 0.026F + Mth.sin(wt * 0.14F + 1.1F) * 0.008F) * moveScale;
            targetPitch += (Mth.sin(wt * 0.085F + 0.6F) * 0.95F + Mth.cos(wt * 0.16F) * 0.25F) * moveScale + bowTrim;
            targetRoll += (Mth.cos(wt * 0.065F + 1.7F) * 1.25F + Mth.sin(wt * 0.13F) * 0.35F) * moveScale;
        }

        if (this.wasAirborneClient && this.onGround() && this.prevClientVy < -0.08D) {
            this.suspHeaveVel -= Mth.clamp((float) (-this.prevClientVy * 0.28D), 0.02F, 0.14F);
        }
        if (this.onGround() && (this.getY() - this.prevClientY) > 0.15D) {
            this.suspHeaveVel -= 0.04F;
            this.suspPitchVel -= 0.75F;
        }
        if (this.onGround() && Math.abs(fwdSpeed) > 0.04D) {
            float t = this.tickCount * 0.85F;
            float speedScale = Mth.clamp((float) (Math.abs(fwdSpeed) * 2.5D), 0.0F, 1.0F);
            targetHeave += (Mth.sin(t * 1.13F) + 0.5F * Mth.sin(t * 2.71F)) * 0.0015F * speedScale;
            targetRoll += (Mth.cos(t * 0.97F) + 0.5F * Mth.cos(t * 2.33F)) * 0.05F * speedScale;
        }

        final float k = inWaterNow ? 0.10F : 0.24F;
        final float damp = inWaterNow ? 0.78F : 0.64F;
        this.suspHeaveVel = (this.suspHeaveVel + (targetHeave - this.suspHeave) * k) * damp;
        this.suspHeave = Mth.clamp(this.suspHeave + this.suspHeaveVel, -0.14F, 0.10F);

        this.suspPitchVel = (this.suspPitchVel + (targetPitch - this.suspPitch) * k) * damp;
        this.suspPitch = Mth.clamp(this.suspPitch + this.suspPitchVel, -4.5F, 4.5F);

        this.suspRollVel = (this.suspRollVel + (targetRoll - this.suspRoll) * k) * damp;
        this.suspRoll = Mth.clamp(this.suspRoll + this.suspRollVel, -4.5F, 4.5F);

        this.prevClientFwdSpeed = fwdSpeed;
        this.prevClientYaw = yawNow;
        this.prevClientY = this.getY();
        this.prevClientVy = vel.y;
        this.wasAirborneClient = !this.onGround();
    }

    private double probeWheelSurfaceY(int wx, int baseY, int wz) {
        for (int dy = 1; dy >= -1; dy--) {
            this.wheelContact.set(wx, baseY + dy, wz);
            net.minecraft.world.level.block.state.BlockState state = this.level().getBlockState(this.wheelContact);
            net.minecraft.world.phys.shapes.VoxelShape shape = state.getCollisionShape(this.level(), this.wheelContact);
            if (!shape.isEmpty()) {
                return baseY + dy + shape.max(net.minecraft.core.Direction.Axis.Y);
            }
        }
        return this.getY() - 0.18D;
    }

    private void tickBalefireHeatServer() {
        boolean balefireRunning = !isWreck() && !isAirdropping() && this.engineRunning()
                && getFuelFluid() == com.hbm_m.inventory.fluid.ModFluids.BALEFIRE.getSource()
                && getFuelAmount() > 0;
        boolean inWater = this.isInWater();
        float heat = getEngineHeat();
        float target = 0.0F;
        if (balefireRunning) {
            target = 0.35F + 0.65F * Mth.clamp(Math.abs(this.getPower()), 0.0F, 1.0F);
            if (inWater) {
                target = Math.min(target, 0.30F);
            }
        }

        float nextHeat;
        if (heat < target) {
            nextHeat = Math.min(target, heat + 0.004F);
        } else {
            float coolRate = inWater ? 0.012F : 0.0025F;
            nextHeat = Math.max(target, heat - coolRate);
        }

        if (Math.abs(nextHeat - heat) >= 0.005F || (nextHeat == 0.0F && heat != 0.0F) || (nextHeat == 1.0F && heat != 1.0F)) {
            this.entityData.set(DATA_ENGINE_HEAT, nextHeat);
        }

        if (inWater && nextHeat > 0.35F && this.tickCount % 12 == 0) {
            Vec3 bay = modelToWorld(0.0D, 1.4D, -2.3D);
            this.level().playSound(null, bay.x, bay.y, bay.z,
                    SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.35F, 0.9F);
        }

        if (nextHeat > 0.60F && this.tickCount % 10 == 0) {
            Vec3 rear = modelToWorld(0.0D, 1.2D, -2.9D);
            AABB burnBox = new AABB(rear.x - 1.4D, rear.y - 1.0D, rear.z - 1.4D,
                    rear.x + 1.4D, rear.y + 1.4D, rear.z + 1.4D);
            for (LivingEntity targetEntity : this.level().getEntitiesOfClass(LivingEntity.class, burnBox)) {
                if (targetEntity.getVehicle() != this) {
                    //? if < 1.21.1 {
                    targetEntity.setSecondsOnFire(2);
                    //?} else {
                    /*targetEntity.igniteForSeconds(2);
                    *///?}
                }
            }
        }

        if (nextHeat > 0.85F && !inWater) {
            this.balefireOverheatTick++;
            if (this.balefireOverheatTick >= 40) {
                this.balefireOverheatTick = 0;
                this.hurt(this.damageSources().onFire(), 1.5F);
            }
        } else {
            this.balefireOverheatTick = 0;
        }
    }

    @Override
    public void travel() {
        if (this.getEngineInfo() instanceof com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo.Wheel wheelInfo) {
            if (!this.baseEngineCaptured) {
                this.baseMaxFwd = wheelInfo.getMaxForwardSpeedRate();
                this.baseMaxBack = wheelInfo.getMaxBackwardSpeedRate();
                this.baseIncrement = wheelInfo.getIncrement();
                this.baseEngineCaptured = true;
            }
            BrdmFuelRegistry.FuelProfile profile = getFuelAmount() > 0
                    ? BrdmFuelRegistry.resolve(getFuelFluid()).profile()
                    : null;
            if (profile == null) {
                profile = BrdmFuelRegistry.FuelProfile.DEFAULT;
            }
            wheelInfo.setMaxForwardSpeedRate(this.baseMaxFwd * profile.speedMult());
            wheelInfo.setMaxBackwardSpeedRate(this.baseMaxBack * profile.speedMult());
            wheelInfo.setIncrement(this.baseIncrement * profile.accelMult());
        }
        boolean wasSliding = iceSkid > 0F;
        iceSkid = 0F;
        this.icyWheelsCount = 0;
        Vec3 incoming = getDeltaMovement();
        super.travel();
        Vec3 driven = getDeltaMovement();
        if (!onGround() || incoming.horizontalDistanceSqr() + driven.horizontalDistanceSqr() < 1.0E-8
                || getSkin() == Brdm2Skin.WINTER.getId() || isInWater() || isInLava()
                || isWreck() || isAirdropping()) return;

        // Wheel centres in model space, scaled and rotated like the unsprung wheels.
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yaw), cos = Mth.cos(yaw);
        int groundY = Mth.floor(getY() - 0.05);
        var chunks = level().getChunkSource();
        net.minecraft.world.level.chunk.LevelChunk chunk = null;
        int icyWheels = 0;
        for (int wheel = 0; wheel < 4; wheel++) {
            double side = ((wheel & 1) == 0 ? 0.9625 : -0.9625) * 1.30;
            double forward = (wheel < 2 ? 1.375 : -1.6875) * 1.30;
            int x = Mth.floor(getX() + side * cos - forward * sin);
            int z = Mth.floor(getZ() + side * sin + forward * cos);
            if (chunk == null || chunk.getPos().x != (x >> 4) || chunk.getPos().z != (z >> 4)) {
                chunk = chunks.getChunkNow(x >> 4, z >> 4);
            }
            if (chunk != null && chunk.getBlockState(wheelContact.set(x, groundY, z))
                    .is(net.minecraft.tags.BlockTags.ICE)) icyWheels++;
        }
        if (icyWheels == 0) return;
        this.icyWheelsCount = icyWheels;

        // Retain world-space momentum as steering turns the hull. SBW still handles
        // engine power, braking and vertical motion, then resolves collisions after travel.
        double slip = icyWheels * (0.82 / 4.0);
        if (level().isClientSide) {
            // Project the retained motion onto the new heading. Allow small steering
            // corrections, with a lower release threshold to avoid chatter.
            double lateral = Math.abs(incoming.x * cos + incoming.z * sin);
            double forward = incoming.z * cos - incoming.x * sin;
            double speed = incoming.horizontalDistance();
            double threshold = Math.max(0.014, speed * 0.075) * (wasSliding ? 0.6 : 1.0);
            double skid = (lateral - threshold) / 0.15;
            boolean braking = upInputDown() || (forward > 0 && backInputDown())
                    || (forward < 0 && forwardInputDown());
            if (braking) {
                double drivenForward = driven.z * cos - driven.x * sin;
                double loss = Math.abs(forward) - Math.copySign(1.0, forward) * drivenForward;
                skid = Math.max(skid, (Math.min(Math.abs(forward), loss) - 0.018) / 0.12);
            }
            if (skid > 0 && speed > 0.05) {
                iceSkid = Mth.sqrt((float) Math.min(skid, 1.0) * icyWheels * 0.25F);
            }
            if (upInputDown() && speed > 0.05) {
                iceSkid = Math.max(iceSkid, Mth.clamp((float) (speed * 2.2D), 0.55F, 1.0F));
            }
        }
        setDeltaMovement(Mth.lerp(slip, driven.x, incoming.x * 0.99), driven.y,
                Mth.lerp(slip, driven.z, incoming.z * 0.99));
    }

    @Override
    public void tick() {
        super.tick();

        // Sync only seat transitions. Late trackers receive the same expiry time.
        if (!this.level().isClientSide) {
            boolean occupied = this.getFirstPassenger() != null;
            if (occupied != (this.entityData.get(DATA_LIGHTS_UNTIL) == Long.MAX_VALUE)) {
                this.entityData.set(DATA_LIGHTS_UNTIL, occupied ? Long.MAX_VALUE
                        : this.level().getGameTime() + LIGHT_HOLD_TICKS);
            }
            if (this.tickCount % 20 == 0 && !isWreck() && !isAirdropping()) {
                tickTrunkRefuel();
            }
            if (this.engineRunning() && Math.abs(this.getPower()) < 0.08F) {
                consumeEnergy(6);
            }
            tickBalefireHeatServer();
        } else {
            this.engineHeatO = getEngineHeat();
            tickClientSuspension(!isAirdropping() && (this.isInWater() || this.isInFluidType()));
        }

        if (this.fallGraceTicks > 0) {
            this.fallGraceTicks--;
        }

        if (isAirdropping()) {
            Vec3 dm = this.getDeltaMovement();
            double vy = Math.max(dm.y, -0.22D);
            this.setDeltaMovement(dm.x * 0.96D, vy, dm.z * 0.96D);
            this.fallDistance = 0.0F;

            if (!this.level().isClientSide) {
                var crushBox = this.getBoundingBox().inflate(0.25D, 0.0D, 0.25D).expandTowards(0.0D, -0.6D, 0.0D);
                for (var victim : this.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, crushBox,
                        e -> e.isAlive() && !e.isInvulnerable() && e.getVehicle() != this)) {
                    victim.hurt(com.hbm_m.damagesource.ModDamageSources.brdmAirdrop(this.level()), 1000.0F);
                    if (victim instanceof ServerPlayer sp && !sp.isAlive()
                            && this.callerUuid != null && this.callerUuid.equals(sp.getUUID())) {
                        ModAdvancements.grant(sp, ModAdvancements.BRDM_AIRDROP_CRUSH);
                    }
                }
            }

            if (!this.level().isClientSide && (this.onGround() || this.isInWater()
                    || !this.level().getBlockState(this.blockPosition().below()).isAir())) {
                setAirdropping(false);
                this.fallGraceTicks = 20;
                if (!this.landedOnce) {
                    this.landedOnce = true;
                    grantTouchdownAdvancement();
                }
            }
        }

        if (!this.level().isClientSide && this.getFirstPassenger() == null && this.entityData.get(DATA_TURRET_ACTIVE)) {
            setTurretControlActive(false);
        }

        if (this.level().isClientSide) {
            dev.architectury.utils.EnvExecutor.runInEnv(dev.architectury.utils.Env.CLIENT, () -> () -> {
                if (com.hbm_m.client.compat.sbw.Brdm2ClientHelper.isLocalDriver(this)) {
                    boolean active = com.hbm_m.client.compat.sbw.Brdm2ClientHelper.isLocalAimActive();
                    this.localTurretActive = active;
                    if (active != this.lastSentTurretActive) {
                        this.lastSentTurretActive = active;
                        com.hbm_m.network.ModPacketHandler.sendToServer(
                                com.hbm_m.network.ModPacketHandler.BRDM2_TURRET_CONTROL,
                                new com.hbm_m.network.Brdm2TurretControlPacket(this.getId(), active));
                    }
                } else {
                    this.localTurretActive = this.entityData.get(DATA_TURRET_ACTIVE);
                    this.lastSentTurretActive = false;
                }
            });
            this.waterAnimO = this.waterAnim;
            boolean inWaterNow = !isAirdropping() && (this.isInWater() || this.isInFluidType());
            float target = inWaterNow ? 1.0F : 0.0F;
            if (this.waterAnim < target) {
                this.waterAnim = Math.min(1.0F, this.waterAnim + 0.05F);
            } else if (this.waterAnim > target) {
                this.waterAnim = Math.max(0.0F, this.waterAnim - 0.05F);
            }

            this.animLeftWheelO = this.animLeftWheel;
            this.animLeftWheel = this.getLeftWheelRot();
            this.animRightWheelO = this.animRightWheel;
            this.animRightWheel = this.getRightWheelRot();
            this.animRudderO = this.animRudder;
            this.animRudder = this.getRudderRot();
            this.animTurretYawO = this.animTurretYaw;
            this.animTurretYaw = this.getTurretYaw(0);
            this.animTurretPitchO = this.animTurretPitch;
            this.animTurretPitch = this.getTurretPitch(0);

            this.fireRecoilO = this.fireRecoil;
            this.fireRecoil *= 0.62F;
            this.fireRecoilAgeO = this.fireRecoilAge;
            if (this.fireRecoil < 0.002F) {
                this.fireRecoil = 0.0F;
                this.fireRecoilAge = 0.0F;
            } else {
                this.fireRecoilAge += 1.0F;
            }
            this.barrelKickO = this.barrelKick;
            this.barrelKick *= 0.52F;
            if (this.barrelKick < 0.002F) {
                this.barrelKick = 0.0F;
            }
            this.muzzleFlashO = this.muzzleFlash;
            this.muzzleFlash = Math.max(0.0F, this.muzzleFlash - (this.muzzleFlashPkt ? 0.55F : 0.42F));

            dev.architectury.utils.EnvExecutor.runInEnv(dev.architectury.utils.Env.CLIENT,
                    () -> () -> com.hbm_m.client.compat.sbw.Brdm2WaterSoundInstance.tickClientWaterSounds(this));

            boolean engineOn = this.engineRunning();
            if (engineOn && !this.wasEngineRunningClient) {
                this.engineStartPuffTicks = 12;
            }
            this.wasEngineRunningClient = engineOn;
            if (this.engineStartPuffTicks > 0) {
                this.engineStartPuffTicks--;
            }

            if (!isWreck() && !isAirdropping()) {
                BrdmFuelRegistry.Resolution fuelRes = getFuelAmount() > 0
                        ? BrdmFuelRegistry.resolve(getFuelFluid())
                        : null;
                BrdmFuelRegistry.ExhaustStyle exhaustStyle = (fuelRes != null && fuelRes.isAccepted())
                        ? fuelRes.profile().exhaustStyle()
                        : BrdmFuelRegistry.ExhaustStyle.STANDARD;
                float heatNow = getEngineHeat();

                if (engineOn) {
                    float absPower = Math.abs(this.getPower());
                    Vec3 exL = modelToWorld(0.869D, 1.54D, -2.72D);
                    Vec3 exR = modelToWorld(-0.869D, 1.54D, -2.72D);
                    Vec3 exDir = modelDirToWorld(0.0D, 0.12D, -1.0D);
                    if (exhaustStyle == BrdmFuelRegistry.ExhaustStyle.BALEFIRE && absPower > 0.10F) {
                        for (Vec3 p : new Vec3[]{exL, exR}) {
                            this.level().addParticle(ParticleTypes.FLAME,
                                    p.x, p.y, p.z,
                                    exDir.x * (0.12D + absPower * 0.14D) + (this.random.nextDouble() - 0.5D) * 0.03D,
                                    exDir.y * 0.12D + 0.02D,
                                    exDir.z * (0.12D + absPower * 0.14D) + (this.random.nextDouble() - 0.5D) * 0.03D);
                            if (absPower > 0.45F && (this.tickCount & 1) == 0) {
                                this.level().addParticle(ParticleTypes.LAVA, p.x, p.y, p.z,
                                        exDir.x * 0.10D, 0.04D, exDir.z * 0.10D);
                            }
                        }
                    } else if (exhaustStyle == BrdmFuelRegistry.ExhaustStyle.NITAN && absPower > 0.40F && (this.tickCount & 1) == 0) {
                        for (Vec3 p : new Vec3[]{exL, exR}) {
                            this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                                    p.x, p.y, p.z,
                                    exDir.x * 0.14D, exDir.y * 0.14D + 0.02D, exDir.z * 0.14D);
                        }
                    } else if (this.engineStartPuffTicks > 0) {
                        for (Vec3 p : new Vec3[]{exL, exR}) {
                            this.level().addParticle(ParticleTypes.LARGE_SMOKE,
                                    p.x, p.y, p.z,
                                    exDir.x * 0.11D + (this.random.nextDouble() - 0.5D) * 0.03D,
                                    exDir.y * 0.11D + 0.03D,
                                    exDir.z * 0.11D + (this.random.nextDouble() - 0.5D) * 0.03D);
                            this.level().addParticle(ParticleTypes.SMOKE,
                                    p.x, p.y, p.z, exDir.x * 0.08D, exDir.y * 0.08D + 0.02D, exDir.z * 0.08D);
                        }
                    } else if (absPower >= 0.08F) {
                        if ((this.tickCount & 1) == 0 || absPower > 0.35F) {
                            double spd = 0.06D + 0.14D * Math.min(1.0F, absPower);
                            boolean heavy = exhaustStyle == BrdmFuelRegistry.ExhaustStyle.HEAVY_SMOKE;
                            for (Vec3 p : new Vec3[]{exL, exR}) {
                                this.level().addParticle(heavy ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
                                        p.x, p.y, p.z,
                                        exDir.x * spd + (this.random.nextDouble() - 0.5D) * 0.02D,
                                        exDir.y * spd + 0.02D,
                                        exDir.z * spd + (this.random.nextDouble() - 0.5D) * 0.02D);
                                if ((heavy || absPower > 0.35F) && (this.tickCount & 1) == 0) {
                                    this.level().addParticle(ParticleTypes.LARGE_SMOKE,
                                            p.x, p.y, p.z,
                                            exDir.x * (spd * 0.8D), exDir.y * (spd * 0.8D) + 0.025D, exDir.z * (spd * 0.8D));
                                }
                            }
                        }
                    } else if (this.tickCount % 3 == 0) {
                        Vec3 p = ((this.tickCount / 3) & 1) == 0 ? exL : exR;
                        this.level().addParticle(ParticleTypes.SMOKE,
                                p.x, p.y, p.z, exDir.x * 0.04D, 0.03D, exDir.z * 0.04D);
                    }
                }
                if (heatNow > 0.50F && (this.tickCount & 1) == 0) {
                    Vec3 bay = modelToWorld(0.0D, 1.85D, -2.1D);
                    this.level().addParticle(heatNow > 0.80F ? ParticleTypes.FLAME : ParticleTypes.SMOKE,
                            bay.x + (this.random.nextDouble() - 0.5D) * 0.45D,
                            bay.y,
                            bay.z + (this.random.nextDouble() - 0.5D) * 0.45D,
                            0.0D, 0.06D, 0.0D);
                }
                if (inWaterNow && heatNow > 0.30F) {
                    Vec3 bay = modelToWorld(0.0D, 1.45D, -2.3D);
                    this.level().addParticle(ParticleTypes.CLOUD,
                            bay.x + (this.random.nextDouble() - 0.5D) * 0.8D,
                            bay.y,
                            bay.z + (this.random.nextDouble() - 0.5D) * 0.8D,
                            0.0D, 0.09D, 0.0D);
                }
                if (this.getHealth() < this.getMaxHealth() * 0.35F && (this.tickCount & 3) == 0) {
                    Vec3 bay = modelToWorld(0.0D, 1.85D, -2.1D);
                    this.level().addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                            bay.x + (this.random.nextDouble() - 0.5D) * 0.4D,
                            bay.y,
                            bay.z + (this.random.nextDouble() - 0.5D) * 0.4D,
                            0.0D, 0.06D, 0.0D);
                }

                if (inWaterNow) {
                    double horizSpeed = this.getDeltaMovement().horizontalDistance();
                    if (this.waterAnim > 0.45F && engineOn) {
                        Vec3 nozzle = modelToWorld(0.0D, 0.88D, -2.95D);
                        Vec3 jetDir = modelDirToWorld(0.0D, -0.02D, -1.0D);
                        Vec3 rightDir = modelDirToWorld(1.0D, 0.0D, 0.0D);
                        float jp = getWaterjetPower();
                        this.level().addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP,
                                nozzle.x + (this.random.nextDouble() - 0.5D) * 0.22D,
                                nozzle.y + (this.random.nextDouble() - 0.5D) * 0.10D,
                                nozzle.z + (this.random.nextDouble() - 0.5D) * 0.22D,
                                jetDir.x * 0.08D, 0.02D, jetDir.z * 0.08D);
                        this.level().addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE,
                                nozzle.x + (this.random.nextDouble() - 0.5D) * 0.25D,
                                nozzle.y - 0.10D,
                                nozzle.z + (this.random.nextDouble() - 0.5D) * 0.25D,
                                jetDir.x * 0.06D, 0.03D, jetDir.z * 0.06D);
                        if (jp > 0.10F) {
                            double wakeSpd = 0.10D + 0.16D * jp;
                            int splashes = 2 + (int) (jp * 4.0F);
                            for (int i = 0; i < splashes; i++) {
                                double lat = (this.random.nextDouble() - 0.5D) * 0.70D;
                                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH,
                                        nozzle.x + rightDir.x * lat * 0.35D,
                                        nozzle.y + (this.random.nextDouble() - 0.5D) * 0.10D,
                                        nozzle.z + rightDir.z * lat * 0.35D,
                                        jetDir.x * wakeSpd + rightDir.x * lat * 0.12D,
                                        0.02D + this.random.nextDouble() * 0.05D,
                                        jetDir.z * wakeSpd + rightDir.z * lat * 0.12D);
                            }
                            int bubbles = 2 + (int) (jp * 3.0F);
                            for (int i = 0; i < bubbles; i++) {
                                double lat = (this.random.nextDouble() - 0.5D) * 0.80D;
                                double back = this.random.nextDouble() * 0.75D;
                                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP,
                                        nozzle.x + jetDir.x * back + rightDir.x * lat * 0.5D,
                                        nozzle.y - 0.04D,
                                        nozzle.z + jetDir.z * back + rightDir.z * lat * 0.5D,
                                        jetDir.x * wakeSpd * 0.7D, 0.025D, jetDir.z * wakeSpd * 0.7D);
                            }
                            int underBubbles = 1 + (int) (jp * 2.0F);
                            for (int i = 0; i < underBubbles; i++) {
                                double lat = (this.random.nextDouble() - 0.5D) * 0.65D;
                                double back = this.random.nextDouble() * 0.65D;
                                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE,
                                        nozzle.x + jetDir.x * back + rightDir.x * lat * 0.45D,
                                        nozzle.y - 0.14D,
                                        nozzle.z + jetDir.z * back + rightDir.z * lat * 0.45D,
                                        jetDir.x * wakeSpd * 0.5D, 0.04D, jetDir.z * wakeSpd * 0.5D);
                            }
                        }
                    }
                    if (horizSpeed > 0.025D) {
                        Vec3 rightDir = modelDirToWorld(1.0D, 0.0D, 0.0D);
                        double bowStrength = Math.min(0.28D, horizSpeed * 0.7D);
                        for (int side : new int[]{-1, 1}) {
                            Vec3 bow = modelToWorld(side * 0.95D, 0.95D, 2.75D);
                            this.level().addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH,
                                    bow.x, bow.y, bow.z,
                                    rightDir.x * side * bowStrength, 0.08D + bowStrength * 0.3D, rightDir.z * side * bowStrength);
                            if ((this.tickCount & 1) == 0) {
                                this.level().addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP,
                                        bow.x, bow.y - 0.1D, bow.z,
                                        rightDir.x * side * bowStrength * 0.6D, 0.04D, rightDir.z * side * bowStrength * 0.6D);
                            }
                            Vec3 hullSide = modelToWorld(side * 1.10D, 0.72D, (this.random.nextDouble() - 0.5D) * 2.8D);
                            this.level().addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH,
                                    hullSide.x, hullSide.y, hullSide.z,
                                    rightDir.x * side * 0.06D, 0.04D, rightDir.z * side * 0.06D);
                        }
                    }
                }
            }

            long remaining = this.entityData.get(DATA_LIGHTS_UNTIL) - this.level().getGameTime();
            if (remaining <= 0 || isAirdropping()) {
                this.lightsTargetOn = false;
            } else if ((this.tickCount & 7) == 0) {
                BlockPos pos = this.blockPosition().above();
                long tod = this.level().getDayTime() % 24000L;
                boolean isNight = this.level().getSkyDarken() >= 2 || (tod >= 12300L && tod <= 23700L);
                int sky = this.level().getBrightness(LightLayer.SKY, pos);
                int blk = this.level().getBrightness(LightLayer.BLOCK, pos);
                boolean lowLight = (sky <= 9 && blk <= 9) || this.level().getMaxLocalRawBrightness(pos) <= 9;
                this.lightsTargetOn = isNight || lowLight;
            }

            this.lightHeatO = this.lightHeat;
            float lightTarget = this.lightsTargetOn ? 1.0F : 0.0F;
            if (this.lightHeat < lightTarget) {
                this.lightHeat = Math.min(1.0F, this.lightHeat + 0.08F);
            } else if (this.lightHeat > lightTarget) {
                this.lightHeat = Math.max(0.0F, this.lightHeat - 0.08F);
            }

            this.tailLightHeatO = this.tailLightHeat;
            boolean braking = !isAirdropping() && this.getFirstPassenger() != null && this.backInputDown();
            float tailTarget = braking ? 1.0F : (this.lightsTargetOn ? 0.50F : 0.0F);
            if (this.tailLightHeat < tailTarget) {
                this.tailLightHeat = Math.min(1.0F, this.tailLightHeat + 0.15F);
            } else if (this.tailLightHeat > tailTarget) {
                this.tailLightHeat = Math.max(0.0F, this.tailLightHeat - 0.10F);
            }
            // Fit the filament cooldown inside the ten-second window.
            if (remaining < 13) {
                this.lightHeat = Math.min(this.lightHeat, Math.max(0L, remaining) * 0.08F);
                this.tailLightHeat = Math.min(this.tailLightHeat, Math.max(0L, remaining) * 0.10F);
            }
        }
    }

    private void grantTouchdownAdvancement() {
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        ServerPlayer target = this.callerUuid != null ? sl.getServer().getPlayerList().getPlayer(this.callerUuid) : null;
        if (target != null) {
            ModAdvancements.grant(target, ModAdvancements.STILL_MINECRAFT);
        } else {
            ModAdvancements.grantNearby(this, 128.0D, ModAdvancements.STILL_MINECRAFT);
        }
    }

    @Override
    public net.minecraft.world.item.ItemStack getPickResult() {
        return com.atsuishio.superbwarfare.item.container.ContainerBlockItem.createInstance(this.getType());
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, @NotNull DamageSource source) {
        if (isAirdropping() || this.fallGraceTicks > 0) {
            return false;
        }
        return super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putInt("BrdmSkin", getSkin());
        compound.putBoolean("BrdmAirdropping", isAirdropping());
        compound.putBoolean("BrdmLandedOnce", this.landedOnce);
        if (this.callerUuid != null) {
            compound.putUUID("BrdmCallerUuid", this.callerUuid);
        }
        compound.putString("BrdmFuelFluid", this.entityData.get(DATA_FUEL_FLUID));
        compound.putInt("BrdmFuelAmount", getFuelAmount());
        compound.putFloat("BrdmEngineHeat", getEngineHeat());
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("BrdmSkin")) {
            setSkin(compound.getInt("BrdmSkin"));
        }
        if (compound.contains("BrdmAirdropping")) {
            setAirdropping(compound.getBoolean("BrdmAirdropping"));
        }
        this.landedOnce = compound.getBoolean("BrdmLandedOnce");
        if (compound.hasUUID("BrdmCallerUuid")) {
            this.callerUuid = compound.getUUID("BrdmCallerUuid");
        }
        if (compound.contains("BrdmFuelAmount")) {
            this.entityData.set(DATA_FUEL_FLUID, compound.getString("BrdmFuelFluid"));
            this.entityData.set(DATA_FUEL_AMOUNT, Mth.clamp(compound.getInt("BrdmFuelAmount"), 0, BrdmFuelRegistry.TANK_CAPACITY));
            this.entityData.set(DATA_ENGINE_HEAT, Mth.clamp(compound.getFloat("BrdmEngineHeat"), 0.0F, 1.0F));
        } else if (compound.contains("Energy")) {
            // Migrate legacy electric BRDM-2 saves to diesel
            int oldEnergy = compound.getInt("Energy");
            if (oldEnergy > 0) {
                int migratedMb = Math.round(Math.min(1.0F, oldEnergy / 5_000_000.0F) * BrdmFuelRegistry.TANK_CAPACITY);
                setFuel(com.hbm_m.inventory.fluid.ModFluids.DIESEL.getSource(), migratedMb);
            }
        }
    }
}
