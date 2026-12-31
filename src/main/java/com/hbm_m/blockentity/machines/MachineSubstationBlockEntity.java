package com.hbm_m.blockentity.machines;

import com.hbm_m.api.energy.Nodespace;
import com.hbm_m.api.network.NodeDirPos;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.network.PylonBaseBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 1:1 {@code TileEntitySubstation} (1.7.10): substation as a pylon (QUAD, 20 m), four cable mounts at 5.25 m height
 * perpendicular to the facing direction. The node occupies the core and the four corner ports ({@code makeExtra}) and connects
 * outward via the eight edge positions.
 */
public class MachineSubstationBlockEntity extends PylonBaseBlockEntity {

    public MachineSubstationBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUBSTATION_BE.get(), pos, state);
    }

    @Override
    public ConnectionType getConnectionType() {
        return ConnectionType.QUAD;
    }

    @Override
    public Vec3[] getMountPos() {
        double topOff = 5.25;
        // Vec3(1,0,0); for metadata 4/5 rotateAroundY(PI/2) -> (0,0,-1)
        Direction dir = getBlockState().hasProperty(HorizontalDirectionalBlock.FACING)
                ? getBlockState().getValue(HorizontalDirectionalBlock.FACING) : Direction.NORTH;
        double vx = 1, vz = 0;
        if (dir == Direction.WEST || dir == Direction.EAST) {
            vx = 0;
            vz = -1;
        }
        return new Vec3[] {
                new Vec3(0.5 + vx * 0.5, topOff, 0.5 + vz * 0.5),
                new Vec3(0.5 + vx * 1.5, topOff, 0.5 + vz * 1.5),
                new Vec3(0.5 - vx * 0.5, topOff, 0.5 - vz * 0.5),
                new Vec3(0.5 - vx * 1.5, topOff, 0.5 - vz * 1.5),
        };
    }

    @Override
    public Vec3 getConnectionPoint() {
        BlockPos p = getBlockPos();
        return new Vec3(p.getX() + 0.5, p.getY() + 5.25, p.getZ() + 0.5);
    }

    @Override
    public double getMaxWireLength() {
        return 20;
    }

    @Override
    protected void addExtraConnections(Nodespace.PowerNode node, BlockPos pos) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        node.positions.add(new BlockPos(x + 1, y, z + 1));
        node.positions.add(new BlockPos(x + 1, y, z - 1));
        node.positions.add(new BlockPos(x - 1, y, z + 1));
        node.positions.add(new BlockPos(x - 1, y, z - 1));
        node.addConnection(new NodeDirPos(x + 2, y, z - 1, Direction.EAST));
        node.addConnection(new NodeDirPos(x + 2, y, z + 1, Direction.EAST));
        node.addConnection(new NodeDirPos(x - 2, y, z - 1, Direction.WEST));
        node.addConnection(new NodeDirPos(x - 2, y, z + 1, Direction.WEST));
        node.addConnection(new NodeDirPos(x - 1, y, z + 2, Direction.SOUTH));
        node.addConnection(new NodeDirPos(x + 1, y, z + 2, Direction.SOUTH));
        node.addConnection(new NodeDirPos(x - 1, y, z - 2, Direction.NORTH));
        node.addConnection(new NodeDirPos(x + 1, y, z - 2, Direction.NORTH));
    }

    // The original has no GUI; these accessors remain only so GUIMachineSubstation/MachineSubstationMenu
    // (no longer opened) still compile. TODO(port): remove substation GUI/menu.
    public long getEnergyStored() { return 0; }
    public long getMaxEnergyStored() { return 0; }
    public int getProgressScaled(int scale) { return 0; }
    public int getProgress() { return 0; }
    public int getMaxProgress() { return 0; }
    public boolean isActive() { return false; }
}
