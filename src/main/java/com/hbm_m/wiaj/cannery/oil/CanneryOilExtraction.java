package com.hbm_m.wiaj.cannery.oil;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.item.ModItems;
import com.hbm_m.wiaj.VirtualWorld;
import com.hbm_m.wiaj.WiajScene;
import com.hbm_m.wiaj.WiajScript;
import com.hbm_m.wiaj.action.ActionCreateActor;
import com.hbm_m.wiaj.action.ActionRemoveActor;
import com.hbm_m.wiaj.action.ActionSetBlock;
import com.hbm_m.wiaj.action.ActionWait;
import com.hbm_m.wiaj.actor.ActorFancyPanel;
import com.hbm_m.wiaj.actor.ActorPlayer;
import com.hbm_m.wiaj.builder.WiajSceneBuilder;
import com.hbm_m.wiaj.cannery.CanneryBase;
import com.hbm_m.wiaj.cannery.Jars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static com.hbm_m.wiaj.cannery.oil.OilWiajHelpers.*;

/**
 * Oil extraction progression: finding deposits, Oil Derrick, Pumpjack, and Hydraulic Fracking Tower.
 */
public class CanneryOilExtraction extends CanneryBase {

	@Override
	public ItemStack getIcon() {
		return new ItemStack(ModBlocks.DERRICK.get());
	}

	@Override
	public String getName() {
		return "cannery.oil_extraction";
	}

	@Override
	public CanneryBase[] seeAlso() {
		return new CanneryBase[] {
			Jars.canneries.get(ModBlocks.REFINERY.get().asItem()),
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
		VirtualWorld world = new VirtualWorld(21, 34, 15);
		WiajScript script = new WiajScript(world);
		WiajSceneBuilder b = new WiajSceneBuilder(script);

		BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
		BlockState stone = Blocks.STONE.defaultBlockState();
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockState oilOre = ModBlocks.ORE_OIL.get().defaultBlockState();
		BlockState bedrockOil = ModBlocks.ORE_BEDROCK_OIL.get().defaultBlockState();
		BlockState deadDirt = ModBlocks.DIRT_DEAD.get().defaultBlockState();
		BlockState oilyDirt = ModBlocks.DIRT_OILY.get().defaultBlockState();
		BlockState oilSpill = ModBlocks.OIL_SPILL.get().defaultBlockState();
		BlockState drillPipe = Blocks.IRON_BARS.defaultBlockState();
		BlockState concrete = ModBlocks.CONCRETE_SMOOTH.get().defaultBlockState();

		// =====================================================================
		// Scene 0: Finding oil (geological cutaway)
		// =====================================================================
		WiajScene s0 = new WiajScene(script);
		b.frameRegion(s0, 3, 0, 2, 17, 10, 13, -45, -30, false, 1.25, 0);

		for (int x = 0; x < 21; x++) {
			for (int z = 0; z < 15; z++) {
				s0.add(new ActionSetBlock(x, 0, z, bedrock));
				if (z >= 2) {
					for (int y = 1; y <= 5; y++) s0.add(new ActionSetBlock(x, y, z, stone));
					s0.add(new ActionSetBlock(x, 6, z, grass));
				}
			}
		}

		// Left: crude deposit + 1x1 spill shaft
		for (int x = 4; x <= 7; x++) for (int z = 4; z <= 7; z++) s0.add(new ActionSetBlock(x, 6, z, deadDirt));
		for (int x = 5; x <= 7; x++) for (int y = 2; y <= 3; y++) for (int z = 4; z <= 6; z++) {
			s0.add(new ActionSetBlock(x, y, z, oilOre));
		}
		s0.add(new ActionSetBlock(6, 4, 5, Blocks.AIR.defaultBlockState()));
		s0.add(new ActionSetBlock(6, 5, 5, Blocks.AIR.defaultBlockState()));
		s0.add(new ActionSetBlock(6, 6, 5, Blocks.AIR.defaultBlockState()));
		s0.add(new ActionSetBlock(6, 3, 5, oilSpill));

		// Right: bedrock oil deposit (no hole)
		for (int x = 12; x <= 15; x++) for (int z = 5; z <= 8; z++) s0.add(new ActionSetBlock(x, 6, z, deadDirt));
		for (int x = 12; x <= 14; x++) for (int z = 5; z <= 7; z++) s0.add(new ActionSetBlock(x, 0, z, bedrockOil));

		net.minecraft.nbt.CompoundTag playerTag = new net.minecraft.nbt.CompoundTag();
		playerTag.putDouble("x", 6.5);
		playerTag.putDouble("y", 7.0);
		playerTag.putDouble("z", 9.5);
		playerTag.putFloat("yaw", 180.0F);
		s0.add(new ActionCreateActor(ID_PLAYER, new ActorPlayer(playerTag)));
		s0.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(5, 2, 4, 8, 4, 7, 0xFFFFCC33).xray()));
		s0.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.ext.0.find", "oil_detector")));
		s0.add(new ActionWait(95));

		s0.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s0.add(new ActionCreateActor(ID_HIGHLIGHT_BASE + 1, new OilWiajActors.ActorWorldHighlight(12, 0, 5, 15, 1, 8, 0xFFCC44FF).xray()));
		s0.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.ext.0.no_pickaxe", null)));
		s0.add(new ActionWait(85));

		s0.add(new ActionRemoveActor(ID_PLAYER));
		s0.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE + 1));
		script.addScene(s0);

		// =====================================================================
		// Scene 1: Oil Derrick at (6, 7, 6) NORTH — all ports at core y=7
		// =====================================================================
		WiajScene s1 = new WiajScene(script);
		s1.add(new ActionRemoveActor(ID_PANEL_MAIN));
		b.frameRegion(s1, 1, 2, 1, 10, 17, 13, -45, -30, true, 1.20, 20);

		for (int y = 6; y >= 4; y--) {
			s1.add(new ActionSetBlock(6, y, 5, drillPipe));
			s1.add(new ActionWait(4));
		}
		s1.add(oilMachine(ID_MACHINE_BASE, ModBlocks.DERRICK.get().defaultBlockState(), 6, 7, 6, Direction.NORTH, 1.0F));
		s1.add(new ActionWait(15));

		// Core (6,7,6) accepts N/S/E/W at y=7
		b.placeCablePath(s1, new BlockPos[] { new BlockPos(6, 7, 7), new BlockPos(6, 7, 13) }, Direction.NORTH, null);
		BlockPos[] s1Crude = b.placePipePath(s1, crude(), new BlockPos[] { new BlockPos(5, 7, 6), new BlockPos(0, 7, 6) }, Direction.EAST, null);
		BlockPos[] s1Gas = b.placePipePath(s1, natGas(), new BlockPos[] { new BlockPos(6, 7, 5), new BlockPos(6, 7, 2), new BlockPos(6, 7, 0) }, Direction.SOUTH, null);
		s1.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_CRUDE, 1.5, s1Crude)));
		s1.add(new ActionCreateActor(ID_FLOW_BASE + 1, new OilWiajActors.ActorFluidFlow(COL_GAS, 1.5, s1Gas)));

		s1.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFF42A5F5, null,
				"cannery.oil.card.derrick", "cannery.oil.card.derrick.0", "cannery.oil.card.derrick.1", "cannery.oil.card.derrick.2")));
		s1.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.ext.1.derrick", null)));
		s1.add(new ActionWait(100));

		s1.add(new ActionRemoveActor(ID_FLOW_BASE));
		s1.add(new ActionRemoveActor(ID_FLOW_BASE + 1));
		s1.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		script.addScene(s1);

		// =====================================================================
		// Scene 2: Pumpjack at (9, 7, 6) NORTH — side ports at (7,7,5/7), (5,7,5/7)
		// =====================================================================
		WiajScene s2 = new WiajScene(script);
		s2.add(new ActionRemoveActor(ID_MACHINE_BASE));
		s2.add(new ActionRemoveActor(ID_PANEL_MAIN));
		b.clearRegion(s2, 0, 7, 0, 10, 7, 14);
		b.frameRegion(s2, 2, 2, 2, 12, 12, 12, -45, -30, true, 1.25, 20);

		s2.add(oilMachine(ID_MACHINE_BASE, ModBlocks.PUMPJACK.get().defaultBlockState(), 9, 7, 6, Direction.NORTH, 1.0F));
		s2.add(new ActionWait(15));

		// Pumpjack ports at (7,7,7)->S, (5,7,7)->S, (5,7,5)->N
		b.placeCablePath(s2, new BlockPos[] { new BlockPos(7, 7, 8), new BlockPos(7, 7, 13) }, Direction.NORTH, null);
		BlockPos[] s2Crude = b.placePipePath(s2, crude(), new BlockPos[] { new BlockPos(5, 7, 8), new BlockPos(2, 7, 8), new BlockPos(0, 7, 8) }, Direction.NORTH, null);
		BlockPos[] s2Gas = b.placePipePath(s2, natGas(), new BlockPos[] { new BlockPos(5, 7, 4), new BlockPos(5, 7, 0) }, Direction.SOUTH, null);
		s2.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_CRUDE, 1.5, s2Crude)));
		s2.add(new ActionCreateActor(ID_FLOW_BASE + 1, new OilWiajActors.ActorFluidFlow(COL_GAS, 1.5, s2Gas)));

		s2.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFFFFB74D, null,
				"cannery.oil.card.pumpjack", "cannery.oil.card.pumpjack.0", "cannery.oil.card.pumpjack.1", "cannery.oil.card.pumpjack.2")));
		s2.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.ext.2.pumpjack", "desh_ingot")));
		s2.add(new ActionWait(100));

		s2.add(new ActionRemoveActor(ID_FLOW_BASE));
		s2.add(new ActionRemoveActor(ID_FLOW_BASE + 1));
		s2.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s2.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s2);

		// =====================================================================
		// Scene 3: Hydraulic Fracking Tower (1.0F full scale) at (13, 7, 6)
		// =====================================================================
		WiajScene s3 = new WiajScene(script);
		s3.add(new ActionRemoveActor(ID_MACHINE_BASE));
		b.clearRegion(s3, 0, 7, 0, 14, 7, 14);
		b.frameRegion(s3, 9, 0, 2, 18, 32, 12, -45, -26, true, 0.72, 25);

		for (int y = 6; y >= 1; y--) s3.add(new ActionSetBlock(13, y, 6, drillPipe));
		s3.add(oilMachine(ID_MACHINE_BASE + 1, ModBlocks.HYDRAULIC_FRACKINING_TOWER.get().defaultBlockState(), 13, 7, 6, Direction.NORTH, 1.0F));
		s3.add(new ActionWait(18));

		// Core (13,7,6) accepts N/S/E/W at y=7
		BlockPos[] s3Frack = b.placePipePath(s3, frackSol(), new BlockPos[] { new BlockPos(0, 7, 6), new BlockPos(12, 7, 6) }, null, Direction.EAST);
		BlockPos[] s3Crude = b.placePipePath(s3, crude(), new BlockPos[] { new BlockPos(14, 7, 6), new BlockPos(20, 7, 6) }, Direction.WEST, null);
		b.placeCablePath(s3, new BlockPos[] { new BlockPos(13, 7, 7), new BlockPos(13, 7, 14) }, Direction.NORTH, null);
		s3.add(new ActionCreateActor(ID_FLOW_BASE, new OilWiajActors.ActorFluidFlow(COL_FRACKSOL, 1.5, s3Frack)));
		s3.add(new ActionCreateActor(ID_FLOW_BASE + 1, new OilWiajActors.ActorFluidFlow(COL_CRUDE, 1.5, s3Crude)));

		// Surface oil-spot damage (strictly z >= 2) + concrete tunnel safely below at y=1..2
		for (int x = 11; x <= 15; x++) {
			for (int z = 2; z <= 8; z++) {
				if (x == 13 && z == 6) continue;
				s3.add(new ActionSetBlock(x, 6, z, oilyDirt));
			}
		}
		for (int x = 10; x <= 16; x++) {
			for (int y = 1; y <= 3; y++) {
				for (int z = 9; z <= 11; z++) {
					s3.add(new ActionSetBlock(x, y, z, (y == 2 && z == 10) ? Blocks.AIR.defaultBlockState() : concrete));
				}
			}
		}

		s3.add(new ActionCreateActor(ID_HIGHLIGHT_BASE, new OilWiajActors.ActorWorldHighlight(11, 4, 2, 16, 7, 9, 0xFFFF5555).xray()));
		s3.add(new ActionCreateActor(ID_HIGHLIGHT_BASE + 1, new OilWiajActors.ActorWorldHighlight(10, 1, 9, 17, 4, 12, 0xFF55FF88).xray()));
		s3.add(new ActionCreateActor(ID_GUI_OVERLAY, rightCard(0xFFAB47BC, null,
				"cannery.oil.card.fracking", "cannery.oil.card.fracking.0", "cannery.oil.card.fracking.1", "cannery.oil.card.fracking.2")));
		s3.add(new ActionCreateActor(ID_PANEL_MAIN, topCaption("cannery.oil.ext.3.fracking", null)));
		s3.add(new ActionWait(110));

		s3.add(new ActionRemoveActor(ID_FLOW_BASE));
		s3.add(new ActionRemoveActor(ID_FLOW_BASE + 1));
		s3.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE));
		s3.add(new ActionRemoveActor(ID_HIGHLIGHT_BASE + 1));
		s3.add(new ActionRemoveActor(ID_GUI_OVERLAY));
		s3.add(new ActionRemoveActor(ID_PANEL_MAIN));
		script.addScene(s3);

		return script;
	}
}
