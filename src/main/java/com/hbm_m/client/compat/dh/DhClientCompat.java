package com.hbm_m.client.compat.dh;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

import org.joml.Matrix4fc;

@OnlyIn(Dist.CLIENT)
public final class DhClientCompat {
    private DhClientCompat() {}

    private static final float EXTENDED_NEAR = 0.05F;
    private static final float EXTENDED_FAR = 8_000_000F;

    public static float extendedNear() { return EXTENDED_NEAR; }
    public static float extendedFar() { return EXTENDED_FAR; }

    /** Keep the frame's X, Y and W exactly, including view bob, zoom and roll. */
    public static Matrix4f extendedProjection(Matrix4fc frame) {
        float a = (EXTENDED_FAR + EXTENDED_NEAR) / (EXTENDED_FAR - EXTENDED_NEAR);
        float b = -2.0F * EXTENDED_NEAR * EXTENDED_FAR / (EXTENDED_FAR - EXTENDED_NEAR);
        // Perspective depth is a * clipW + b, even for P * cameraEffects.
        return new Matrix4f(frame).m02(a * frame.m03()).m12(a * frame.m13())
                .m22(a * frame.m23()).m32(a * frame.m33() + b);
    }
}
