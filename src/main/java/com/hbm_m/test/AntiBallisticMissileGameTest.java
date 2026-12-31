package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.MachineRadarBlockEntity;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.missile.MissileAntiBallisticEntity;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.server.missile.MissileTrackBroadcaster;
import com.hbm_m.server.radar.RadarGuidanceRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Verification tests for reworked ABM interception:
 * - smooth turn-rate / CPA / vector math helpers,
 * - high-altitude target selection without a Y=2000 ceiling,
 * - radar salvo target deconfliction across multiple ABMs.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class AntiBallisticMissileGameTest {

    private AntiBallisticMissileGameTest() {}

    private static final String BATCH = "abm_rework";

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    @GameTest(template = "empty3x3x3", batch = BATCH)
    public static void vectorMathHelpersHold(GameTestHelper h) {
        // rotateToward caps angle strictly and handles anti-parallel safely.
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 east = new Vec3(1.0D, 0.0D, 0.0D);
        double maxRad = Math.toRadians(8.5D);
        Vec3 turned = MissileAntiBallisticEntity.rotateToward(up, east, maxRad);
        double angle = MissileAntiBallisticEntity.angleBetween(up, turned);
        check(Math.abs(angle - maxRad) < 1.0E-4D, "rotateToward angle mismatch: " + Math.toDegrees(angle));
        check(!Double.isNaN(turned.x) && !Double.isNaN(turned.y) && !Double.isNaN(turned.z), "rotateToward returned NaN");

        Vec3 anti = MissileAntiBallisticEntity.rotateToward(up, new Vec3(0.0D, -1.0D, 0.0D), maxRad);
        check(Math.abs(MissileAntiBallisticEntity.angleBetween(up, anti) - maxRad) < 1.0E-4D,
                "anti-parallel rotateToward failed");

        // CPA detects head-on crossing between tick endpoints that would otherwise tunnel.
        Vec3 a0 = new Vec3(0.0D, 100.0D, 0.0D);
        Vec3 a1 = new Vec3(20.0D, 100.0D, 0.0D);
        Vec3 b0 = new Vec3(20.0D, 100.0D, 0.0D);
        Vec3 b1 = new Vec3(0.0D, 100.0D, 0.0D);
        double t = MissileAntiBallisticEntity.computeCpaFraction(a0, a1, b0, b1);
        check(Math.abs(t - 0.5D) < 1.0E-4D, "CPA fraction expected 0.5, got " + t);

        Vec3 aMid = a0.add(a1.subtract(a0).scale(t));
        Vec3 bMid = b0.add(b1.subtract(b0).scale(t));
        check(aMid.distanceTo(bMid) < 1.0E-4D, "CPA midpoint distance should be 0");

        h.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = BATCH, timeoutTicks = 40)
    public static void radarHighAltitudeAndSalvoDeconfliction(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos base = h.absolutePos(new BlockPos(2, 1, 2));
        BlockPos radarPos = new BlockPos(base.getX(), Math.max(base.getY(), MachineRadarBlockEntity.RADAR_ALTITUDE + 5), base.getZ());
        level.setBlock(radarPos, ModBlocks.LARGE_RADAR.get().defaultBlockState(), 3);
        check(level.getBlockEntity(radarPos) instanceof MachineRadarBlockEntity, "Radar BE missing");
        MachineRadarBlockEntity radar = (MachineRadarBlockEntity) level.getBlockEntity(radarPos);
        radar.setEnergyStored(100_000L);
        MachineRadarBlockEntity.tick(level, radarPos, radar.getBlockState(), radar);

        check(radar.isGuidanceCapable(), "Large radar should be guidance-capable when powered at Y>=55");
        check(RadarGuidanceRegistry.getActiveRadar(level, radarPos) == radar, "Radar not registered in guidance registry");

        // Spawn two high-altitude enemy missiles (Y > 2200) inside large radar horizontal range.
        MissileBaseEntity m1 = ModEntities.MISSILE_GENERIC.get().create(level);
        MissileBaseEntity m2 = ModEntities.MISSILE_GENERIC.get().create(level);
        check(m1 != null && m2 != null, "Failed to create test missiles");
        m1.setPos(radarPos.getX() + 400.0D, 2300.0D, radarPos.getZ() + 0.0D);
        m2.setPos(radarPos.getX() + 420.0D, 2350.0D, radarPos.getZ() + 0.0D);
        MissileTrackBroadcaster.onMissileSpawned(m1);
        MissileTrackBroadcaster.onMissileSpawned(m2);

        MissileAntiBallisticEntity abm1 = ModEntities.MISSILE_ANTI_BALLISTIC.get().create(level);
        MissileAntiBallisticEntity abm2 = ModEntities.MISSILE_ANTI_BALLISTIC.get().create(level);
        check(abm1 != null && abm2 != null, "Failed to create test ABMs");
        abm1.setPos(radarPos.getX(), radarPos.getY() + 2.0D, radarPos.getZ());
        abm2.setPos(radarPos.getX() + 5.0D, radarPos.getY() + 2.0D, radarPos.getZ());
        MissileTrackBroadcaster.onMissileSpawned(abm1);
        MissileTrackBroadcaster.onMissileSpawned(abm2);

        try {
            MissileBaseEntity t1 = RadarGuidanceRegistry.selectTargetForRadar(
                    level, radar, abm1, abm1.getX(), abm1.getY(), abm1.getZ());
            check(t1 != null, "Radar failed to select high-altitude target (Y>2200)");
            abm1.tracking = t1;

            MissileBaseEntity t2 = RadarGuidanceRegistry.selectTargetForRadar(
                    level, radar, abm2, abm2.getX(), abm2.getY(), abm2.getZ());
            check(t2 != null, "Radar failed to select second high-altitude target");
            check(t2 != t1, "Salvo deconfliction failed: both ABMs assigned the same missile");
        } finally {
            MissileTrackBroadcaster.onMissileRemoved(m1);
            MissileTrackBroadcaster.onMissileRemoved(m2);
            MissileTrackBroadcaster.onMissileRemoved(abm1);
            MissileTrackBroadcaster.onMissileRemoved(abm2);
            RadarGuidanceRegistry.unregister(radar);
            level.destroyBlock(radarPos, false);
        }

        h.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = BATCH)
    public static void radarHeightmapUnpackAndNetworkLean(GameTestHelper h) {
        // 384-block level height (-64..319) uses 9 bits/entry -> 7 entries per long -> 37 longs.
        int levelHeight = 384;
        int minBuildHeight = -64;
        int bits = 9;
        int perLong = 64 / bits;
        long[] packed = new long[(256 + perLong - 1) / perLong];
        for (int i = 0; i < 256; i++) {
            int expectedY = minBuildHeight + ((i * 3) % 300);
            int encoded = expectedY - minBuildHeight;
            packed[i / perLong] |= ((long) encoded) << ((i % perLong) * bits);
        }
        int[] unpacked = MachineRadarBlockEntity.unpackHeightmap(packed, levelHeight, minBuildHeight);
        check(unpacked != null && unpacked.length == 256, "unpackHeightmap returned wrong size");
        for (int i = 0; i < 256; i++) {
            int expectedY = minBuildHeight + ((i * 3) % 300);
            check(unpacked[i] == expectedY, "unpackHeightmap mismatch at " + i + ": " + unpacked[i] + " != " + expectedY);
        }
        check(MachineRadarBlockEntity.unpackHeightmap(new long[1], levelHeight, minBuildHeight) == null,
                "unpackHeightmap should reject malformed array length");

        // Verify radar screen network update tag does NOT contain the full 40 KB height_map.
        ServerLevel level = h.getLevel();
        BlockPos screenPos = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(screenPos, ModBlocks.RADAR_SCREEN.get().defaultBlockState(), 3);
        try {
            if (level.getBlockEntity(screenPos) instanceof com.hbm_m.blockentity.machines.MachineRadarScreenBlockEntity screen) {
                //? if < 1.21.1 {
                net.minecraft.nbt.CompoundTag syncTag = screen.getUpdateTag();
                //?} else {
                /*net.minecraft.nbt.CompoundTag syncTag = screen.getUpdateTag(level.registryAccess());
                *///?}
                check(!syncTag.contains("height_map"), "Radar screen getUpdateTag must not ship 40KB height_map");
            } else {
                throw new GameTestAssertException("Radar screen BE missing");
            }
        } finally {
            level.destroyBlock(screenPos, false);
        }

        h.succeed();
    }
}
