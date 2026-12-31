package com.hbm_m.platform.legacy;

import com.hbm_m.lib.RefStrings;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;

/**
 * [26.x] Registry keys for places where 26.x requires a {@link ResourceKey} instead of a name
 * (e.g. {@code EntityType.Builder.build}). Rule {@code mc26_entity_build}.
 */
public final class RegIds {

    private RegIds() {}

    /** Legacy: {@code build("name")} or {@code build("hbm_m:name")}. */
    public static ResourceKey<EntityType<?>> entity(String name) {
        ResourceLocation id = name.indexOf(':') >= 0 ? ResourceLocation.parse(name) : ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, name);
        return ResourceKey.create(Registries.ENTITY_TYPE, id);
    }
}
