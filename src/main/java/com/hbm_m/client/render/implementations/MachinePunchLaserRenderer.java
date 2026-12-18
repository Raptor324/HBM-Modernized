package com.hbm_m.client.render.implementations;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachinePunchLaserBlockEntity;
import com.hbm_m.client.render.machine.MachineRenderers;
import com.hbm_m.client.render.machine.MachineSpecBuilder;

import net.minecraft.client.renderer.LightTexture;

/**
 * PL-5000: Sauggreifer holt Tafeln vom Stapel, Stanzen und Schneiden auf dem Tisch, Entlader holt das Fertigteil ab.
 * Ablauf und Wege stehen in {@link PunchLaserMotion}, der Takt kommt aus
 * {@link MachinePunchLaserBlockEntity#getCycle(float)}.
 */
public final class MachinePunchLaserRenderer {

    public static void register() {
        MachineSpecBuilder<MachinePunchLaserBlockEntity> laser =
            MachineRenderers.machine("punch_laser", ModBlockEntities.PUNCH_LASER_BE.get(), MachinePunchLaserBlockEntity.class)
            .part("Body")
            .part("Laser")
            .part("Ram", (be, pt, t, pose) -> {
                pose.translate(0, PunchLaserMotion.ram(be.getCycle(pt)), 0);
                return true;
            })
            .part("Carriage", (be, pt, t, pose) -> {
                pose.translate(0, 0, PunchLaserMotion.carriageZ(be.getCycle(pt)));
                return true;
            })
            .part("Clamps", (be, pt, t, pose) -> {
                float p = be.getCycle(pt);
                pose.translate(PunchLaserMotion.clampsX(p), 0, PunchLaserMotion.carriageZ(p));
                return true;
            })
            .part("Sheet", (be, pt, t, pose) -> {
                float p = be.getCycle(pt);
                if (!PunchLaserMotion.sheetVisible(p)) return false;
                pose.translate(PunchLaserMotion.sheetX(p), PunchLaserMotion.sheetY(p), PunchLaserMotion.carriageZ(p));
                return true;
            })
            .part("Loader", (be, pt, t, pose) -> {
                pose.translate(PunchLaserMotion.loaderX(be.getCycle(pt)), 0, 0);
                return true;
            })
            .part("LoaderLift", (be, pt, t, pose) -> {
                float p = be.getCycle(pt);
                pose.translate(PunchLaserMotion.loaderX(p), PunchLaserMotion.loaderY(p, sheets(be, false)), 0);
                return true;
            })
            .part("LoaderSheet", (be, pt, t, pose) -> {
                float p = be.getCycle(pt);
                if (!PunchLaserMotion.loaderSheetVisible(p)) return false;
                pose.translate(PunchLaserMotion.loaderX(p), PunchLaserMotion.loaderY(p, sheets(be, false)), 0);
                return true;
            })
            .part("Unloader", (be, pt, t, pose) -> {
                pose.translate(PunchLaserMotion.unloaderX(be.getCycle(pt)), 0, 0);
                return true;
            })
            .lightOverride("Glow", be -> LightTexture.pack(15, 15))
            .part("Glow", (be, pt, t, pose) -> PunchLaserMotion.cutting(be.getCycle(pt)));

        // Blechstapel aus einzelnen Tafeln (Gruppe "LoaderSheet"). Nicht ueber die Skalierung der Gruppe "Stack":
        // die Instanz-Pipeline uebertraegt nur Position und Drehung.
        for (int i = 0; i < PunchLaserMotion.STACK_SHEETS; i++) {
            final int index = i;
            final double y = PunchLaserMotion.STACK_Y + i * PunchLaserMotion.SHEET_THICKNESS - PunchLaserMotion.LOADER_SHEET_Y;
            laser.part("LoaderSheet", "Stack" + i, (be, pt, t, pose) -> {
                if (index >= sheets(be, PunchLaserMotion.sheetTaken(be.getCycle(pt)))) return false;
                pose.translate(0, y, 0);
                return true;
            });
        }

        laser
            .blockTransform((be, animator) -> {
                animator.translate(0.5, 0.0, 0.5);
                switch (ObjBerHelper.facing(be)) {
                    case NORTH -> animator.rotate(180, 0, 1, 0);
                    case EAST -> animator.rotate(90, 0, 1, 0);
                    case WEST -> animator.rotate(270, 0, 1, 0);
                    default -> { } // SOUTH: Modellfront (+Z) zeigt schon nach Sueden
                }
            })
            .itemParts("Body", "Laser", "Ram", "Carriage", "Clamps", "Sheet", "Loader", "LoaderLift", "Stack", "Unloader")
            .viewDistance(128)
            .register();
    }

    private static int sheets(MachinePunchLaserBlockEntity be, boolean oneTaken) {
        return PunchLaserMotion.sheets(be.getInputCount() - (oneTaken ? 1 : 0), be.getInputMax());
    }

    private MachinePunchLaserRenderer() {}
}
