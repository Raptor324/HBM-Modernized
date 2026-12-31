package com.hbm_m.client.render.implementations;

/**
 * PL-5000 motion schedule over one cycle {@code p} in [0, 1] (0 = rest pose). Pure numeric
 * kinematics in block units relative to model rest positions (+X = unloader side).
 *
 * <p>Sequence: suction loader drops onto stack, lifts a sheet, places it onto left table wing;
 * clamps pull it under the head for punching/cutting, push it to right wing, and unloader drops
 * it into the output bin.</p>
 */
final class PunchLaserMotion {

    /** Sheet count in a full stack, single-sheet thickness, and stack bottom Y in model space. */
    static final int STACK_SHEETS = 9;
    static final double SHEET_THICKNESS = 1 / 16.0;
    static final double STACK_Y = 0.125;
    /** Bottom Y of the sheet held by the suction loader ("LoaderSheet") in model space. */
    static final double LOADER_SHEET_Y = 1.3125;

    private static final double LOADER_TRAVEL = 2.625;   // Stack -> left table wing
    private static final double SHEET_IN = -2.875;       // Work position -> left table wing
    private static final double SHEET_OUT = 3.25;        // Work position -> right table wing
    private static final double UNLOADER_TRAVEL = 2.6;
    private static final double DROP = -0.1875;          // Table height -> bin top edge

    // Cycle phase timestamps
    private static final double GRAB = 0.08, LIFTED = 0.16, OVER_TABLE = 0.28, RELEASE = 0.32, CLEAR = 0.36;
    private static final double WORK_START = 0.45, WORK_END = 0.77, AT_OUT = 0.86, PICKED = 0.89, HOME = 0.97;
    private static final int STROKES = 6;

    /** Visual sheet count in the stack for {@code count} of {@code max} items (at least 1 when non-empty). */
    static int sheets(int count, int max) {
        if (count <= 0 || max <= 0) return 0;
        return Math.min(STACK_SHEETS, (count * STACK_SHEETS + max - 1) / max);
    }

    /** Once grabbed, the sheet currently being processed is removed from the stack. */
    static boolean sheetTaken(double p) { return p >= GRAB; }

    static double loaderX(double p) {
        return LOADER_TRAVEL * (ramp(p, LIFTED, OVER_TABLE) - ramp(p, CLEAR, 0.50));
    }

    /** @param sheets sheet count in the stack before grabbing */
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

    /** Transverse carriage motion: oscillates sheet beneath the tool head. */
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

    /** Smoothstep ramp: 0 before {@code from}, 1 from {@code to} onward. */
    private static double ramp(double p, double from, double to) {
        double q = clamp((p - from) / (to - from));
        return q * q * (3 - 2 * q);
    }

    private static double clamp(double v) { return v < 0 ? 0 : Math.min(v, 1); }

    private PunchLaserMotion() {}
}
