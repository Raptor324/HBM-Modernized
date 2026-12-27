package com.hbm_m.client.overlay;

import java.util.Set;

import com.hbm_m.lib.RefStrings;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.fml.common.Mod;
//?} elif neoforge {
/*import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
*///?}

/**
 * Client-side filming mode: hides all gameplay HUD layers (hotbar, status bars, crosshair,
 * potion icons, chat, mod HUDs) while keeping first-person hands/items, vignette, spyglass,
 * helmet/gas-mask/thermal/radiation/nuclear-flash overlays and optical weapon scopes.
 */
//? if forge {
@Mod.EventBusSubscriber(modid = RefStrings.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
//?} elif neoforge {
/*@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
*///?}
public final class FilmingMode {

    private FilmingMode() {}

    private static boolean active = false;

    private static final Set<String> ALLOWED_MINECRAFT_LAYERS = Set.of(
            // Forge 1.20.1 VanillaGuiOverlay IDs
            "vignette",
            "spyglass",
            "helmet",
            "frostbite",
            "portal",
            "sleep_fade",
            // NeoForge 1.21.1+ / 26.3 VanillaGuiLayers IDs
            "camera_overlays",
            "sleep_overlay"
    );

    private static final Set<String> ALLOWED_HBM_LAYERS = Set.of(
            "gas_mask_overlay",
            "thermal_overlay",
            "radiation_pixels",
            "nuclear_flash"
    );

    public static boolean isActive() {
        return active;
    }

    public static void toggle() {
        active = !active;
    }

    public static void setActive(boolean value) {
        active = value;
    }

    /**
     * Returns true if the given GUI overlay/layer represents a camera, eye, or optical scope
     * effect that should remain visible in filming mode.
     */
    public static boolean isAllowedLayer(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        String ns = id.getNamespace();
        String path = id.getPath();
        if ("minecraft".equals(ns)) {
            return ALLOWED_MINECRAFT_LAYERS.contains(path);
        }
        if (RefStrings.MODID.equals(ns)) {
            return ALLOWED_HBM_LAYERS.contains(path);
        }
        // Third-party optical scope / visor / vignette overlays (exclude generic HUD & crosshairs)
        if (path.contains("hud") || path.contains("crosshair")) {
            return false;
        }
        return path.contains("scope")
                || path.contains("optic")
                || path.contains("spyglass")
                || path.contains("vignette")
                || path.contains("visor")
                || path.contains("gas_mask")
                || path.contains("gasmask")
                || path.contains("night_vision")
                || path.contains("nvg");
    }

    // Runs at NORMAL priority (after GunClientEventsForge at HIGH so GunHud.renderScope draws
    // before HOTBAR is canceled, and before vanilla/mod overlays render).
    //? if forge {
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onRenderGuiOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (!active) {
            return;
        }
        if (!isAllowedLayer(event.getOverlay().id())) {
            event.setCanceled(true);
        }
    }
    //?} elif neoforge {
    /*@SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        if (!active) {
            return;
        }
        if (!isAllowedLayer(event.getName())) {
            event.setCanceled(true);
        }
    }
    *///?}
}
