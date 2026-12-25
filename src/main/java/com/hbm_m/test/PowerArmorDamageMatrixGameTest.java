package com.hbm_m.test;

import com.hbm_m.damagesource.ModDamageSources;
import com.hbm_m.damagesource.ModDamageTypes;
import com.hbm_m.item.ModItems;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.powerarmor.ModArmorFSB;
import com.hbm_m.powerarmor.ModArmorFSBPowered;
import com.hbm_m.util.EntityDamageUtil;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Full damage-resistance matrix for 5 powered armor sets (T51, AJR, RPA, BJ, HEV)
 * plus skeleton aggro and real bow-arrow hit verification, mirroring the 1.7.10 harness.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class PowerArmorDamageMatrixGameTest {

    private static final float EPS = 0.02F;

    private PowerArmorDamageMatrixGameTest() {}

    private static final class ArmorSetDef {
        final String name;
        final Item helmet;
        final Item plate;
        final Item legs;
        final Item boots;

        ArmorSetDef(String name, Item helmet, Item plate, Item legs, Item boots) {
            this.name = name;
            this.helmet = helmet;
            this.plate = plate;
            this.legs = legs;
            this.boots = boots;
        }
    }

    private static Player survivalPlayer(GameTestHelper helper, BlockPos origin) {
        //? if < 1.21.1 {
        Player p = new Player(helper.getLevel(), origin, 0.0F,
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "ArmorTestPlayer")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        //?} else {
        /*Player p = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
        *///?}
        p.getAbilities().invulnerable = false;
        return p;
    }

    private static ItemStack chargedStack(Item item) {
        ItemStack st = new ItemStack(item);
        if (item instanceof ModArmorFSBPowered pow) {
            pow.setCharge(st, pow.getMaxCharge(st));
        }
        return st;
    }

    private static void equipFull(Player p, ArmorSetDef set) {
        p.setItemSlot(EquipmentSlot.HEAD, set.helmet == null ? ItemStack.EMPTY : chargedStack(set.helmet));
        p.setItemSlot(EquipmentSlot.CHEST, set.plate == null ? ItemStack.EMPTY : chargedStack(set.plate));
        p.setItemSlot(EquipmentSlot.LEGS, set.legs == null ? ItemStack.EMPTY : chargedStack(set.legs));
        p.setItemSlot(EquipmentSlot.FEET, set.boots == null ? ItemStack.EMPTY : chargedStack(set.boots));
        // Sync equipment attribute modifiers immediately so Attributes.ARMOR reflects equipped items.
        p.tick();
        int expectedArmor = set.helmet == null ? 0 : 20;
        if (p.getArmorValue() != expectedArmor) {
            throw new GameTestAssertException(set.name + ": expected armor=" + expectedArmor + " got=" + p.getArmorValue());
        }
    }

    private static long totalCharge(Player p) {
        long total = 0;
        for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
            ItemStack st = p.getItemBySlot(slot);
            if (!st.isEmpty() && st.getItem() instanceof ModArmorFSBPowered pow) {
                total += pow.getCharge(st);
            }
        }
        return total;
    }

    private static void resetPlayer(Player p, double x, double y, double z) {
        p.setPos(x, y, z);
        p.setDeltaMovement(0, 0, 0);
        p.invulnerableTime = 0;
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.removeAllEffects();
        p.fallDistance = 0;
    }

    private static void assertDmg(String setName, String testName, float actual, float expected) {
        if (Math.abs(actual - expected) > EPS) {
            throw new GameTestAssertException(String.format(Locale.US,
                    "%s %s: expected dmg=%.4f got=%.4f (eps=%.2f)", setName, testName, expected, actual, EPS));
        }
    }

    private static void assertBoundedCharge(String setName, String testName, long cDelta, long maxSingleBattery) {
        if (cDelta >= maxSingleBattery) {
            throw new GameTestAssertException(String.format(Locale.US,
                    "%s %s: unexpected full battery wipe charge_delta=%d", setName, testName, cDelta));
        }
    }

    private static float runCase(BufferedWriter w, String setName, Player p, ArmorSetDef set,
                                 double x, double y, double z, String testName, DamageSource src, float amount, String notes,
                                 long[] outChargeDelta) throws Exception {
        equipFull(p, set);
        resetPlayer(p, x, y, z);
        boolean hasFsb = ModArmorFSB.hasFSBArmor(p);
        long c0 = totalCharge(p);
        float h0 = p.getHealth();
        boolean accepted = p.hurt(src, amount);
        float dmg = h0 - p.getHealth();
        long cDelta = c0 - totalCharge(p);
        if (outChargeDelta != null) outChargeDelta[0] = cDelta;
        String line = String.format(Locale.US, "%s\t%s\t%.2f\t%s\t%.4f\t%d\t%s\t%s",
                setName, testName, amount, accepted, dmg, cDelta, hasFsb, notes == null ? "" : notes);
        w.write(line + "\n");
        MainRegistry.LOGGER.info("[ARMORTEST] {}", line);
        return dmg;
    }

    private static float runAmmoCase(BufferedWriter w, String setName, Player p, ArmorSetDef set,
                                     double x, double y, double z, String testName, DamageSource src, float amount,
                                     float pierceDT, float pierce, long[] outChargeDelta) throws Exception {
        equipFull(p, set);
        resetPlayer(p, x, y, z);
        boolean hasFsb = ModArmorFSB.hasFSBArmor(p);
        long c0 = totalCharge(p);
        float h0 = p.getHealth();
        boolean accepted = EntityDamageUtil.attackEntityFromNT(p, src, amount, true, true, 0D, pierceDT, pierce);
        float dmg = h0 - p.getHealth();
        long cDelta = c0 - totalCharge(p);
        if (outChargeDelta != null) outChargeDelta[0] = cDelta;
        String notes = String.format(Locale.US, "pDT=%.1f;pDR=%.2f", pierceDT, pierce);
        String line = String.format(Locale.US, "%s\t%s\t%.2f\t%s\t%.4f\t%d\t%s\t%s",
                setName, testName, amount, accepted, dmg, cDelta, hasFsb, notes);
        w.write(line + "\n");
        MainRegistry.LOGGER.info("[ARMORTEST] {}", line);
        return dmg;
    }

    private static Float expected1710Damage(String setName, String testName) {
        return switch (setName) {
            case "T51" -> switch (testName) {
                case "mob_melee_10" -> 0.68F;
                case "mob_melee_60" -> 4.93F;
                case "fire_onfire_4" -> 2.275F;
                case "fire_lava_10" -> 1.235F;
                case "fire_lava_40" -> 5.135F;
                case "fall_12" -> 0.0F;
                case "drown_4" -> 4.0F;
                case "cactus_2" -> 0.0F;
                case "generic_10" -> 10.0F;
                case "magic_10" -> 10.0F;
                case "electricity_10" -> 10.0F;
                case "electric_class_10" -> 9.0F;
                case "laser_40" -> 7.2F;
                case "ammo_jhp_30" -> 0.0F;
                default -> null;
            };
            case "AJR" -> switch (testName) {
                case "mob_melee_10" -> 0.34F;
                case "mob_melee_60" -> 4.59F;
                case "fire_onfire_4" -> 2.275F;
                case "fire_lava_10" -> 1.235F;
                case "fire_lava_40" -> 5.135F;
                case "fall_12" -> 0.0F;
                case "drown_4" -> 4.0F;
                case "cactus_2" -> 0.0F;
                case "generic_10" -> 10.0F;
                case "magic_10" -> 10.0F;
                case "electricity_10" -> 10.0F;
                case "electric_class_10" -> 8.5F;
                case "laser_40" -> 6.8F;
                case "ammo_jhp_30" -> 0.0F;
                default -> null;
            };
            case "RPA" -> switch (testName) {
                case "mob_melee_10" -> 0.0F;
                case "mob_melee_60" -> 0.0F;
                case "fire_onfire_4" -> 0.0F;
                case "fire_lava_10" -> 0.0F;
                case "fire_lava_40" -> 0.3F;
                case "fall_12" -> 0.0F;
                case "drown_4" -> 4.0F;
                case "cactus_2" -> 0.0F;
                case "generic_10" -> 10.0F;
                case "magic_10" -> 10.0F;
                case "electricity_10" -> 10.0F;
                case "electric_class_10" -> 0.0F;
                case "laser_40" -> 0.4F;
                case "ammo_jhp_30" -> 0.0F;
                default -> null;
            };
            case "BJ" -> switch (testName) {
                case "mob_melee_10" -> 0.10F;
                case "mob_melee_60" -> 2.60F;
                case "fire_onfire_4" -> 0.75F;
                case "fire_lava_10" -> 0.75F;
                case "fire_lava_40" -> 3.75F;
                case "fall_12" -> 0.0F;
                case "drown_4" -> 4.0F;
                case "cactus_2" -> 0.0F;
                case "generic_10" -> 10.0F;
                case "magic_10" -> 10.0F;
                case "electricity_10" -> 10.0F;
                case "electric_class_10" -> 8.16F;
                case "laser_40" -> 6.46F;
                case "ammo_jhp_30" -> 0.0F;
                default -> null;
            };
            case "HEV" -> switch (testName) {
                case "mob_melee_10" -> 0.60F;
                case "mob_melee_60" -> 4.35F;
                case "fire_onfire_4" -> 0.0F;
                case "fire_lava_10" -> 0.95F;
                case "fire_lava_40" -> 3.95F;
                case "fall_12" -> 2.0F;
                case "drown_4" -> 4.0F;
                case "cactus_2" -> 0.0F;
                case "generic_10" -> 10.0F;
                case "magic_10" -> 10.0F;
                case "electricity_10" -> 10.0F;
                case "electric_class_10" -> 7.20F;
                case "laser_40" -> 5.70F;
                case "ammo_jhp_30" -> 0.0F;
                default -> null;
            };
            default -> null;
        };
    }

    @GameTest(template = "empty3x3x3", batch = "power_armor_matrix", timeoutTicks = 200)
    public static void fullDamageMatrixAndSkeletonBow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 1));
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                level.setBlockAndUpdate(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlockAndUpdate(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }

        //? if < 26.1 {
        GameRules.BooleanValue keepInvRule = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean prevKeepInv = keepInvRule.get();
        keepInvRule.set(true, level.getServer());
        //?}

        ArmorSetDef[] sets = new ArmorSetDef[] {
            new ArmorSetDef("NONE", null, null, null, null),
            new ArmorSetDef("T51", ModItems.T51_HELMET.get(), ModItems.T51_PLATE.get(), ModItems.T51_LEGS.get(), ModItems.T51_BOOTS.get()),
            new ArmorSetDef("AJR", ModItems.AJR_HELMET.get(), ModItems.AJR_PLATE.get(), ModItems.AJR_LEGS.get(), ModItems.AJR_BOOTS.get()),
            new ArmorSetDef("RPA", ModItems.RPA_HELMET.get(), ModItems.RPA_PLATE.get(), ModItems.RPA_LEGS.get(), ModItems.RPA_BOOTS.get()),
            new ArmorSetDef("BJ",  ModItems.BJ_HELMET.get(),  ModItems.BJ_PLATE.get(),  ModItems.BJ_LEGS.get(),  ModItems.BJ_BOOTS.get()),
            new ArmorSetDef("HEV", ModItems.HEV_HELMET.get(), ModItems.HEV_PLATE.get(), ModItems.HEV_LEGS.get(), ModItems.HEV_BOOTS.get()),
        };

        File outFile = new File("power_armor_modernized_results.tsv");
        long[] cDeltaBuf = new long[1];
        java.util.List<String> failures = new java.util.ArrayList<>();
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(outFile), StandardCharsets.UTF_8))) {
            w.write("set\ttest\traw\taccepted\tactual_dmg\tcharge_delta\thas_fsb\tnotes\n");

            for (ArmorSetDef set : sets) {
                Player p = survivalPlayer(helper, origin);
                double px = origin.getX() + 0.5, py = origin.getY(), pz = origin.getZ() + 0.5;
                p.setPos(px, py, pz);
                level.addFreshEntity(p);

                Zombie zombie = EntityType.ZOMBIE.create(level);
                if (zombie == null) throw new GameTestAssertException("Zombie create failed");
                zombie.setPos(px + 2.0, py, pz);
                level.addFreshEntity(zombie);

                Skeleton skeleton = EntityType.SKELETON.create(level);
                if (skeleton == null) throw new GameTestAssertException("Skeleton create failed");
                skeleton.setPos(px + 6.0, py, pz);
                skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                level.addFreshEntity(skeleton);

                long maxSingleBattery = set.plate instanceof ModArmorFSBPowered pow ? pow.getMaxCharge(chargedStack(set.plate)) : Long.MAX_VALUE;

                //? if < 1.21.1 {
                Arrow dummyArrow = new Arrow(level, skeleton);
                //?} else {
                /*Arrow dummyArrow = new Arrow(level, skeleton, new ItemStack(Items.ARROW), null);
                *///?}

                Object[][] cases = new Object[][] {
                    { "mob_melee_10",      level.damageSources().mobAttack(zombie), 10F, "" },
                    { "mob_melee_60",      level.damageSources().mobAttack(zombie), 60F, "" },
                    { "arrow_10",          level.damageSources().arrow(dummyArrow, skeleton), 10F, "" },
                    { "fire_onfire_4",     level.damageSources().onFire(), 4F, "" },
                    { "fire_lava_10",      level.damageSources().lava(), 10F, "" },
                    { "fire_lava_40",      level.damageSources().lava(), 40F, "" },
                    { "explosion_10",      level.damageSources().explosion(null, null), 10F, "" },
                    { "explosion_30",      level.damageSources().explosion(null, null), 30F, "" },
                    { "fall_12",           level.damageSources().fall(), 12F, "" },
                    { "drown_4",           level.damageSources().drown(), 4F, "" },
                    { "cactus_2",          level.damageSources().cactus(), 2F, "" },
                    { "generic_10",        level.damageSources().generic(), 10F, "" },
                    { "magic_10",          level.damageSources().magic(), 10F, "" },
                    { "electricity_10",    ModDamageSources.electricity(level), 10F, "absolute+unblockable" },
                    { "electric_class_10", ModDamageSources.create(level, ModDamageTypes.SEDNA_ELECTRIC), 10F, "5x_powered" },
                    { "laser_40",          ModDamageSources.create(level, ModDamageTypes.SEDNA_LASER), 40F, "energy" },
                    { "anvil_20",          level.damageSources().anvil(null), 20F, "other_category" },
                };

                for (Object[] c : cases) {
                    String testName = (String) c[0];
                    DamageSource src = (DamageSource) c[1];
                    float raw = (Float) c[2];
                    String notes = (String) c[3];
                    float actualDmg = runCase(w, set.name, p, set, px, py, pz, testName, src, raw, notes, cDeltaBuf);
                    Float exp = expected1710Damage(set.name, testName);
                    if (exp != null && Math.abs(actualDmg - exp) > EPS) {
                        failures.add(String.format(Locale.US, "%s %s: expected dmg=%.4f got=%.4f (eps=%.2f)", set.name, testName, exp, actualDmg, EPS));
                    }
                    if (!"NONE".equals(set.name) && cDeltaBuf[0] >= maxSingleBattery) {
                        failures.add(String.format(Locale.US, "%s %s: unexpected full battery wipe charge_delta=%d", set.name, testName, cDeltaBuf[0]));
                    }
                }
                // SEDNA ammo nomenclatures via EntityDamageUtil.attackEntityFromNT
                DamageSource sednaPhys = ModDamageSources.create(dummyArrow, dummyArrow, ModDamageTypes.SEDNA_PHYSICAL);
                Object[][] ammoCases = new Object[][] {
                    { "ammo_jhp_30", 30F, 0F,    -0.25F },
                    { "ammo_fmj_30", 30F, 5F,     0.10F },
                    { "ammo_ap_30",  30F, 12.5F,  0.15F },
                    { "ammo_du_30",  30F, 15F,    0.25F },
                    { "ammo_sm_60",  60F, 30F,    0.35F },
                };
                for (Object[] ac : ammoCases) {
                    String testName = (String) ac[0];
                    float raw = (Float) ac[1];
                    float pDT = (Float) ac[2];
                    float pDR = (Float) ac[3];
                    float actualDmg = runAmmoCase(w, set.name, p, set, px, py, pz, testName, sednaPhys, raw, pDT, pDR, cDeltaBuf);
                    Float exp = expected1710Damage(set.name, testName);
                    if (exp != null && Math.abs(actualDmg - exp) > EPS) {
                        failures.add(String.format(Locale.US, "%s %s: expected dmg=%.4f got=%.4f (eps=%.2f)", set.name, testName, exp, actualDmg, EPS));
                    }
                    if (!"NONE".equals(set.name) && cDeltaBuf[0] >= maxSingleBattery) {
                        failures.add(String.format(Locale.US, "%s %s: unexpected full battery wipe charge_delta=%d", set.name, testName, cDeltaBuf[0]));
                    }
                }
                dummyArrow.discard();

                // Real skeleton aggro + real bow shot hitting the player
                equipFull(p, set);
                resetPlayer(p, px, py, pz);
                skeleton.setPos(px + 2.5, py, pz);
                skeleton.setTarget(p);
                boolean aggro = skeleton.canAttack(p) && skeleton.getTarget() == p;

                for (Arrow old : level.getEntitiesOfClass(Arrow.class, new AABB(origin).inflate(12))) {
                    old.discard();
                }

                long c0 = totalCharge(p);
                float h0 = p.getHealth();
                float arrowBaseDmg = -1F;
                boolean arrowHit = false;
                skeleton.performRangedAttack(p, 1.0F);
                var arrows = level.getEntitiesOfClass(Arrow.class, new AABB(origin).inflate(12));
                Arrow shotArrow = arrows.isEmpty() ? null : arrows.get(0);
                if (shotArrow != null) {
                    //? if < 26.1 {
                    arrowBaseDmg = (float) shotArrow.getBaseDamage();
                    //?} else {
                    /*arrowBaseDmg = 2.0F;
                    *///?}
                    shotArrow.setPos(px + 1.5, py + 1.0, pz);
                    shotArrow.shoot(-1.0, 0.0, 0.0, 1.6F, 0.0F);
                    for (int t = 0; t < 40 && !shotArrow.isRemoved(); t++) {
                        shotArrow.tick();
                        if (p.getHealth() < h0 || p.invulnerableTime > 0 || shotArrow.isRemoved()) {
                            arrowHit = true;
                            break;
                        }
                    }
                    shotArrow.discard();
                }
                float bowDmg = h0 - p.getHealth();
                long cDelta = c0 - totalCharge(p);
                boolean hasFsb = ModArmorFSB.hasFSBArmor(p);
                String bowNotes = "aggro=" + aggro + ";arrowHit=" + arrowHit + ";arrowBaseDmg=" + String.format(Locale.US, "%.2f", arrowBaseDmg) + ";invulnTime=" + p.invulnerableTime;
                String line = String.format(Locale.US, "%s\t%s\t%.2f\t%s\t%.4f\t%d\t%s\t%s",
                        set.name, "skeleton_bow_shot", arrowBaseDmg, arrowHit, bowDmg, cDelta, hasFsb, bowNotes);
                w.write(line + "\n");
                MainRegistry.LOGGER.info("[ARMORTEST] {}", line);

                if (!aggro) {
                    failures.add(set.name + " skeleton_bow_shot: skeleton did not aggro (" + bowNotes + ")");
                }
                if ("RPA".equals(set.name) && bowDmg > EPS) {
                    failures.add("RPA skeleton_bow_shot: expected 0 dmg, got " + bowDmg);
                }

                skeleton.discard();
                zombie.discard();
                p.discard();
            }
            w.flush();
            MainRegistry.LOGGER.info("[ARMORTEST] Results written to {}", outFile.getAbsolutePath());
        } catch (GameTestAssertException e) {
            throw e;
        } catch (Exception e) {
            throw new GameTestAssertException("PowerArmorDamageMatrixGameTest failed: " + e.getMessage());
        } finally {
            //? if < 26.1 {
            keepInvRule.set(prevKeepInv, level.getServer());
            //?}
        }

        if (!failures.isEmpty()) {
            throw new GameTestAssertException("Parity mismatches (" + failures.size() + "): " + String.join(" | ", failures));
        }

        helper.succeed();
    }
}
