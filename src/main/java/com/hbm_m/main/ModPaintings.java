package com.hbm_m.main;

/**
 * Painting variants. Data-driven since 1.21 ({@code data/hbm_m/painting_variant/*.json}), still a built-in
 * registry in 1.20.1 - without registering them here, the {@code minecraft:placeable} tag fails there
 * ("missing following references: hbm_m:bober1").
 * Sizes as in the JSON (blocks) times 16 pixels.
 */
public final class ModPaintings {

    private ModPaintings() {}

    //? if < 1.21.1 {
    public static final dev.architectury.registry.registries.DeferredRegister<net.minecraft.world.entity.decoration.PaintingVariant> PAINTINGS =
            dev.architectury.registry.registries.DeferredRegister.create(com.hbm_m.lib.RefStrings.MODID, net.minecraft.core.registries.Registries.PAINTING_VARIANT);

    public static final dev.architectury.registry.registries.RegistrySupplier<net.minecraft.world.entity.decoration.PaintingVariant> BOBER1 =
            PAINTINGS.register("bober1", () -> new net.minecraft.world.entity.decoration.PaintingVariant(3 * 16, 2 * 16));
    //?}

    public static void init() {
        //? if < 1.21.1 {
        PAINTINGS.register();
        //?}
    }
}
