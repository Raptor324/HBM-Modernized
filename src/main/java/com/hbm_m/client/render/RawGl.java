package com.hbm_m.client.render;

/**
 * Darf hier roh in OpenGL gerufen werden?
 *
 * <p>Bis 1.21.x immer. Auf 26.x rendert Minecraft ueber renderpearl, das neben OpenGL auch Vulkan kann; dort gibt es
 * keinen GL-Kontext, und jeder direkte {@code GL11}/{@code GlStateManager}-Aufruf stuerzt ab oder wirft. Alle
 * Nebenpaesse mit rohem GL (Lichtkegel, Partikel-Zustand, Shader-Resync, Waffen-Tiefenbereich) fragen deshalb hier
 * nach und lassen den GL-Teil unter Vulkan weg.
 */
public final class RawGl {

    private RawGl() {}

    public static boolean allowed() {
        //? if >=26.1 {
        /*return com.hbm_m.platform.legacy.client.LegacyRenderSystem.isOpenGl();
        *///?} else {
        return true;
        //?}
    }
}
