package com.hbm_m.wiaj.cannery.oil;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.wiaj.VirtualWorld;
import com.hbm_m.wiaj.WiajScene;
import com.hbm_m.wiaj.WiajScript;
import com.hbm_m.wiaj.action.ActionCreateActor;
import com.hbm_m.wiaj.action.ActionRemoveActor;
import com.hbm_m.wiaj.action.ActionSetBlock;
import com.hbm_m.wiaj.action.ActionWait;
import com.hbm_m.wiaj.actor.ActorFancyPanel;
import com.hbm_m.wiaj.builder.WiajSceneBuilder;
import com.hbm_m.wiaj.cannery.CanneryBase;
import com.hbm_m.wiaj.cannery.Jars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

import static com.hbm_m.wiaj.cannery.oil.OilWiajHelpers.*;

/**
 * T1 Oil Refining: Firebox/Oilburner + Boiler + Oil Refinery, Chemical Plants (Desh & Polymer),
 * Fractioning Tower self-heating loop, Flare Stack & Drain.
 */
public class CanneryOilRefineryT1 extends CanneryBase {

	@Override
	public ItemStack getIcon() {
		return new ItemStack(ModBlocks.REFINERY.get());
	}

	@Override
	public String getName() {
		return "cannery.oil_refinery_t1";
	}

	@Override
	public CanneryBase[] seeAlso() {
		return new CanneryBase[] {
			Jars.canneries.get(ModBlocks.DERRICK.get().asItem()),
			Jars.canneries.get(ModBlocks.CRACKING_TOWER.get().asItem()),
			Jars.canneries.get(ModBlocks.VACUUM_DISTILL.get().asItem())
		};
	}

	private static ActorFancyPanel topCaption(String key, String itemId) {
		Object[][] rows = itemId != null
				? new Object[][] { { item(itemId), " " + tr(key) } }
				: new Object[][] { { tr(key) } };
		return new ActorFancyPanel(com.hbm_m.wiaj.actor.WiajFonts.font(), 0, 6, rows, 320)
				.setScreenAnchor(ActorFancyPanel.ScreenAnchor.TOP_CENTER)
				.setColors(CanneryBase.colorBlue);
	}

	private static OilWiajActors.ActorOilFlowchart rightCard(int border, ItemStack[] icons, String title, String... lines) {
		return new OilWiajActors.ActorOilFlowchart(-10, 0, border, icons, title, lines)
				.setScreenAnchor(ActorFancyPanel.ScreenAnchor.MIDDLE_RIGHT);
	}

	@Override
	public WiajScript createScript() {
		VirtualWorld world = new VirtualWorld(25, 14, 19);
		WiajScript script = new WiajScript(world);
		WiajSceneBuilder b = new WiajSceneBuilder(script);

		// =====================================================================
		// Scene 0: Firebox (3,1,9) + Boiler (3,2,9) + Refinery (10,1,9)
		// =====================================================================
		WiajScene s0 = new WiajScene(script);
		b.frameRegion(s0, 1, 1, 6, 13, 10, 12, -45, -30, true, 1.10, 0);
		floor(s0, 25, 19);

		s0.add(oilMachine(ID_MACHINE_BASE, ModBlocks.FIREBOX.get().defaultBlockState(), 3, 1, 9, Direction.NORTH, 1.0F));
		s0.add(oilMachine(ID_MACHINE_BASE + 1, ModBlocks.BOILER.get().defaultBlockState(), 3, 2, 9, Direction.NORTH, 1.0F, false));
		s0.add(oilMachine(ID_MACHINE_BASE + 2, ModBlocks.REFINERY.get().defaultBlockState(), 10, 1, 9, Direction.NORTH, 1.0F));
		s0.add(new ActionWait(15));

		// Crude -> Boiler west port (2,2,9) -> pipe at (1,2,9)
		BlockPos[] pCrude = b.placePipePath(s0, crude(), new BlockPos[] { new BlockPos(0, 2, 9), new BlockPos(1, 2, 9) }, null, Direction.EAST);
		// Hot crude: Boiler east port (4,2,9) -> Refinery west-south corner (9,1,10)
		BlockPos[] pHot = b.placePipePath(s0, hotCrude(), new BlockPos[] {
				new BlockPos(5, 2, 9), new BlockPos(7, 2, 9), new BlockPos(7, 1, 9), new BlockPos(7, 1, 10), new BlockPos(8, 1, 10)
		}, Direction.WEST, Direction.EAST);
		// Power cable to Refinery (9,1,8) WEST
		b.placeCablePath(s0, new BlockPos[] { new BlockPos(8, 1, 8), new BlockPos(6, 1, 8), new BlockPos(6, 1, 0) }, Direction.EAST, null);

		s0.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_CRUDE, 1.5, pCrude)));
		s0.add(new ActionCreateActor(ID_FLOW_BASE + 1, new OilWiajActors.ActorFluidFlow(COL_HOT_CRUDE, 1.5, pHot)));

		s0.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t1.0.core", "fluid_identifier_multi")));
		s0.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFFFFB74D, new ItemStack[] { item("sulfur") },
				"cannery.oil.card.t1_fractions", "cannery.oil.card.t1_fractions.0", "cannery.oil.card.t1_fractions.1",
				"cannery.oil.card.t1_fractions.2", "cannery.oil.card.t1_fractions.3")));
		s0.add(new ActionWait(95));

		s0.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s0.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s0);

		// =====================================================================
		// Scene 1: Chemical Plants at y=1 (19,1,4) WEST and (19,1,14) WEST
		// =====================================================================
		WiajScene s1 = new WiajScene(script);
		b.frameRegion(s1, 9, 1, 2, 21, 9, 16, -45, -30, true, 0.95, 20);

		s1.add(oilMachine(ID_MACHINE_BASE + 3, ModBlocks.CHEMICAL_PLANT.get().defaultBlockState(), 19, 1, 4, Direction.WEST, 1.0F));
		s1.add(oilMachine(ID_MACHINE_BASE + 4, ModBlocks.CHEMICAL_PLANT.get().defaultBlockState(), 19, 1, 14, Direction.WEST, 1.0F));
		s1.add(new ActionWait(15));

		// Refinery (11,1,8) EAST -> ChemPlant1 (18,1,4) WEST
		BlockPos[] pLight = b.placePipePath(s1, lightOil(), new BlockPos[] {
				new BlockPos(12, 1, 8), new BlockPos(14, 1, 8), new BlockPos(14, 1, 4), new BlockPos(17, 1, 4)
		}, Direction.WEST, Direction.EAST);
		// Refinery (11,1,10) SOUTH -> ChemPlant2 (18,1,14) WEST
		BlockPos[] pPetro = b.placePipePath(s1, petroleum(), new BlockPos[] {
				new BlockPos(11, 1, 11), new BlockPos(11, 1, 14), new BlockPos(17, 1, 14)
		}, Direction.NORTH, Direction.EAST);

		s1.add(new ActionCreateActor(ID_FLOW_BASE + 2, new OilWiajActors.ActorFluidFlow(COL_LIGHTOIL, 1.5, pLight)));
		s1.add(new ActionCreateActor(ID_FLOW_BASE + 3, new OilWiajActors.ActorFluidFlow(COL_PETROIL, 1.5, pPetro)));

		s1.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFF4CAF50, new ItemStack[] { item("desh_ingot"), item("polymer_ingot") },
				"cannery.oil.card.t1_main", "cannery.oil.card.t1_main.0", "cannery.oil.card.t1_main.1", "cannery.oil.card.t1_main.2")));
		s1.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t1.1.desh_polymer", null)));
		s1.add(new ActionWait(105));

		s1.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s1.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s1);

		// =====================================================================
		// Scene 2: Fraction Tower (19,1,8) WEST + Oilburner (3,1,9) + Boiler (3,3,9)
		// =====================================================================
		WiajScene s2 = new WiajScene(script);
		b.frameRegion(s2, 1, 1, 5, 22, 9, 15, -45, -30, false, 0.90, 20);

		s2.add(oilMachine(ID_MACHINE_BASE + 5, ModBlocks.FRACTION_TOWER.get().defaultBlockState(), 19, 1, 8, Direction.WEST, 1.0F));
		// Replace Firebox + Boiler(y=2) with Oilburner(y=1..2) + Boiler(y=3)
		s2.add(new ActionRemoveActor(ID_FLOW_BASE));
		s2.add(new ActionRemoveActor(ID_FLOW_BASE + 1));
		b.clearRegion(s2, 0, 2, 9, 1, 2, 9);
		b.clearRegion(s2, 5, 1, 9, 8, 2, 10);
		s2.add(new ActionRemoveActor(ID_MACHINE_BASE));
		s2.add(new ActionRemoveActor(ID_MACHINE_BASE + 1));
		s2.add(oilMachine(ID_MACHINE_BASE, ModBlocks.OILBURNER.get().defaultBlockState(), 3, 1, 9, Direction.NORTH, 1.0F));
		s2.add(oilMachine(ID_MACHINE_BASE + 1, ModBlocks.BOILER.get().defaultBlockState(), 3, 3, 9, Direction.NORTH, 1.0F, false));
		s2.add(new ActionWait(15));

		// Reconnect Boiler at y=3
		b.placePipePath(s2, crude(), new BlockPos[] { new BlockPos(0, 3, 9), new BlockPos(1, 3, 9) }, null, Direction.EAST);
		b.placePipePath(s2, hotCrude(), new BlockPos[] {
				new BlockPos(5, 3, 9), new BlockPos(7, 3, 9), new BlockPos(7, 1, 10), new BlockPos(8, 1, 10)
		}, Direction.WEST, Direction.EAST);
		// Refinery (11,1,8) NORTH -> Naphtha (bridges over lightOil at y=2) -> Fraction Tower (18,1,8) WEST
		b.placePipePath(s2, naphtha(), new BlockPos[] {
				new BlockPos(11, 1, 7), new BlockPos(11, 2, 7), new BlockPos(15, 2, 7), new BlockPos(15, 2, 8), new BlockPos(15, 1, 8), new BlockPos(17, 1, 8)
		}, Direction.SOUTH, Direction.EAST);
		// Fraction Tower north (19,1,6) -> Diesel out (around ChemPlant1)
		b.placePipePath(s2, diesel(), new BlockPos[] {
				new BlockPos(19, 1, 6), new BlockPos(22, 1, 6), new BlockPos(22, 1, 0)
		}, Direction.SOUTH, null);
		// Fraction Tower south (19,1,10) -> Heating Oil (bridges over pPetro at y=2) -> Oilburner south port (3,1,10)
		BlockPos[] pHeat = b.placePipePath(s2, heatingOil(), new BlockPos[] {
				new BlockPos(19, 1, 10), new BlockPos(19, 1, 11), new BlockPos(13, 1, 11), new BlockPos(13, 2, 11), new BlockPos(13, 2, 12), new BlockPos(3, 2, 12), new BlockPos(3, 1, 12), new BlockPos(3, 1, 11)
		}, Direction.NORTH, Direction.NORTH);
		s2.add(new ActionCreateActor(ID_FLOW_BASE + 4, new OilWiajActors.ActorFluidFlow(COL_HEATING, 1.5, pHeat)));
		s2.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(2, 1, 8, 5, 3, 11, 0xFFFF8833)));
		s2.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t1.2.self_heat", null)));
		s2.add(new ActionWait(110));

		s2.add(new ActionRemoveActor(ID_FLOW_BASE + 4));
		s2.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s2.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s2);

		// =====================================================================
		// Scene 3: Flare Stack (16,1,15) NORTH & Drain (8,1,16) WEST
		// =====================================================================
		WiajScene s3 = new WiajScene(script);
		b.frameRegion(s3, 5, 1, 10, 19, 12, 18, -45, -28, false, 0.95, 20);

		s3.add(oilMachine(ID_MACHINE_BASE + 7, ModBlocks.FLARE_STACK.get().defaultBlockState(), 16, 1, 16, Direction.NORTH, 1.0F));
		s3.add(oilMachine(ID_MACHINE_BASE + 8, ModBlocks.MACHINE_DRAIN.get().defaultBlockState(), 8, 1, 16, Direction.EAST, 1.0F));
		s3.add(new ActionWait(15));

		// Flare Stack south port (16,1,17) -> pipe at (16,1,18) routed clear at z=18
		BlockPos[] pFlare = b.placePipePath(s3, natGas(), new BlockPos[] {
				new BlockPos(23, 1, 0), new BlockPos(23, 1, 18), new BlockPos(16, 1, 18)
		}, null, Direction.NORTH);
		// Drain (8,1,16) EAST: body spans x=[6..8], z=16; core (8,1,16) accepts EAST
		b.placePipePath(s3, heavyOil(), new BlockPos[] { new BlockPos(12, 1, 16), new BlockPos(9, 1, 16) }, null, Direction.WEST);
		s3.add(new ActionSetBlock(4, 1, 16, ModBlocks.OIL_SPILL.get().defaultBlockState()));

		s3.add(new ActionCreateActor(ID_FLOW_BASE + 5, new OilWiajActors.ActorFluidFlow(COL_GAS, 1.5, pFlare)));
		s3.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(15, 1, 14, 18, 13, 17, 0xFFFF6633)));
		s3.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t1.3.flare_drain", null)));
		s3.add(new ActionWait(100));

		s3.add(new ActionRemoveActor(ID_FLOW_BASE + 5));
		s3.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s3.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s3);

		return script;
	}
}
