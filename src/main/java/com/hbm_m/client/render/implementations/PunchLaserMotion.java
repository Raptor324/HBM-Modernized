package com.hbm_m.client.render.implementations;

/**
 * Bewegungsablauf der PL-5000 ueber einen Durchgang, {@code p} = 0..1 (0 = alles in Ruhelage). Nur Zahlen, kein
 * Minecraft: alle Wege in Bloecken relativ zur Ruhelage im Modell, Achsen wie im Modell (+X = Entladeseite).
 *
 * <p>Ablauf: Sauger senkt sich auf den Stapel, hebt eine Tafel ab, legt sie auf den linken Tischfluegel; die Pratzen
 * ziehen sie unter den Kopf, es wird gestanzt und geschnitten, dann auf den rechten Fluegel geschoben, wo der Entlader
 * sie holt und in die Kiste fallen laesst.</p>
 */
final class PunchLaserMotion {

    /** Tafeln im vollen Stapel, Dicke einer Tafel und Unterkante des Stapels im Modell. */
    static final int STACK_SHEETS = 9;
    static final double SHEET_THICKNESS = 1 / 16.0;
    static final double STACK_Y = 0.125;
    /** Unterkante der Tafel am Sauger ("LoaderSheet") im Modell. */
    static final double LOADER_SHEET_Y = 1.3125;

    private static final double LOADER_TRAVEL = 2.625;   // Stapel -> linker Tischfluegel
    private static final double SHEET_IN = -2.875;       // Arbeitsstellung -> linker Tischfluegel
    private static final double SHEET_OUT = 3.25;        // Arbeitsstellung -> rechter Tischfluegel
    private static final double UNLOADER_TRAVEL = 2.6;
    private static final double DROP = -0.1875;          // Tischhoehe -> Oberkante der Kiste

    // Zeitpunkte im Durchgang
    private static final double GRAB = 0.08, LIFTED = 0.16, OVER_TABLE = 0.28, RELEASE = 0.32, CLEAR = 0.36;
    private static final double WORK_START = 0.45, WORK_END = 0.77, AT_OUT = 0.86, PICKED = 0.89, HOME = 0.97;
    private static final int STROKES = 6;

    /** Tafeln im Stapel bei {@code count} von {@code max} Blechen; ab einem Blech liegt mindestens eine Tafel da. */
    static int sheets(int count, int max) {
        if (count <= 0 || max <= 0) return 0;
        return Math.min(STACK_SHEETS, (count * STACK_SHEETS + max - 1) / max);
    }

    /** Ab dem Greifen fehlt das Blech, das gerade verarbeitet wird, auf dem Stapel. */
    static boolean sheetTaken(double p) { return p >= GRAB; }

    static double loaderX(double p) {
        return LOADER_TRAVEL * (ramp(p, LIFTED, OVER_TABLE) - ramp(p, CLEAR, 0.50));
    }

    /** @param sheets Tafeln im Stapel vor dem Greifen */
    static double loaderY(double p, int sheets) {
        if (p < LIFTED) {
            double depth = 1.25 - Math.max(1, sheets) * SHEET_THICKNESS;
            return -depth * (p < GRAB ? ramp(p, 0, GRAB) : 1 - ramp(p, GRAB, LIFTED));
        }
        return -0.25 * (ramp(p, OVER_TABLE, RELEASE) - ramp(p, RELEASE, CLEAR));
    }

    static boolean loaderSheetVisible(double p) { return p >= GRAB && p < RELEASE; }

    static boolean sheetVisible(double p) { return p >= RELEASE; }

    static double sheetX(double p) {
        return SHEET_IN * (1 - ramp(p, CLEAR, WORK_START)) + workX(p)
                + SHEET_OUT * ramp(p, WORK_END, AT_OUT)
                + UNLOADER_TRAVEL * ramp(p, PICKED, HOME);
    }

    static double sheetY(double p) {
        double q = clamp((p - HOME) / (1 - HOME));
        return DROP * q * q;
    }

    static double clampsX(double p) {
        return SHEET_IN * (ramp(p, 0.20, RELEASE) - ramp(p, CLEAR, WORK_START)) + workX(p)
                + SHEET_OUT * (ramp(p, WORK_END, AT_OUT) - ramp(p, PICKED, HOME));
    }

    /** Koordinatenfuehrung quer: Blech pendelt unter dem Werkzeugkopf. */
    static double carriageZ(double p) {
        return 0.3 * Math.sin(work(p) * Math.PI * 4);
    }

    private static double workX(double p) {
        return 0.35 * Math.sin(work(p) * Math.PI * 2);
    }

    static double ram(double p) {
        double s = Math.sin(work(p) * Math.PI * 2 * STROKES);
        return s > 0 ? -0.12 * s * s : 0;
    }

    static boolean cutting(double p) { return p >= WORK_START && p < WORK_END; }

    static double unloaderX(double p) {
        return UNLOADER_TRAVEL * (ramp(p, PICKED, HOME) - ramp(p, WORK_END, AT_OUT));
    }

    private static double work(double p) { return clamp((p - WORK_START) / (WORK_END - WORK_START)); }

    /** 0 vor {@code from}, 1 ab {@code to}, dazwischen weich an- und auslaufend. */
    private static double ramp(double p, double from, double to) {
        double q = clamp((p - from) / (to - from));
        return q * q * (3 - 2 * q);
    }

    private static double clamp(double v) { return v < 0 ? 0 : Math.min(v, 1); }

    private PunchLaserMotion() {}
}
