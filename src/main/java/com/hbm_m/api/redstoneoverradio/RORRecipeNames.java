package com.hbm_m.api.redstoneoverradio;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;

/**
 * Recipe names for radio values ({@code VAL:recipe}) and radio commands ({@code FUN:setrecipe!name}).
 * <p>
 * In the original, recipe names are plain strings without colons ({@code GenericRecipe.getInternalName}).
 * In the port, they are recipe IDs ({@code hbm_m:path}); however, the colon is also the parameter separator
 * ({@link IRORInteractive#PARAM_SEPARATOR}). Therefore: own recipes are reported and accepted without
 * namespace, external ones with namespace - and split parameters are reassembled.
 */
public final class RORRecipeNames {

    private static final String NAMESPACE = com.hbm_m.lib.RefStrings.MODID;

    private RORRecipeNames() { }

    /** Original {@code getRecipeName()}: without a recipe, {@code "null"}. */
    public static String name(@Nullable ResourceLocation id) {
        if (id == null) return "null";
        return NAMESPACE.equals(id.getNamespace()) ? id.getPath() : id.toString();
    }

    /** Recipe ID from command parameters; {@code null} for empty or invalid names. */
    @Nullable
    public static ResourceLocation parse(String[] params) {
        if (params == null || params.length == 0) return null;
        String joined = String.join(IRORInteractive.PARAM_SEPARATOR, params);
        if (joined.isEmpty() || "null".equals(joined)) return null;
        return joined.contains(":") ? ResourceLocation.tryParse(joined) : ResourceLocation.tryParse(NAMESPACE + ":" + joined);
    }
}
