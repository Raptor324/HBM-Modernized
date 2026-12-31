package com.hbm_m.client.render.mob;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.lib.RefStrings;

import net.minecraft.client.renderer.entity.ChickenRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Chicken;

/** 1:1 port of {@code RenderDuck}: chicken model with duck texture. */
public class DuckRenderer extends ChickenRenderer {

    public static final ResourceLocation DUCC = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/entity/duck.png");

    public DuckRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    //? if <26.1 {
    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull Chicken entity) {
        return DUCC;
    }
    //?} else {
    /*// [26.x] Vanilla renderers operate on RenderState.
    @Override
    public ResourceLocation getTextureLocation(net.minecraft.client.renderer.entity.state.ChickenRenderState state) {
        return DUCC;
    }
    *///?}
}
