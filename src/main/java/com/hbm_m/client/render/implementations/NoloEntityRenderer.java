package com.hbm_m.client.render.implementations;

import com.hbm_m.main.MainRegistry;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FoxRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Fox;

@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
public class NoloEntityRenderer extends FoxRenderer {

    private static final ResourceLocation NOLO_TEXTURE = ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/entity/nolo.png");

    public NoloEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    //? if <26.1 {
    @Override
    public ResourceLocation getTextureLocation(Fox fox) {
        return NOLO_TEXTURE;
    }
    //?} else {
    /*@Override
    public ResourceLocation getTextureLocation(net.minecraft.client.renderer.entity.state.FoxRenderState state) {
        return NOLO_TEXTURE;
    }
    *///?}
}
