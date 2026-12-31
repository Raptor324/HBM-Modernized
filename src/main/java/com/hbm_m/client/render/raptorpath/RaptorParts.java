package com.hbm_m.client.render.raptorpath;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.client.render.LegacyAnimator;
import com.hbm_m.client.render.machine.MachineSpecBuilder;
import com.hbm_m.client.render.machine.PartAnimator;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Small helpers for render migration: attach {@link ObjAtlasMesh} parts to Nucleus
 * {@code MachineSpecBuilder.dynamicPart} (state-dependent selection and toggling) without modifying core classes.
 */
//? if forge {
@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
//?} elif neoforge {
/*@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
*///?}
public final class RaptorParts {

    private RaptorParts() {}

    /** Key indicating "do not draw" (empty geometry, no GPU buffer). */
    public static final String NONE = "none";

    /** Static part (rendered up to static view distance). */
    public static <T extends BlockEntity> MachineSpecBuilder<T> mesh(MachineSpecBuilder<T> b, String name, ObjAtlasMesh m) {
        return b.dynamicPart(name, be -> m.quads(), be -> m.cacheKey());
    }

    /** Animated part (rendered only up to animation view distance). */
    public static <T extends BlockEntity> MachineSpecBuilder<T> mesh(MachineSpecBuilder<T> b, String name, PartAnimator<T> anim, ObjAtlasMesh m) {
        return b.dynamicPart(name, anim, be -> m.quads(), be -> m.cacheKey());
    }

    /** Static part with state-selected geometry ({@code null} = hidden). */
    public static <T extends BlockEntity> MachineSpecBuilder<T> select(MachineSpecBuilder<T> b, String name,
                                                                       Function<T, ObjAtlasMesh> sel) {
        return b.dynamicPart(name, be -> quads(sel.apply(be)), be -> key(sel.apply(be)));
    }

    /** Animated part with state-selected geometry ({@code null} = hidden). */
    public static <T extends BlockEntity> MachineSpecBuilder<T> select(MachineSpecBuilder<T> b, String name, PartAnimator<T> anim,
                                                                       Function<T, ObjAtlasMesh> sel) {
        return b.dynamicPart(name, anim, be -> quads(sel.apply(be)), be -> key(sel.apply(be)));
    }

    /** Static part rendered only when {@code cond} holds. */
    public static <T extends BlockEntity> MachineSpecBuilder<T> when(MachineSpecBuilder<T> b, String name, Predicate<T> cond, ObjAtlasMesh m) {
        return select(b, name, be -> cond.test(be) ? m : null);
    }

    /** Animated part rendered only when {@code cond} holds. */
    public static <T extends BlockEntity> MachineSpecBuilder<T> when(MachineSpecBuilder<T> b, String name, PartAnimator<T> anim,
                                                                     Predicate<T> cond, ObjAtlasMesh m) {
        return select(b, name, anim, be -> cond.test(be) ? m : null);
    }

    /**
     * Part that moves intermittently and rests at its exact bind pose (identity animator, e.g., stopped rotor or
     * unpowered engine): rendered as a static part while idle (preserving static view distance) and as an animated
     * part only while moving.
     */
    public static <T extends BlockEntity> MachineSpecBuilder<T> idleStatic(MachineSpecBuilder<T> b, String name, PartAnimator<T> anim,
                                                                         Predicate<T> moving, ObjAtlasMesh m) {
        when(b, name, anim, moving, m);
        return when(b, name + "_idle", moving.negate(), m);
    }

    private static List<net.minecraft.client.renderer.block.model.BakedQuad> quads(@Nullable ObjAtlasMesh m) {
        return m == null ? List.of() : m.quads();
    }

    private static String key(@Nullable ObjAtlasMesh m) {
        return m == null ? NONE : m.cacheKey();
    }

    /** {@code GL11.glRotatef(deg, 0, 1, 0)} in block transform. */
    public static void rotY(LegacyAnimator a, float deg) {
        a.rotate(deg, 0, 1, 0);
    }
}
