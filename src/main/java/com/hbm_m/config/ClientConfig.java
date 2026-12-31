package com.hbm_m.config;

/**
 * 1:1 {@code com.hbm.config.ClientConfig} (hbmClient.json), except what is already in {@link ModClothConfig}
 * (GUN_*, RENDER_REEDS, RENDER_REBAR_*, TOOL_HUD_INDICATOR_*). Statically bound to {@code ConfigSchema},
 * so it ends up in client.json and the config menu. NEI_HIDE_SECRETS and SHOW_BLOCK_META_OVERLAY are omitted.
 */
public final class ClientConfig {

    private ClientConfig() { }

    public static int geigerOffsetHorizontal = 0;
    public static int geigerOffsetVertical = 0;
    public static int infoOffsetHorizontal = 0;
    public static int infoOffsetVertical = 0;
    /** 0 = top left, 1 = top right, 2 = right of crosshair, 3 = left of crosshair. */
    public static int infoPosition = 0;
    public static boolean itemTooltipShowOredict = true;
    /** Custom-Nuke-Tooltip (TileEntityNukeCustom.entries), siehe ClientModEvents.handleItemTooltip. */
    public static boolean itemTooltipShowCustomNuke = true;
    /** DODD RBMK diagnostics; like in the original, gates the entire look-overlay hook (BlockLookOverlayHud, RBMKDiagnosticOverlay). */
    public static boolean doddRbmkDiagnostic = true;
    public static boolean renderCableHang = true;
    public static boolean nukeHudFlash = true;
    public static boolean nukeHudShake = true;
    public static boolean coolingTowerParticles = true;
    public static int renderHeliostatBeamLimit = 250;
    public static boolean badgesHud = true;
}
