package com.hbm_m.client.render.implementations;

import java.util.List;

import com.hbm_m.blockentity.machines.TopolLaunchDebris;
import com.hbm_m.blockentity.machines.TopolLaunchPadBlockEntity;
import com.hbm_m.client.render.HbmBerBounds;
import com.hbm_m.client.render.MeshRenderCache;
import com.hbm_m.client.render.SingleMeshVboRenderer;
import com.hbm_m.client.render.missile.MissileRenderData;
import com.hbm_m.client.render.missile.MissileRenderRegistry;
import com.hbm_m.client.render.raptorpath.ObjAtlasMesh;
import com.hbm_m.entity.logic.EntityTopol;
import com.hbm_m.item.missile.MissileItem;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.joml.Quaternionf;

/**
 * Renders the Topol-M launcher: stationary chassis, rotating launch canister.
 *
 * <p>Both parts use separate OBJ models due to relative motion but share one texture. In the model,
 * the canister extends longitudinally toward +Z with its origin at the elevation hinge;
 * elevation is achieved by rotating around the X axis up to -90 degrees.
 *
 * <p>Die Textur liegt im Blockatlas (atlases/blocks.json), damit das Netz mit rund 50 000 Dreiecken als
 * VBO gezeichnet wird und nicht jedes Bild ueber die CPU laeuft.
 */
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
public class TopolLauncherRenderer implements HbmBerBounds<TopolLaunchPadBlockEntity> {

    private static final ResourceLocation SPRITE = ResourceLocation.fromNamespaceAndPath(
            RefStrings.MODID, "models/machines/topol_chassis");
    private static final ObjAtlasMesh CHASSIS = ObjAtlasMesh.groups(
            "models/machines/topol_chassis.obj", SPRITE, "topol_launcher_chassis", "chassis");
    private static final ResourceLocation PARTS_SPRITE = ResourceLocation.fromNamespaceAndPath(
            RefStrings.MODID, "models/machines/topol_parts");
    private static final String PARTS_OBJ = "models/machines/topol_parts.obj";

    /** Offener Behaelter samt Rohrinnerem; der Deckel ist ein eigenes Teil. */
    private static final ObjAtlasMesh CANISTER = ObjAtlasMesh.of("topol_launcher_canister", b -> {
        b.group("models/machines/topol_canister.obj", "canister", SPRITE);
        b.group(PARTS_OBJ, "tube", PARTS_SPRITE);
    });
    private static final ObjAtlasMesh CAP = ObjAtlasMesh.of("topol_launcher_cap", b -> {
        b.group("models/machines/topol_cap.obj", "cap", SPRITE);
        b.group(PARTS_OBJ, "cap_inside", PARTS_SPRITE);
    });
    private static final ObjAtlasMesh RING_HALF = ObjAtlasMesh.groups(
            PARTS_OBJ, PARTS_SPRITE, "topol_launcher_ring_half", "ring_half");
    private static final ObjAtlasMesh BASE_PLATE = ObjAtlasMesh.groups(
            PARTS_OBJ, PARTS_SPRITE, "topol_launcher_base_plate", "base_plate");

    /** Mitte des Deckels: so viel liegt sie ueber der Muendung. */
    private static final double CAP_CENTER = 0.7D;

    private static final ObjAtlasMesh WHEEL = ObjAtlasMesh.groups(
            "models/machines/topol_chassis.obj", SPRITE, "topol_launcher_wheel", "wheel");
    /** Mitte eines Rads: seitlich und ueber dem Boden. Im Modell liegt sie im Ursprung. */
    private static final double WHEEL_X = 1.75D;
    private static final double WHEEL_Y = 0.98D;

    /** Lateral offset of elevation hinge. */
    private static final float PIVOT_X = (float) TopolLaunchPadBlockEntity.PIVOT_LATERAL;

    public TopolLauncherRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TopolLaunchPadBlockEntity be, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        renderDebris(be, partialTicks, poseStack, buffer, packedLight);

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.0D, 0.5D);

        Direction facing = Direction.NORTH;
        if (be.getBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            facing = be.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        switch (facing) {
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            case SOUTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(270.0F));
            default -> { }
        }

        draw(CHASSIS, poseStack, packedLight, be, buffer);
        drawWheels(poseStack, packedLight, be.getBlockPos(), buffer, 0.0F, 0.0F);

        poseStack.pushPose();
        // Rotation pivot lies forward of tube end; canister is shifted back accordingly beforehand.
        // This lowers it onto the launch bed during elevation rather than swinging behind vehicle - see HINGE_OFFSET.
        poseStack.translate(PIVOT_X,
                TopolLaunchPadBlockEntity.PIVOT_HEIGHT,
                -TopolLaunchPadBlockEntity.PIVOT_FORWARD + TopolLaunchPadBlockEntity.HINGE_OFFSET);
        float progress = be.getErectorProgress(partialTicks);
        if (progress > 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F * progress));
        }
        poseStack.translate(0.0D, 0.0D, -TopolLaunchPadBlockEntity.HINGE_OFFSET);
        draw(CANISTER, poseStack, packedLight, be, buffer);
        if (!be.isCapOff()) {
            poseStack.pushPose();
            enterTube(poseStack, TopolLaunchPadBlockEntity.CANISTER_LENGTH + CAP_CENTER);
            draw(CAP, poseStack, packedLight, be, buffer);
            poseStack.popPose();
        }

        // Ejection: loaded missile travels along canister axis out of the tube. Rendered in canister
        // coordinate system so it follows elevation angle.
        drawEjectingMissile(be, partialTicks, poseStack, buffer, packedLight);

        poseStack.popPose();
        poseStack.popPose();
    }

    /** Das Fahrzeug mit liegendem Behaelter, Ursprung am Boden in der Mitte, Kabine nach +Z. */
    public static void renderVehicle(PoseStack poseStack, int light, BlockPos pos, MultiBufferSource buffer,
                                     float steer, float spin, boolean capOff) {
        draw(CHASSIS, poseStack, light, pos, buffer);
        drawWheels(poseStack, light, pos, buffer, steer, spin);
        poseStack.pushPose();
        poseStack.translate(PIVOT_X, TopolLaunchPadBlockEntity.PIVOT_HEIGHT, -TopolLaunchPadBlockEntity.PIVOT_FORWARD);
        draw(CANISTER, poseStack, light, pos, buffer);
        if (!capOff) {
            enterTube(poseStack, TopolLaunchPadBlockEntity.CANISTER_LENGTH + CAP_CENTER);
            draw(CAP, poseStack, light, pos, buffer);
        }
        poseStack.popPose();
    }

    /** Ein Rad, sechzehnmal gezeichnet. Rechts steht es um 180 Grad gedreht, damit die Nabe aussen liegt. */
    private static void drawWheels(PoseStack poseStack, int light, BlockPos pos, MultiBufferSource buffer,
                                   float steer, float spin) {
        for (int axle = 0; axle < EntityTopol.AXLES.length; axle++) {
            float turn = EntityTopol.axleSteer(axle, steer);
            for (int side = -1; side <= 1; side += 2) {
                poseStack.pushPose();
                poseStack.translate(side * WHEEL_X, WHEEL_Y, EntityTopol.AXLES[axle]);
                poseStack.mulPose(Axis.YP.rotationDegrees(side > 0 ? turn : turn + 180.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(side * spin));
                draw(WHEEL, poseStack, light, pos, buffer);
                poseStack.popPose();
            }
        }
    }

    /**
     * Renders the missile until its engine ignites: in the tube, then coasting above it, with the guide rings and
     * the base plate that have not separated yet. The motion itself is defined by
     * {@link TopolLaunchPadBlockEntity#ejectTailOffset}, because the server ignites at the same spot.
     */
    private static void drawEjectingMissile(TopolLaunchPadBlockEntity be, float partialTicks,
                                            PoseStack poseStack, MultiBufferSource buffer, int light) {
        float ticks = be.getEjectTicks(partialTicks);
        if (ticks < 0.0F) {
            return;
        }

        ItemStack missileStack = be.getMissilePreviewStack();
        if (missileStack.isEmpty() || !(missileStack.getItem() instanceof MissileItem)) {
            return;
        }
        MissileRenderData data = MissileRenderRegistry.get(missileStack);
        if (data == null) {
            return;
        }

        poseStack.pushPose();
        enterTube(poseStack, TopolLaunchPadBlockEntity.ejectTailOffset(ticks));
        data.render(poseStack, light, be.getBlockPos(), buffer, be);

        if (be.hasSabot()) {
            if (be.isBasePlateAttached()) {
                poseStack.pushPose();
                poseStack.translate(0.0D, -0.25D, 0.0D);
                draw(BASE_PLATE, poseStack, light, be, buffer);
                poseStack.popPose();
            }
            for (int ring = 0; ring < TopolLaunchPadBlockEntity.ringCount(); ring++) {
                if (!be.isRingAttached(ring)) {
                    continue;
                }
                poseStack.pushPose();
                poseStack.translate(0.0D, TopolLaunchPadBlockEntity.ringHeight(ring), 0.0D);
                draw(RING_HALF, poseStack, light, be, buffer);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                draw(RING_HALF, poseStack, light, be, buffer);
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }

    /** From canister space to upright parts on the tube centerline: Y then points towards the muzzle. */
    private static void enterTube(PoseStack poseStack, double distance) {
        // Canister origin lies at hinge height.
        poseStack.translate(0.0D, TopolLaunchPadBlockEntity.CANISTER_AXIS_HEIGHT, distance);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
    }

    /** Parts that already fell off. They move in world axes, independent of the vehicle. */
    private static void renderDebris(TopolLaunchPadBlockEntity be, float partialTicks, PoseStack poseStack,
                                     MultiBufferSource buffer, int packedLight) {
        Level level = be.getLevel();
        for (TopolLaunchDebris piece : be.getDebris()) {
            double x = piece.x(partialTicks);
            double y = piece.y(partialTicks);
            double z = piece.z(partialTicks);
            BlockPos at = be.getBlockPos().offset(Mth.floor(x), Mth.floor(y + 0.5D), Mth.floor(z));
            int light = level == null ? packedLight : LevelRenderer.getLightColor(level, at);

            poseStack.pushPose();
            poseStack.translate(x, y, z);
            poseStack.mulPose(new Quaternionf().rotationAxis(
                    (float) Math.toRadians(piece.angle(partialTicks)), piece.axisX, 0.0F, piece.axisZ));
            poseStack.mulPose(Axis.YP.rotationDegrees(piece.yaw));
            draw(switch (piece.kind) {
                case CAP -> CAP;
                case RING_HALF -> RING_HALF;
                case BASE_PLATE -> BASE_PLATE;
            }, poseStack, light, be, buffer);
            poseStack.popPose();
        }
    }

    /** The launch happens up to 65 blocks above the vehicle, often with the block itself out of view. */
    @Override
    public boolean shouldRenderOffScreen(TopolLaunchPadBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    private static void draw(ObjAtlasMesh mesh, PoseStack pose, int light, TopolLaunchPadBlockEntity be,
                             MultiBufferSource buffer) {
        draw(mesh, pose, light, be.getBlockPos(), buffer);
    }

    private static void draw(ObjAtlasMesh mesh, PoseStack pose, int light, BlockPos pos, MultiBufferSource buffer) {
        List<BakedQuad> quads = mesh.quads();
        if (quads.isEmpty()) {
            return;
        }
        SingleMeshVboRenderer renderer = MeshRenderCache.getOrCreateRendererFromQuadList(mesh.cacheKey(), quads);
        if (renderer != null) {
            renderer.render(pose, light, pos, null, buffer);
        }
    }
}
