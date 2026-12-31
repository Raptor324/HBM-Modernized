package com.hbm_m.block.machines;

import net.minecraft.util.StringRepresentable;

public enum PipeRenderShape implements StringRepresentable {
    ISOLATED("isolated"),
    THROUGH_X("through_x"),
    THROUGH_Y("through_y"),
    THROUGH_Z("through_z"),
    COMPLEX("complex");

    private final String serializedName;

    PipeRenderShape(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }


    public static PipeRenderShape fromConnections(boolean north, boolean south, boolean east, boolean west, boolean up, boolean down) {
        int mask = (east ? 32 : 0) + (west ? 16 : 0) + (up ? 8 : 0) + (down ? 4 : 0) + (south ? 2 : 0) + (north ? 1 : 0);
        if (mask == 0) {
            return ISOLATED;
        }
        // 1:1 RenderTestPipe.renderWorldBlock: the straight through_* model (both opposing
        // arms) is drawn for a double connection OR a SINGLE connection on that axis
        // (masks 0b100000/0b010000, 0b001000/0b000100, 0b000010/0b000001). A single arm
        // alone looks like a half-block stub — the original never draws that.
        // Only mixed multi-axis connections fall to COMPLEX (arms + corner octants).
        if (mask == 0b110000 || mask == 0b100000 || mask == 0b010000) { // east and/or west (48, 32, 16)
            return THROUGH_X;
        }
        if (mask == 0b001100 || mask == 0b001000 || mask == 0b000100) { // up and/or down (12, 8, 4)
            return THROUGH_Y;
        }
        if (mask == 0b000011 || mask == 0b000010 || mask == 0b000001) { // north and/or south (3, 2, 1)
            return THROUGH_Z;
        }
        return COMPLEX;
    }
}
