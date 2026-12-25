package com.hbm_m.particle.nt;

import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.client.render.ImmediateVertexWriter;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;

/**
 * Colored smoke puff emitted along the trajectory of {@link SignalFlareNT}.
 * Uses {@code nukeClouds} so it integrates cleanly with {@code LongRangePipeline}
 * (DH/far-backend depth occlusion, Iris/Oculus {@code NtDirectPass}, and non-DH virtualization).
 */
@OnlyIn(Dist.CLIENT)
public class SignalFlareSmokeNT extends ParticleNT {

    private final float baseScale;
    private final float endScale;
    private final float baseAlpha;
    private final Vector3f scratchLeft = new Vector3f();
    private final Vector3f scratchUp = new Vector3f();

    public SignalFlareSmokeNT(ClientLevel level, double x, double y, double z,
                              float r, float g, float b, float startScale) {
        super(level, x, y, z);
        this.noClip = true;
        this.lifetime = 65 + this.random.nextInt(30);
        this.xd = (this.random.nextDouble() - 0.5D) * 0.04D;
        this.yd = 0.015D + this.random.nextDouble() * 0.025D;
        this.zd = (this.random.nextDouble() - 0.5D) * 0.04D;
        this.friction = 0.985F;
        this.gravity = 0.0F;
        this.rCol = r;
        this.gCol = g;
        this.bCol = b;
        this.baseScale = startScale;
        this.endScale = startScale * (2.8F + this.random.nextFloat() * 0.8F);
        this.baseAlpha = 0.55F + this.random.nextFloat() * 0.15F;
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
        this.x += this.xd;
        this.y += this.yd;
        this.z += this.zd;
        this.xd *= this.friction;
        this.yd *= this.friction;
        this.zd *= this.friction;
    }

    @Override
    public void render(VertexConsumer consumer, Camera camera, float partialTicks, PoseStack levelPoseStack) {
        double wx = Mth.lerp(partialTicks, this.xo, this.x);
        double wy = Mth.lerp(partialTicks, this.yo, this.y);
        double wz = Mth.lerp(partialTicks, this.zo, this.z);

        Vec3 off = virtualizedOffset(wx, wy, wz, camera);
        float vScale = virtualScale(wx, wy, wz, camera);

        float t = Math.min(1.0F, (this.age + partialTicks) / Math.max(1.0F, (float) this.lifetime));
        float fadeIn = Math.min(1.0F, (this.age + partialTicks) / 4.0F);
        float fadeOut = 1.0F - t * t;
        float a = this.baseAlpha * fadeIn * fadeOut;
        if (a <= 0.01F) return;

        float scale = Mth.lerp(t, this.baseScale, this.endScale) * vScale;
        this.scratchLeft.set(camera.getLeftVector()).mul(scale);
        this.scratchUp.set(camera.getUpVector()).mul(scale);

        ImmediateVertexWriter.billboardQuad(
                consumer, null,
                (float) off.x, (float) off.y, (float) off.z,
                this.scratchLeft, this.scratchUp,
                this.rCol, this.gCol, this.bCol, a,
                1.0F, 1.0F, 0.0F, 0.0F);
    }

    @Override
    public double getBoundingRadius() {
        return 5.0D;
    }

    @Override
    public RenderType getRenderType() {
        return ClientRenderHandler.CustomRenderTypes.nukeClouds(NukeTorex.getCloudletTexture());
    }
}
