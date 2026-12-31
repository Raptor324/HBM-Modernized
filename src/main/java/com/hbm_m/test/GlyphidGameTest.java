package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.generic.GlyphidBlock;
import com.hbm_m.block.generic.GlyphidSpawnerBlock;
import com.hbm_m.config.FalloutConfigJSON;
import com.hbm_m.config.MobConfig;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.config.RadiationConfig;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.mob.glyphid.EntityGlyphid;
import com.hbm_m.explosion.vanillant.ExplosionVNT;
import com.hbm_m.explosion.vanillant.standard.BlockAllocatorGlyphidDig;
import com.hbm_m.item.ModItems;
import com.hbm_m.platform.ItemHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class GlyphidGameTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static Block[] spawners() {
        return new Block[] { ModBlocks.GLYPHID_SPAWNER.get(), ModBlocks.GLYPHID_SPAWNER_INFESTED.get(),
                ModBlocks.GLYPHID_SPAWNER_RADIOACTIVE.get() };
    }

    @GameTest(template = "empty3x3x3", batch = "glyphid")
    public static void glyphidRampant(GameTestHelper helper) {
        var config = ModClothConfig.get();
        boolean mode = config.rampantMode;
        double mult = config.pollutionMult;
        try {
            config.pollutionMult = 1;
            config.rampantMode = true;
            for (double expected : new double[] { 3, 3, 2 }) {
                if (expected == 2) config.pollutionMult = 2;
                check(MobConfig.pollutionMult() == expected, "Multiplier " + MobConfig.pollutionMult());
                check(MobConfig.sootFogThreshold() == RadiationConfig.sootFogThreshold * expected,
                        "Smog threshold " + MobConfig.sootFogThreshold());
            }
            config.rampantMode = false;
            check(MobConfig.sootFogThreshold() == RadiationConfig.sootFogThreshold && MobConfig.pollutionMult() == 2,
                    "Rampant overrides survived toggle");
        } finally {
            config.rampantMode = mode;
            config.pollutionMult = mult;
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "glyphid")
    public static void glyphidFallout(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var original = level.getBlockState(pos);
        try {
            for (Block block : new Block[] { ModBlocks.GLYPHID_BASE.get(), ModBlocks.GLYPHID_BASE_INFESTED.get(),
                    ModBlocks.GLYPHID_SPAWNER.get(), ModBlocks.GLYPHID_SPAWNER_INFESTED.get() }) {
                for (int type = 0; type <= 1; type++) {
                    var before = block.defaultBlockState().setValue(GlyphidBlock.TYPE, type);
                    level.setBlock(pos, before, 2);
                    var be = level.getBlockEntity(pos);
                    for (var entry : FalloutConfigJSON.entries) {
                        if (entry.eval(level, pos, before, 0)) break;
                    }
                    var after = level.getBlockState(pos);
                    check(after == before.setValue(GlyphidBlock.TYPE, 2), "Fallout " + before + " -> " + after);
                    if (block instanceof GlyphidSpawnerBlock) {
                        check(be != null && be == level.getBlockEntity(pos) && be.getBlockState() == after,
                                "Spawner lost its state at " + pos);
                    }
                }
            }
        } finally {
            level.setBlock(pos, original, 2);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "glyphid")
    public static void glyphidDig(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var original = level.getBlockState(pos);
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        var allocator = new BlockAllocatorGlyphidDig(150, 4);
        var explosion = new ExplosionVNT(level, x, y, z, 1F);
        try {
            level.setBlock(pos, ModBlocks.GLYPHID_BASE.get().defaultBlockState(), 2);
            check(allocator.allocate(explosion, level, x, y, z, 1F).contains(pos), "No dig rays reached " + pos);
            for (Block block : spawners()) {
                level.setBlock(pos, block.defaultBlockState(), 2);
                check(!allocator.allocate(explosion, level, x, y, z, 1F).contains(pos), "Dug through " + block);
            }
        } finally {
            level.setBlock(pos, original, 2);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "glyphid")
    public static void glyphidFortune(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        for (int fortune = 0; fortune <= 3; fortune++) {
            ItemHooks.setEnchantmentLevel(tool, level, "minecraft:fortune", fortune);
            for (Block block : spawners()) {
                for (int i = 0; i < 32; i++) {
                    var drops = Block.getDrops(block.defaultBlockState(), level, pos, null, null, tool);
                    check(drops.size() == 1 && drops.get(0).is(ModItems.EGG_GLYPHID.get()), "Unexpected drops " + drops);
                    int count = drops.get(0).getCount();
                    check(count > fortune && count <= fortune + 3, block + " Fortune " + fortune + " dropped " + count);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty15x7x15", batch = "glyphid")
    public static void glyphidOrders(GameTestHelper helper) {
        var leader = helper.spawn(ModEntities.GLYPHID.get(), new BlockPos(6, 2, 6));
        var grunt = helper.spawn(ModEntities.GLYPHID.get(), new BlockPos(8, 2, 6));
        var scout = helper.spawn(ModEntities.GLYPHID_SCOUT.get(), new BlockPos(6, 2, 8));
        var nuclear = helper.spawn(ModEntities.GLYPHID_NUCLEAR.get(), new BlockPos(8, 2, 8));
        try {
            var point = new com.hbm_m.entity.logic.EntityWaypoint(helper.getLevel());
            point.setPos(leader.getX(), leader.getY(), leader.getZ());
            leader.communicate(EntityGlyphid.TASK_FOLLOW, point);
            check(grunt.getWaypoint() == point && nuclear.getWaypoint() == point,
                    "Missing followers " + grunt.getCurrentTask() + "/" + nuclear.getCurrentTask());
            check(scout.getCurrentTask() == EntityGlyphid.TASK_IDLE, "Scout accepted ordinary order");
            nuclear.communicate(EntityGlyphid.TASK_BUILD_HIVE, point);
            check(scout.getCurrentTask() == EntityGlyphid.TASK_BUILD_HIVE && scout.getWaypoint() == point,
                    "Scout ignored Nuclear order " + scout.getCurrentTask());
            check(grunt.getCurrentTask() == EntityGlyphid.TASK_FOLLOW, "Nuclear redirected grunt");
        } finally {
            leader.discard();
            grunt.discard();
            scout.discard();
            nuclear.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "glyphid")
    public static void glyphidSubtypeAndRetaliation(GameTestHelper helper) {
        var level = helper.getLevel();
        var bug = new EntityGlyphid(ModEntities.GLYPHID.get(), level);
        var other = new EntityGlyphid(ModEntities.GLYPHID.get(), level);
        var zombie = new Zombie(level);
        bug.setSubtype(EntityGlyphid.TYPE_RADIOACTIVE);
        check(bug.getSubtype() == 2 && bug.getAttributeValue(Attributes.ATTACK_DAMAGE) == 2
                && bug.getAttributeValue(Attributes.MOVEMENT_SPEED) == 1, "Radioactive watcher changed base combat stats");
        float health = bug.getHealth();
        bug.hurt(level.damageSources().mobAttack(other), 8F);
        check(bug.getHealth() == health && bug.getEntityToAttack() == null,
                "Friendly fire changed target");
        bug.hurt(level.damageSources().mobAttack(zombie), 8F);
        check(bug.getHealth() < health && bug.getEntityToAttack() == zombie,
                "Did not retaliate, target " + bug.getEntityToAttack());
        bug.onBlinded();
        check(bug.getEntityToAttack() == null && bug.getTarget() == null, "Blind glyphid retained target");
        helper.succeed();
    }
}
