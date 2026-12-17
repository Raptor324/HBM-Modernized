package com.hbm_m.wiaj.cannery.oil;

import com.hbm_m.api.energy.WireBlock;
import com.hbm_m.api.energy.WireCenterVisual;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.FluidDuctBlock;
import com.hbm_m.block.machines.PipeRenderShape;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.lib.RefStrings;

import dev.architectury.registry.registries.RegistrySupplier;
import com.hbm_m.wiaj.WiajScene;
import com.hbm_m.wiaj.action.ActionSetBlock;
import com.hbm_m.wiaj.action.ActionSetTile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluid;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Shared helpers, semantic palettes and builders for the oil & petrochemistry WIAJ demos
 * ({@code CanneryOilExtraction}, {@code CanneryOilRefineryT1}, {@code CanneryOilCrackingT2},
 * {@code CanneryOilEndgameT3}).
 * <p>
 * Everything binds to the real port content: machines come from {@link ModBlocks} /
 * {@link com.hbm_m.blockentity.ModBlockEntities}, fluids from {@link ModFluids}, items by id.
 * The fluid ducts are the COLORED duct, which the block color handler tints by the fluid type
 * stored on the duct's BlockEntity - so every pipe in the demos carries its fraction's color.
 */
public final class OilWiajHelpers {

	private OilWiajHelpers() { }

	public static final int[] COLOR_GREEN  = new int[] { 0xFFB8FFB8, 0xFF4CD964, 0xFF1F7A33, 0xFF1A1F22 };
	public static final int[] COLOR_RED    = new int[] { 0xFFFFB0B0, 0xFFE53935, 0xFF8E1B1B, 0xFF1A1F22 };
	public static final int[] COLOR_CYAN   = new int[] { 0xFFB0F4FF, 0xFF26C6DA, 0xFF007C91, 0xFF1A1F22 };
	public static final int[] COLOR_PURPLE = new int[] { 0xFFE3B8FF, 0xFFAB47BC, 0xFF6A1B9A, 0xFF1A1F22 };

	// Reserved, non-overlapping Actor ID ranges (one scene owns all of them at once)
	public static final int ID_MACHINE_BASE   = 0;    // 0..49:  machines
	public static final int ID_FLOW_BASE      = 50;   // 50..79:  flow pulses along pipes
	public static final int ID_PLAYER         = 85;   // player with the oil detector
	public static final int ID_HIGHLIGHT_BASE = 90;   // 90..109: 3D highlights
	public static final int ID_GUI_OVERLAY    = 110;  // 2D flow / stats card
	public static final int ID_PANEL_MAIN     = 120;  // main text panel
	public static final int ID_PANEL_ICON     = 121;  // extra icon panel

	// Flow pulse colors (track the fraction's own tint where it is readable)
	public static final int COL_CRUDE       = 0xEE3A3A3A;
	public static final int COL_HOT_CRUDE   = 0xEE8B2500;
	public static final int COL_LIGHT_OIL   = 0xEED8B878;
	public static final int COL_HEAVY_OIL   = 0xEE6E4A3A;
	public static final int COL_NAPHTHA     = 0xEED87828;
	public static final int COL_PETROIL     = 0xEE44413D;
	public static final int COL_NAT_GAS     = 0xEEFFFEED;
	public static final int COL_HEATING_OIL = 0xEEB08830;
	public static final int COL_STEAM       = 0xEEE5E5E5;
	public static final int COL_HYDROGEN    = 0xEE4286F4;
	public static final int COL_REFORMATE   = 0xEE835472;
	public static final int COL_REFORM_GAS  = 0xEE8888E8;
	public static final int COL_SOUR_GAS    = 0xEEC9BE0D;
	public static final int COL_FRACK_SOL   = 0xEE798A6B;
	public static final int COL_GAS         = COL_NAT_GAS;
	public static final int COL_FRACKSOL    = COL_FRACK_SOL;
	public static final int COL_LIGHTOIL    = COL_LIGHT_OIL;
	public static final int COL_HEAVYOIL    = COL_HEAVY_OIL;
	public static final int COL_HEATING     = COL_HEATING_OIL;

	public static com.hbm_m.wiaj.action.ActionCreateActor oilMachine(int id,
			net.minecraft.world.level.block.state.BlockState state, int x, int y, int z, Direction facing, float scale) {
		return oilMachine(id, state, x, y, z, facing, scale, true);
	}

	public static com.hbm_m.wiaj.action.ActionCreateActor oilMachine(int id,
			net.minecraft.world.level.block.state.BlockState state, int x, int y, int z, Direction facing, float scale, boolean requiresSupport) {
		OilWiajActors.ActorOilMachine renderer = new OilWiajActors.ActorOilMachine(state, requiresSupport);
		return new com.hbm_m.wiaj.action.ActionCreateActor(id,
				new com.hbm_m.wiaj.actor.ActorTileEntity(renderer, renderer.tag(x, y, z, facing, scale)).smoothPlace());
	}

	public static String tr(String key) {
		return net.minecraft.locale.Language.getInstance().getOrDefault(key);
	}

	/** A registered HBM item by path, e.g. {@code item("desh_ingot")}. */
	public static ItemStack item(String path) {
		Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, path));
		return item == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
	}

	// =========================================================================
	// Fluids
	// =========================================================================

	public static Fluid crude()        { return ModFluids.CRUDE_OIL.getSource(); }
	public static Fluid hotCrude()     { return ModFluids.HOTOIL.getSource(); }
	public static Fluid lightOil()     { return ModFluids.LIGHTOIL.getSource(); }
	public static Fluid heavyOil()     { return ModFluids.HEAVYOIL.getSource(); }
	public static Fluid naphtha()      { return ModFluids.NAPHTHA.getSource(); }
	public static Fluid petroil()      { return ModFluids.PETROIL.getSource(); }
	public static Fluid petroleum()    { return ModFluids.PETROLEUM.getSource(); }
	public static Fluid spentSteam()   { return ModFluids.SPENTSTEAM.getSource(); }
	public static Fluid xylene()       { return ModFluids.XYLENE.getSource(); }
	public static Fluid hotCrackOil()  { return ModFluids.HOTCRACKOIL.getSource(); }
	public static Fluid natGas()       { return ModFluids.GAS.getSource(); }
	public static Fluid heatingOil()   { return ModFluids.HEATINGOIL.getSource(); }
	public static Fluid steam()        { return ModFluids.STEAM.getSource(); }
	public static Fluid hydrogen()     { return ModFluids.HYDROGEN.getSource(); }
	public static Fluid reformate()    { return ModFluids.REFORMATE.getSource(); }
	public static Fluid reformGas()    { return ModFluids.REFORMGAS.getSource(); }
	public static Fluid sourGas()      { return ModFluids.SOURGAS.getSource(); }
	public static Fluid frackSol()     { return ModFluids.FRACKSOL.getSource(); }
	public static Fluid desulfurized() { return ModFluids.OIL_DS.getSource(); }
	public static Fluid heavyVacuum()  { return ModFluids.HEAVYOIL_VACUUM.getSource(); }
	public static Fluid lightVacuum()  { return ModFluids.LIGHTOIL_VACUUM.getSource(); }
	public static Fluid bitumen()      { return ModFluids.BITUMEN.getSource(); }
	public static Fluid aromatics()    { return ModFluids.AROMATICS.getSource(); }
	public static Fluid unsaturateds() { return ModFluids.UNSATURATEDS.getSource(); }
	public static Fluid lubricant()    { return ModFluids.LUBRICANT.getSource(); }
	public static Fluid gasoline()     { return ModFluids.GASOLINE.getSource(); }
	public static Fluid diesel()       { return ModFluids.DIESEL.getSource(); }
	public static Fluid kerosene()     { return ModFluids.KEROSENE.getSource(); }
	public static Fluid lpg()          { return ModFluids.LPG.getSource(); }
	public static Fluid cokerOil()     { return ModFluids.OIL_COKER.getSource(); }
	public static Fluid crackOil()     { return ModFluids.CRACKOIL.getSource(); }

	// =========================================================================
	// Machines
	// =========================================================================

	/** The block's {@code facing} property set to {@code dir}; the default state if it has none. */
	public static BlockState facing(Block block, Direction dir) {
		BlockState state = block.defaultBlockState();
		for (Property<?> prop : state.getValues().keySet()) {
			if (prop instanceof DirectionProperty dirProp && "facing".equals(dirProp.getName())) {
				return state.setValue(dirProp, dir);
			}
		}
		return state;
	}

	/**
	 * Places a machine as a scene actor: its BlockEntity renderer draws it (animation included),
	 * or - for the model-shaped multiblocks that have no renderer - its baked block model.
	 * {@code scale} below 1 shrinks machines that are taller than the jar world (coker, fracking tower).
	 */
	public static int machine(WiajScene scene, int actorId, int x, int y, int z, Direction dir, float scale,
			dev.architectury.registry.registries.RegistrySupplier<Block> block,
			dev.architectury.registry.registries.RegistrySupplier<? extends BlockEntityType<?>> type, boolean smooth) {
		OilWiajActors.ActorOilMachine renderer = new OilWiajActors.ActorOilMachine(block, type);
		com.hbm_m.wiaj.actor.ActorBase actor =
				new com.hbm_m.wiaj.actor.ActorTileEntity(renderer, renderer.tag(x, y, z, dir, scale));
		if (smooth) actor.smoothPlace();
		scene.add(new com.hbm_m.wiaj.action.ActionCreateActor(actorId, actor));
		return actorId;
	}

	/** Same as {@link #machine} at scale 1 without the smooth placement. */
	public static int machine(WiajScene scene, int actorId, int x, int y, int z, Direction dir,
			dev.architectury.registry.registries.RegistrySupplier<Block> block,
			dev.architectury.registry.registries.RegistrySupplier<? extends BlockEntityType<?>> type) {
		return machine(scene, actorId, x, y, z, dir, 1.0F, block, type, false);
	}

	/** A model-shaped machine as a plain world block (no BlockEntity renderer involved). */
	public static void machineBlock(WiajScene scene, int x, int y, int z, Direction dir,
			dev.architectury.registry.registries.RegistrySupplier<Block> block) {
		scene.add(new ActionSetBlock(x, y, z, facing(block.get(), dir)));
	}

	/**
	 * Lays a colored fluid duct along axis-aligned runs between {@code waypoints} (consecutive
	 * waypoints share all but one coordinate). The run ends reach one block outward, so the pipe
	 * visually plugs into the machine it was aimed at. Flags merge with a duct already on a cell,
	 * so a path may start on an existing pipe and form a junction.
	 */
	public static void duct(WiajScene scene, Fluid fluid, BlockPos... waypoints) {
		if (waypoints.length < 2) throw new IllegalArgumentException("a duct needs at least two waypoints");
		BlockPos first = waypoints[0], second = waypoints[1];
		BlockPos last = waypoints[waypoints.length - 1], before = waypoints[waypoints.length - 2];
		Direction autoStart = Direction.getNearest(Integer.signum(first.getX() - second.getX()),
				Integer.signum(first.getY() - second.getY()), Integer.signum(first.getZ() - second.getZ()));
		Direction autoEnd = Direction.getNearest(Integer.signum(last.getX() - before.getX()),
				Integer.signum(last.getY() - before.getY()), Integer.signum(last.getZ() - before.getZ()));
		duct(scene, fluid, autoStart, autoEnd, waypoints);
	}

	/**
	 * Same, with explicit end caps: {@code startCap} / {@code endCap} are the directions the first
	 * and the last run end reach into ({@code null} = no cap, for starts sitting on an existing
	 * duct or ends that just stop).
	 */
	public static void duct(WiajScene scene, Fluid fluid, Direction startCap, Direction endCap, BlockPos... waypoints) {
		if (waypoints.length < 2) throw new IllegalArgumentException("a duct needs at least two waypoints");
		Set<BlockPos> points = new LinkedHashSet<>();
		for (int i = 0; i < waypoints.length - 1; i++) {
			BlockPos from = waypoints[i];
			BlockPos to = waypoints[i + 1];
			int dx = Integer.signum(to.getX() - from.getX());
			int dy = Integer.signum(to.getY() - from.getY());
			int dz = Integer.signum(to.getZ() - from.getZ());
			if (dx != 0 && (dy != 0 || dz != 0) || dy != 0 && dz != 0) {
				throw new IllegalArgumentException("duct segments must be axis-aligned: " + from + " -> " + to);
			}
			int steps = Math.abs(to.getX() - from.getX()) + Math.abs(to.getY() - from.getY()) + Math.abs(to.getZ() - from.getZ());
			for (int s2 = 0; s2 <= steps; s2++) {
				points.add(from.offset(dx * s2, dy * s2, dz * s2));
			}
		}
		BlockPos capA = startCap != null ? waypoints[0].relative(startCap) : null;
		BlockPos capB = endCap != null ? waypoints[waypoints.length - 1].relative(endCap) : null;

		for (BlockPos p : points) {
			boolean n = points.contains(p.north()) || p.north().equals(capA) || p.north().equals(capB);
			boolean s = points.contains(p.south()) || p.south().equals(capA) || p.south().equals(capB);
			boolean e = points.contains(p.east()) || p.east().equals(capA) || p.east().equals(capB);
			boolean w = points.contains(p.west()) || p.west().equals(capA) || p.west().equals(capB);
			boolean u = points.contains(p.above()) || p.above().equals(capA) || p.above().equals(capB);
			boolean d = points.contains(p.below()) || p.below().equals(capA) || p.below().equals(capB);
			scene.add(new PlaceDuct(p, n, s, e, w, u, d, fluid));
		}
	}

	/**
	 * Sets (or merges into) a duct cell when the scene reaches it. A cell that already carries a
	 * duct keeps its connections, so two runs sharing a cell form a junction.
	 */
	public static final class PlaceDuct implements com.hbm_m.wiaj.action.WiajAction {
		private final BlockPos pos;
		private final boolean n, s, e, w, u, d;
		private final Fluid fluid;

		PlaceDuct(BlockPos pos, boolean n, boolean s, boolean e, boolean w, boolean u, boolean d, Fluid fluid) {
			this.pos = pos;
			this.n = n;
			this.s = s;
			this.e = e;
			this.w = w;
			this.u = u;
			this.d = d;
			this.fluid = fluid;
		}

		@Override
		public int getDuration() {
			return 0;
		}

		@Override
		public void act(com.hbm_m.wiaj.VirtualWorld world, WiajScene scene) {
			BlockState old = world.getBlockState(pos);
			boolean on = old.getBlock() instanceof FluidDuctBlock;
			BlockState state = ductState(
					n || (on && old.getValue(FluidDuctBlock.NORTH)),
					s || (on && old.getValue(FluidDuctBlock.SOUTH)),
					e || (on && old.getValue(FluidDuctBlock.EAST)),
					w || (on && old.getValue(FluidDuctBlock.WEST)),
					u || (on && old.getValue(FluidDuctBlock.UP)),
					d || (on && old.getValue(FluidDuctBlock.DOWN)));
			if (fluid != null && world.getBlockEntity(pos) == null) {
				FluidDuctBlockEntity be = new FluidDuctBlockEntity(pos, state);
				be.setFluidTypeSilent(fluid);
				world.setTileEntity(pos.getX(), pos.getY(), pos.getZ(), be);
			}
			world.setBlock(pos.getX(), pos.getY(), pos.getZ(), state);
		}
	}

	public static BlockState ductState(boolean n, boolean s, boolean e, boolean w, boolean u, boolean d) {
		return ModBlocks.FLUID_DUCT_COLORED.get().defaultBlockState()
				.setValue(FluidDuctBlock.NORTH, n)
				.setValue(FluidDuctBlock.SOUTH, s)
				.setValue(FluidDuctBlock.EAST, e)
				.setValue(FluidDuctBlock.WEST, w)
				.setValue(FluidDuctBlock.UP, u)
				.setValue(FluidDuctBlock.DOWN, d)
				.setValue(FluidDuctBlock.SHAPE, PipeRenderShape.fromConnections(n, s, e, w, u, d));
	}

	public static void placeDuct(WiajScene scene, int x, int y, int z, Fluid fluid,
			boolean n, boolean s, boolean e, boolean w, boolean u, boolean d) {
		BlockState state = ductState(n, s, e, w, u, d);
		FluidDuctBlockEntity be = new FluidDuctBlockEntity(new BlockPos(x, y, z), state);
		if (fluid != null) be.setFluidTypeSilent(fluid);
		scene.add(new ActionSetTile(x, y, z, be));
		scene.add(new ActionSetBlock(x, y, z, state));
	}

	/** Straight red cable run along X, both ends capped. */
	public static void cableX(WiajScene scene, int x1, int x2, int y, int z) {
		cable(scene, x1, x2, y, z, true);
	}

	/** Straight red cable run along Z, both ends capped. */
	public static void cableZ(WiajScene scene, int x, int y, int z1, int z2) {
		cable(scene, z1, z2, y, x, false);
	}

	private static void cable(WiajScene scene, int a1, int a2, int y, int b, boolean alongX) {
		int min = Math.min(a1, a2), max = Math.max(a1, a2);
		for (int a = min; a <= max; a++) {
			int x = alongX ? a : b;
			int z = alongX ? b : a;
			boolean pos = a < max, neg = a > min;
			scene.add(new ActionSetBlock(x, y, z, ModBlocks.RED_CABLE.get().defaultBlockState()
					.setValue(WireBlock.NORTH, alongX ? false : neg)
					.setValue(WireBlock.SOUTH, alongX ? false : pos)
					.setValue(WireBlock.EAST, alongX ? pos : false)
					.setValue(WireBlock.WEST, alongX ? neg : false)
					.setValue(WireBlock.UP, false).setValue(WireBlock.DOWN, false)
					.setValue(WireBlock.CENTER, alongX ? WireCenterVisual.STRAIGHT_X : WireCenterVisual.STRAIGHT_Z)));
		}
	}

	public static void floor(WiajScene scene, int sizeX, int sizeZ) {
		for (int x = 0; x < sizeX; x++) {
			for (int z = 0; z < sizeZ; z++) {
				boolean border = (x == 0 || x == sizeX - 1 || z == 0 || z == sizeZ - 1);
				scene.add(new ActionSetBlock(x, 0, z,
						border ? ModBlocks.CONCRETE_HAZARD.get() : ModBlocks.CONCRETE_SMOOTH.get()));
			}
		}
	}

	public static void fillBox(WiajScene scene, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
		for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
			for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
				for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
					scene.add(new ActionSetBlock(x, y, z, block));
				}
			}
		}
	}

	public static void fillBox(WiajScene scene, int x1, int y1, int z1, int x2, int y2, int z2,
			dev.architectury.registry.registries.RegistrySupplier<Block> block) {
		fillBox(scene, x1, y1, z1, x2, y2, z2, block.get());
	}

	public static void fillBoxState(WiajScene scene, int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
		for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
			for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
				for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
					scene.add(new ActionSetBlock(x, y, z, state));
				}
			}
		}
	}

	public static void clearBox(WiajScene scene, int x1, int y1, int z1, int x2, int y2, int z2) {
		fillBox(scene, x1, y1, z1, x2, y2, z2, Blocks.AIR);
	}
}
