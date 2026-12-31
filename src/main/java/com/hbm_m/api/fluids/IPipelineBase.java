package com.hbm_m.api.fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * Port interface for {@code com.hbm.tileentity.network.TileEntityPipelineBase} (pipeline anchors connected
 * via overhead lines using the wrench). The anchor blocks themselves ({@code pipe_anchor}) arrive in the
 * block pass; the wrench already operates against this interface.
 */
public interface IPipelineBase {

    enum ConnectionType { SMALL }

    /** Original {@code TileEntityPipelineBase.NetworkType}: anchors of different networks cannot be connected. */
    enum NetworkType { FLUID, EXHAUST, PNEUMATIC }

    default NetworkType getNetworkType() { return NetworkType.FLUID; }

    /** Connected target anchors (for the renderer). */
    java.util.List<BlockPos> getConnected();

    ConnectionType getConnectionType();
    Vec3 getMountPos();
    double getMaxPipeLength();
    Fluid getPipelineFluid();
    void setPipelineFluid(Fluid fluid);
    BlockPos getPipelinePos();
    void addConnection(BlockPos pos);

    default Vec3 getConnectionPoint() {
        BlockPos p = getPipelinePos();
        return getMountPos().add(p.getX(), p.getY(), p.getZ());
    }

    /**
     * Returns a status code based on the operation.<br>
     * 0: Connected<br>
     * 1: Connections are incompatible<br>
     * 2: Both parties are the same block<br>
     * 3: Connection length exceeds maximum<br>
     * 4: Pipeline fluid types do not match
     */
    static int canConnect(IPipelineBase first, IPipelineBase second) {

        if (first.getNetworkType() != second.getNetworkType()) return 1;
        if (first.getConnectionType() != second.getConnectionType()) return 1;
        if (first == second) return 2;

        // connect with NONE type anchors
        Fluid none = net.minecraft.world.level.material.Fluids.EMPTY;
        if (first.getPipelineFluid() == none && second.getPipelineFluid() != first.getPipelineFluid()) first.setPipelineFluid(second.getPipelineFluid());
        if (second.getPipelineFluid() == none && first.getPipelineFluid() != second.getPipelineFluid()) second.setPipelineFluid(first.getPipelineFluid());

        if (first.getPipelineFluid() != second.getPipelineFluid()) return 4;

        double len = Math.min(first.getMaxPipeLength(), second.getMaxPipeLength());

        Vec3 delta = second.getConnectionPoint().subtract(first.getConnectionPoint());

        return len >= delta.length() ? 0 : 3;
    }
}
