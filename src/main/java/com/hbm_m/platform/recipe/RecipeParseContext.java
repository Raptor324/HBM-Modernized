package com.hbm_m.platform.recipe;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;

/**
 * Registry-Kontext des gerade laufenden Rezept-Decodes.
 *
 * <p>Ab 26.x sind Rezepte eine Datapack-Registry: Tags/Items muessen ueber die {@link RegistryOps} des
 * Ladevorgangs aufgeloest werden (dort sind die Item-Tags schon geladen, {@code BuiltInRegistries.ITEM} hat sie
 * zu diesem Zeitpunkt noch nicht gebunden). {@link PlatformRecipeSerializer} legt die Ops hier ab, damit die
 * alten {@code readJson}-Parser ({@link RecipeHooks}, {@code IngredientCompat}) sie ohne Signaturaenderung nutzen.
 */
public final class RecipeParseContext {

    private static final ThreadLocal<RegistryOps<JsonElement>> CURRENT = new ThreadLocal<>();

    private RecipeParseContext() {}

    /** Setzt den Kontext aus den Decoder-Ops; liefert den vorherigen Wert fuer {@link #restore}. */
    public static RegistryOps<JsonElement> push(DynamicOps<?> ops) {
        RegistryOps<JsonElement> previous = CURRENT.get();
        //? if >= 1.21.1 {
        /*if (ops instanceof RegistryOps<?> registryOps) {
            CURRENT.set(registryOps.withParent(JsonOps.INSTANCE));
        } else {
            CURRENT.remove();
        }
        *///?} else {
        // 1.20.1: RegistryOps#withParent gibt es nicht; push() wird dort auch nicht aufgerufen.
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

    /** Ops fuer JSON-Codecs: mit Registry-Kontext, sonst plain {@link JsonOps}. */
    public static DynamicOps<JsonElement> jsonOps() {
        RegistryOps<JsonElement> ops = CURRENT.get();
        return ops != null ? ops : JsonOps.INSTANCE;
    }

    public static RegistryOps<JsonElement> current() {
        return CURRENT.get();
    }
}
