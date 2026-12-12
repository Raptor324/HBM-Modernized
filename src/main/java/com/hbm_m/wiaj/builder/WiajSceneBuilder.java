package com.hbm_m.wiaj.builder;

import com.hbm_m.api.energy.WireBlock;
import com.hbm_m.api.energy.WireCenterVisual;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.FluidDuctBlock;
import com.hbm_m.block.machines.PipeRenderShape;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.wiaj.VirtualWorld;
import com.hbm_m.wiaj.WiajScene;
import com.hbm_m.wiaj.WiajScript;
import com.hbm_m.wiaj.action.ActionOffsetBy;
import com.hbm_m.wiaj.action.ActionRotateBy;
import com.hbm_m.wiaj.action.ActionSetBlock;
import com.hbm_m.wiaj.action.ActionSetZoom;
import com.hbm_m.wiaj.action.WiajAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayList;
import java.util.List;

/**
 * Fluent authoring helper for WIAJ scenes: tracks camera state across scenes,
 * computes exact framing via {@link WiajCameraMath}, and builds properly connected
 * fluid ducts and power cables.
 */
public final class WiajSceneBuilder {

	private final WiajScript script;
	private double yaw = -45.0;
	private double pitch = -30.0;
	private double offsetX = 0.0;
	private double offsetY = 0.0;
	private double offsetZ = 0.0;
	private double zoom = 1.0;

	public WiajSceneBuilder(WiajScript script) {
		this.script = script;
	}

	public void setCamera(WiajScene scene, double targetYaw, double targetPitch,
			double targetOffX, double targetOffY, double targetOffZ, double targetZoom, int ticks) {
		if (ticks <= 0) {
			if (targetYaw != yaw || targetPitch != pitch) {
				scene.add(new ActionRotateBy(targetYaw - yaw, targetPitch - pitch, 0));
			}
			if (targetOffX != offsetX || targetOffY != offsetY || targetOffZ != offsetZ) {
				scene.add(new ActionOffsetBy(targetOffX - offsetX, targetOffY - offsetY, targetOffZ - offsetZ, 0));
			}
			if (targetZoom != zoom) {
				scene.add(new ActionSetZoom(targetZoom, 0));
			}
		} else {
			if (Math.abs(targetYaw - yaw) > 1e-4 || Math.abs(targetPitch - pitch) > 1e-4) {
				scene.add(new ActionRotateBy(targetYaw - yaw, targetPitch - pitch, ticks));
			}
			if (Math.abs(targetOffX - offsetX) > 1e-4 || Math.abs(targetOffY - offsetY) > 1e-4 || Math.abs(targetOffZ - offsetZ) > 1e-4) {
				scene.add(new ActionOffsetBy(targetOffX - offsetX, targetOffY - offsetY, targetOffZ - offsetZ, ticks));
			}
			if (Math.abs(targetZoom - zoom) > 1e-4) {
				// ActionSetZoom(z, time > 0) is ADDITIVE in WiajScript!
				scene.add(new ActionSetZoom(targetZoom - zoom, ticks));
			}
		}
		this.yaw = targetYaw;
		this.pitch = targetPitch;
		this.offsetX = targetOffX;
		this.offsetY = targetOffY;
		this.offsetZ = targetOffZ;
		this.zoom = targetZoom;
	}

	/**
	 * Auto-frames a 3D bounding box inside the reference 640x360 safe zone
	 * (avoiding left seeAlso column, top caption strip, bottom playback bar, and optional right card).
	 */
	public void frameRegion(WiajScene scene, double minX, double minY, double minZ,
			double maxX, double maxY, double maxZ, double targetYaw, double targetPitch,
			boolean hasRightCard, double maxZoom, int ticks) {
		int safeLeft = 52;
		int safeTop = 76;
		int safeRight = hasRightCard ? 430 : 620;
		int safeBottom = 316;
		WiajCameraMath.CameraFit fit = WiajCameraMath.computeFraming(
				minX, minY, minZ, maxX, maxY, maxZ,
				script.world, targetYaw, targetPitch,
				640, 360, safeLeft, safeTop, safeRight, safeBottom, maxZoom);
		setCamera(scene, targetYaw, targetPitch, fit.offsetX(), fit.offsetY(), fit.offsetZ(), fit.zoom(), ticks);
	}

	public void clearRegion(WiajScene scene, int x1, int y1, int z1, int x2, int y2, int z2) {
		int minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
		int minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
		int minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					scene.add(new ActionSetBlock(x, y, z, Blocks.AIR.defaultBlockState()));
				}
			}
		}
	}

	public BlockPos[] placePipePath(WiajScene scene, Fluid fluid, BlockPos[] waypoints, Direction startCap, Direction endCap) {
		List<BlockPos> cells = expandWaypoints(waypoints);
		for (int i = 0; i < cells.size(); i++) {
			BlockPos pos = cells.get(i);
			Direction prevDir = i > 0 ? dirBetween(pos, cells.get(i - 1)) : startCap;
			Direction nextDir = i + 1 < cells.size() ? dirBetween(pos, cells.get(i + 1)) : endCap;
			scene.add(new PlaceDuctAction(pos, fluid, prevDir, nextDir));
		}
		return waypoints;
	}

	public void placeCablePath(WiajScene scene, BlockPos[] waypoints, Direction startCap, Direction endCap) {
		List<BlockPos> cells = expandWaypoints(waypoints);
		for (int i = 0; i < cells.size(); i++) {
			BlockPos pos = cells.get(i);
			Direction prevDir = i > 0 ? dirBetween(pos, cells.get(i - 1)) : startCap;
			Direction nextDir = i + 1 < cells.size() ? dirBetween(pos, cells.get(i + 1)) : endCap;
			scene.add(new PlaceCableAction(pos, prevDir, nextDir));
		}
	}

	private static List<BlockPos> expandWaypoints(BlockPos[] waypoints) {
		List<BlockPos> cells = new ArrayList<>();
		for (int i = 0; i < waypoints.length; i++) {
			BlockPos cur = waypoints[i];
			if (i == 0) {
				cells.add(cur);
				continue;
			}
			BlockPos prev = waypoints[i - 1];
			int cx = prev.getX(), cy = prev.getY(), cz = prev.getZ();
			int tx = cur.getX(), ty = cur.getY(), tz = cur.getZ();
			while (cx != tx) {
				cx += Integer.compare(tx, cx);
				cells.add(new BlockPos(cx, cy, cz));
			}
			while (cy != ty) {
				cy += Integer.compare(ty, cy);
				cells.add(new BlockPos(cx, cy, cz));
			}
			while (cz != tz) {
				cz += Integer.compare(tz, cz);
				cells.add(new BlockPos(cx, cy, cz));
			}
		}
		return cells;
	}

	private static Direction dirBetween(BlockPos from, BlockPos to) {
		int dx = to.getX() - from.getX();
		int dy = to.getY() - from.getY();
		int dz = to.getZ() - from.getZ();
		if (dx > 0) return Direction.EAST;
		if (dx < 0) return Direction.WEST;
		if (dy > 0) return Direction.UP;
		if (dy < 0) return Direction.DOWN;
		if (dz > 0) return Direction.SOUTH;
		return Direction.NORTH;
	}

	private static BooleanProperty ductProp(Direction d) {
		return switch (d) {
			case DOWN -> FluidDuctBlock.DOWN;
			case UP -> FluidDuctBlock.UP;
			case NORTH -> FluidDuctBlock.NORTH;
			case SOUTH -> FluidDuctBlock.SOUTH;
			case WEST -> FluidDuctBlock.WEST;
			case EAST -> FluidDuctBlock.EAST;
		};
	}

	private static BooleanProperty wireProp(Direction d) {
		return switch (d) {
			case DOWN -> WireBlock.DOWN;
			case UP -> WireBlock.UP;
			case NORTH -> WireBlock.NORTH;
			case SOUTH -> WireBlock.SOUTH;
			case WEST -> WireBlock.WEST;
			case EAST -> WireBlock.EAST;
		};
	}

	private static final class PlaceDuctAction implements WiajAction {
		private final BlockPos pos;
		private final Fluid fluid;
		private final Direction d1, d2;

		PlaceDuctAction(BlockPos pos, Fluid fluid, Direction d1, Direction d2) {
			this.pos = pos;
			this.fluid = fluid;
			this.d1 = d1;
			this.d2 = d2;
		}

		@Override public int getDuration() { return 0; }

		@Override
		public void act(VirtualWorld world, WiajScene scene) {
			BlockState existing = world.getBlock(pos);
			BlockState state = existing.getBlock() instanceof FluidDuctBlock
					? existing
					: ModBlocks.FLUID_DUCT.get().defaultBlockState();
			if (d1 != null) state = state.setValue(ductProp(d1), true);
			if (d2 != null) state = state.setValue(ductProp(d2), true);
			state = state.setValue(FluidDuctBlock.SHAPE, PipeRenderShape.fromConnections(
					state.getValue(FluidDuctBlock.NORTH), state.getValue(FluidDuctBlock.SOUTH),
					state.getValue(FluidDuctBlock.EAST), state.getValue(FluidDuctBlock.WEST),
					state.getValue(FluidDuctBlock.UP), state.getValue(FluidDuctBlock.DOWN)));
			world.setBlock(pos.getX(), pos.getY(), pos.getZ(), state);
			if (fluid != null) {
				FluidDuctBlockEntity be = new FluidDuctBlockEntity(pos, state);
				be.setFluidTypeSilent(fluid);
				world.setTileEntity(pos.getX(), pos.getY(), pos.getZ(), be);
			}
		}
	}

	private static final class PlaceCableAction implements WiajAction {
		private final BlockPos pos;
		private final Direction d1, d2;

		PlaceCableAction(BlockPos pos, Direction d1, Direction d2) {
			this.pos = pos;
			this.d1 = d1;
			this.d2 = d2;
		}

		@Override public int getDuration() { return 0; }

		@Override
		public void act(VirtualWorld world, WiajScene scene) {
			BlockState existing = world.getBlock(pos);
			BlockState state = existing.getBlock() instanceof WireBlock
					? existing
					: ModBlocks.RED_CABLE.get().defaultBlockState();
			if (d1 != null) state = state.setValue(wireProp(d1), true);
			if (d2 != null) state = state.setValue(wireProp(d2), true);
			boolean n = state.getValue(WireBlock.NORTH), s = state.getValue(WireBlock.SOUTH);
			boolean e = state.getValue(WireBlock.EAST), w = state.getValue(WireBlock.WEST);
			boolean u = state.getValue(WireBlock.UP), d = state.getValue(WireBlock.DOWN);
			WireCenterVisual center = (e || w) && !n && !s && !u && !d ? WireCenterVisual.STRAIGHT_X
					: (n || s) && !e && !w && !u && !d ? WireCenterVisual.STRAIGHT_Z
					: (u || d) && !n && !s && !e && !w ? WireCenterVisual.STRAIGHT_Y
					: WireCenterVisual.JUNCTION;
			state = state.setValue(WireBlock.CENTER, center);
			world.setBlock(pos.getX(), pos.getY(), pos.getZ(), state);
		}
	}
}
