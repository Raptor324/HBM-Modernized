package com.hbm_m.wiaj;

import com.hbm_m.api.energy.WireBlock;
import com.hbm_m.block.machines.FluidDuctBlock;
import com.hbm_m.block.machines.PipeRenderShape;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.wiaj.action.ActionCreateActor;
import com.hbm_m.wiaj.action.ActionWait;
import com.hbm_m.wiaj.actor.ActorFancyPanel;
import com.hbm_m.wiaj.actor.ActorTileEntity;
import com.hbm_m.wiaj.actor.IWiajMachineInfo;
import com.hbm_m.wiaj.actor.IWiajUiPanel;
import com.hbm_m.wiaj.builder.WiajCameraMath;
import com.hbm_m.wiaj.builder.WiajPortLookup;
import com.mojang.logging.LogUtils;

import net.minecraft.client.gui.Font;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.*;

/**
 * Strict multi-category verifier for WIAJ demo jars.
 * Replays every scene action-by-action and validates at every {@link ActionWait} beat and at scene end:
 * GEOMETRY, CONNECTIVITY (exact port & fluid checks), CAMERA framing, UI_LAYOUT (overlaps & clipping),
 * and TEXT (Format error, %%, unresolved keys).
 */
public final class WiajLayoutVerifier {

	public static final String VERIFY_PROPERTY = "hbm.wiaj.verify";
	public static final int REPORT_ACTOR_ID = 1_000_000;
	private static final Direction[] SIDES = { Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST };

	private WiajLayoutVerifier() { }

	public enum Severity { ERROR, WARNING }

	public enum Category { GEOMETRY, CONNECTIVITY, FLOW, CAMERA, UI_LAYOUT, TEXT }

	public record Violation(int scene, Severity severity, Category category, String message, BlockPos pos) {
		@Override
		public String toString() {
			return "[" + severity + "/" + category + "] scene " + scene + ": " + message + " at " + pos.toShortString();
		}
	}

	private record Machine(String name, BlockState state, BlockPos core, Direction facing, float scale,
			Set<BlockPos> cells, List<WiajPortLookup.PortSpec> ports, boolean requiresSupport, boolean isFocal) { }

	public static boolean isEnabled() {
		return Boolean.getBoolean(VERIFY_PROPERTY);
	}

	public static List<Violation> verify(WiajScript script) {
		return verify(script, 640, 360, 0);
	}

	public static List<Violation> verify(WiajScript script, int refW, int refH, int seeAlsoCount) {
		VirtualWorld world = script.world;
		List<Violation> result = new ArrayList<>();
		Set<String> seen = new HashSet<>();

		world.nuke();
		script.actors.clear();
		script.reset();

		for (int i = 0; i < script.scenes.size(); i++) {
			WiajScene scene = script.scenes.get(i);
			for (var action : scene.actions) {
				if (action instanceof ActionWait wait && wait.getDuration() >= 20) {
					collectUnique(result, seen, checkBeat(script, i, refW, refH, seeAlsoCount));
				}
				action.act(world, scene);
			}
			collectUnique(result, seen, checkBeat(script, i, refW, refH, seeAlsoCount));
		}

		script.reset();
		return result;
	}

	private static void collectUnique(List<Violation> out, Set<String> seen, List<Violation> batch) {
		for (Violation v : batch) {
			if (seen.add(v.scene() + "|" + v.category() + "|" + v.message() + "@" + v.pos())) {
				out.add(v);
			}
		}
	}

	private static List<Violation> checkBeat(WiajScript script, int scene, int refW, int refH, int seeAlsoCount) {
		VirtualWorld world = script.world;
		List<Violation> out = new ArrayList<>();

		// ---- 1. Machines & GEOMETRY ----
		Map<BlockPos, Machine> cellToMachine = new HashMap<>();
		List<Machine> machines = new ArrayList<>();
		for (var entry : script.actors.entrySet()) {
			if (!(entry.getValue() instanceof ActorTileEntity tile)) continue;
			if (!(tile.getRenderer() instanceof IWiajMachineInfo info)) continue;
			CompoundTag tag = tile.getActorData();
			int x = (int) tag.getDouble("x"), y = (int) tag.getDouble("y"), z = (int) tag.getDouble("z");
			Direction facing = Direction.from3DDataValue(tag.contains("facing") ? tag.getInt("facing") : Direction.NORTH.get3DDataValue());
			float scale = tag.contains("scale") ? tag.getFloat("scale") : 1.0F;
			BlockPos core = new BlockPos(x, y, z);

			BlockState state;
			String name;
			try {
				state = info.machineState(facing);
				name = state.getBlock().getDescriptionId().replace("block.hbm_m.", "").replace("block.minecraft.", "minecraft:");
			} catch (RuntimeException e) {
				out.add(new Violation(scene, Severity.ERROR, Category.GEOMETRY, "machine state could not be resolved (" + e + ")", core));
				continue;
			}

			Set<BlockPos> cells = WiajPortLookup.getFootprint(state, core, facing);
			List<WiajPortLookup.PortSpec> ports = WiajPortLookup.getPorts(state, core, facing);
			Machine m = new Machine(name, state, core, facing, scale, cells, ports, info.requiresGroundSupport(), info.isFocal());
			machines.add(m);

			if (scale == 1.0F) {
				int minY = Integer.MAX_VALUE;
				boolean hasSupport = false;
				for (BlockPos cell : cells) {
					if (!inWorld(world, cell)) {
						out.add(new Violation(scene, Severity.ERROR, Category.GEOMETRY, "machine '" + name + "' extends outside VirtualWorld", cell));
					} else if (!world.getBlockState(cell).isAir()) {
						out.add(new Violation(scene, Severity.ERROR, Category.GEOMETRY, "machine '" + name + "' clips into solid block", cell));
					}
					Machine other = cellToMachine.put(cell, m);
					if (other != null && other != m) {
						out.add(new Violation(scene, Severity.ERROR, Category.GEOMETRY, "machine '" + name + "' overlaps '" + other.name() + "'", cell));
					}
					if (cell.getY() < minY) minY = cell.getY();
				}
				if (m.requiresSupport() && minY > 0) {
					for (BlockPos cell : cells) {
						if (cell.getY() == minY) {
							BlockPos below = cell.below();
							if (!world.getBlockState(below).isAir() || cellToMachine.containsKey(below)) {
								hasSupport = true;
								break;
							}
						}
					}
					if (!hasSupport) {
						out.add(new Violation(scene, Severity.ERROR, Category.GEOMETRY, "machine '" + name + "' floats in air (no ground support at y=" + (minY - 1) + ")", core));
					}
				}
			}
		}

		// ---- 2. Ducts, Cables & CONNECTIVITY ----
		for (int x = 0; x < world.sizeX; x++) {
			for (int y = 0; y < world.sizeY; y++) {
				for (int z = 0; z < world.sizeZ; z++) {
					BlockPos pos = new BlockPos(x, y, z);
					BlockState state = world.getBlockState(pos);
					String kind = connectionKind(state);
					if (kind == null) continue;

					Machine inside = cellToMachine.get(pos);
					if (inside != null) {
						out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, kind + " runs through machine '" + inside.name() + "'", pos));
						continue;
					}

					int connCount = 0;
					for (Direction dir : SIDES) {
						if (!state.getValue(connectionProperty(state, dir))) continue;
						connCount++;
						BlockPos next = pos.relative(dir);
						if (!inWorld(world, next)) continue;

						BlockState neighbour = world.getBlockState(next);
						String neighbourKind = connectionKind(neighbour);
						if (neighbourKind != null) {
							if (!neighbour.getValue(connectionProperty(neighbour, dir.getOpposite()))) {
								out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, kind + " -> " + dir + " is not answered by " + neighbourKind, pos));
							} else if (!kind.equals(neighbourKind)) {
								out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, kind + " and " + neighbourKind + " meet directly", pos));
							} else if ("duct".equals(kind)) {
								Fluid f1 = ductFluid(world, pos);
								Fluid f2 = ductFluid(world, next);
								if (f1 != Fluids.EMPTY && f2 != Fluids.EMPTY && !f1.equals(f2)) {
									out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, "duct fluid mismatch (" + f1 + " vs " + f2 + ")", pos));
								}
							}
						} else {
							Machine targetMachine = cellToMachine.get(next);
							if (targetMachine != null) {
								if (targetMachine.scale() != 1.0F) {
									out.add(new Violation(scene, Severity.ERROR, Category.GEOMETRY, kind + " connects to scaled machine '" + targetMachine.name() + "'", pos));
								} else if (!matchesPort(targetMachine, next, dir.getOpposite(), kind)) {
									out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, kind + " -> " + dir + " plugs into non-port cell of '" + targetMachine.name() + "'", pos));
								}
							} else if (neighbour.isAir()) {
								out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, kind + " -> " + dir + " points into air", pos));
							}
						}
					}

					if (connCount == 0) {
						out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, "isolated " + kind + " with 0 connections", pos));
					} else if ("duct".equals(kind)) {
						PipeRenderShape expected = PipeRenderShape.fromConnections(
								state.getValue(FluidDuctBlock.NORTH), state.getValue(FluidDuctBlock.SOUTH),
								state.getValue(FluidDuctBlock.EAST), state.getValue(FluidDuctBlock.WEST),
								state.getValue(FluidDuctBlock.UP), state.getValue(FluidDuctBlock.DOWN));
						if (state.getValue(FluidDuctBlock.SHAPE) != expected) {
							out.add(new Violation(scene, Severity.ERROR, Category.CONNECTIVITY, "duct SHAPE mismatch (expected " + expected + ")", pos));
						}
					}
				}
			}
		}

		// ---- 3. CAMERA & UI_LAYOUT & TEXT ----
		int[] focalRect = null;
		if (!machines.isEmpty()) {
			int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
			int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
			for (Machine m : machines) {
				if (!m.isFocal()) continue;
				for (BlockPos c : m.cells()) {
					if (c.getX() < minX) minX = c.getX();
					if (c.getY() < minY) minY = c.getY();
					if (c.getZ() < minZ) minZ = c.getZ();
					if (c.getX() + 1 > maxX) maxX = c.getX() + 1;
					if (c.getY() + 1 > maxY) maxY = c.getY() + 1;
					if (c.getZ() + 1 > maxZ) maxZ = c.getZ() + 1;
				}
			}
			if (minX < maxX) {
				focalRect = WiajCameraMath.projectBox(minX, minY, minZ, maxX, maxY, maxZ,
						world, script.rotationYaw, script.rotationPitch,
						script.offsetX, script.offsetY, script.offsetZ, script.zoom, refW, refH);
				int fw = focalRect[2] - focalRect[0];
				int fh = focalRect[3] - focalRect[1];
				if (focalRect[2] < 0 || focalRect[0] > refW || focalRect[3] < 0 || focalRect[1] > refH) {
					out.add(new Violation(scene, Severity.ERROR, Category.CAMERA, "focal machines projected completely off-screen", BlockPos.ZERO));
				} else if (fw < 40 || fh < 30) {
					out.add(new Violation(scene, Severity.WARNING, Category.CAMERA, "focal machines projected too small (" + fw + "x" + fh + "px)", BlockPos.ZERO));
				}
			}
		}

		List<int[]> panelRects = new ArrayList<>();
		int[] seeAlsoCol = new int[] { 12, 12, 44, 15 + 36 * (1 + seeAlsoCount) };
		int[] playbackBar = new int[] { refW / 2 - 52, refH - 40, refW / 2 + 52, refH };

		boolean langLoaded = !net.minecraft.locale.Language.getInstance().getOrDefault("cannery.oil_extraction").equals("cannery.oil_extraction");
		for (var entry : script.actors.entrySet()) {
			if (!(entry.getValue() instanceof IWiajUiPanel panel)) continue;
			for (String s : panel.getRenderedStrings()) {
				if (s.contains("Format error")) {
					out.add(new Violation(scene, Severity.ERROR, Category.TEXT, "Format error in text: " + s, BlockPos.ZERO));
				}
				if (s.contains("%%")) {
					out.add(new Violation(scene, Severity.ERROR, Category.TEXT, "Double %% in text: " + s, BlockPos.ZERO));
				}
				if (langLoaded && s.contains("cannery.")) {
					out.add(new Violation(scene, Severity.ERROR, Category.TEXT, "Unresolved localization key: " + s, BlockPos.ZERO));
				}
			}
			int[] r = panel.computeScreenRect(refW, refH);
			if (r[0] < 2 || r[1] < 2 || r[2] > refW - 2 || r[3] > refH - 2) {
				out.add(new Violation(scene, Severity.ERROR, Category.UI_LAYOUT,
						"UI panel clips viewport [" + r[0] + "," + r[1] + "," + r[2] + "," + r[3] + "] in " + refW + "x" + refH, BlockPos.ZERO));
			}
			if (rectsOverlap(r, seeAlsoCol)) {
				out.add(new Violation(scene, Severity.ERROR, Category.UI_LAYOUT, "UI panel overlaps left seeAlso icon column", BlockPos.ZERO));
			}
			if (rectsOverlap(r, playbackBar)) {
				out.add(new Violation(scene, Severity.ERROR, Category.UI_LAYOUT, "UI panel overlaps bottom playback bar", BlockPos.ZERO));
			}
			for (int[] prev : panelRects) {
				if (rectsOverlap(r, prev)) {
					out.add(new Violation(scene, Severity.ERROR, Category.UI_LAYOUT, "two UI panels overlap each other", BlockPos.ZERO));
				}
			}
			panelRects.add(r);

			if (!panel.isBackgroundOcclusionExempt() && focalRect != null && rectsOverlap(r, focalRect)) {
				int ox = Math.min(r[2], focalRect[2]) - Math.max(r[0], focalRect[0]);
				int oy = Math.min(r[3], focalRect[3]) - Math.max(r[1], focalRect[1]);
				double overlapArea = (double) ox * oy;
				double focalArea = Math.max(1.0, (double) (focalRect[2] - focalRect[0]) * (focalRect[3] - focalRect[1]));
				if (overlapArea / focalArea > 0.25) {
					out.add(new Violation(scene, Severity.WARNING, Category.UI_LAYOUT,
							"UI panel covers " + Math.round(100.0 * overlapArea / focalArea) + "% of focal machine", BlockPos.ZERO));
				}
			}
		}

		return out;
	}

	private static boolean rectsOverlap(int[] a, int[] b) {
		return a[0] < b[2] && a[2] > b[0] && a[1] < b[3] && a[3] > b[1];
	}

	private static boolean matchesPort(Machine m, BlockPos cell, Direction outwardDir, String kind) {
		for (WiajPortLookup.PortSpec p : m.ports()) {
			if (p.worldCell().equals(cell) && p.outwardDir() == outwardDir) {
				if ("duct".equals(kind) && p.kind().acceptsFluid()) return true;
				if ("cable".equals(kind) && p.kind().acceptsEnergy()) return true;
			}
		}
		return false;
	}

	private static Fluid ductFluid(VirtualWorld world, BlockPos pos) {
		if (world.getBlockEntity(pos) instanceof FluidDuctBlockEntity be) {
			return be.getFluidType();
		}
		return Fluids.EMPTY;
	}

	private static boolean inWorld(VirtualWorld world, BlockPos pos) {
		return pos.getX() >= 0 && pos.getX() < world.sizeX
				&& pos.getY() >= 0 && pos.getY() < world.sizeY
				&& pos.getZ() >= 0 && pos.getZ() < world.sizeZ;
	}

	private static String connectionKind(BlockState state) {
		if (state.getBlock() instanceof FluidDuctBlock) return "duct";
		if (state.getBlock() instanceof WireBlock) return "cable";
		return null;
	}

	private static BooleanProperty connectionProperty(BlockState state, Direction dir) {
		if (state.getBlock() instanceof FluidDuctBlock) {
			return switch (dir) {
				case DOWN -> FluidDuctBlock.DOWN;
				case UP -> FluidDuctBlock.UP;
				case NORTH -> FluidDuctBlock.NORTH;
				case SOUTH -> FluidDuctBlock.SOUTH;
				case WEST -> FluidDuctBlock.WEST;
				default -> FluidDuctBlock.EAST;
			};
		}
		return switch (dir) {
			case DOWN -> WireBlock.DOWN;
			case UP -> WireBlock.UP;
			case NORTH -> WireBlock.NORTH;
			case SOUTH -> WireBlock.SOUTH;
			case WEST -> WireBlock.WEST;
			default -> WireBlock.EAST;
		};
	}

	public static WiajScript finish(WiajScript script, Font font) {
		if (!isEnabled()) return script;
		List<Violation> violations = verify(script);
		var logger = LogUtils.getLogger();
		if (violations.isEmpty()) {
			logger.info("[WIAJ] jar layout OK ({} scenes)", script.scenes.size());
			return script;
		}
		Map<Integer, List<Violation>> byScene = new LinkedHashMap<>();
		for (Violation v : violations) {
			logger.error("[WIAJ] jar layout: {}", v);
			byScene.computeIfAbsent(v.scene(), s -> new ArrayList<>()).add(v);
		}
		if (font == null) return script;
		for (var entry : byScene.entrySet()) {
			List<Object[]> rows = new ArrayList<>();
			rows.add(new Object[] { "LAYOUT ERRORS (scene " + entry.getKey() + ")" });
			int shown = 0;
			for (Violation v : entry.getValue()) {
				if (shown++ >= 7) {
					rows.add(new Object[] { "... +" + (entry.getValue().size() - 7) + " more" });
					break;
				}
				rows.add(new Object[] { v.pos().toShortString() + " " + v.message() });
			}
			script.scenes.get(entry.getKey()).add(new ActionCreateActor(REPORT_ACTOR_ID,
					new ActorFancyPanel(font, 0, 0, rows.toArray(new Object[0][]), 0)
							.setColors(0xFFFFB0B0, 0xFFE53935, 0xFF8E1B1B, 0xEB1A1D22).setOrientation(ActorFancyPanel.Orientation.CENTER)));
		}
		return script;
	}
}
