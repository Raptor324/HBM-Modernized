package com.hbm_m.particle.nt;

import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.client.render.effect.FleijaSphereMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Long-range FLEIJA sphere effect (standard cyan and rainbow Euphemium variants)
 * rendered through {@link ParticleEngineNT} and {@code LongRangePipeline}.
 *
 * <p>Automatically participates in Distant Horizons / Voxy depth occlusion,
 * Iris/Oculus {@code NtDirectPass}, Fabulous graphics, and non-LOD distance
 * virtualization, seamlessly covering 0 m to multi-km distances.</p>
 */
@OnlyIn(Dist.CLIENT)
public class FleijaCloudNT extends ParticleNT implements ReplaceOnRespawn {

    private final int maxAge;
    private final boolean rainbow;

    public FleijaCloudNT(ClientLevel level, double x, double y, double z, int maxAge, boolean rainbow) {
        super(level, x, y, z);
        this.noClip = true;
        this.maxAge = Math.max(1, maxAge);
        this.rainbow = rainbow;
        this.age = 1;
        this.lifetime = this.maxAge;
    }

    @Override
    public void tick() {
        this.age++;
        if (this.age >= this.lifetime) {
            this.remove();
        }
    }

    @Override
    public double getBoundingRadius() {
        if (this.rainbow) {
            return Math.max(8.0D, this.age + 1.0D);
        }
        // Outer shockwave radius = 5.0 * (age * 2.0) = 10.0 * age
        return Math.max(16.0D, 10.0D * (this.age + 1.0D));
    }

    @Override
    public void render(VertexConsumer consumer, Camera camera, float partialTicks, PoseStack levelPoseStack) {
        Vec3 centerOffset = virtualizedOffset(this.x, this.y, this.z, camera);
        float vScale = virtualScale(this.x, this.y, this.z, camera);

        PoseStack localPose = new PoseStack();
        localPose.translate(centerOffset.x, centerOffset.y, centerOffset.z);

        if (this.rainbow) {
            renderRainbow(localPose, consumer, partialTicks, vScale);
        } else {
            renderStandard(localPose, consumer, partialTicks, vScale);
        }
    }

    private void renderStandard(PoseStack poseStack, VertexConsumer consumer, float partialTick, float vScale) {
        double baseScale = (this.age + partialTick) * 2.0;
        double ageScale = baseScale / this.maxAge;

        double innerScale = ageScale * 1.2;
        if (innerScale > 1.0) {
            innerScale = Math.max(1.0 - (innerScale - 1.0) * 5.0, 0.0);
        }
        innerScale *= 2.0 * baseScale * vScale;

        // Inner cyan sphere (0, 1, 1)
        if (innerScale > 0.001) {
            poseStack.pushPose();
            poseStack.scale((float) innerScale, (float) innerScale, (float) innerScale);
            FleijaSphereMesh.renderSphere(poseStack, consumer, 0.0F, 1.0F, 1.0F, 1.0F);
            poseStack.popPose();

            // Outer layers (0, 0.125, 0.125), additive
            poseStack.pushPose();
            poseStack.scale((float) innerScale, (float) innerScale, (float) innerScale);
            for (int i = 0; i < 3; i++) {
                poseStack.scale(1.05F, 1.05F, 1.05F);
                FleijaSphereMesh.renderSphere(poseStack, consumer, 0.0F, 0.125F, 0.125F, 1.0F);
            }
            poseStack.popPose();
        }

        // Expanding shockwave
        float shockTint = Math.max(0.0F, (1.0F - (float) ageScale) * 0.75F);
        if (shockTint > 0.001F) {
            poseStack.pushPose();
            float shockwave = (float) (5.0 * baseScale * vScale);
            poseStack.scale(shockwave, shockwave, shockwave);
            FleijaSphereMesh.renderSphere(poseStack, consumer, shockTint, shockTint, shockTint, 1.0F);
            poseStack.popPose();
        }
    }

    private void renderRainbow(PoseStack poseStack, VertexConsumer consumer, float partialTick, float vScale) {
        RandomSource rand = this.level.random;
        float base = (this.age + partialTick) * vScale;
        poseStack.pushPose();
        poseStack.scale(base, base, base);

        poseStack.pushPose();
        poseStack.scale(0.5F, 0.5F, 0.5F);
        FleijaSphereMesh.renderSphere(poseStack, consumer, randC(rand), randC(rand), randC(rand), 1.0F);
        poseStack.popPose();

        for (float i = 0.6F; i <= 1.0F; i += 0.1F) {
            poseStack.pushPose();
            poseStack.scale(i, i, i);
            FleijaSphereMesh.renderSphere(poseStack, consumer, randC(rand), randC(rand), randC(rand), 1.0F);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static float randC(RandomSource rand) {
        return rand.nextInt(0x100) / 255.0F;
    }

    @Override
    public RenderType getRenderType() {
        return ClientRenderHandler.CustomRenderTypes.fleijaSphere();
    }

    public static void fromPacket(ClientLevel level, net.minecraft.world.entity.player.Player player,
                                  RandomSource rand, double x, double y, double z,
                                  net.minecraft.nbt.CompoundTag tag) {
        ParticleEngineNT.INSTANCE.add(new FleijaCloudNT(
                level, x, y, z, Math.max(1, tag.getInt("maxAge")), tag.getBoolean("rainbow")));
    }
}
