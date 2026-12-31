package com.hbm_m.compat.sbw;

import java.util.*;
import java.util.function.Consumer;
import com.hbm_m.entity.projectile.EntityBulletBeamBase;
import com.hbm_m.item.weapon.sedna.factory.XFactory40mm;
import com.hbm_m.item.weapon.sedna.factory.XFactoryRocket;
import com.hbm_m.item.weapon.sedna.factory.XFactory556mm;
import com.hbm_m.powerarmor.resist.DamageResistanceHandler.DamageClass;
import com.hbm_m.util.EntityDamageUtil;
import com.hbm_m.util.MovingObjectPosition;
import com.hbm_m.util.Vec3NT;
import org.joml.Vector3d;
import com.atsuishio.superbwarfare.tools.OBB;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.hbm_m.entity.projectile.EntityBulletBaseMK4;
import com.hbm_m.item.weapon.sedna.BulletConfig;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.sounds.SoundSource;


public final class SbwTrace {
    private record Permit(Entity rider, Entity vehicle, Entity bullet) {}
    private static final ThreadLocal<Permit> ACTIVE = new ThreadLocal<>();
    public static boolean allowed(Entity e, DamageSource source) {
        Permit p = ACTIVE.get();
        return p != null && p.rider == e && p.vehicle == e.getVehicle() && p.bullet == source.getDirectEntity();
    }
    public static boolean enclosed(Entity e) {
        return e.getVehicle() instanceof VehicleEntity v && v.isEnclosed(e);
    }

    private record Profile(double power, boolean rare, boolean heavy) {}
    private static final Map<BulletConfig, Profile> profiles = new WeakHashMap<>();
    private static Profile profile(BulletConfig c) {
        if (c.dmgClass==DamageClass.PLASMA) return new Profile(0.52,false,false);
        String id = c.ammo == null || c.ammo.getItem() == null ? "" :
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(c.ammo.getItem()).getPath()
                        .replace("ammo_standard_", "").replace("ammo_secret_", "");
        double power = switch (id) {
            case "stone", "stone_shot", "m357_bp", "m357_sp", "m357_fmj", "m357_jhp", "m44_bp", "m44_sp", "m44_jhp", "p22_sp", "p22_fmj", "p22_jhp", "p9_sp", "p9_fmj", "p9_jhp", "r556_sp", "r556_jhp", "r762_jhp", "g12_bp", "g12_bp_magnum", "g12_bp_slug", "g12", "g12_magnum", "g10", "g10_shrapnel", "p45_sp", "p45_fmj", "p45_jhp" -> 0.12;
            case "stone_ap", "stone_iron", "m357_ap", "m357_express", "m44_fmj", "m44_ap", "m44_express", "p22_ap", "p9_ap", "r556_fmj", "r762_sp", "r762_fmj", "bmg50_jhp", "g12_slug", "g12_flechette", "g10_slug", "p45_ap" -> 0.42;
            case "r556_ap", "r762_ap", "bmg50_sp", "p45_du", "ammo_dgk" -> 0.86;
            case "r762_du", "bmg50_fmj", "g10_du" -> 1.55;
            case "bmg50_ap" -> 2.6;
            case "bmg50_sm" -> 6.5;
            case "bmg50_du", "ammo_shell_apfsds_t", "ammo_shell_apfsds_du" -> 4.4;
            case "bmg50_black", "coil_tungsten", "coil_ferrouranium" -> Double.POSITIVE_INFINITY;
            default -> c.doesPenetrate ? 1.2 : 0.3;
        };
        return new Profile(power, id.endsWith("_du") || id.endsWith("_sm") || id.endsWith("_jhp") || id.endsWith("_sp"), id.startsWith("bmg50_"));
    }
    private record Span(double in, double out, Vec3 normal, Vec3 back, OBB.Part part) {}
    private record Hit(double t, Entity target, VehicleEntity vehicle, OBB.Part part, Vec3 normal, int kind) {}
    private static final int ENTER=0, MODULE=1, BODY=2, EXIT=3;
    private static final class State {
        double remaining;
        int exitedId=-1;
        float exitDamage;
        final Set<Integer> inside = new HashSet<>(), struck = new HashSet<>();
        State(double power) { remaining = power; }
        boolean spend(EntityBulletBaseMK4 b, double cost) {
            if (Double.isInfinite(remaining)) return true;
            if (remaining <= cost) { b.discard(); return false; }
            double ratio = (remaining-cost)/remaining;
            remaining -= cost;
            b.damage *= (float)ratio;
            b.setDeltaMovement(b.getDeltaMovement().scale(Math.sqrt(ratio)));
            b.hasImpulse = true;
            return true;
        }
    }
    private static final Map<EntityBulletBaseMK4,State> states = new WeakHashMap<>();

    /** Snapshot at the last successful exit, independent of later block impacts. */
    public static float exitDamage(EntityBulletBaseMK4 bullet, Entity vehicle) {
        State state=states.get(bullet);
        return state!=null && state.exitedId==vehicle.getId()?state.exitDamage:0;
    }

    // Slab intersections in local coordinates. Keep the unbounded ends for multi-tick crossings.
    private static Span clip(Vec3 start, Vec3 delta, OBB box, AABB bounds) {
        Vector3d p = new Vector3d(start.x,start.y,start.z), d = new Vector3d(delta.x,delta.y,delta.z);
        Vector3d e;
        if (box != null) {
            box.rotation().transformInverse(p.sub(box.center));
            box.rotation().transformInverse(d);
            e = box.extents();
        } else {
            Vec3 center = bounds.getCenter();
            p.sub(center.x,center.y,center.z);
            e = new Vector3d(bounds.getXsize(),bounds.getYsize(),bounds.getZsize()).mul(0.5);
        }
        double lo = -Double.MAX_VALUE, hi = Double.MAX_VALUE;
        int a=0, z=0;
        for (int i=0;i<3;i++) {
            double v=d.get(i), x=p.get(i), r=e.get(i);
            if (Math.abs(v)<1e-10) { if (Math.abs(x)>r) return null; continue; }
            double m=-x/v, w=r/Math.abs(v);
            if (m-w>lo) { lo=m-w; a=i; }
            if (m+w<hi) { hi=m+w; z=i; }
            if (hi<=lo || hi<=0 || lo>1) return null;
        }
        Vector3d n=new Vector3d().setComponent(a,-Math.signum(d.get(a)));
        Vector3d back=new Vector3d().setComponent(z,Math.signum(d.get(z)));
        if (box!=null) { box.rotation().transform(n); box.rotation().transform(back); }
        return new Span(lo,hi,new Vec3(n.x,n.y,n.z),new Vec3(back.x,back.y,back.z),box==null?null:box.part);
    }

    private static boolean engine(OBB.Part p) {
        return p==OBB.Part.MAIN_ENGINE || p==OBB.Part.SUB_ENGINE;
    }
    private static void collect(VehicleEntity v, Vec3 start, Vec3 delta, List<Hit> hits, State state) {
        List<Span> hull=new ArrayList<>(), modules=new ArrayList<>();
        for (OBB box:v.getOBBs()) {
            if (box.part==OBB.Part.COLLISION || box.part==OBB.Part.INTERACTIVE) continue;
            Span s=clip(start,delta,box,null);
            if (s==null) continue;
            if (box.part==OBB.Part.BODY || box.part==OBB.Part.EMPTY || box.part==OBB.Part.TURRET) hull.add(s);
            else modules.add(s);
        }
        hull.sort(Comparator.comparingDouble(Span::in));
        for (int i=0;i<hull.size();i++) {
            Span s=hull.get(i), end=s;
            while (i+1<hull.size() && hull.get(i+1).in<=end.out+1e-7) {
                Span next=hull.get(++i);
                if (next.out>end.out) end=next;
            }
            if (s.in>=0 || state.inside.contains(v.getId())) {
                if (s.in>=0 && !state.inside.contains(v.getId()))
                    hits.add(new Hit(s.in,v,v,s.part,s.normal,ENTER));
                for (Entity rider:v.getPassengers()) {
                    if (!v.isEnclosed(rider)) continue;
                    Span r=clip(start,delta,null,rider.getBoundingBox());
                    if (r==null) continue;
                    double t=Math.max(0,Math.max(s.in,r.in));
                    if (t<Math.min(end.out,r.out) && t<=1) hits.add(new Hit(t,rider,v,null,null,BODY));
                }
                if (end.out<=1) hits.add(new Hit(end.out,v,v,end.part,end.back,EXIT));
            }
        }
        for (Span m:modules) {
            double t=m.in;
            if (engine(m.part)) {
                t=Double.MAX_VALUE;
                for (Span s:hull) {
                    double first=Math.max(0,Math.max(s.in,m.in));
                    if (first<Math.min(s.out,m.out)) t=Math.min(t,first);
                }
            }
            if (t>=0 && t<=1) hits.add(new Hit(t,v,v,m.part,m.normal,MODULE));
        }
    }

    public static boolean process(EntityBulletBaseMK4 b,List<Entity> list,Vec3 start,Vec3 end,
                                  Consumer<HitResult> impact,int age) {
        boolean near=false;
        for (Entity e:list) if (e instanceof VehicleEntity || enclosed(e)) { near=true; break; }
        if (!near) return false;
        Vec3 delta=end.subtract(start);
        if (delta.lengthSqr()<1e-12) { list.clear(); return false; }
        Profile profile=profiles.computeIfAbsent(b.config,SbwTrace::profile);
        State state=states.get(b);
        if (state==null) state=new State(profile.power);
        List<Hit> hits=new ArrayList<>();
        for (Entity e:list) {
            if (!e.isAlive() || !e.isPickable() || enclosed(e) || (e==b.getThrower() && age<b.selfDamageDelay())) continue;
            if (e instanceof VehicleEntity v && !v.enableAABB()) {
                if (b.getThrower()==null || b.getThrower().getVehicle()!=v) collect(v,start,delta,hits,state);
            } else {
                Span s=clip(start,delta,null,e.getBoundingBox().inflate(0.3));
                if (s!=null && s.in>=0) hits.add(new Hit(s.in,e,null,null,null,BODY));
            }
        }
        hits.sort(ORDER);
        Vec3 dir=delta.normalize();
        double last=0;
        double reach=1;
        double initialSpeed=b.getDeltaMovement().length();
        double time=1;

        for (Hit h:hits) {
            double speed=b.getDeltaMovement().length()/initialSpeed;
            if (speed<=0) { b.discard(); return true; }
            reach=last+time*speed;
            if (h.t>reach) break;
            time-=(h.t-last)/speed;
            Vec3 pos=start.add(delta.scale(h.t));
            if (!state.inside.isEmpty() && !state.spend(b,(h.t-last)*delta.length()*0.035)) return true;
            last=h.t;
            VehicleEntity v=h.vehicle;
            if (!h.target.isAlive()) continue;
            if (h.kind==BODY) {
                if (v!=null && (!state.inside.contains(v.getId()) || h.target.getVehicle()!=v || !enclosed(h.target))) continue;
                if (!state.struck.add(h.target.getId())) continue;
                EntityHitResult contact=new EntityHitResult(h.target,pos);
                if (v==null) impact.accept(contact);
                else permit(h.target,v,b,()->impact.accept(contact));
                if (b.isRemoved() || (v!=null && !state.spend(b,0.22))) return true;
                continue;
            }
            if (h.kind==MODULE && engine(h.part) && !state.inside.contains(v.getId())) continue;
            if (h.kind!=EXIT && b.config.onImpact!=null && b.config.onImpact!=XFactory556mm.INCENDIARY) {
                // A HEAT round detonates once. Only its directed component follows the interior path.
                if (b.config.onImpact==XFactory40mm.LAMBDA_STANDARD_EXPLODE_HEAT ||
                        b.config.onImpact==XFactoryRocket.LAMBDA_STANDARD_EXPLODE_HEAT) {
                    if (b.config.onImpact==XFactoryRocket.LAMBDA_STANDARD_EXPLODE_HEAT && b.tickCount<3) continue;
                    heat(b,v,pos,dir,h);
                    return true;
                }
                // Preserve ignition, lingering fire and unique impact callbacks. Never
                // dispatch the same callback to an overlapping module a second time.
                if (!state.struck.add(v.getId())) continue;
                impact.accept(new EntityHitResult(v,pos));
                if (b.isRemoved()) return true;
                continue;
            }
            if (h.kind==MODULE) {
                if (!state.struck.add(~(v.getId()*32+h.part.ordinal()))) continue;
                if (!engine(h.part) && !state.inside.contains(v.getId()))
                    SbwBulletCompat.armorParticles(b.level(),pos.add(h.normal.scale(0.015)),b.config);
                if (engine(h.part)) damage(b,b.getThrower(),afterArmor(v,b.damage*1.25F),v,h.part);
                else damage(b,v,h.part,0.18F);
                if (!state.spend(b,engine(h.part)?0.95:0.24)) return true;
                continue;
            }
            double cosine=Math.abs(dir.dot(h.normal));
            double armor=armor(v,h,dir);
            if (h.kind==EXIT) {
                if (state.inside.remove(v.getId())) {
                    if (!state.spend(b,armor)) return true;
                    state.exitedId=v.getId();
                    state.exitDamage=b.damage;
                    states.put(b,state);
                }
                continue;
            }
            // One burst per merged exterior entry, including glancing hits.
            SbwBulletCompat.armorParticles(b.level(),pos.add(h.normal.scale(0.015)),b.config);
            if (state.remaining<=armor && b.config.onRicochet!=null && b.ricochets<b.config.maxRicochetCount
                    && cosine<=Math.sin(Math.toRadians(b.config.ricochetAngle*(profile.rare?0.55:1)))+1e-8) {
                states.put(b,state);
                b.ricochets++;
                Vec3 velocity=b.getDeltaMovement();
                b.setDeltaMovement(velocity.subtract(h.normal.scale(2*velocity.dot(h.normal))));
                b.setPos(pos.add(h.normal.scale(0.002)));
                state.spend(b,state.remaining*0.55);
                b.level().playSound(null,pos.x,pos.y,pos.z,com.hbm_m.sound.HbmSoundsNT.get("hbm:weapon.ricochet"),SoundSource.PLAYERS,0.65F,1F);
                return true;
            }
            boolean penetrated=state.remaining>armor;
            b.level().playSound(null,pos.x,pos.y,pos.z,com.atsuishio.superbwarfare.init.ModSounds.HIT.get(),SoundSource.PLAYERS,1F,penetrated?1.4F:0.85F);
            if (penetrated && v instanceof Brdm2Entity) {
                // SbwTrace already paid for the armor. Offset the BRDM data's flat
                // deduction only for confirmed penetration, retaining SBW multipliers.
                float scale=profile.heavy ? 0.85F : 0.65F;
                damage(b,b.getThrower(),afterArmor(v,b.damage*scale),v,h.part);
            } else {
                damage(b,v,h.part,penetrated ? (profile.heavy ? 0.85F : 0.30F) : 0.025F);
            }
            if (!state.spend(b,armor)) return true;
            state.inside.add(v.getId());
        }
        reach=Math.min(1,last+time*b.getDeltaMovement().length()/initialSpeed);
        if (!state.inside.isEmpty() && !state.spend(b,(reach-last)*delta.length()*0.035)) return true;
        if (!hits.isEmpty() && !b.isRemoved()) states.put(b,state);
        if (reach<1-1e-8) {
            b.setPos(start.add(delta.scale(reach)));
            return true;
        }
        list.clear();
        return false;
    }

    private static void heat(EntityBulletBaseMK4 b, VehicleEntity v, Vec3 point, Vec3 dir, Hit contact) {
        MovingObjectPosition mop = new MovingObjectPosition(v, new Vec3NT(point));
        // Retain the original explosion but replace its flat direct damage to this vehicle.
        com.hbm_m.item.weapon.sedna.factory.Lego.standardExplode(b, mop, 3.5F);
        if (v.isAlive() && !v.isRemoved()) {
            damage(b,v,contact.part,1.0F);
            if (contact.kind==ENTER) {
                Vec3 origin=point.subtract(dir.scale(0.002));
                Vec3 ray=dir.scale(10);
                var bound=b.level().clip(new net.minecraft.world.level.ClipContext(origin,origin.add(ray),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,b));
                if (bound.getType()!=HitResult.Type.MISS) ray=bound.getLocation().subtract(origin);
                List<Hit> events=new ArrayList<>();
                collect(v,origin,ray,events,new State(0));
                events.sort(ORDER);
                double power=0;
                for (Hit e:events) {
                    if (e.kind==ENTER) {
                        power=1.0-armor(v,e,dir)/4.0;
                        if (power<=0) break;
                    } else if (e.kind==EXIT) break;
                    else if (power>0 && e.kind==MODULE && engine(e.part)) {
                        damage(b,v,e.part,(float)power);
                        power*=0.35;
                    } else if (power>0 && e.kind==BODY && e.target instanceof LivingEntity living
                            && living.getVehicle()==v && living.isAlive()) {
                        float amount=(float)(b.damage*power);
                        permit(living,v,b,()->EntityDamageUtil.attackEntityFromNT(living,
                                BulletConfig.getDamage(b,b.getThrower(),DamageClass.EXPLOSIVE),
                                amount,true,true,0.5F,3F,0.15F));
                        power*=0.5;
                    }
                }
            }
        }
        b.discard();
    }

    private static void permit(Entity target, VehicleEntity vehicle, Entity shot, Runnable action) {
        Permit previous=ACTIVE.get();
        ACTIVE.set(new Permit(target,vehicle,shot));
        try { action.run(); }
        finally { if (previous==null) ACTIVE.remove(); else ACTIVE.set(previous); }
    }

    private static final Comparator<Hit> ORDER=Comparator.comparingDouble(Hit::t).thenComparingInt(Hit::kind);

    private static double armor(VehicleEntity v, Hit h, Vec3 dir) {
        double front=h.normal.dot(v.getLookAngle());
        double thickness=h.part==OBB.Part.TURRET ? 1.05 : Math.abs(h.normal.y)>0.8 ? 0.48 : front>0.7 ? 1.15 : 0.75;
        return thickness/Math.max(0.04,Math.abs(dir.dot(h.normal)));
    }

    /** Return a stop point, or null to continue to the original block/coin. */
    public static Vec3 beam(EntityBulletBeamBase b,List<Entity> list,Vec3 start,Vec3 end,
                            Consumer<MovingObjectPosition> impact) {
        Vec3 ray=end.subtract(start);
        Vec3 dir=ray.normalize();
        List<Hit> hits=new ArrayList<>();
        boolean electric=b.config.dmgClass==DamageClass.ELECTRIC;
        double initial=b.isSpectral()?Double.POSITIVE_INFINITY:electric?0.0:
                b.config.dmgClass==DamageClass.SUBATOMIC?4.0:2.4;
        State state=new State(initial);
        for (Entity e:list) {
            if (!e.isAlive() || !e.isPickable() || e==b.thrower || enclosed(e)) continue;
            if (e instanceof VehicleEntity v && !v.enableAABB()) {
                if (b.thrower==null || b.thrower.getVehicle()!=v) collect(v,start,ray,hits,state);
            } else {
                Span s=clip(start,ray,null,e.getBoundingBox().inflate(0.3));
                if (s!=null && s.in>=0 && s.in<1) hits.add(new Hit(s.in,e,null,null,null,BODY));
            }
        }
        hits.sort(ORDER);
        for (Hit h:hits) {
            Vec3 pos=start.add(ray.scale(h.t));
            VehicleEntity v=h.vehicle;
            if (!h.target.isAlive()) continue;
            MovingObjectPosition mop=new MovingObjectPosition(h.target,new Vec3NT(pos));
            if (h.kind==BODY) {
                if (v!=null && (!state.inside.contains(v.getId()) || h.target.getVehicle()!=v)) continue;
                if (!state.struck.add(h.target.getId())) continue;
                if (v==null) impact.accept(mop);
                else permit(h.target,v,b,()->impact.accept(mop));
                if (b.isRemoved()) return pos;
                continue;
            }
            double cost;
            if (h.kind==ENTER) {
                if (!state.inside.add(v.getId())) continue;
                if (electric) {
                    impact.accept(mop);
                    return pos;
                }
                SbwBulletCompat.armorParticles(b.level(),pos.add(h.normal.scale(0.015)),b.config);
                damage(b,b.thrower,b.damage*0.35F,v,h.part);
                cost=armor(v,h,dir);
            } else if (h.kind==EXIT) {
                if (!state.inside.remove(v.getId())) continue;
                cost=armor(v,h,dir);
            } else {
                if (engine(h.part) && !state.inside.contains(v.getId())) continue;
                if (!state.struck.add(~(v.getId()*32+h.part.ordinal()))) continue;
                damage(b,b.thrower,b.damage*(engine(h.part)?1.2F:0.2F),v,h.part);
                cost=engine(h.part)?0.95:0.24;
                if (electric) return pos;
            }
            if (cost>=state.remaining) return pos;
            if (Double.isFinite(state.remaining)) {
                b.damage*=(float)(1-cost/state.remaining);
                state.remaining-=cost;
            }
        }
        return null;
    }

    private static float afterArmor(VehicleEntity vehicle, float raw) {
        return vehicle instanceof Brdm2Entity && raw>0 ? raw+7F : raw;
    }

    private static void damage(EntityBulletBaseMK4 b,VehicleEntity v,OBB.Part part,float scale) {
        damage(b,b.getThrower(),b.damage*scale,v,part);
    }

    private static void damage(Entity b,LivingEntity shooter,float amount,VehicleEntity v,OBB.Part part) {
        float before=v.getHealth();
        v.invulnerableTime=0;
        if (b instanceof EntityBulletBeamBase)
            v.hurt(com.atsuishio.superbwarfare.init.ModDamageTypes.causeLaserDamage(b.level().registryAccess(),b,shooter),amount);
        else v.hurt(com.atsuishio.superbwarfare.init.ModDamageTypes.causeGunFireAbsoluteDamage(
                b.level().registryAccess(),b,shooter),amount);
        float loss=Math.max(0,before-v.getHealth());
        switch (part) {
            case MAIN_ENGINE -> v.setMainEngineHealth(v.getMainEngineHealth()-loss);
            case SUB_ENGINE -> v.setSubEngineHealth(v.getSubEngineHealth()-loss);
            case WHEEL_LEFT -> v.setLeftWheelHealth(v.getLeftWheelHealth()-loss);
            case WHEEL_RIGHT -> v.setRightWheelHealth(v.getRightWheelHealth()-loss);
            case TURRET -> v.setTurretHealth(v.getTurretHealth()-loss);
            default -> {}
        }
    }
}
