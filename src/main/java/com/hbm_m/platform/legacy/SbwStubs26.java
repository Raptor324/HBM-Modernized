package com.hbm_m.platform.legacy;

import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.item.weapon.sedna.BulletConfig;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * [26.x] Platzhalter für die SuperbWarfare-Anbindung (BRDM-2): die Mod gibt es für 26.x nicht, die Originale sind nicht
 * im Build (siehe {@code mc26CompatExcludes}); Regel {@code mc26_sbw_stubs}. {@code SbwCompat#isLoaded()} liefert auf
 * 26.x immer {@code false}, diese Methoden werden also nie mit Wirkung aufgerufen.
 */
public final class SbwStubs26 {

	private SbwStubs26() {}

	public static final class SbwEntityRegistrar {
		private SbwEntityRegistrar() {}

		public static boolean interceptDoorHit(Projectile projectile) {
			return false;
		}

		public static void register() {}

		public static void registerContainer() {}

		public static boolean isBrdm(@Nullable Entity entity) {
			return false;
		}

		public static long getNearbyVehicleFuelDemand(Level level, BlockPos pos, Direction facing, Fluid fluid) {
			return 0L;
		}

		public static int tryRefuelNearbyVehicles(Level level, BlockPos pos, Direction facing, Fluid fluid, int amount) {
			return 0;
		}

		public static void spawnAirdroppedBrdm(ServerLevel level, double x, double y, double z, int skin, @Nullable UUID caller) {}

		public static void spawnParkedBrdm(ServerLevel level, double x, double y, double z, float yaw, int skin) {}

		public static void setBrdmTurretControlActive(Entity entity, boolean active) {}
	}

	public static final class SbwBulletCompat {
		private SbwBulletCompat() {}

		public static boolean isObbVehicle(Entity entity) {
			return false;
		}

		public static boolean isVehicle(Entity entity) {
			return false;
		}

		public static void damageVehiclesFromMine(Level level, BlockPos pos, float radius, float baseDamage) {}

		@Nullable
		public static Vec3 clipObbVehicle(Entity projectile, Entity target, Vec3 start, Vec3 end) {
			return null;
		}

		public static boolean handleVehicleHit(Entity projectile, @Nullable LivingEntity shooter, @Nullable BulletConfig config,
				float damage, Entity target, Vec3 hitPos, boolean canPenetrate) {
			return false;
		}

		public static void onLivingHit(Entity projectile, @Nullable LivingEntity shooter, @Nullable BulletConfig config,
				LivingEntity victim, Vec3 hitPos, boolean headshot) {}

		public static void onBlockHit(Entity projectile, @Nullable BulletConfig config, BlockPos pos, Vec3 hitPos,
				Direction face, boolean ricocheted) {}
	}

	/** Nur vom Client aufgerufen. */
	public static final class SbwClientRegistrar {
		private SbwClientRegistrar() {}

		public static void register() {}

		public static void renderBrdmFuelHud(GuiGraphics guiGraphics, int width, int height) {}

		public static int getBrdmPassengerHudLift() {
			return 0;
		}

		public static float getBrdmCameraRoll(float partialTicks) {
			return 0.0F;
		}

		public static void applyBrdmPassengerPoseTransform(Entity vehicle, Entity passenger, float partialTicks, PoseStack ps) {}
	}

	/** Nur vom Client aufgerufen. */
	public static final class Brdm2NucleusRenderer {
		private Brdm2NucleusRenderer() {}

		public static void submitVehicleLights(Entity vehicle, float partialTicks) {}
	}
}
