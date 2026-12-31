package com.hbm_m.platform.recipe;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;

/**
 * Registry context of the currently running recipe decode.
 *
 * <p>Starting in 26.x, recipes are a datapack registry: tags/items must be resolved via the {@link RegistryOps}
 * of the loading process (where item tags are already loaded; {@code BuiltInRegistries.ITEM} has not bound them
 * at that point yet). {@link PlatformRecipeSerializer} stores the ops here so the old {@code readJson} parsers
 * ({@link RecipeHooks}, {@code IngredientCompat}) can use them without signature changes.
 */
public final class RecipeParseContext {

    private static final ThreadLocal<RegistryOps<JsonElement>> CURRENT = new ThreadLocal<>();

    private RecipeParseContext() {}

    /** Sets the context from the decoder ops; returns the previous value for {@link #restore}. */
    public static RegistryOps<JsonElement> push(DynamicOps<?> ops) {
        RegistryOps<JsonElement> previous = CURRENT.get();
        //? if >= 1.21.1 {
        /*if (ops instanceof RegistryOps<?> registryOps) {
            CURRENT.set(registryOps.withParent(JsonOps.INSTANCE));
        } else {
            CURRENT.remove();
        }
        *///?} else {
        // 1.20.1: RegistryOps#withParent does not exist; push() is not called there either.
        CURRENT.remove();
        //?}
        return previous;
    }

    public static void restore(RegistryOps<JsonElement> previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    /** Ops for JSON codecs: with registry context, otherwise plain {@link JsonOps}. */
    public static DynamicOps<JsonElement> jsonOps() {
        RegistryOps<JsonElement> ops = CURRENT.get();
        return ops != null ? ops : JsonOps.INSTANCE;
    }

    public static RegistryOps<JsonElement> current() {
        return CURRENT.get();
    }
}
