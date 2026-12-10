package com.hbm_m.client.render.implementations;

import org.joml.Vector3f;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachinePunchLaserBlockEntity;
import com.hbm_m.client.render.machine.MachineRenderers;

/**
 * PL-5000: Belader (Sauggreifer) holt eine Tafel vom Stapel und legt sie auf den Tisch, die Koordinatenfuehrung
 * schiebt das Blech unter dem Kopf hin und her, der Stoessel stanzt, der Laserkopf leuchtet; danach holt der
 * Greifarm rechts das Fertigteil ab. Takt aus {@link MachinePunchLaserBlockEntity#getAnim(float)} (Client-Ticks).
 */
public final class MachinePunchLaserRenderer {

    /** Ticks fuer einen Greiferzyklus (Belader -> Tisch -> zurueck, dann Entladung). */
    private static final float CYCLE = 80F;

    public static void register() {
        MachineRenderers.machine("punch_laser", ModBlockEntities.PUNCH_LASER_BE.get(), MachinePunchLaserBlockEntity.class)
            .part("Body")
            .part("Laser")
            .translatingPart("Ram", new Vector3f(0, 1, 0), (be, pt) -> ram(be.getAnim(pt)))
            .translatingPart("Carriage", new Vector3f(0, 0, 1), (be, pt) -> carriage(be.getAnim(pt)))
            .translatingPart("Clamps", new Vector3f(0, 0, 1), (be, pt) -> carriage(be.getAnim(pt)))
            .translatingPart("Sheet", new Vector3f(0, 0, 1), (be, pt) -> carriage(be.getAnim(pt)))
            .translatingPart("Loader", new Vector3f(1, 0, 0), (be, pt) -> 2.4 * travel(be.getAnim(pt) / CYCLE, 0F))
            .translatingPart("Unloader", new Vector3f(-1, 0, 0), (be, pt) -> 2.6 * travel(be.getAnim(pt) / CYCLE, 0.5F))
            .conditionalPart("Glow", be -> be.working)
            .lightOverride("Glow", be -> be.working ? net.minecraft.client.renderer.LightTexture.pack(15, 15) : -1)
            .blockTransform((be, animator) -> {
                animator.translate(0.5, 0.0, 0.5);
                switch (ObjBerHelper.facing(be)) {
                    case NORTH -> animator.rotate(180, 0, 1, 0);
                    case EAST -> animator.rotate(90, 0, 1, 0);
                    case WEST -> animator.rotate(270, 0, 1, 0);
                    default -> { } // SOUTH: Modellfront (+Z) zeigt schon nach Sueden
                }
            })
            .itemParts("Body", "Laser", "Ram", "Carriage", "Clamps", "Sheet", "Loader", "Unloader")
            .viewDistance(128)
            .register();
    }

    /** Stoessel: kurzer Hub nach unten im Stanztakt. */
    private static double ram(float t) {
        double s = Math.sin(t * Math.PI * 2 / 8.0);
        return s > 0 ? -0.12 * s * s : 0;
    }

    /** Koordinatenfuehrung: Blech pendelt unter dem Werkzeugkopf. */
    private static double carriage(float t) {
        return 0.3 * Math.sin(t * Math.PI * 2 / 40.0);
    }

    /** Hin- und Rueckfahrt eines Greifers innerhalb seiner Zyklushaelfte (0 = Ruhelage, 1 = am Tisch). */
    private static double travel(float cycles, float offset) {
        double p = cycles - Math.floor(cycles) - offset;
        if (p < 0 || p >= 0.5) return 0;
        double q = p < 0.25 ? p / 0.25 : (0.5 - p) / 0.25;
        return q * q * (3 - 2 * q);
    }

    private MachinePunchLaserRenderer() {}
}
