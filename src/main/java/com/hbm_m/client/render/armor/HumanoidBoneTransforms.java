package com.hbm_m.client.render.armor;

import org.joml.Quaternionf;

import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * Single source of truth for humanoid bone transforms, baby scaling (1.20/1.21 vs 26.x part scale),
 * and allocation-free Euler rotations used across 3D armor, accessories, jetpacks, and gas masks.
 */
public final class HumanoidBoneTransforms {

    public static final float PX = 0.0625F;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0D);

    private static final ThreadLocal<Quaternionf> SCRATCH_QUAT = ThreadLocal.withInitial(Quaternionf::new);

    private HumanoidBoneTransforms() {}

    public static ModelPart resolveBone(HumanoidModel<?> model, ArmorRenderSpec.Bone bone) {
        return switch (bone) {
            case HEAD -> model.head;
            case BODY -> model.body;
            case LEFT_ARM -> model.leftArm;
            case RIGHT_ARM -> model.rightArm;
            case LEFT_LEG -> model.leftLeg;
            case RIGHT_LEG -> model.rightLeg;
        };
    }

    /**
     * Transforms {@code pose} to the animated {@code bone} joint.
     * On MC &lt; 26.1 applies {@code AgeableListModel} baby scaling when {@code parentModel.young} is true;
     * on MC &gt;= 26.1 applies the per-part scale set by {@code LegacyLivingLayer}.
     */
    public static void applyBone(PoseStack pose, HumanoidModel<?> parentModel, ArmorRenderSpec.Bone bone,
                                 boolean scaleToPixels, boolean subtractRestPivot) {
        RenderHooks.applyHumanoidBabyScale(pose, parentModel, bone == ArmorRenderSpec.Bone.HEAD);
        ModelPart part = resolveBone(parentModel, bone);
        pose.translate(part.x * PX, part.y * PX, part.z * PX);
        if (part.zRot != 0.0F || part.yRot != 0.0F || part.xRot != 0.0F) {
            pose.mulPose(SCRATCH_QUAT.get().rotationZYX(part.zRot, part.yRot, part.xRot));
        }
        RenderHooks.applyModelPartScale(pose, part);
        if (subtractRestPivot && (bone.restX != 0.0F || bone.restY != 0.0F || bone.restZ != 0.0F)) {
            pose.translate(-bone.restX * PX, -bone.restY * PX, -bone.restZ * PX);
        }
        if (scaleToPixels) {
            pose.scale(PX, PX, PX);
        }
    }

    public static void applyHead(PoseStack pose, HumanoidModel<?> parentModel, boolean scaleToPixels) {
        applyBone(pose, parentModel, ArmorRenderSpec.Bone.HEAD, scaleToPixels, false);
    }

    public static void applyBody(PoseStack pose, HumanoidModel<?> parentModel, boolean scaleToPixels) {
        applyBone(pose, parentModel, ArmorRenderSpec.Bone.BODY, scaleToPixels, false);
    }

    public static void rotateXDeg(PoseStack pose, float deg) {
        pose.mulPose(SCRATCH_QUAT.get().rotationX(deg * DEG_TO_RAD));
    }

    public static void rotateYDeg(PoseStack pose, float deg) {
        pose.mulPose(SCRATCH_QUAT.get().rotationY(deg * DEG_TO_RAD));
    }

    public static void rotateZDeg(PoseStack pose, float deg) {
        pose.mulPose(SCRATCH_QUAT.get().rotationZ(deg * DEG_TO_RAD));
    }
}
