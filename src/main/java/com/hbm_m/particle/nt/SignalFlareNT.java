package com.hbm_m.particle.nt;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.client.render.ImmediateVertexWriter;
import com.hbm_m.item.weapon.sedna.factory.SignalFlarePhysics;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;

/**
 * Long-range signal flare visual rendered through {@link ParticleEngineNT} and
 * {@code LongRangePipeline}.
 *
 * <p>Simulates the exact same ascent + post-apex parachute descent as server
 * {@code EntityBulletBaseMK4}, emits a colored smoke trail ({@link SignalFlareSmokeNT}),
 * and renders a bright two-layer additive star with an angular size floor so it
 * remains readable across kilometers while still depth-testing against far-terrain
 * LODs (Distant Horizons, Voxy, etc.).</p>
 */
@OnlyIn(Dist.CLIENT)
public class SignalFlareNT extends ParticleNT {

    private static final ResourceLocation FLARE_TEX =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/particle/flare.png");

    private static final Map<Integer, SignalFlareNT> ACTIVE_BY_ID = new ConcurrentHashMap<>();

    private final int flareId;
    private final float velocityMult;
    private final double flareGravity;
    private final float smokeR, smokeG, smokeB;
    private boolean impacted = false;
    private final Vector3f scratchLeft = new Vector3f();
    private final Vector3f scratchUp = new Vector3f();

    public SignalFlareNT(ClientLevel level, int flareId,
                         double x, double y, double z,
                         double mx, double my, double mz,
                         float velocityMult, double flareGravity,
                         int lifetime, int colorType) {
        super(level, x, y, z);
        this.flareId = flareId;
        this.noClip = true;
        this.xd = mx;
        this.yd = my;
        this.zd = mz;
        this.velocityMult = velocityMult > 0.0F ? velocityMult : SignalFlarePhysics.FLARE_VELOCITY;
        this.flareGravity = flareGravity > 0.0D ? flareGravity : SignalFlarePhysics.FLARE_GRAVITY;
        this.lifetime = lifetime > 0 ? lifetime : SignalFlarePhysics.FLARE_LIFETIME_TICKS;

        if (colorType == 1) {
            // Supply flare (blue)
            this.rCol = 0.35F; this.gCol = 0.65F; this.bCol = 1.0F;
            this.smokeR = 0.35F; this.smokeG = 0.58F; this.smokeB = 0.95F;
        } else if (colorType == 2) {
            // Weapon flare (green)
            this.rCol = 0.35F; this.gCol = 1.0F; this.bCol = 0.45F;
            this.smokeR = 0.32F; this.smokeG = 0.82F; this.smokeB = 0.38F;
        } else {
            // Standard signal flare (red)
            this.rCol = 1.0F; this.gCol = 0.30F; this.bCol = 0.25F;
            this.smokeR = 0.92F; this.smokeG = 0.28F; this.smokeB = 0.24F;
        }

        ACTIVE_BY_ID.put(flareId, this);
    }

    /** Called when the server projectile impacts a block or entity. */
    public static void onImpact(int flareId, double x, double y, double z, boolean entityHit) {
        SignalFlareNT flare = ACTIVE_BY_ID.get(flareId);
        if (flare == null || flare.dead) return;
        flare.impacted = true;
        flare.xo = x;
        flare.yo = y;
        flare.zo = z;
        flare.setPos(x, y, z);
        flare.xd = 0.0D;
        flare.yd = 0.0D;
        flare.zd = 0.0D;
        // Short bright flash on entity / point-blank hits; brief burnout on distant block hits
        int burnout = (entityHit || flare.age < 6) ? 6 : 15;
        flare.lifetime = Math.min(flare.lifetime, flare.age + burnout);
    }

    public static void clearTracked() {
        ACTIVE_BY_ID.clear();
    }

    @Override
    public void remove() {
        super.remove();
        ACTIVE_BY_ID.remove(this.flareId, this);
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;

        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }

        if (!this.impacted) {
            this.x += this.xd * this.velocityMult;
            this.y += this.yd * this.velocityMult;
            this.z += this.zd * this.velocityMult;
            this.yd -= this.flareGravity;

            Vec3 damped = SignalFlarePhysics.applyParachuteStep(this.xd, this.yd, this.zd, this.age + 1);
            this.xd = damped.x;
            this.yd = damped.y;
            this.zd = damped.z;
        }

        // Delay smoke trail until age >= 8 so close-range/point-blank shots stay clean
        if (this.age >= 8 && this.age < this.lifetime - 15) {
            if (this.impacted) {
                if ((this.age & 3) == 0) {
                    ParticleEngineNT.INSTANCE.add(new SignalFlareSmokeNT(
                            this.level, this.x, this.y, this.z,
                            this.smokeR, this.smokeG, this.smokeB, 0.45F));
                }
            } else if ((this.age & 1) == 0) {
                float ramp = Math.min(1.0F, (this.age - 8) / 14.0F);
                float puffScale = Mth.lerp(ramp, 0.50F, 1.35F);
                ParticleEngineNT.INSTANCE.add(new SignalFlareSmokeNT(
                        this.level, this.x, this.y, this.z,
                        this.smokeR, this.smokeG, this.smokeB, puffScale));
            }
        }
    }

    @Override
    public void render(VertexConsumer consumer, Camera camera, float partialTicks, PoseStack levelPoseStack) {
        double wx = Mth.lerp(partialTicks, this.xo, this.x);
        double wy = Mth.lerp(partialTicks, this.yo, this.y);
        double wz = Mth.lerp(partialTicks, this.zo, this.z);

        Vec3 camPos = camera.getPosition();
        double dx = wx - camPos.x;
        double dy = wy - camPos.y;
        double dz = wz - camPos.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

        Vec3 off = virtualizedOffset(wx, wy, wz, camera);
        float vScale = virtualScale(wx, wy, wz, camera);

        float ageF = this.age + partialTicks;
        float rampIn = Mth.lerp(Math.min(1.0F, ageF / 4.0F), 0.45F, 1.0F);
        float fadeWindow = this.impacted ? 6.0F : 25.0F;
        float fadeOut = ageF > this.lifetime - fadeWindow
                ? Math.max(0.0F, (this.lifetime - ageF) / fadeWindow)
                : 1.0F;
        float lifeMul = rampIn * fadeOut;
        if (lifeMul <= 0.01F) return;

        float flicker = 0.86F + 0.14F * Mth.sin(ageF * 1.45F + this.flareId * 0.7F);
        // Base world size near the player + angular floor so the star stays visible at 1-5+ km
        float baseSize = 3.8F * rampIn;
        float angularFloor = (float) Math.min(55.0D, dist * 0.0085D);
        float outerScale = Math.max(baseSize, angularFloor) * flicker * lifeMul * vScale;
        float innerScale = outerScale * 0.48F;

        float ox = (float) off.x;
        float oy = (float) off.y;
        float oz = (float) off.z;

        // Outer colored halo
        this.scratchLeft.set(camera.getLeftVector()).mul(outerScale);
        this.scratchUp.set(camera.getUpVector()).mul(outerScale);
        ImmediateVertexWriter.billboardQuad(
                consumer, null, ox, oy, oz,
                this.scratchLeft, this.scratchUp,
                this.rCol, this.gCol, this.bCol, 0.72F * lifeMul,
                1.0F, 1.0F, 0.0F, 0.0F);

        // Inner white-hot core
        this.scratchLeft.set(camera.getLeftVector()).mul(innerScale);
        this.scratchUp.set(camera.getUpVector()).mul(innerScale);
        ImmediateVertexWriter.billboardQuad(
                consumer, null, ox, oy, oz,
                this.scratchLeft, this.scratchUp,
                1.0F, 1.0F, 1.0F, 0.95F * lifeMul,
                1.0F, 1.0F, 0.0F, 0.0F);
    }

    @Override
    public double getBoundingRadius() {
        return 55.0D;
    }

    @Override
    public RenderType getRenderType() {
        return ClientRenderHandler.CustomRenderTypes.signalFlare(FLARE_TEX);
    }

    public static void fromPacket(ClientLevel level, net.minecraft.world.entity.player.Player player,
                                  net.minecraft.util.RandomSource rand, double x, double y, double z,
                                  net.minecraft.nbt.CompoundTag tag) {
        int flareId = tag.getInt("id");
        if ("impact".equals(tag.getString("action"))) {
            onImpact(flareId, x, y, z, tag.getBoolean("entityHit"));
            return;
        }
        ParticleEngineNT.INSTANCE.add(new SignalFlareNT(
                level, flareId, x, y, z,
                tag.getDouble("mx"), tag.getDouble("my"), tag.getDouble("mz"),
                tag.getFloat("vel"), tag.getDouble("grav"),
                tag.getInt("life"), tag.getInt("color")));
    }
}
