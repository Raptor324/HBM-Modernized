package com.hbm_m.wiaj.builder;

import com.hbm_m.block.machines.*;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Exact multiblock footprint and fluid/energy port lookup for WIAJ scenes.
 * Every port is returned in world coordinates with the outward direction the machine faces
 * toward the adjacent pipe/cable.
 */
public final class WiajPortLookup {

	public enum PortKind {
		FLUID, ENERGY, BOTH;

		public boolean acceptsFluid() {
			return this == FLUID || this == BOTH;
		}

		public boolean acceptsEnergy() {
			return this == ENERGY || this == BOTH;
		}
	}

	public record PortSpec(BlockPos worldCell, Direction outwardDir, PortKind kind) {
		/** The world position where the adjacent pipe/cable block must sit. */
		public BlockPos adjacentPipePos() {
			return worldCell.relative(outwardDir);
		}

		/** The direction flag that the adjacent pipe/cable must set to connect into this port. */
		public Direction pipeConnectDir() {
			return outwardDir.getOpposite();
		}
	}

	private WiajPortLookup() { }

	public static Set<BlockPos> getFootprint(BlockState state, BlockPos core, Direction facing) {
		Set<BlockPos> cells = new HashSet<>();
		if (state.getBlock() instanceof IMultiblockController controller && controller.getStructureHelper() != null) {
			cells.addAll(controller.getStructureHelper().getAllPartPositions(core, facing));
		}
		cells.add(core);
		return cells;
	}

	public static List<PortSpec> getPorts(BlockState state, BlockPos core, Direction facing) {
		Block block = state.getBlock();
		List<PortSpec> out = new ArrayList<>();

		if (block instanceof MachineDerrickBlock || block instanceof MachineFrackingTowerBlock) {
			Direction effectiveFacing = block instanceof MachineFrackingTowerBlock ? Direction.NORTH : facing;
			addLocal(out, core, effectiveFacing, 0, 0, 0, PortKind.BOTH,
					Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN);
			return out;
		}

		if (block instanceof MachinePumpjackBlock) {
			addLocal(out, core, facing, -2, 0, -1, PortKind.BOTH, Direction.NORTH);
			addLocal(out, core, facing, -4, 0, -1, PortKind.BOTH, Direction.NORTH);
			addLocal(out, core, facing, -2, 0, 1, PortKind.BOTH, Direction.SOUTH);
			addLocal(out, core, facing, -4, 0, 1, PortKind.BOTH, Direction.SOUTH);
			return out;
		}

		if (block instanceof MachineRefineryBlock
				|| block instanceof MachineVacuumDistillBlock
				|| block instanceof MachineHydrotreaterBlock
				|| block instanceof MachineCokerBlock) {
			addCornerPorts(out, core, facing, PortKind.BOTH);
			return out;
		}

		if (block instanceof MachineFluidTankBlock) {
			addLocal(out, core, facing, -1, 0, -1, PortKind.FLUID, Direction.NORTH);
			addLocal(out, core, facing, 1, 0, -1, PortKind.FLUID, Direction.NORTH);
			addLocal(out, core, facing, -1, 0, 1, PortKind.FLUID, Direction.SOUTH);
			addLocal(out, core, facing, 1, 0, 1, PortKind.FLUID, Direction.SOUTH);
			return out;
		}

		if (block instanceof MachineBoilerBlock) {
			addLocal(out, core, facing, -1, 0, 0, PortKind.FLUID, Direction.WEST);
			addLocal(out, core, facing, 1, 0, 0, PortKind.FLUID, Direction.EAST);
			addLocal(out, core, facing, 0, 3, 0, PortKind.FLUID, Direction.UP);
			return out;
		}

		if (block instanceof MachineIndustrialBoilerBlock) {
			addLocal(out, core, facing, -1, 0, 0, PortKind.FLUID, Direction.WEST);
			addLocal(out, core, facing, 1, 0, 0, PortKind.FLUID, Direction.EAST);
			addLocal(out, core, facing, 0, 0, -1, PortKind.FLUID, Direction.NORTH);
			addLocal(out, core, facing, 0, 0, 1, PortKind.FLUID, Direction.SOUTH);
			addLocal(out, core, facing, 0, 4, 0, PortKind.FLUID, Direction.UP);
			return out;
		}

		if (block instanceof MachineOilburnerBlock) {
			addLocal(out, core, facing, -1, 0, 0, PortKind.FLUID, Direction.WEST);
			addLocal(out, core, facing, 1, 0, 0, PortKind.FLUID, Direction.EAST);
			addLocal(out, core, facing, 0, 0, -1, PortKind.FLUID, Direction.NORTH);
			addLocal(out, core, facing, 0, 0, 1, PortKind.FLUID, Direction.SOUTH);
			return out;
		}

		if (block instanceof MachineElectricHeaterBlock) {
			addLocal(out, core, facing, 0, 0, -2, PortKind.ENERGY, Direction.NORTH);
			return out;
		}

		if (block instanceof MachineCrackingTowerBlock) {
			addLocal(out, core, facing, 1, 0, -3, PortKind.BOTH, Direction.NORTH);
			addLocal(out, core, facing, -2, 0, -3, PortKind.BOTH, Direction.NORTH);
			addLocal(out, core, facing, 1, 0, 3, PortKind.BOTH, Direction.SOUTH);
			addLocal(out, core, facing, -2, 0, 3, PortKind.BOTH, Direction.SOUTH);
			addLocal(out, core, facing, 2, 0, -2, PortKind.BOTH, Direction.EAST);
			addLocal(out, core, facing, 2, 0, 2, PortKind.BOTH, Direction.EAST);
			addLocal(out, core, facing, -3, 0, -2, PortKind.BOTH, Direction.WEST);
			addLocal(out, core, facing, -3, 0, 2, PortKind.BOTH, Direction.WEST);
			return out;
		}

		if (block instanceof MachineFractionTowerBlock || block instanceof MachineFlareStackBlock) {
			addLocal(out, core, facing, -1, 0, 0, PortKind.FLUID, Direction.WEST);
			addLocal(out, core, facing, 1, 0, 0, PortKind.FLUID, Direction.EAST);
			addLocal(out, core, facing, 0, 0, -1, PortKind.FLUID, Direction.NORTH);
			addLocal(out, core, facing, 0, 0, 1, PortKind.FLUID, Direction.SOUTH);
			return out;
		}

		if (block instanceof MachineDrainBlock) {
			addLocal(out, core, facing, 0, 0, 0, PortKind.FLUID,
					Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
			return out;
		}

		if (block instanceof MachineChemicalPlantBlock) {
			addLocal(out, core, facing, -1, 0, -1, PortKind.BOTH, Direction.WEST, Direction.NORTH);
			addLocal(out, core, facing, 1, 0, -1, PortKind.BOTH, Direction.EAST, Direction.NORTH);
			addLocal(out, core, facing, -1, 0, 1, PortKind.BOTH, Direction.WEST, Direction.SOUTH);
			addLocal(out, core, facing, 1, 0, 1, PortKind.BOTH, Direction.EAST, Direction.SOUTH);
			addLocal(out, core, facing, -1, 0, 0, PortKind.BOTH, Direction.WEST);
			addLocal(out, core, facing, 1, 0, 0, PortKind.BOTH, Direction.EAST);
			addLocal(out, core, facing, 0, 0, -1, PortKind.BOTH, Direction.NORTH);
			addLocal(out, core, facing, 0, 0, 1, PortKind.BOTH, Direction.SOUTH);
			return out;
		}

		if (block instanceof MachineSolidifierBlock || block instanceof MachineLiquefactorBlock) {
			addLocal(out, core, facing, 0, 3, 0, PortKind.BOTH, Direction.UP);
			addLocal(out, core, facing, -1, 1, 0, PortKind.BOTH, Direction.WEST);
			addLocal(out, core, facing, 1, 1, 0, PortKind.BOTH, Direction.EAST);
			addLocal(out, core, facing, 0, 1, -1, PortKind.BOTH, Direction.NORTH);
			addLocal(out, core, facing, 0, 1, 1, PortKind.BOTH, Direction.SOUTH);
			addLocal(out, core, facing, 0, 0, 0, PortKind.BOTH, Direction.DOWN);
			return out;
		}

		if (block instanceof MachineCatalyticReformerBlock) {
			addCornerPorts(out, core, facing, PortKind.BOTH);
			addLocal(out, core, facing, -2, 0, 0, PortKind.BOTH, Direction.WEST);
			addLocal(out, core, facing, 2, 0, 0, PortKind.BOTH, Direction.EAST);
			addLocal(out, core, facing, 0, 0, -2, PortKind.BOTH, Direction.NORTH, Direction.EAST, Direction.WEST);
			addLocal(out, core, facing, 0, 0, 2, PortKind.BOTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
			return out;
		}

		if (block instanceof MachineCompressorBlock) {
			addLocal(out, core, facing, -1, 0, 0, PortKind.BOTH, Direction.WEST);
			addLocal(out, core, facing, 1, 0, 0, PortKind.BOTH, Direction.EAST);
			addLocal(out, core, facing, 0, 0, 1, PortKind.BOTH, Direction.SOUTH);
			return out;
		}

		if (block instanceof BarrelTankBlock) {
			addAll6(out, core, PortKind.FLUID);
			return out;
		}
		if (block instanceof MachineBatteryBlock) {
			addAll6(out, core, PortKind.ENERGY);
			return out;
		}
		if (block instanceof MachineDieselGeneratorBlock) {
			addAll6(out, core, PortKind.BOTH);
			return out;
		}

		return out;
	}

	private static void addCornerPorts(List<PortSpec> out, BlockPos core, Direction facing, PortKind kind) {
		addLocal(out, core, facing, -1, 0, -1, kind, Direction.WEST, Direction.NORTH);
		addLocal(out, core, facing, 1, 0, -1, kind, Direction.EAST, Direction.NORTH);
		addLocal(out, core, facing, -1, 0, 1, kind, Direction.WEST, Direction.SOUTH);
		addLocal(out, core, facing, 1, 0, 1, kind, Direction.EAST, Direction.SOUTH);
	}

	private static void addAll6(List<PortSpec> out, BlockPos core, PortKind kind) {
		for (Direction d : Direction.values()) {
			out.add(new PortSpec(core, d, kind));
		}
	}

	private static void addLocal(List<PortSpec> out, BlockPos core, Direction facing,
			int lx, int ly, int lz, PortKind kind, Direction... localOutwardDirs) {
		BlockPos worldCell = core.offset(MultiblockStructureHelper.rotate(new BlockPos(lx, ly, lz), facing));
		for (Direction localDir : localOutwardDirs) {
			out.add(new PortSpec(worldCell, rotateDir(localDir, facing), kind));
		}
	}

	public static Direction rotateDir(Direction localDir, Direction facing) {
		if (localDir.getAxis() == Direction.Axis.Y) return localDir;
		return switch (facing) {
			case NORTH -> localDir;
			case SOUTH -> localDir.getOpposite();
			case WEST -> localDir.getCounterClockWise();
			case EAST -> localDir.getClockWise();
			default -> localDir;
		};
	}
}
