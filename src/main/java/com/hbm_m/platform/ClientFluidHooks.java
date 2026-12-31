package com.hbm_m.platform;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Клиентские мосты для рендера жидкостей (IClientFluidTypeExtensions).
 *
 * <p>ТОЛЬКО КЛИЕНТ — вызывается из BER. Тела единые: пакеты
 * {@code IClientFluidTypeExtensions} и {@code FluidStack} переписываются
 * автозаменой {@code !loader_packages} при neoforge-prepare.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientFluidHooks {

    private ClientFluidHooks() {
    }

    /**
     * Спрайт "still" текстуры жидкости из атласа блоков.
     *
     * @param fluid  жидкость
     * @param amount количество (мб) — влияет только на выбор still/flowing-логики лоадера
     * @return спрайт или null, если у жидкости нет still-текстуры
     */
    @org.jetbrains.annotations.Nullable
    public static TextureAtlasSprite stillSprite(Fluid fluid, int amount) {
        // Вызывается из BER каждый кадр: без FluidStack-аллокации — перегрузка со стеком
        // в обоих лоадерах лишь дефолт-делегирует к безаргументной, а наши жидкости её не переопределяют.
        //? if <26.1 {
        net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions ext =
                net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(fluid);
        ResourceLocation stillTexture = ext.getStillTexture();
        if (stillTexture == null) return null;
        return net.minecraft.client.Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(stillTexture);
        //?} else {
        /*// 26.x: Texturen und Tönung stehen im gebackenen FluidModel (statt in IClientFluidTypeExtensions).
        net.minecraft.client.renderer.block.FluidModel model = fluidModel(fluid);
        return model == null || model.stillMaterial() == null ? null : model.stillMaterial().sprite();
        *///?}
    }

    //? if >=26.1 {
    /*@org.jetbrains.annotations.Nullable
    private static net.minecraft.client.renderer.block.FluidModel fluidModel(Fluid fluid) {
        return net.minecraft.client.Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
    }
    *///?}

    /**
     * Tint жидкости (ARGB) для данного объёма.
     */
    public static int tint(Fluid fluid, int amount) {
        //? if <26.1 {
        net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions ext =
                net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(fluid);
        return ext.getTintColor();
        //?} else {
        /*net.minecraft.client.renderer.block.FluidModel model = fluidModel(fluid);
        if (model == null || model.fluidTintSource() == null) return 0xFFFFFFFF;
        return model.fluidTintSource().color(fluid.defaultFluidState());
        *///?}
    }

    /**
     * Обёртка спрайта в Material атласа блоков (для ретекстура квадов).
     */
    public static Material blockMaterial(ResourceLocation texture) {
        return new Material(InventoryMenu.BLOCK_ATLAS, texture);
    }
}
