package com.hbm_m.client.missile.track;

import com.hbm_m.client.render.missile.MissileRenderData;
import com.hbm_m.entity.missile.MissileBaseEntity;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** World anchor and the original RenderMissileNuclear Y/Z/-Y rotation, before camera virtualization. */
public record MissileVisualPose(double x, double y, double z, Quaternionf rotation) {
    public static MissileVisualPose live(MissileBaseEntity e, float pt) {
        return new MissileVisualPose(Mth.lerp(pt, e.xOld, e.getX()), Mth.lerp(pt, e.yOld, e.getY()),
                Mth.lerp(pt, e.zOld, e.getZ()), orientation(Mth.rotLerp(pt, e.yRotO, e.getYRot()),
                Mth.rotLerp(pt, e.xRotO, e.getXRot()), e.getLaunchFacing()));
    }

    public static MissileVisualPose tracked(MissileTrackClient.InterpolatedPose p) {
        return new MissileVisualPose(p.x(), p.y(), p.z(), orientation(p.yaw(), p.pitch(), p.current().launchFacing()));
    }

    public static Quaternionf orientation(float yaw, float pitch, Direction facing) {
        float y = (float) Math.toRadians(yaw - 90.0F);
        float roll = switch (facing) {
            case WEST -> 90;
            case SOUTH -> 180;
            case EAST -> 270;
            default -> 0;
        };
        return new Quaternionf().rotationY(y).rotateZ((float) Math.toRadians(pitch))
                .rotateY((float) Math.toRadians(roll) - y);
    }

    public Vec3 point(float localX, float localY, float localZ) {
        Vector3f offset = rotation.transform(new Vector3f(localX, localY, localZ));
        return new Vec3(x + offset.x, y + offset.y, z + offset.z);
    }

    /** Local nozzle rim centers and radii measured on the unscaled missile OBJs. */
    public enum Engines {
        ATLAS(0, 0.50F, 0, -1.25F, 0, 0, 0, 1.25F),
        HUGE(0, 0.375F, 0, -0.625F, 0.625F, 0, 0, 0.625F, -0.625F, 0),
        ABM(0, 0.25F, 0.25F, -0.25F, -0.25F, -0.25F, 0.25F, 0.25F, -0.25F, 0.25F),
        SHUTTLE(-0.998F, 0.48F, -2.30F, -0.01F, 2.30F, -0.01F),
        MICRO(0, 0.30F, 0, 0),
        SINGLE(0, 0.48F, 0, 0);

        public final float y, radius;
        private final float[] centers;

        Engines(float y, float radius, float... centers) {
            this.y = y;
            this.radius = radius;
            this.centers = centers;
        }

        public int count() { return centers.length / 2; }
        public float x(int i) { return centers[i * 2]; }
        public float z(int i) { return centers[i * 2 + 1]; }

        public static Engines of(MissileRenderData data) {
            if (data == null) return SINGLE;
            return switch (data.renderType()) {
                case TYPE_NUCLEAR -> ATLAS;
                case TYPE_TIER3 -> HUGE;
                case TYPE_ABM -> ABM;
                case TYPE_ROBIN -> SHUTTLE;
                case TYPE_TIER0 -> MICRO;
                default -> SINGLE;
            };
        }
    }
}
