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
 * T3 Endgame Oil: Hydrotreater (with 1 PU Hydrogen Compressor) -> 2x Compressors -> Vacuum Refinery,
 * Vacuum Fractions + Coker, and 2-stage Catalytic Reformer series.
 */
public class CanneryOilEndgameT3 extends CanneryBase {

	@Override
	public ItemStack getIcon() {
		return new ItemStack(ModBlocks.VACUUM_DISTILL.get());
	}

	@Override
	public String getName() {
		return "cannery.oil_endgame_t3";
	}

	@Override
	public CanneryBase[] seeAlso() {
		return new CanneryBase[] {
			Jars.canneries.get(ModBlocks.DERRICK.get().asItem()),
			Jars.canneries.get(ModBlocks.REFINERY.get().asItem()),
			Jars.canneries.get(ModBlocks.CRACKING_TOWER.get().asItem())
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
		VirtualWorld world = new VirtualWorld(33, 28, 19);
		WiajScript script = new WiajScript(world);
		WiajSceneBuilder b = new WiajSceneBuilder(script);

		// =====================================================================
		// Scene 0: Vacuum Refinery (23,1,9) + 2x Compressors at y=1 + Hydrotreater (6,1,9)
		// =====================================================================
		WiajScene s0 = new WiajScene(script);
		b.frameRegion(s0, 10, 1, 6, 28, 10, 12, -45, -30, false, 0.95, 0);
		floor(s0, 33, 19);

		s0.add(oilMachine(ID_MACHINE_BASE, ModBlocks.COMPRESSOR.get().defaultBlockState(), 12, 1, 9, Direction.NORTH, 1.0F));
		s0.add(oilMachine(ID_MACHINE_BASE + 1, ModBlocks.COMPRESSOR.get().defaultBlockState(), 17, 1, 9, Direction.NORTH, 1.0F));
		s0.add(oilMachine(ID_MACHINE_BASE + 2, ModBlocks.VACUUM_DISTILL.get().defaultBlockState(), 23, 1, 9, Direction.NORTH, 1.0F));
		s0.add(new ActionWait(15));

		// Crude -> Comp1 -> Comp2 -> Vacuum Refinery (all at y=1!)
		b.placePipePath(s0, crude(), new BlockPos[] { new BlockPos(0, 1, 9), new BlockPos(10, 1, 9) }, null, Direction.EAST);
		b.placePipePath(s0, crude(), new BlockPos[] { new BlockPos(14, 1, 9), new BlockPos(15, 1, 9) }, Direction.WEST, Direction.EAST);
		b.placePipePath(s0, crude(), new BlockPos[] { new BlockPos(19, 1, 9), new BlockPos(20, 1, 9), new BlockPos(20, 1, 8), new BlockPos(21, 1, 8) }, Direction.WEST, Direction.EAST);
		// Vacuum Refinery sour gas out (24,1,8) EAST -> (32,1,8)
		BlockPos[] pSour = b.placePipePath(s0, sourGas(), new BlockPos[] { new BlockPos(25, 1, 8), new BlockPos(32, 1, 8) }, Direction.WEST, null);

		s0.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_SOUR_GAS, 1.5, pSour)));
		s0.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(25, 1, 8, 30, 2, 9, 0xFFEEDD33).xray()));
		s0.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t3.0.sour_trap", null)));
		s0.add(new ActionWait(85));

		// Part 2: Add Hydrotreater (6,1,9) + Hydrogen 1 PU Compressor (6,1,3)
		s0.add(new ActionRemoveActor(ID_FLOW_BASE));
		s0.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		b.frameRegion(s0, 3, 1, 2, 28, 10, 12, -45, -30, false, 0.72, 20);

		s0.add(oilMachine(ID_MACHINE_BASE + 3, ModBlocks.HYDROTREATER.get().defaultBlockState(), 6, 1, 9, Direction.NORTH, 1.0F));
		s0.add(oilMachine(ID_MACHINE_BASE + 4, ModBlocks.COMPRESSOR.get().defaultBlockState(), 6, 1, 3, Direction.NORTH, 1.0F));
		s0.add(new ActionWait(15));

		// Clear old crude segment (8..10) & sour gas (25..32) and replace cleanly (tiles auto-cleared!)
		b.clearRegion(s0, 0, 1, 9, 10, 1, 9);
		b.clearRegion(s0, 25, 1, 8, 32, 1, 8);
		b.placePipePath(s0, crude(), new BlockPos[] { new BlockPos(0, 1, 9), new BlockPos(3, 1, 9), new BlockPos(3, 1, 8), new BlockPos(4, 1, 8) }, null, Direction.EAST);
		// Hydrogen -> H2 Compressor (5,1,3) -> out (6,1,4) -> Hydrotreater (5,1,8)
		BlockPos[] pH2 = b.placePipePath(s0, hydrogen(), new BlockPos[] { new BlockPos(0, 1, 3), new BlockPos(4, 1, 3) }, null, Direction.EAST);
		b.placePipePath(s0, hydrogen(), new BlockPos[] { new BlockPos(6, 1, 5), new BlockPos(6, 1, 7), new BlockPos(5, 1, 7) }, Direction.NORTH, Direction.SOUTH);
		// Desulfurized oil: Hydrotreater (7,1,10) -> Comp1 (11,1,9)
		b.placePipePath(s0, desulfurized(), new BlockPos[] { new BlockPos(8, 1, 10), new BlockPos(10, 1, 10), new BlockPos(10, 1, 9) }, Direction.WEST, Direction.EAST);
		// Reform gas out (25,1,8) -> (32,1,8)
		BlockPos[] pRefGas = b.placePipePath(s0, reformGas(), new BlockPos[] { new BlockPos(25, 1, 8), new BlockPos(32, 1, 8) }, Direction.WEST, null);

		s0.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_REFORM_GAS, 1.5, pRefGas)));
		s0.add(new ActionCreateActor(ID_FLOW_BASE + 1, new OilWiajActors.ActorFluidFlow(COL_HYDROGEN, 1.5, pH2)));
		s0.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(5, 1, 8, 8, 8, 11, 0xFF55FF88)));
		s0.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t3.0.hydro_ok", "catalytic_converter")));
		s0.add(new ActionWait(105));

		s0.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s0.add(new ActionRemoveActor(ID_FLOW_BASE));
		s0.add(new ActionRemoveActor(ID_FLOW_BASE + 1));
		s0.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s0);

		// =====================================================================
		// Scene 1: Vacuum Fractions (Fraction Tower + Coker on Oilburner)
		// =====================================================================
		WiajScene s1 = new WiajScene(script);
		b.frameRegion(s1, 21, 1, 1, 31, 26, 16, -45, -24, true, 0.65, 25);

		s1.add(oilMachine(ID_MACHINE_BASE + 5, ModBlocks.FRACTION_TOWER.get().defaultBlockState(), 29, 1, 3, Direction.WEST, 1.0F));
		s1.add(oilMachine(ID_MACHINE_BASE + 6, ModBlocks.OILBURNER.get().defaultBlockState(), 29, 1, 14, Direction.WEST, 1.0F));
		s1.add(oilMachine(ID_MACHINE_BASE + 7, ModBlocks.COKER.get().defaultBlockState(), 29, 3, 14, Direction.WEST, 1.0F, false));
		s1.add(new ActionWait(15));

		// Light vacuum: Vacuum Refinery north-east port (24,1,8) -> Fraction Tower (28,1,3)
		b.placePipePath(s1, lightVacuum(), new BlockPos[] {
				new BlockPos(24, 1, 7), new BlockPos(24, 1, 3), new BlockPos(27, 1, 3)
		}, Direction.SOUTH, Direction.EAST);
		// Heavy vacuum: Vacuum Refinery (24,1,10) -> Coker (28,3,13)
		b.placePipePath(s1, heavyVacuum(), new BlockPos[] {
				new BlockPos(25, 1, 10), new BlockPos(25, 1, 13), new BlockPos(25, 3, 13), new BlockPos(27, 3, 13)
		}, Direction.WEST, Direction.EAST);

		s1.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(28, 1, 2, 31, 4, 5, 0xFF42A5F5)));
		s1.add(new ActionCreateActor(ID_HIGHLIGHT_BASE + 1, new OilWiajActors.ActorWorldHighlight(28, 1, 13, 31, 26, 16, 0xFF90A4AE)));
		s1.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFF26A69A, null,
				"cannery.oil.card.t3_vac", "cannery.oil.card.t3_vac.0", "cannery.oil.card.t3_vac.1", "cannery.oil.card.t3_vac.2")));
		s1.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t3.1.vac_fractions", null)));
		s1.add(new ActionWait(105));

		s1.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s1.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE + 1));
		s1.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s1.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s1);

		// =====================================================================
		// Scene 2: 2-Stage Catalytic Reformer Series + Endgame Summary
		// =====================================================================
		WiajScene s2 = new WiajScene(script);
		b.frameRegion(s2, 5, 1, 12, 19, 8, 17, -45, -28, false, 0.90, 20);

		s2.add(oilMachine(ID_MACHINE_BASE + 8, ModBlocks.CATALYTIC_REFORMER.get().defaultBlockState(), 8, 1, 15, Direction.NORTH, 1.0F));
		s2.add(oilMachine(ID_MACHINE_BASE + 9, ModBlocks.CATALYTIC_REFORMER.get().defaultBlockState(), 16, 1, 15, Direction.NORTH, 1.0F));
		s2.add(new ActionWait(15));

		// Heating Oil -> Reformer 1 (6,1,15) -> Naphtha -> Reformer 2 (14,1,15) -> Reformate (18,1,15)
		b.placePipePath(s2, heatingOil(), new BlockPos[] { new BlockPos(0, 1, 15), new BlockPos(5, 1, 15) }, null, Direction.EAST);
		b.placePipePath(s2, naphtha(), new BlockPos[] { new BlockPos(11, 1, 15), new BlockPos(13, 1, 15) }, Direction.WEST, Direction.EAST);
		BlockPos[] pRefOut = b.placePipePath(s2, reformate(), new BlockPos[] { new BlockPos(19, 1, 15), new BlockPos(23, 1, 15) }, Direction.WEST, null);

		s2.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_REFORMATE, 1.5, pRefOut)));
		s2.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(6, 1, 13, 11, 8, 18, 0xFFEC407A)));
		s2.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.t3.2.reformer", "catalytic_converter")));
		s2.add(new ActionWait(95));

		s2.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s2.add(new ActionRemoveActor(ID_FLOW_BASE));
		s2.add(new ActionRemoveActor(ID_PANEL_MAIN));

		// Full-screen summary card (exempt from 3D occlusion check)
		s2.add(new ActionCreateActor(ID_PANEL_MAIN,
				new ActorFancyPanel(com.hbm_m.wiaj.actor.WiajFonts.font(), 0, 0, new Object[][] {
					{ tr("cannery.oil.t3.2.summary.0") },
					{ tr("cannery.oil.t3.2.summary.1") },
					{ tr("cannery.oil.t3.2.summary.2") },
					{ tr("cannery.oil.t3.2.summary.3") }
				}, 250)
				.setBackgroundOcclusionExempt(true)
				.setColors(CanneryBase.colorGold)
				.setOrientation(ActorFancyPanel.Orientation.CENTER)));
		s2.add(new ActionWait(120));
		s2.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s2);

		return script;
	}
}
