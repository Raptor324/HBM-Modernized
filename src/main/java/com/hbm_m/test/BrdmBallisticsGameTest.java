package com.hbm_m.test;

import com.hbm_m.compat.sbw.*;
import com.hbm_m.entity.projectile.EntityBulletBaseMK4;
import com.hbm_m.item.weapon.sedna.BulletConfig;
import com.hbm_m.item.weapon.sedna.factory.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

// Register only via GameTestRegistration when SBW is present. Holder scanning loads this class eagerly.
@PrefixGameTestTemplate(false)
public class BrdmBallisticsGameTest {
    @GameTest(templateNamespace = "sbw_trace", template = "empty15x7x15", timeoutTicks = 4800)
    public static void fire(GameTestHelper h) {
        for (int x=1;x<14;x++) for (int z=1;z<14;z++)
            h.setBlock(new BlockPos(x,1,z),net.minecraft.world.level.block.Blocks.STONE);
        shot(h,0);
    }

    private static void shot(GameTestHelper h,int i) {
        var world=h.getLevel();
        var car=new Brdm2Entity(SbwEntityRegistrar.BRDM2.get(),world);
        Vec3 center=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(7,2,7)));
        car.setPos(i==17 ? center.add(-2.5,0,0) : center);
        var second=new Brdm2Entity(SbwEntityRegistrar.BRDM2.get(),world);
        if (i==17) {
            second.setPos(center.add(2.5,0,0));
            world.addFreshEntity(second);
        }
        car.setNoGravity(true);
        world.addFreshEntity(car);
        var rider=new Villager(EntityType.VILLAGER,world);
        rider.setNoAi(true);
        rider.setPos(center);
        world.addFreshEntity(rider);
        h.assertTrue(rider.startRiding(car,true),"Cannot occupy BRDM seat");
        h.runAfterDelay(6,()->{
            BulletConfig cfg=switch(i>=23 ? i : i==18 || i==22 ? 0 : i==19 || i==21 ? 1 : i==20 ? 2 : i/4) {
                case 23 -> XFactoryEnergy.energy_las;
                case 24 -> XFactoryEnergy.energy_las_overcharge;
                case 25 -> XFactoryAccelerator.tau_uranium_charge;
                case 26 -> XFactoryEnergy.energy_tesla;
                case 27 -> XFactoryAccelerator.coil_tungsten;
                case 28 -> XFactory40mm.g40_heat;
                case 29 -> XFactory40mm.g40_he;
                case 30 -> XFactoryTurret.shell_ap;
                case 31 -> XFactoryTurret.shell_du;
                case 32 -> XFactory556mm.r556_inc_ap;
                case 33 -> XFactory12ga.g12_sub;
                case 34 -> XFactoryAccelerator.coil_ferrouranium;
                case 35 -> XFactoryFlamer.flame_gas;
                case 36,37 -> XFactory762mm.r762_du;
                case 0 -> XFactory9mm.p9_fmj;
                case 1 -> XFactory762mm.r762_du;
                case 2 -> XFactory50.bmg50_du;
                default -> XFactory50.bmg50_black;
            };
            Vec3 dir=switch(i>=16 ? 0 : i%4) {
                case 0 -> new Vec3(1,0,0);
                case 1 -> new Vec3(-1,0,0);
                case 2 -> new Vec3(0,0,1);
                default -> new Vec3(0,0,-1);
            };
            Vec3 aim=new Vec3(rider.getX(),car.getY()+1.85,rider.getZ());
            if (i==16) {
                aim=new Vec3(rider.getX(),rider.getBoundingBox().maxY-0.01,rider.getZ());
                h.assertTrue(aim.y>car.getY()+2.50,"Fixture needs exposed rider");
            }
            if (i==36) aim=car.position().add(0,1.82,0);
            if (i==20 || i==37) aim=car.position().add(0,1.82,-2.60);
            if (i==18 || i==33) {
                aim=car.position().add(0,2.50,1.65);
                dir=new Vec3(1,-0.05,0).normalize();
            }
            Vec3 p=aim.subtract(dir.scale((i==17 ? 3.5 : 5.5)+aim.subtract(car.position()).dot(dir)));
            final Vec3 target=aim;
            var shooter=new Villager(EntityType.VILLAGER,world);
            shooter.setPos(p);
            if (i>=23 && i<=26) {
                var beam=new com.hbm_m.entity.projectile.EntityBulletBeamBase(shooter,cfg,12);
                beam.setPos(p);
                beam.headingX=1;
                beam.headingY=beam.headingZ=0;
                float initial=beam.damage;
                beam.performHitscanExternal(10);
                float loss=rider.getMaxHealth()-rider.getHealth();
                boolean ok=switch(i) {
                    case 23,26 -> loss==0 && beam.beamLength<6;
                    case 24 -> loss>0 && loss<initial && beam.damage<initial;
                    default -> loss>0 && beam.damage==initial;
                };
                beam.discard();
                rider.discard();
                car.discard();
                h.assertTrue(ok,"Beam "+i+" loss "+loss+" amount "+beam.damage+" length "+beam.beamLength);
                shot(h,i+1);
                return;
            }
            var b=new EntityBulletBaseMK4(world,shooter,cfg,i>=36 ? 6F*cfg.damageMult : i==19 || i==21 || i>=27 ? 12 : 32,0,p.x,p.y,p.z,dir.x,dir.y,dir.z);
            b.setDeltaMovement(dir.scale((i==17 ? 12.0 : i==21 ? 1.0 : 10.0)/cfg.velocity));
            float hp=rider.getHealth(), hull=car.getHealth();
            world.addFreshEntity(b);
            float engine=car.getMainEngineHealth();
            var control=new Villager(EntityType.VILLAGER,world);
            var baseline=new EntityBulletBaseMK4(world,shooter,cfg,12,0,p.x,p.y,p.z-6,1,0,0);
            if (i==19) {
                control.setNoAi(true);
                control.setNoGravity(true);
                control.setPos(rider.position().add(0,0,-6));
                world.addFreshEntity(control);
                baseline.setDeltaMovement(new Vec3(10.0/cfg.velocity,0,0));
                world.addFreshEntity(baseline);
            }
            var burst=new java.util.ArrayList<EntityBulletBaseMK4>();
            if (i==22) for (int k=0;k<99;k++) {
                var extra=new EntityBulletBaseMK4(world,shooter,cfg,6,0,p.x,p.y,p.z,1,0,0);
                extra.setDeltaMovement(b.getDeltaMovement());
                burst.add(extra);
                world.addFreshEntity(extra);
            }
            h.runAfterDelay(i==21 ? 10 : 2,()->{
                String info="Shot "+i+" HP "+rider.getHealth()+" hull "+car.getHealth()+" damage "+b.damage+" ticks "+b.tickCount+" pos "+b.position()+" car "+car.position()+" aim "+target+" removed "+b.isRemoved()+" rider "+rider.getBoundingBox()+" engine "+engine+" -> "+car.getMainEngineHealth()+" control "+control.getHealth();
                boolean armor=i>=27 || ((i==22 || i<4 || i==16 || i==18)
                        ? car.getHealth()==hull : car.getHealth()<hull);
                if (i>=36) System.out.printf(java.util.Locale.ROOT,
                        "BRDM-DU shot=%d hull=%.3f engine=%.3f%n",i,hull-car.getHealth(),engine-car.getMainEngineHealth());
                boolean ok=i==36 ? hull-car.getHealth()>2 && hull-car.getHealth()<3 && engine==car.getMainEngineHealth() && hp==rider.getHealth()
                        : i==37 ? hull-car.getHealth()>3 && engine>car.getMainEngineHealth()
                        : i==35 ? b.isRemoved() && rider.getHealth()==hp
                        : i==34 ? !b.isRemoved() && b.damage==12 && rider.getHealth()<hp
                        : i==33 ? b.ricochets==1 && b.damage<12
                        : i==32 ? b.damage<12 && b.isRemoved()
                        : i==30 || i==31 ? rider.getHealth()<hp && b.damage<12
                        : i==29 ? b.isRemoved() && rider.getHealth()==hp
                        : i==28 ? b.isRemoved() && rider.getHealth()<hp
                        : i==27 ? !b.isRemoved() && rider.getHealth()<hp && b.damage==12
                        : i==19 ? rider.getHealth()<hp && rider.getHealth()>control.getHealth() && control.getHealth()<hp
                        : i==20 ? car.getMainEngineHealth()<engine && rider.getHealth()==hp
                        : i==21 ? b.tickCount>4 && b.damage<12 && rider.getHealth()<hp
                        : i==22 ? burst.stream().allMatch(e->e.isRemoved() && e.tickCount==1) && rider.getHealth()==hp
                        : i==16 ? rider.getHealth()==hp && !b.isRemoved()
                        : i==18 ? b.ricochets==1 && b.damage<32 && b.getDeltaMovement().y>0
                        : i==17 ? second.getHealth()<second.getMaxHealth() && b.damage==32 && !b.isRemoved() && rider.getHealth()<hp
                        : i<4 ? rider.getHealth()==hp && b.isRemoved() && b.tickCount==1
                        : i>=12 ? rider.getHealth()<hp && b.damage==32 && !b.isRemoved()
                        : b.damage<32 && (i==6 || rider.getHealth()<hp);
                if (i==19) { baseline.discard(); control.discard(); }
                for (var extra:burst) extra.discard();
                b.discard();
                rider.discard();
                car.discard();
                if (i==17) second.discard();
                h.assertTrue(armor && ok,info);
                if (i==37) benchmark(h);
                else shot(h,i+1);
            });
        });
    }

    private static void benchmark(GameTestHelper h) {
        var world=h.getLevel();
        var car=new Brdm2Entity(SbwEntityRegistrar.BRDM2.get(),world);
        car.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(7,2,7))));
        world.addFreshEntity(car);
        var rider=new Villager(EntityType.VILLAGER,world);
        rider.setNoAi(true);
        rider.setPos(car.position());
        world.addFreshEntity(rider);
        h.assertTrue(rider.startRiding(car,true),"Missing benchmark passenger");
        h.runAfterDelay(8,()->sample(h,car,rider,0,new long[12]));
    }

    // The test helper runs after entity ticks. Sample the completed tick after the volley,
    // excluding construction of the projectiles and the tick which reads the ring buffer.
    private static void sample(GameTestHelper h, Brdm2Entity car, Villager rider, int step, long[] samples) {
        int count=switch(step/16) {
            case 0 -> 0;
            case 1 -> 100;
            case 2 -> 500;
            default -> 1000;
        };
        var world=h.getLevel();
        var server=world.getServer();
        var cfg=XFactory9mm.p9_fmj;
        var shooter=new Villager(EntityType.VILLAGER,world);
        Vec3 start=car.position().add(-5,1.8,0);
        shooter.setPos(start);
        var shots=new java.util.ArrayList<EntityBulletBaseMK4>(count);
        for (int i=0;i<count;i++) {
            var bullet=new EntityBulletBaseMK4(world,shooter,cfg,6,0,start.x,start.y,
                    start.z+(i%21-10)*0.1,1,0,0);
            bullet.setDeltaMovement(new Vec3(10/cfg.velocity,0,0));
            shots.add(bullet);
            world.addFreshEntity(bullet);
        }
        h.runAfterDelay(2,()->{
            h.assertTrue(shots.stream().allMatch(b->b.isRemoved() && b.tickCount==1),"Miss in volley "+step);
            //? if <1.21.1 {
            long[] times=server.tickTimes;
            //?} else {
            /*long[] times=server.getTickTimesNanos();
            *///?}
            int index=step%16-4;
            if (index>=0) samples[index]=times[(server.getTickCount()-1)%times.length];
            if (index==samples.length-1) {
                java.util.Arrays.sort(samples);
                System.out.printf(java.util.Locale.ROOT,"BRDM-MSPT count=%d median=%.3f peak=%.3f%n",
                        count,(samples[5]+samples[6])/2e6,samples[11]/1e6);
            }
            if (step==63) {
                rider.discard();
                car.discard();
                sweep(h,rounds(),0);
            } else h.runAfterDelay(1,()->sample(h,car,rider,step+1,samples));
        });
    }

    private record Round(String name, BulletConfig config) {}
    private static Round[] rounds() {
        return new Round[] {
                new Round("STONE", XFactoryBlackPowder.stone),
                new Round("STONE_AP", XFactoryBlackPowder.flint),
                new Round("STONE_IRON", XFactoryBlackPowder.iron),
                new Round("STONE_SHOT", XFactoryBlackPowder.shot),
                new Round("M357_BP", XFactory357.m357_bp),
                new Round("M357_SP", XFactory357.m357_sp),
                new Round("M357_FMJ", XFactory357.m357_fmj),
                new Round("M357_JHP", XFactory357.m357_jhp),
                new Round("M357_AP", XFactory357.m357_ap),
                new Round("M357_EXPRESS", XFactory357.m357_express),
                new Round("M44_BP", XFactory44.m44_bp),
                new Round("M44_SP", XFactory44.m44_sp),
                new Round("M44_FMJ", XFactory44.m44_fmj),
                new Round("M44_JHP", XFactory44.m44_jhp),
                new Round("M44_AP", XFactory44.m44_ap),
                new Round("M44_EXPRESS", XFactory44.m44_express),
                new Round("P22_SP", XFactory22lr.p22_sp),
                new Round("P22_FMJ", XFactory22lr.p22_fmj),
                new Round("P22_JHP", XFactory22lr.p22_jhp),
                new Round("P22_AP", XFactory22lr.p22_ap),
                new Round("P9_SP", XFactory9mm.p9_sp),
                new Round("P9_FMJ", XFactory9mm.p9_fmj),
                new Round("P9_JHP", XFactory9mm.p9_jhp),
                new Round("P9_AP", XFactory9mm.p9_ap),
                new Round("R556_SP", XFactory556mm.r556_sp),
                new Round("R556_FMJ", XFactory556mm.r556_fmj),
                new Round("R556_JHP", XFactory556mm.r556_jhp),
                new Round("R556_AP", XFactory556mm.r556_ap),
                new Round("R762_SP", XFactory762mm.r762_sp),
                new Round("R762_FMJ", XFactory762mm.r762_fmj),
                new Round("R762_JHP", XFactory762mm.r762_jhp),
                new Round("R762_AP", XFactory762mm.r762_ap),
                new Round("R762_DU", XFactory762mm.r762_du),
                new Round("BMG50_SP", XFactory50.bmg50_sp),
                new Round("BMG50_FMJ", XFactory50.bmg50_fmj),
                new Round("BMG50_JHP", XFactory50.bmg50_jhp),
                new Round("BMG50_AP", XFactory50.bmg50_ap),
                new Round("BMG50_DU", XFactory50.bmg50_du),
                new Round("G12_BP", XFactory12ga.g12_bp),
                new Round("G12_BP_MAGNUM", XFactory12ga.g12_bp_magnum),
                new Round("G12_BP_SLUG", XFactory12ga.g12_bp_slug),
                new Round("G12", XFactory12ga.g12),
                new Round("G12_SLUG", XFactory12ga.g12_slug),
                new Round("G12_FLECHETTE", XFactory12ga.g12_flechette),
                new Round("G12_MAGNUM", XFactory12ga.g12_magnum),
                new Round("G10", XFactory10ga.g10),
                new Round("G10_SHRAPNEL", XFactory10ga.g10_shrapnel),
                new Round("G10_DU", XFactory10ga.g10_du),
                new Round("G10_SLUG", XFactory10ga.g10_slug),
                new Round("P45_SP", XFactory45.p45_sp),
                new Round("P45_FMJ", XFactory45.p45_fmj),
                new Round("P45_JHP", XFactory45.p45_jhp),
                new Round("P45_AP", XFactory45.p45_ap),
                new Round("P45_DU", XFactory45.p45_du),
                new Round("BMG50_SM", XFactory50.bmg50_sm),
                new Round("AMMO_DGK", XFactoryTurret.dgk_normal),
                new Round("AMMO_SHELL_APFSDS_T", XFactoryTurret.shell_ap),
                new Round("AMMO_SHELL_APFSDS_DU", XFactoryTurret.shell_du),
                new Round("BMG50_BLACK", XFactory50.bmg50_black)
        };
    }

    private static final int[] ANGLES={0,15,30,45,60,75,85};

    // Aim at the same spot on the left side. Use equal incident damage and speed
    // so the comparison isolates the armor profile, independent of weapon stats.
    private static void sweep(GameTestHelper h,Round[] rounds,int index) {
        if (index==rounds.length*ANGLES.length) {
            h.succeed();
            return;
        }
        var world=h.getLevel();
        var car=new Brdm2Entity(SbwEntityRegistrar.BRDM2.get(),world);
        car.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(7,2,7))));
        world.addFreshEntity(car);
        Round round=rounds[index/ANGLES.length];
        int angle=ANGLES[index%ANGLES.length];
        h.runAfterDelay(3,()->{
            Vec3 dir=new Vec3(Math.cos(Math.toRadians(angle)),0,Math.sin(Math.toRadians(angle)));
            Vec3 point=car.position().add(-1.45,1.85,0);
            Vec3 start=point.subtract(dir.scale(4));
            var shooter=new Villager(EntityType.VILLAGER,world);
            shooter.setPos(start);
            var b=new EntityBulletBaseMK4(world,shooter,round.config,32,0,start.x,start.y,start.z,dir.x,dir.y,dir.z);
            b.setDeltaMovement(dir.scale(10.0/round.config.velocity));
            float hp=car.getHealth();
            world.addFreshEntity(b);
            h.runAfterDelay(5,()->{
                float exit=SbwTrace.exitDamage(b,car);
                String outcome=exit>0 ? "through" : b.ricochets>0 ? "bounce" : b.isRemoved() ?
                        (b.damage==32 ? "blocked" : "inside") : "pending";
                System.out.printf(java.util.Locale.ROOT,"BRDM-ROUND %s,%d,%s,%.3f,%.3f%n",round.name,
                        angle,outcome,hp-car.getHealth(),exit);
                boolean heavyHit=angle==0 && round.name.startsWith("BMG50_") && round.config!=XFactory50.bmg50_jhp;
                boolean valid=(!heavyHit || hp-car.getHealth()>10F) && !outcome.equals("pending") && b.tickCount>0 && Float.isFinite(b.damage) && b.damage<=32 &&
                        (round.config==XFactory50.bmg50_black ?
                                outcome.equals("through") && b.damage==32 && car.getHealth()<hp :
                                !outcome.equals("through") || b.damage<32);
                b.discard();
                car.discard();
                h.assertTrue(valid,"Invalid sweep result "+round.name+" "+angle+" "+outcome);
                sweep(h,rounds,index+1);
            });
        });
    }
}
