package com.hbm_m.client.compat.dh;

import com.hbm_m.client.render.far.LongRangeSpace;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

@OnlyIn(Dist.CLIENT)
public final class DhClientCompat {
    private DhClientCompat() {}

    public static float extendedNear() { return LongRangeSpace.extendedNear(); }
    public static float extendedFar() { return LongRangeSpace.extendedFar(); }

    /** Keep the frame's X, Y and W exactly, including view bob, zoom and roll. */
    public static Matrix4f extendedProjection(Matrix4fc frame) {
        return LongRangeSpace.extendedProjection(frame);
    }
}
