package com.hbm_m.compat.sbw;

import java.util.Locale;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.bomb.TNTBlocks;
import com.hbm_m.radiation.ChunkRadiationManager;
import com.hbm_m.radiation.PlayerHandler;
import com.hbm_m.world.biome.CraterBiomes;

import com.hbm_m.platform.SbwSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;

/**
 * Facade for optional SuperbWarfare integration.
 * <p>Must NEVER import {@code com.atsuishio.superbwarfare.*} directly so NTM Modernized
 * runs cleanly when SuperbWarfare is absent (and compiles cleanly on NeoForge 1.21.1).
 */
public final class SbwCompat {

    public static final String SBW_MOD_ID = "superbwarfare";
    static final String BRDM_ID = "brdm_2";
    private static final float MIN_CHUNK_RAD = 10.0F;
    private static final float MIN_PLAYER_RAD = 500.0F;
    private static final int BIOME_SEARCH_RADIUS = 150;
    private static final int BIOME_SEARCH_STEP = 8;
    private static final long BRDM_COOLDOWN_TICKS = 3L * 24000L;
    private static final String COOLDOWN_NBT_KEY = "hbm_m_brdm_next_drop_tick";

    private static final ThreadLocal<net.minecraft.world.entity.LivingEntity> DISEASE_EFFECT_TARGET = new ThreadLocal<>();

    private SbwCompat() { }

    public static void onDoorHit(net.minecraft.world.level.Level level, BlockPos pos,
                                 net.minecraft.world.entity.projectile.Projectile projectile) {
        if (!(level instanceof ServerLevel server) || pos == null || !isLoaded()
                || !server.hasChunkAt(pos)
                || !(server.getBlockEntity(pos) instanceof com.hbm_m.interfaces.ProjectileDamageableDoor door)
                || !SbwEntityRegistrar.interceptDoorHit(projectile)) return;
        float hardness = server.getBlockState(pos).getDestroySpeed(server, pos);
        if (hardness < 0) return;
        int required = Math.max(2, (int) Math.ceil(hardness / 2.5F));
        int hits = door.hbm$getProjectileHits() + 1;
        if (hits >= required) server.destroyBlock(pos, true);
        else door.hbm$setProjectileHits(hits);
    }

    /** True only when the integration can run, not merely when SBW is installed. */
    public static boolean isLoaded() {
        return SbwSupport.current() == SbwSupport.ENABLED;
    }

    public static void registerEntities() {
        //? if <26.1 {
        if (isLoaded()) {
            SbwEntityRegistrar.register();
        } else {
            if (SbwSupport.current() == SbwSupport.INCOMPATIBLE) {
                com.hbm_m.main.MainRegistry.LOGGER.warn("Incompatible Superb Warfare vehicle API. HBM vehicle integration disabled. Saved BRDM-2 vehicles will remain dormant. Use Superb Warfare 0.8.9.1 or later.");
            }
            DormantBrdm.register();
        }
        //?}
    }

    public static void registerContainer() {
        if (isLoaded()) {
            SbwEntityRegistrar.registerContainer();
        }
    }

    public static void registerClientRenderers() {
        //? if <26.1 {
        if (isLoaded()) {
            com.hbm_m.client.compat.sbw.SbwClientRegistrar.register();
        } else {
            dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(
                    DormantBrdm.TYPE, com.hbm_m.client.render.EmptyEntityRenderer::new);
        }
        //?}
    }

    public static void renderBrdmFuelHud(net.minecraft.client.gui.GuiGraphics guiGraphics, int width, int height) {
        if (isLoaded()) {
            com.hbm_m.client.compat.sbw.SbwClientRegistrar.renderBrdmFuelHud(guiGraphics, width, height);
        }
    }

    public static int getBrdmPassengerHudLift() {
        if (isLoaded()) {
            return com.hbm_m.client.compat.sbw.SbwClientRegistrar.getBrdmPassengerHudLift();
        }
        return 0;
    }

    public static float getBrdmCameraRoll(float partialTicks) {
        if (isLoaded()) {
            return com.hbm_m.client.compat.sbw.SbwClientRegistrar.getBrdmCameraRoll(partialTicks);
        }
        return 0.0F;
    }

    public static void applyBrdmPassengerPoseTransform(net.minecraft.world.entity.Entity vehicle,
                                                       net.minecraft.world.entity.Entity passenger,
                                                       float partialTicks,
                                                       com.mojang.blaze3d.vertex.PoseStack ps) {
        if (isLoaded()) {
            com.hbm_m.client.compat.sbw.SbwClientRegistrar.applyBrdmPassengerPoseTransform(vehicle, passenger, partialTicks, ps);
        }
    }

    public static long getNearbyVehicleFuelDemand(net.minecraft.world.level.Level level, BlockPos pos,
                                                  net.minecraft.core.Direction facing,
                                                  net.minecraft.world.level.material.Fluid fluid) {
        if (!isLoaded() || fluid == null) {
            return 0L;
        }
        return SbwEntityRegistrar.getNearbyVehicleFuelDemand(level, pos, facing, fluid);
    }

    public static int tryRefuelNearbyVehicles(net.minecraft.world.level.Level level, BlockPos pos,
                                              net.minecraft.core.Direction facing,
                                              net.minecraft.world.level.material.Fluid fluid,
                                              int amount) {
        if (!isLoaded() || fluid == null || amount <= 0) {
            return 0;
        }
        return SbwEntityRegistrar.tryRefuelNearbyVehicles(level, pos, facing, fluid, amount);
    }

    public static boolean shouldTriggerBrdmDrop(ServerLevel level, Player player) {
        if (!isLoaded()) {
            return false;
        }
        if (!player.isCreative() && !player.isSpectator() && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            long nextTick = com.hbm_m.platform.MobHooks.getPersistentData(sp).getLong(COOLDOWN_NBT_KEY);
            if (level.getGameTime() < nextTick) {
                return false;
            }
        }
        if (PlayerHandler.getPlayerRads(player) > MIN_PLAYER_RAD) {
            return true;
        }
        BlockPos center = player.blockPosition();
        for (int dx = -16; dx <= 16; dx += 16) {
            for (int dz = -16; dz <= 16; dz += 16) {
                BlockPos sample = center.offset(dx, 0, dz);
                if (ChunkRadiationManager.getRadiation(level, sample.getX(), sample.getY(), sample.getZ()) > MIN_CHUNK_RAD) {
                    return true;
                }
                if (TNTBlocks.isCraterBiome(level, sample)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void recordBrdmDropCooldown(ServerLevel level, net.minecraft.server.level.ServerPlayer player) {
        if (!player.isCreative() && !player.isSpectator()) {
            com.hbm_m.platform.MobHooks.getPersistentData(player)
                    .putLong(COOLDOWN_NBT_KEY, level.getGameTime() + BRDM_COOLDOWN_TICKS);
        }
    }

    public static Brdm2Skin selectBrdmSkin(ServerLevel level, BlockPos center) {
        Holder<Biome> nearest = findNearestNonCraterBiome(level, center);
        if (nearest == null) {
            return Brdm2Skin.WOODLAND;
        }

        String path = nearest.unwrapKey()
                .map(k -> k.location().getPath().toLowerCase(Locale.ROOT))
                .orElse("");

        if (nearest.value().getPrecipitationAt(center) == Biome.Precipitation.SNOW
                || nearest.value().getBaseTemperature() <= 0.15F
                || path.contains("snow") || path.contains("ice") || path.contains("frozen") || path.contains("glacier")) {
            return Brdm2Skin.WINTER;
        }

        if (nearest.is(BiomeTags.IS_BADLANDS)
                || path.contains("desert") || path.contains("badlands") || path.contains("mesa")) {
            return Brdm2Skin.DESERT;
        }

        return Brdm2Skin.WOODLAND;
    }

    @Nullable
    private static Holder<Biome> findNearestNonCraterBiome(ServerLevel level, BlockPos center) {
        Holder<Biome> atCenter = level.getBiome(center);
        if (!isCraterBiome(atCenter)) {
            return atCenter;
        }

        Holder<Biome> best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int r = BIOME_SEARCH_STEP; r <= BIOME_SEARCH_RADIUS; r += BIOME_SEARCH_STEP) {
            for (int dx = -r; dx <= r; dx += BIOME_SEARCH_STEP) {
                for (int dz = -r; dz <= r; dz += BIOME_SEARCH_STEP) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) {
                        continue;
                    }
                    double dSq = (double) dx * dx + (double) dz * dz;
                    if (dSq > (double) BIOME_SEARCH_RADIUS * BIOME_SEARCH_RADIUS || dSq >= bestDistSq) {
                        continue;
                    }
                    BlockPos pos = center.offset(dx, 0, dz);
                    Holder<Biome> biome = level.getBiome(pos);
                    if (!isCraterBiome(biome)) {
                        bestDistSq = dSq;
                        best = biome;
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    private static boolean isCraterBiome(Holder<Biome> biome) {
        ResourceKey<Biome> key = biome.unwrapKey().orElse(null);
        return key == CraterBiomes.CRATER_KEY
                || key == CraterBiomes.INNER_CRATER_KEY
                || key == CraterBiomes.OUTER_CRATER_KEY;
    }

    public static boolean isRidingBrdm(@Nullable net.minecraft.world.entity.Entity entity) {
        return entity != null && isLoaded() && SbwEntityRegistrar.isBrdm(entity.getVehicle());
    }

    public static boolean isApplyingDiseaseEffect(net.minecraft.world.entity.LivingEntity entity) {
        return DISEASE_EFFECT_TARGET.get() == entity;
    }

    public static void applyDiseaseEffect(net.minecraft.world.entity.LivingEntity entity,
                                                     net.minecraft.world.effect.MobEffectInstance effect) {
        var previous = DISEASE_EFFECT_TARGET.get();
        DISEASE_EFFECT_TARGET.set(entity);
        try {
            entity.addEffect(effect);
        } finally {
            if (previous == null) DISEASE_EFFECT_TARGET.remove();
            else DISEASE_EFFECT_TARGET.set(previous);
        }
    }

    public static void setBrdmTurretControlActive(@Nullable net.minecraft.world.entity.Entity vehicle, boolean active) {
        if (isLoaded() && vehicle != null) {
            SbwEntityRegistrar.setBrdmTurretControlActive(vehicle, active);
        }
    }

    public static boolean shouldBypassVehicleDamage(net.minecraft.world.damagesource.DamageSource source) {
        if ((source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)
                || source.is(net.minecraft.world.damagesource.DamageTypes.WITHER))
                && source.getEntity() == null) {
            return true;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.STARVE)) {
            return true;
        }
        return source.is(com.hbm_m.damagesource.ModDamageTypes.RADIATION)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.DIGAMMA)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.ASBESTOS)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.BLACKLUNG)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.MONOXIDE)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.LEAD)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.OVERDOSE)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.MKU)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.EUTHANIZED)
                || source.is(com.hbm_m.damagesource.ModDamageTypes.SUICIDE);
    }

    public static void damageVehiclesFromMine(net.minecraft.world.level.Level level, BlockPos pos, float radius, float baseDamage) {
        if (isLoaded()) {
            SbwBulletCompat.damageVehiclesFromMine(level, pos, radius, baseDamage);
        }
    }

    public static boolean isObbVehicle(@Nullable net.minecraft.world.entity.Entity entity) {
        return entity != null && isLoaded() && SbwBulletCompat.isObbVehicle(entity);
    }

    public static boolean isVehicle(@Nullable net.minecraft.world.entity.Entity entity) {
        return entity != null && isLoaded() && SbwBulletCompat.isVehicle(entity);
    }

    @Nullable
    public static net.minecraft.world.phys.Vec3 clipObbVehicle(net.minecraft.world.entity.Entity projectile,
                                                               net.minecraft.world.entity.Entity target,
                                                               net.minecraft.world.phys.Vec3 start,
                                                               net.minecraft.world.phys.Vec3 end) {
        return isLoaded() ? SbwBulletCompat.clipObbVehicle(projectile, target, start, end) : null;
    }

    public static boolean handleBulletVehicleHit(net.minecraft.world.entity.Entity projectile,
                                                 @Nullable net.minecraft.world.entity.LivingEntity shooter,
                                                 @Nullable com.hbm_m.item.weapon.sedna.BulletConfig config,
                                                 float damage,
                                                 net.minecraft.world.entity.Entity target,
                                                 net.minecraft.world.phys.Vec3 hitPos,
                                                 boolean canPenetrate) {
        return isLoaded() && SbwBulletCompat.handleVehicleHit(projectile, shooter, config, damage, target, hitPos, canPenetrate);
    }

    public static void onBulletHitLiving(net.minecraft.world.entity.Entity projectile,
                                         @Nullable net.minecraft.world.entity.LivingEntity shooter,
                                         @Nullable com.hbm_m.item.weapon.sedna.BulletConfig config,
                                         net.minecraft.world.entity.LivingEntity victim,
                                         net.minecraft.world.phys.Vec3 hitPos,
                                         boolean headshot) {
        if (isLoaded()) {
            SbwBulletCompat.onLivingHit(projectile, shooter, config, victim, hitPos, headshot);
        }
    }

    public static void onBulletHitBlock(net.minecraft.world.entity.Entity projectile,
                                        @Nullable com.hbm_m.item.weapon.sedna.BulletConfig config,
                                        BlockPos pos,
                                        net.minecraft.world.phys.Vec3 hitPos,
                                        net.minecraft.core.Direction face,
                                        boolean ricocheted) {
        if (isLoaded()) {
            SbwBulletCompat.onBlockHit(projectile, config, pos, hitPos, face, ricocheted);
        }
    }

    public static void spawnAirdroppedBrdm(ServerLevel level, double x, double y, double z,
                                            int skinOrdinal, @Nullable UUID callerUuid) {
        if (isLoaded()) {
            SbwEntityRegistrar.spawnAirdroppedBrdm(level, x, y, z, skinOrdinal, callerUuid);
        }
    }

    public static void spawnParkedBrdm(ServerLevel level, double x, double y, double z,
                                       float yaw, int skinOrdinal) {
        if (isLoaded()) {
            SbwEntityRegistrar.spawnParkedBrdm(level, x, y, z, yaw, skinOrdinal);
        }
    }

    public static boolean isBrdmEntity(@Nullable net.minecraft.world.entity.Entity entity) {
        return entity != null && isLoaded() && SbwEntityRegistrar.isBrdm(entity);
    }
}
