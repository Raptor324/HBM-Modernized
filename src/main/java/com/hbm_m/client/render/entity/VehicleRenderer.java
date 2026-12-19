package com.hbm_m.client.render.entity;

import java.util.List;

import com.hbm_m.client.render.MeshRenderCache;
import com.hbm_m.client.render.SingleMeshVboRenderer;
import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.vehicle.VehicleEntity;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Grundgeruest der Fahrzeug-Renderer ueber Raptors VBO-Pfad: jedes bewegliche Teil ist ein eigener Mesh aus derselben
 * OBJ. Die Modelle schauen nach +Z, +X ist links, der Ursprung liegt am Boden.
 */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public abstract class VehicleRenderer<T extends VehicleEntity> extends EntityRenderer<T> {

    private final ResourceLocation texture;

    protected VehicleRenderer(EntityRendererProvider.Context context, String model) {
        super(context);
        this.texture = textureOf(model);
        this.shadowRadius = 0.0F;
    }

    private static ResourceLocation textureOf(String model) {
        return ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/models/machines/" + model + ".png");
    }

    protected static ObjAtlasMesh mesh(String model, String group) {
        return ObjAtlasMesh.groups("models/machines/" + model + ".obj", ObjAtlasMesh.spriteIdOf(textureOf(model)),
                "hbm_m/" + model + "/" + group, group);
    }

    /** Was zum Zeichnen eines Teils noetig ist. */
    protected record Brush(PoseStack pose, int light, BlockPos pos, MultiBufferSource buffer) {

        void draw(ObjAtlasMesh mesh) {
            List<BakedQuad> quads = mesh.quads();
            if (quads.isEmpty()) {
                return;
            }
            SingleMeshVboRenderer renderer = MeshRenderCache.getOrCreateRendererFromQuadList(mesh.cacheKey(), quads);
            if (renderer != null) {
                renderer.render(this.pose, this.light, this.pos, null, this.buffer);
            }
        }

        /** Dreht alles Folgende um eine senkrechte Achse, im Uhrzeigersinn von oben. */
        void yaw(double x, double z, float degrees) {
            this.pose.translate(x, 0.0D, z);
            this.pose.mulPose(Axis.YP.rotationDegrees(-degrees));
            this.pose.translate(-x, 0.0D, -z);
        }

        /** Dreht alles Folgende um eine Querachse, positiv kippt oben nach vorn. */
        void pitch(double y, double z, float degrees) {
            this.pose.translate(0.0D, y, z);
            this.pose.mulPose(Axis.XP.rotationDegrees(degrees));
            this.pose.translate(0.0D, -y, -z);
        }
    }

    protected abstract float roll(T vehicle, float partialTick);

    /** Hoehe, um die sich das Fahrzeug neigt. */
    protected double rotationCenter(T vehicle) {
        return 0.0D;
    }

    protected abstract void drawParts(T vehicle, float partialTick, Brush brush);

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        double center = rotationCenter(entity);
        pose.pushPose();
        pose.translate(0.0D, center, 0.0D);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
        pose.mulPose(Axis.ZP.rotationDegrees(roll(entity, partialTick)));
        pose.translate(0.0D, -center, 0.0D);
        drawParts(entity, partialTick, new Brush(pose, light, entity.blockPosition(), buffer));
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffer, light);
    }

    /** Sitzt der Betrachter in der Ich-Sicht in diesem Fahrzeug? Dann saehe er die Zelle nur von innen. */
    protected static boolean isCockpitView(VehicleEntity vehicle) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity viewer = minecraft.getCameraEntity();
        return minecraft.options.getCameraType().isFirstPerson() && viewer != null && viewer.getVehicle() == vehicle;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return this.texture;
    }
}
