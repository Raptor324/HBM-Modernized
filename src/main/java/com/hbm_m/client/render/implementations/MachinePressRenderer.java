package com.hbm_m.client.render.implementations;

import com.hbm_m.blockentity.machines.MachinePressBlockEntity;
import com.hbm_m.client.render.machine.MachineRenderApi;
import com.hbm_m.client.render.machine.MachineRenderers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Press on the {@link MachineRenderers} factory: Base is the static part,
 * Head is a TRACKED rig (ANIM TRACK FORMAT v2); the stamp and workpiece are
 * drawn by an immediate-mode hook (items, not OBJ). Geometry comes from the
 * multipart blockstate model ({@code hbm_m:machine_parts_loader}).
 */
public final class MachinePressRenderer {

    private static final String HEAD_PART = "Head";

    private static final float PIXEL = 1.0F / 16.0F;
    private static final float WORKPIECE_HEIGHT = 1.125F + PIXEL;
    private static final float WORKPIECE_SCALE = 0.55F;
    private static final float STAMP_SCALE = 0.65F;

    // press.json head_transform.travel = 0.8; the stroke length matches the
    // legacy animator's max(0, travel - PIXEL).
    private static final float EFFECTIVE_TRAVEL = Math.max(0.0F, 0.8F - PIXEL);

    // press.json head_transform.translation = T(0, 0.8, 0): the static rest
    // translation the legacy animator applied before the stroke (net Y = 0.8 - dist).
    private static final float HEAD_REST_Y = 0.8F;

    public static void register() {
        MachineRenderers.machine("press", com.hbm_m.blockentity.ModBlockEntities.PRESS_BE.get(),
                MachinePressBlockEntity.class)
            .part("Base")
            // Smooth per-tick approach interpolation (matching 1.7.10 RenderPress and E-Press).
            // Previously used a tracked segment classifier with integer elapsed = press / stampSpeed,
            // which snapped the head whenever stampSpeed ramped up or sync packets drifted by 1 tick.
            .translatingPart(HEAD_PART, new Vector3f(0f, 1f, 0f),
                    (be, pt) -> HEAD_REST_Y - be.getPressAnimationProgress(pt) * EFFECTIVE_TRAVEL)
            .hook(new com.hbm_m.client.render.machine.MachineRenderHook<MachinePressBlockEntity>() {
                @Override
                public void render(MachinePressBlockEntity be, float pt, PoseStack ps,
                                   MultiBufferSource bs, int light, int overlay, MachineRenderApi api) {
                    renderItems(be, pt, ps, bs, light, overlay, api);
                }

                @Override
                public boolean mayDrawContent(MachinePressBlockEntity be) {
                    return !be.getMaterialStack().isEmpty() || !be.getStampStack().isEmpty();
                }
            })
            .register();
    }

    private MachinePressRenderer() {}

    // Hook: stamp item on the head plus workpiece item on the table.

    private static void renderItems(MachinePressBlockEntity blockEntity, float partialTick,
                                    PoseStack poseStack, MultiBufferSource bufferSource,
                                    int packedLight, int packedOverlay, MachineRenderApi api) {
        renderWorkpiece(blockEntity, poseStack, bufferSource, packedLight, packedOverlay);
        renderStampItem(blockEntity, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
    }

    private static void renderWorkpiece(MachinePressBlockEntity blockEntity, PoseStack poseStack,
                                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        ItemStack stack = blockEntity.getMaterialStack();
        if (stack.isEmpty()) {
            return;
        }

        var mc = Minecraft.getInstance();

        poseStack.pushPose();
        // Local (0, 0) here is the block center after the block transform
        poseStack.translate(0.32F, WORKPIECE_HEIGHT, 0.32F);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        poseStack.pushPose();
        poseStack.scale(WORKPIECE_SCALE, WORKPIECE_SCALE, WORKPIECE_SCALE);
        poseStack.translate(-0.5F, -0.5F, 0.32F);

        mc.getItemRenderer().renderStatic(
                stack,
                ItemDisplayContext.FIXED,
                packedLight,
                packedOverlay,
                poseStack,
                bufferSource,
                blockEntity.getLevel(),
                (int) blockEntity.getBlockPos().asLong()
        );

        poseStack.popPose();
        poseStack.popPose();
    }

    private static void renderStampItem(MachinePressBlockEntity blockEntity, float partialTick,
                                        PoseStack poseStack, MultiBufferSource bufferSource,
                                        int packedLight, int packedOverlay) {
        ItemStack stamp = blockEntity.getStampStack();
        if (stamp.isEmpty()) {
            return;
        }

        var mc = Minecraft.getInstance();

        // Stamp height tracks the same interpolated press progress as Head.
        float offsetY = HEAD_REST_Y
                - blockEntity.getPressAnimationProgress(partialTick) * EFFECTIVE_TRAVEL;

        poseStack.pushPose();
        // Block center on X/Z, at the head height plus a small offset
        poseStack.translate(0.32F, offsetY + 0.98F, 0.32F);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        poseStack.pushPose();
        poseStack.scale(STAMP_SCALE, STAMP_SCALE, STAMP_SCALE);
        poseStack.translate(-0.5F, -0.5F, 0.0F);

        mc.getItemRenderer().renderStatic(
                stamp,
                ItemDisplayContext.FIXED,
                packedLight,
                packedOverlay,
                poseStack,
                bufferSource,
                blockEntity.getLevel(),
                (int) blockEntity.getBlockPos().asLong()
        );

        poseStack.popPose();
        poseStack.popPose();
    }
}
