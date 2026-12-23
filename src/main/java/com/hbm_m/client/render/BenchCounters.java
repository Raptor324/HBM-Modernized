package com.hbm_m.client.render;

/**
 * Laufende Zähler für Mess- und Diagnoseläufe (NucleusBenchHook auf 26.x). Nur einfache Inkremente auf dem
 * Render-Thread; kostet praktisch nichts und wird nie zurückgesetzt (der Mess-Hook bildet Differenzen).
 */
public final class BenchCounters {
    private BenchCounters() {}

    /** Aufrufe von AbstractPartBasedRenderer.render. */
    public static long berRender;
    /** ... davon verworfen: BE nicht live im Client-Level. */
    public static long notLive;
    /** ... davon verworfen: Frustum. */
    public static long frustum;
    /** ... davon verworfen: kein Modell. */
    public static long noModel;
    /** Maschinen durch Okklusion/Distanz verworfen. */
    public static long culled;
    /** Maschinen, die bis zu den Teilen kamen. */
    public static long rendered;
    /** Bauteile über den Vanilla-Sofortpfad. */
    public static long immediateParts;
    /** Bauteile über das 26.x-Instancing. */
    public static long instancedParts;
    /** Maschinen, die komplett aus der gemerkten Aufnahme kamen (kein BER-Aufruf). */
    public static long replayed;
    /** Maschinen, bei denen nur die ruhenden Teile aus der Aufnahme kamen. */
    public static long replayedPartly;

    public static long[] snapshot() {
        return new long[] {berRender, notLive, frustum, noModel, culled, rendered, immediateParts, instancedParts,
                replayed, replayedPartly};
    }

    public static final String[] NAMES = {"render", "notLive", "frustum", "noModel", "culled", "rendered",
            "immParts", "instParts", "replay", "replayPartly"};
}
