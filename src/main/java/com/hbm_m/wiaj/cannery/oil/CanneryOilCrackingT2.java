package com.hbm_m.wiaj.cannery.oil;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.wiaj.VirtualWorld;
import com.hbm_m.wiaj.WiajScene;
import com.hbm_m.wiaj.WiajScript;
import com.hbm_m.wiaj.action.ActionCreateActor;
import com.hbm_m.wiaj.action.ActionRemoveActor;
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
 * T2 Oil Cracking: Industrial Boiler + Stacked Fraction Towers, Catalytic Cracking Tower (1.0F),
 * Buffer Tank + Overflow Priority, and Coker -> Fraction Tower -> Boiler -> 2nd Refinery chain.
 */
public class CanneryOilCrackingT2 extends CanneryBase {

	@Override
	public ItemStack getIcon() {
		return new ItemStack(ModBlocks.CRACKING_TOWER.get());
	}

	@Override
	public String getName() {
		return "cannery.oil_cracking_t2";
	}

	@Override
	public CanneryBase[] seeAlso() {
		return new CanneryBase[] {
			Jars.canneries.get(ModBlocks.DERRICK.get().asItem()),
			Jars.canneries.get(ModBlocks.REFINERY.get().asItem()),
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
		VirtualWorld world = new VirtualWorld(29, 28, 21);
		WiajScript script = new WiajScript(world);
		WiajSceneBuilder b = new WiajSceneBuilder(script);

		// =====================================================================
		// Scene 0: Oilburner (4,1,9) + Industrial Boiler (4,3,9) + Refinery (11,1,9) + 3x Fraction Tower
		// =====================================================================
		WiajScene s0 = new WiajScene(script);
		b.frameRegion(s0, 2, 1, 4, 20, 10, 12, -45, -30, false, 1.00, 0);
		floor(s0, 29, 21);

		s0.add(oilMachine(ID_MACHINE_BASE, ModBlocks.OILBURNER.get().defaultBlockState(), 4, 1, 9, Direction.NORTH, 1.0F));
		s0.add(oilMachine(ID_MACHINE_BASE + 1, ModBlocks.INDUSTRIAL_BOILER.get().defaultBlockState(), 4, 3, 9, Direction.NORTH, 1.0F, false));
		s0.add(oilMachine(ID_MACHINE_BASE + 2, ModBlocks.REFINERY.get().defaultBlockState(), 11, 1, 9, Direction.NORTH, 1.0F));
		for (int i = 0; i < 3; i++) {
			s0.add(oilMachine(ID_MACHINE_BASE + 3 + i, ModBlocks.FRACTION_TOWER.get().defaultBlockState(), 18, 1 + i * 3, 6, Direction.WEST, 1.0F, i == 0));
		}
		s0.add(new ActionWait(15));

		// Crude -> Industrial Boiler west (3,3,9) -> pipe (2,3,9)
		b.placePipePath(s0, crude(), new BlockPos[] { new BlockPos(0, 3, 9), new BlockPos(2, 3, 9) }, null, Direction.EAST);
		// Hot crude: Boiler east (5,3,9) -> Refinery west-south (10,1,10)
		b.placePipePath(s0, hotCrude(), new BlockPos[] {
				new BlockPos(6, 3, 9), new BlockPos(8, 3, 9), new BlockPos(8, 1, 10), new BlockPos(9, 1, 10)
		}, Direction.WEST, Direction.EAST);
		// Power cable to Refinery (10,1,8)
		b.placeCablePath(s0, new BlockPos[] { new BlockPos(9, 1, 8), new BlockPos(7, 1, 8), new BlockPos(7, 1, 0) }, Direction.EAST, null);
		// Refinery (12,1,8) -> Fraction Tower (17,1,6) WEST
		b.placePipePath(s0, heavyOil(), new BlockPos[] {
				new BlockPos(13, 1, 8), new BlockPos(15, 1, 8), new BlockPos(15, 1, 6), new BlockPos(16, 1, 6)
		}, Direction.WEST, Direction.EAST);

		s0.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(3, 3, 8, 6, 8, 11, 0xFFFF8833)));
		s0.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t2.0.boiler", null)));
		s0.add(new ActionWait(70));

		s0.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s0.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(17, 1, 5, 20, 10, 8, 0xFF42A5F5)));
		s0.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t2.0.towers", null)));
		s0.add(new ActionWait(75));

		s0.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s0.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s0);

		// =====================================================================
		// Scene 1: Catalytic Cracking Tower (1.0F) at (12, 1, 16) NORTH
		// =====================================================================
		WiajScene s1 = new WiajScene(script);
		b.frameRegion(s1, 7, 1, 8, 17, 16, 20, -45, -28, true, 0.85, 20);

		s1.add(oilMachine(ID_MACHINE_BASE + 6, ModBlocks.CRACKING_TOWER.get().defaultBlockState(), 12, 1, 16, Direction.NORTH, 1.0F));
		s1.add(new ActionWait(15));

		// Steam from Industrial Boiler top (4,7,9) -> Cracker north-west port (10,1,13) -> pipe (10,1,12)
		BlockPos[] pSteam = b.placePipePath(s1, steam(), new BlockPos[] {
				new BlockPos(4, 8, 9), new BlockPos(4, 9, 9), new BlockPos(9, 9, 9), new BlockPos(9, 9, 12), new BlockPos(9, 1, 12), new BlockPos(10, 1, 12)
		}, Direction.DOWN, Direction.SOUTH);
		// Crude oil into Cracker west port (9,1,14) -> pipe (8,1,14)
		b.placePipePath(s1, crude(), new BlockPos[] { new BlockPos(0, 1, 14), new BlockPos(8, 1, 14) }, null, Direction.EAST);
		// Spent steam out east port (14,1,14) -> pipe (15,1,14)
		b.placePipePath(s1, spentSteam(), new BlockPos[] { new BlockPos(15, 1, 14), new BlockPos(18, 1, 14) }, Direction.WEST, null);

		s1.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_STEAM, 1.6, pSteam)));
		s1.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFFAB47BC, new ItemStack[] { item("bakelite_ingot"), item("rubber_ingot") },
				"cannery.oil.card.t2_crack", "cannery.oil.card.t2_crack.0", "cannery.oil.card.t2_crack.1", "cannery.oil.card.t2_crack.2")));
		s1.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t2.1.cracking", null)));
		s1.add(new ActionWait(110));

		s1.add(new ActionRemoveActor(ID_FLOW_BASE));
		s1.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s1.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s1);

		// =====================================================================
		// Scene 2: Fluid Tank (22, 1, 3) WEST + Priority Branch
		// =====================================================================
		WiajScene s2 = new WiajScene(script);
		b.frameRegion(s2, 11, 1, 1, 24, 9, 11, -45, -30, true, 0.90, 20);

		s2.add(oilMachine(ID_MACHINE_BASE + 7, ModBlocks.FLUID_TANK.get().defaultBlockState(), 22, 1, 3, Direction.WEST, 1.0F));
		s2.add(new ActionWait(15));

		// Refinery (12,1,10) -> Light Oil -> Fluid Tank port (21,1,2) WEST -> pipe (20,1,2)
		BlockPos[] pTank = b.placePipePath(s2, lightOil(), new BlockPos[] {
				new BlockPos(13, 1, 10), new BlockPos(14, 1, 10), new BlockPos(14, 2, 10), new BlockPos(14, 2, 2), new BlockPos(14, 1, 2), new BlockPos(20, 1, 2)
		}, Direction.WEST, Direction.EAST);
		s2.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_LIGHTOIL, 1.5, pTank)));
		s2.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(20, 1, 1, 24, 4, 6, 0xFF42A5F5)));
		s2.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFF42A5F5, null,
				"cannery.oil.card.t2_priority", "cannery.oil.card.t2_priority.0", "cannery.oil.card.t2_priority.1", "cannery.oil.card.t2_priority.2")));
		s2.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t2.2.priority", null)));
		s2.add(new ActionWait(100));

		s2.add(new ActionRemoveActor(ID_FLOW_BASE));
		s2.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s2.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s2.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s2);

		// =====================================================================
		// Scene 3: Coker Chain (Oilburner + Coker -> Fraction Tower -> Boiler -> 2nd Refinery)
		// =====================================================================
		WiajScene s3 = new WiajScene(script);
		// Clear Scene 1 cracker & pipes so there are ZERO collisions
		s3.add(new ActionRemoveActor(ID_MACHINE_BASE + 6));
		b.clearRegion(s3, 0, 1, 12, 28, 10, 20);
		b.clearRegion(s3, 4, 8, 9, 9, 9, 12);
		b.frameRegion(s3, 5, 1, 12, 27, 26, 19, -45, -24, true, 0.65, 25);

		// Oilburner (7,1,15) + Coker (7,3,15) NORTH (1.0F)
		s3.add(oilMachine(ID_MACHINE_BASE + 8, ModBlocks.OILBURNER.get().defaultBlockState(), 7, 1, 15, Direction.NORTH, 1.0F));
		s3.add(oilMachine(ID_MACHINE_BASE + 9, ModBlocks.COKER.get().defaultBlockState(), 7, 3, 15, Direction.NORTH, 1.0F, false));
		// Fraction Tower (13,1,15) NORTH
		s3.add(oilMachine(ID_MACHINE_BASE + 10, ModBlocks.FRACTION_TOWER.get().defaultBlockState(), 13, 1, 15, Direction.NORTH, 1.0F));
		// Oilburner (19,1,15) + Industrial Boiler (19,3,15) NORTH
		s3.add(oilMachine(ID_MACHINE_BASE + 11, ModBlocks.OILBURNER.get().defaultBlockState(), 19, 1, 15, Direction.NORTH, 1.0F));
		s3.add(oilMachine(ID_MACHINE_BASE + 12, ModBlocks.INDUSTRIAL_BOILER.get().defaultBlockState(), 19, 3, 15, Direction.NORTH, 1.0F, false));
		// 2nd Refinery (25,1,15) NORTH
		s3.add(oilMachine(ID_MACHINE_BASE + 13, ModBlocks.REFINERY.get().defaultBlockState(), 25, 1, 15, Direction.NORTH, 1.0F));
		s3.add(new ActionWait(18));

		// Heavy Oil -> Coker west-north port (6,3,14)
		BlockPos[] pCokerIn = b.placePipePath(s3, heavyOil(), new BlockPos[] { new BlockPos(0, 3, 14), new BlockPos(5, 3, 14) }, null, Direction.EAST);
		// Coker Oil -> Coker east-south port (8,3,16) -> Fraction Tower west port (12,1,15)
		b.placePipePath(s3, cokerOil(), new BlockPos[] {
				new BlockPos(9, 3, 16), new BlockPos(10, 3, 16), new BlockPos(10, 1, 15), new BlockPos(11, 1, 15)
		}, Direction.WEST, Direction.EAST);
		// Cracked Oil -> Fraction Tower east port (14,1,15) -> Boiler west port (18,3,15)
		b.placePipePath(s3, crackOil(), new BlockPos[] {
				new BlockPos(15, 1, 15), new BlockPos(16, 1, 15), new BlockPos(16, 3, 15), new BlockPos(17, 3, 15)
		}, Direction.WEST, Direction.EAST);
		// Hot Cracked Oil -> Boiler east port (20,3,15) -> 2nd Refinery west-south port (24,1,16)
		b.placePipePath(s3, hotCrackOil(), new BlockPos[] {
				new BlockPos(21, 3, 15), new BlockPos(22, 3, 15), new BlockPos(22, 1, 16), new BlockPos(23, 1, 16)
		}, Direction.WEST, Direction.EAST);
		// Power cable to 2nd Refinery (24,1,14) NORTH via z=12
		b.placeCablePath(s3, new BlockPos[] { new BlockPos(23, 1, 14), new BlockPos(23, 1, 11) }, Direction.EAST, null);

		s3.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_HEAVYOIL, 1.5, pCokerIn)));
		s3.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(5, 1, 13, 10, 26, 18, 0xFFAAAAAA)));
		s3.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFF90A4AE, new ItemStack[] { item("coke_petroleum") },
				"cannery.oil.card.t2_coker", "cannery.oil.card.t2_coker.0", "cannery.oil.card.t2_coker.1", "cannery.oil.card.t2_coker.2")));
		s3.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t2.3.coker", null)));
		s3.add(new ActionWait(110));

		s3.add(new ActionRemoveActor(ID_FLOW_BASE));
		s3.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s3.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s3.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s3);

		return script;
	}
}
