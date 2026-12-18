package com.hbm_m.blockentity;
import com.hbm_m.api.energy.SwitchBlockEntity;
import com.hbm_m.api.energy.WireBlockEntity;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.entity.doors.DoorBlockEntity;
import com.hbm_m.blockentity.bomb.LandMineBlockEntity;
import com.hbm_m.blockentity.bomb.NukeFatManBlockEntity;
import com.hbm_m.blockentity.crates.DeshCrateBlockEntity;
import com.hbm_m.blockentity.crates.IronCrateBlockEntity;
import com.hbm_m.blockentity.crates.SteelCrateBlockEntity;
import com.hbm_m.blockentity.crates.TemplateCrateBlockEntity;
import com.hbm_m.blockentity.crates.TungstenCrateBlockEntity;
import com.hbm_m.blockentity.machines.AnvilBlockEntity;
import com.hbm_m.blockentity.machines.BatterySocketBlockEntity;
import com.hbm_m.blockentity.machines.BlastFurnaceBlockEntity;
import com.hbm_m.blockentity.machines.MachineBlastFurnaceBlockEntity;
import com.hbm_m.blockentity.machines.DeconBlockEntity;
import com.hbm_m.blockentity.machines.TestBlockEntity;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.blockentity.machines.FluidExhaustBlockEntity;
import com.hbm_m.blockentity.machines.FluidPumpBlockEntity;
import com.hbm_m.blockentity.machines.FluidValveBlockEntity;
import com.hbm_m.blockentity.machines.GeigerCounterBlockEntity;
import com.hbm_m.blockentity.machines.HeatingOvenBlockEntity;
import com.hbm_m.blockentity.machines.LaunchPadBlockEntity;
import com.hbm_m.blockentity.machines.LaunchPadRustedBlockEntity;
import com.hbm_m.blockentity.machines.CargoElevatorBlockEntity;
import com.hbm_m.blockentity.machines.MachineAdvancedAssemblerBlockEntity;
import com.hbm_m.blockentity.machines.MachineArcWelderBlockEntity;
import com.hbm_m.blockentity.machines.MachineAssemblerBlockEntity;
import com.hbm_m.blockentity.machines.MachineBatteryBlockEntity;
import com.hbm_m.blockentity.machines.MachineBreederBlockEntity;
import com.hbm_m.blockentity.machines.MachineCatalyticReformerBlockEntity;
import com.hbm_m.blockentity.machines.MachineCentrifugeBlockEntity;
import com.hbm_m.blockentity.machines.MachineChemicalFactoryBlockEntity;
import com.hbm_m.blockentity.machines.MachineChemicalPlantBlockEntity;
import com.hbm_m.blockentity.machines.MachineChungusBlockEntity;
import com.hbm_m.blockentity.machines.MachineCoolingTowerBlockEntity;
import com.hbm_m.blockentity.machines.MachineCoreEmitterBlockEntity;
import com.hbm_m.blockentity.machines.MachineCoreInjectorBlockEntity;
import com.hbm_m.blockentity.machines.MachineCoreReceiverBlockEntity;
import com.hbm_m.blockentity.machines.MachineCrackingTowerBlockEntity;
import com.hbm_m.blockentity.machines.MachineCrucibleBlockEntity;
import com.hbm_m.blockentity.machines.MachineCrystallizerBlockEntity;
import com.hbm_m.blockentity.machines.MachineCyclotronBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionTorusBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionKlystronBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionKlystronCreativeBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionBreederBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionCollectorBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionCouplerBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionBoilerBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionMhdtBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionPlasmaForgeBlockEntity;
import com.hbm_m.blockentity.machines.fusion.StructTorusCoreBlockEntity;
import com.hbm_m.blockentity.machines.MachineDerrickBlockEntity;
import com.hbm_m.blockentity.machines.MachineDeuteriumTowerBlockEntity;
import com.hbm_m.blockentity.machines.MachineFelBlockEntity;
import com.hbm_m.blockentity.machines.MachineFlareStackBlockEntity;
import com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity;
import com.hbm_m.blockentity.machines.MachineFrackingTowerBlockEntity;
import com.hbm_m.blockentity.machines.MachineFractionTowerBlockEntity;
import com.hbm_m.blockentity.machines.MachineElectricFurnaceBlockEntity;
import com.hbm_m.blockentity.machines.MachineFurnaceBrickBlockEntity;
import com.hbm_m.blockentity.machines.MachineFurnaceIronBlockEntity;
import com.hbm_m.blockentity.machines.MachineFurnaceSteelBlockEntity;
import com.hbm_m.blockentity.machines.MachineGasCentBlockEntity;
import com.hbm_m.blockentity.machines.MachineHydrotreaterBlockEntity;
import com.hbm_m.blockentity.machines.MachineIndustrialBoilerBlockEntity;
import com.hbm_m.blockentity.machines.MachineIndustrialTurbineBlockEntity;
import com.hbm_m.blockentity.machines.MachineLiquefactorBlockEntity;
import com.hbm_m.blockentity.machines.MachineMiningDrillBlockEntity;
import com.hbm_m.blockentity.machines.MachineMixerBlockEntity;
import com.hbm_m.blockentity.machines.MachineOreSlopperBlockEntity;
import com.hbm_m.blockentity.machines.MachinePressBlockEntity;
import com.hbm_m.blockentity.machines.MachinePumpjackBlockEntity;
import com.hbm_m.blockentity.machines.MachineRadarBlockEntity;
import com.hbm_m.blockentity.machines.MachineRadarScreenBlockEntity;
import com.hbm_m.blockentity.machines.MachineRbmkConsoleBlockEntity;
import com.hbm_m.blockentity.machines.MachineRefineryBlockEntity;
import com.hbm_m.blockentity.machines.MachineShredderBlockEntity;
import com.hbm_m.blockentity.machines.MachineSilexBlockEntity;
import com.hbm_m.blockentity.machines.MachineSolarBoilerBlockEntity;
import com.hbm_m.blockentity.machines.MachineSolderingStationBlockEntity;
import com.hbm_m.blockentity.machines.MachineSteamCondenserBlockEntity;
import com.hbm_m.blockentity.machines.MachineSteamTurbineBlockEntity;
import com.hbm_m.blockentity.machines.MachineSubstationBlockEntity;
import com.hbm_m.blockentity.machines.MachineTowerSmallBlockEntity;
import com.hbm_m.blockentity.machines.MachineTurbofanBlockEntity;
import com.hbm_m.blockentity.machines.MachineVacuumDistillBlockEntity;
import com.hbm_m.blockentity.machines.MachineWatzPowerplantBlockEntity;
import com.hbm_m.blockentity.machines.MachineWoodBurnerBlockEntity;
import com.hbm_m.blockentity.machines.MachineZirnoxBlockEntity;
import com.hbm_m.blockentity.machines.MachineZirnoxDestroyedBlockEntity;
import com.hbm_m.blockentity.machines.TransitionSealBlockEntity;
import com.hbm_m.blockentity.machines.UniversalMachinePartBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKAbsorberBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKAutoloaderBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKBlankBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKBoilerBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKControlAutoBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKControlManualBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKCoolerBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKCraneConsoleBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKGaugeBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKGraphBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKHeaterBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKIndicatorBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKDisplayBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKKeyPadBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKLeverBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKModeratorBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKNumitronBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKOutgasserBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKPanelBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKTerminalBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKReflectorBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKRodBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKSteamInletBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKSteamOutletBlockEntity;
import com.hbm_m.blockentity.machines.rbmk.RBMKStorageBlockEntity;
import com.hbm_m.lib.RefStrings;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;


public class ModBlockEntities {

	public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
			DeferredRegister.create(RefStrings.MODID, Registries.BLOCK_ENTITY_TYPE);

	/** R6c: 1:1 TileEntityCrashedBomb / TileEntityFireworks. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.CrashedBombBlockEntity>> CRASHED_BOMB =
		BLOCK_ENTITIES.register("crashed_bomb", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.CrashedBombBlockEntity::new, ModBlocks.DUD_BALEFIRE.get(), ModBlocks.DUD_CONVENTIONAL.get(), ModBlocks.DUD_NUKE.get(), ModBlocks.DUD_SALTED.get()).build(null));
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.FireworksBlockEntity>> FIREWORKS =
		BLOCK_ENTITIES.register("fireworks", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.FireworksBlockEntity::new, ModBlocks.FIREWORKS.get()).build(null));

	/** R7p: 1:1 TileEntityWatzStruct. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.machines.WatzBlocks.StructCoreBlockEntity>> STRUCT_WATZ_CORE =
		BLOCK_ENTITIES.register("struct_watz_core", () ->
			BlockEntityType.Builder.of(com.hbm_m.block.machines.WatzBlocks.StructCoreBlockEntity::new, ModBlocks.STRUCT_WATZ_CORE.get()).build(null));

	/** R7o: 1:1 TileEntityHatch. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.machines.SealBlocks.HatchBlockEntity>> SEAL_HATCH =
		BLOCK_ENTITIES.register("seal_hatch", () ->
			BlockEntityType.Builder.of(com.hbm_m.block.machines.SealBlocks.HatchBlockEntity::new, ModBlocks.SEAL_HATCH.get()).build(null));

	/** R7n: 1:1 TileEntityBlastDoor. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.entity.doors.BlastDoorBlockEntity>> BLAST_DOOR_ENTITY =
		BLOCK_ENTITIES.register("blast_door", () ->
			BlockEntityType.Builder.of(com.hbm_m.block.entity.doors.BlastDoorBlockEntity::new, ModBlocks.BLAST_DOOR.get()).build(null));

	// dummy_block_blast BE упразднён вместе с блоком (рама — universal_machine_part).


	/** R7k: 1:1 CranePartitioner.TileEntityCranePartitioner. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.CranePartitionerBlockEntity>> CRANE_PARTITIONER =
		BLOCK_ENTITIES.register("crane_partitioner", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.network.CranePartitionerBlockEntity::new, ModBlocks.CRANE_PARTITIONER.get()).build(null));

	/** R7j: 1:1 TileEntityPipeAnchor. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.PipeAnchorBlockEntity>> PIPE_ANCHOR =
		BLOCK_ENTITIES.register("pipe_anchor", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.network.PipeAnchorBlockEntity::new, ModBlocks.PIPE_ANCHOR.get()).build(null));

	/** 1:1 TileEntityPipeExhaustAnchor. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.ExhaustPipeAnchorBlockEntity>> PIPE_ANCHOR_EXHAUST =
		BLOCK_ENTITIES.register("pipe_anchor_exhaust", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.network.ExhaustPipeAnchorBlockEntity::new, ModBlocks.PIPE_ANCHOR_EXHAUST.get()).build(null));

	/** 1:1 TileEntityPneumaticPipeAnchor. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.PneumaticPipeAnchorBlockEntity>> PIPE_ANCHOR_PNEUMATIC =
		BLOCK_ENTITIES.register("pipe_anchor_pneumatic", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.network.PneumaticPipeAnchorBlockEntity::new, ModBlocks.PIPE_ANCHOR_PNEUMATIC.get()).build(null));

	/** R7i: 1:1 FluidDuctBox/FluidDuctBoxExhaust (TileEntityPipeBaseNT/TileEntityPipeExhaust). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.BoxDuctBlockEntities.Pipe>> FLUID_DUCT_BOX =
		BLOCK_ENTITIES.register("fluid_duct_box", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.network.BoxDuctBlockEntities.Pipe::new, ModBlocks.FLUID_DUCT_BOX.get(), ModBlocks.FLUID_DUCT_EXHAUST.get()).build(null));

	/** R7i: 1:1 PowerCableBox (TileEntityCableBaseNT). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.BoxDuctBlockEntities.Cable>> RED_CABLE_BOX =
		BLOCK_ENTITIES.register("red_cable_box", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.network.BoxDuctBlockEntities.Cable::new, ModBlocks.RED_CABLE_BOX.get()).build(null));

	/** R7h: 1:1 TileEntityPipePaintable / TileEntityPipeExhaustPaintable. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.PaintableDuctBlockEntity>> FLUID_DUCT_PAINTABLE =
		BLOCK_ENTITIES.register("fluid_duct_paintable", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.network.PaintableDuctBlockEntity::new, ModBlocks.FLUID_DUCT_PAINTABLE.get(), ModBlocks.FLUID_DUCT_PAINTABLE_BLOCK_EXHAUST.get()).build(null));

	/** Zugsystem: 1:1 RailStandardSwitch.TileEntityRailSwitch (rail_large_switch, rail_large_switch_flipped). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.rail.RailSwitchBlockEntity>> RAIL_SWITCH =
		BLOCK_ENTITIES.register("rail_switch", () ->
			BlockEntityType.Builder.of(com.hbm_m.block.rail.RailSwitchBlockEntity::new, ModBlocks.RAIL_LARGE_SWITCH.get(), ModBlocks.RAIL_LARGE_SWITCH_FLIPPED.get()).build(null));

	/** R7e: 1:1 TileEntityCableSwitch (cable_switch, cable_detector). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.api.energy.CableSwitchBlockEntity>> CABLE_SWITCH =
		BLOCK_ENTITIES.register("cable_switch", () ->
			BlockEntityType.Builder.of(com.hbm_m.api.energy.CableSwitchBlockEntity::new, ModBlocks.CABLE_SWITCH.get(), ModBlocks.CABLE_DETECTOR.get()).build(null));

	/** R7e: 1:1 CableDiode.TileEntityDiode. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.api.energy.CableDiodeBlockEntity>> CABLE_DIODE =
		BLOCK_ENTITIES.register("cable_diode", () ->
			BlockEntityType.Builder.of(com.hbm_m.api.energy.CableDiodeBlockEntity::new, ModBlocks.CABLE_DIODE.get()).build(null));

	/** R7a: Chicago Pile MK1. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.Fuel>> GRAPHITE_PILE_FUEL =
		BLOCK_ENTITIES.register("graphite_pile_fuel", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.Fuel::new, ModBlocks.BLOCK_GRAPHITE_FUEL.get()).build(null));

	/** R7a: Chicago Pile MK1. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.BreedingFuel>> GRAPHITE_PILE_BREEDING =
		BLOCK_ENTITIES.register("graphite_pile_breeding", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.BreedingFuel::new, ModBlocks.BLOCK_GRAPHITE_LITHIUM.get()).build(null));

	/** R7a: Chicago Pile MK1. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.Detector>> GRAPHITE_PILE_DETECTOR =
		BLOCK_ENTITIES.register("graphite_pile_detector", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.Detector::new, ModBlocks.BLOCK_GRAPHITE_DETECTOR.get()).build(null));

	/** R7a: Chicago Pile MK1. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.Source>> GRAPHITE_PILE_SOURCE =
		BLOCK_ENTITIES.register("graphite_pile_source", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.GraphitePileBlockEntities.Source::new, ModBlocks.BLOCK_GRAPHITE_PLUTONIUM.get(), ModBlocks.BLOCK_GRAPHITE_SOURCE.get()).build(null));

	/** R6d: 1:1 TileEntityGeysir. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.GeysirBlockEntity>> GEYSIR =
		BLOCK_ENTITIES.register("geysir", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.GeysirBlockEntity::new, ModBlocks.GEYSIR_NETHER.get(), ModBlocks.GEYSIR_CHLORINE.get()).build(null));

	/** R6d: 1:1 TileEntityTrappedBrick. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.TrappedBrickBlockEntity>> TRAPPED_BRICK =
		BLOCK_ENTITIES.register("trapped_brick", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.TrappedBrickBlockEntity::new, ModBlocks.BRICK_JUNGLE_TRAP.get()).build(null));

	/** R6d: 1:1 TileEntityVent. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.deco.VentBlockEntity>> VENT =
		BLOCK_ENTITIES.register("vent", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.deco.VentBlockEntity::new, ModBlocks.VENT_CHLORINE.get(), ModBlocks.VENT_CLOUD.get(), ModBlocks.VENT_PINK_CLOUD.get()).build(null));

	/** R6c: 1:1 BlockVolcano.TileEntityVolcanoCore. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.VolcanoCoreBlockEntity>> VOLCANO_CORE =
		BLOCK_ENTITIES.register("volcano_core", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.VolcanoCoreBlockEntity::new, ModBlocks.VOLCANO_CORE.get(), ModBlocks.VOLCANO_RAD_CORE.get()).build(null));

	/** R6c: 1:1 TileEntityCharge. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.ChargeBlockEntity>> CHARGE =
		BLOCK_ENTITIES.register("charge", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.ChargeBlockEntity::new, ModBlocks.CHARGE_DYNAMITE.get(), ModBlocks.CHARGE_MINER.get(), ModBlocks.CHARGE_C4.get(), ModBlocks.CHARGE_SEMTEX.get()).build(null));

	/** R6c: 1:1 BlockFissure.TileEntityFissure. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.FissureBlockEntity>> FISSURE =
		BLOCK_ENTITIES.register("fissure", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.FissureBlockEntity::new, ModBlocks.ORE_VOLCANO.get()).build(null));

	/** 1:1 TileEntityDecoBlockAltF (statue_elb_f, RenderDecoBlockAlt). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.StatueBlockEntity>> STATUE_ELB_F =
		BLOCK_ENTITIES.register("statue_elb_f", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.StatueBlockEntity::new, ModBlocks.STATUE_ELB_F.get()).build(null));

	/** R6b: 1:1 TileEntityFileCabinet. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.FileCabinetBlockEntity>> FILE_CABINET =
		BLOCK_ENTITIES.register("file_cabinet", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.FileCabinetBlockEntity::new, ModBlocks.FILE_CABINET.get(), ModBlocks.FILE_CABINET_STEEL.get()).build(null));

	/** Restport: 1:1 TileEntityObjTester. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.ObjTesterBlockEntity>> OBJ_TESTER =
		BLOCK_ENTITIES.register("obj_tester", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.ObjTesterBlockEntity::new, ModBlocks.OBJ_TESTER.get()).build(null));

	/** R6b: 1:1 TileEntityBobble / TileEntitySnowglobe / TileEntityPlushie. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.TrinketBlockEntity>> TRINKET =
		BLOCK_ENTITIES.register("trinket", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.TrinketBlockEntity::new, ModBlocks.BOBBLEHEAD.get(), ModBlocks.SNOWGLOBE.get(), ModBlocks.PLUSHIE.get()).build(null));

	/** R6b: 1:1 TileEntitySkeletonHolder / TileEntityVendingMachine. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.SkeletonHolderBlockEntity>> SKELETON_HOLDER =
		BLOCK_ENTITIES.register("skeleton_holder", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.SkeletonHolderBlockEntity::new, ModBlocks.SKELETON_HOLDER.get()).build(null));
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.VendingMachineBlockEntity>> VENDING_MACHINE =
		BLOCK_ENTITIES.register("vending_machine", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.VendingMachineBlockEntity::new, ModBlocks.VENDING_MACHINE.get(), ModBlocks.VENDING_MACHINE_SNACKS.get()).build(null));

	/** R6b: 1:1 TileEntityEmitter / TileEntityPartEmitter. */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.EmitterBlockEntity>> DECO_EMITTER =
		BLOCK_ENTITIES.register("deco_emitter", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.EmitterBlockEntity::new, ModBlocks.DECO_EMITTER.get()).build(null));
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.PartEmitterBlockEntity>> PART_EMITTER =
		BLOCK_ENTITIES.register("part_emitter", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.PartEmitterBlockEntity::new, ModBlocks.PART_EMITTER.get()).build(null));

	/** R6b: 1:1 TileEntityDecoBlock (boxcar, boat). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.DecoBlockEntity>> DECO_BLOCK =
		BLOCK_ENTITIES.register("deco_block", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.DecoBlockEntity::new, ModBlocks.BOXCAR.get(), ModBlocks.BOAT.get()).build(null));

	/** R6b: Laterne (1:1 TileEntityLantern). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.LanternBlockEntity>> LANTERN =
		BLOCK_ENTITIES.register("lantern", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.LanternBlockEntity::new, ModBlocks.LANTERN.get()).build(null));

	/** R6b: Flutlicht (1:1 TileEntityFloodlight / TileEntityFloodlightBeam). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.FloodlightBlockEntity>> FLOODLIGHT =
		BLOCK_ENTITIES.register("floodlight", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.FloodlightBlockEntity::new, ModBlocks.FLOODLIGHT.get()).build(null));
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.FloodlightBeamBlockEntity>> FLOODLIGHT_BEAM =
		BLOCK_ENTITIES.register("floodlight_beam", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.FloodlightBeamBlockEntity::new, ModBlocks.FLOODLIGHT_BEAM.get()).build(null));

	/** audit10: Stromdetektor (1:1 TileEntityMachineDetector). */
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineDetectorBlockEntity>> MACHINE_DETECTOR =
		BLOCK_ENTITIES.register("machine_detector", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineDetectorBlockEntity::new, ModBlocks.DETECTOR.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<MachineCrystallizerBlockEntity>> CRYSTALLIZER =
		BLOCK_ENTITIES.register("crystallizer", () ->
			BlockEntityType.Builder.of(MachineCrystallizerBlockEntity::new, ModBlocks.CRYSTALLIZER.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.nature.OreBedrockBlockEntity>> ORE_BEDROCK_BE =
		BLOCK_ENTITIES.register("ore_bedrock_mineral", () ->
			BlockEntityType.Builder.of(com.hbm_m.blockentity.nature.OreBedrockBlockEntity::new, ModBlocks.ORE_BEDROCK.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<MachineFrackingTowerBlockEntity>> HYDRAULIC_FRACKINING_TOWER_BE =
		BLOCK_ENTITIES.register("hydraulic_frackining_tower_be", () ->
            BlockEntityType.Builder.of(MachineFrackingTowerBlockEntity::new, ModBlocks.HYDRAULIC_FRACKINING_TOWER.get())
                .build(null));

    public static final RegistrySupplier<BlockEntityType<MachineBreederBlockEntity>> BREEDER_BE =
            BLOCK_ENTITIES.register("breeder", () ->
                    BlockEntityType.Builder.of(MachineBreederBlockEntity::new, ModBlocks.BREEDER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCoolingTowerBlockEntity>> COOLING_TOWER_BE =
            BLOCK_ENTITIES.register("cooling_tower_be", () ->
                    BlockEntityType.Builder.of(MachineCoolingTowerBlockEntity::new, ModBlocks.COOLING_TOWER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineTowerSmallBlockEntity>> TOWER_SMALL_BE =
            BLOCK_ENTITIES.register("tower_small_be", () ->
                    BlockEntityType.Builder.of(MachineTowerSmallBlockEntity::new, ModBlocks.TOWER_SMALL.get()).build(null));

    // ===== Fusionsreaktor =====
    public static final RegistrySupplier<BlockEntityType<FusionTorusBlockEntity>> FUSION_TORUS_BE =
            BLOCK_ENTITIES.register("fusion_torus_be", () ->
                    BlockEntityType.Builder.of(FusionTorusBlockEntity::new, ModBlocks.TORUS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSatDockBlockEntity>> SAT_DOCK_BE =
            BLOCK_ENTITIES.register("sat_dock_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSatDockBlockEntity::new, ModBlocks.SAT_DOCK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSatLinkBlockEntity>> SATLINK_BE =
            BLOCK_ENTITIES.register("machine_satlink_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSatLinkBlockEntity::new, ModBlocks.MACHINE_SATLINK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.RebarBlockEntity>> REBAR_BE =
            BLOCK_ENTITIES.register("rebar_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.RebarBlockEntity::new, ModBlocks.REBAR.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<FusionKlystronBlockEntity>> FUSION_KLYSTRON_BE =
            BLOCK_ENTITIES.register("fusion_klystron_be", () ->
                    BlockEntityType.Builder.of(FusionKlystronBlockEntity::new, ModBlocks.KLYSTRON.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FusionKlystronCreativeBlockEntity>> FUSION_KLYSTRON_CREATIVE_BE =
            BLOCK_ENTITIES.register("fusion_klystron_creative_be", () ->
                    BlockEntityType.Builder.of(FusionKlystronCreativeBlockEntity::new, ModBlocks.KLYSTRON_CREATIVE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FusionBreederBlockEntity>> FUSION_BREEDER_BE =
            BLOCK_ENTITIES.register("fusion_breeder_be", () ->
                    BlockEntityType.Builder.of(FusionBreederBlockEntity::new, ModBlocks.BREEDER_FUSION.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FusionCollectorBlockEntity>> FUSION_COLLECTOR_BE =
            BLOCK_ENTITIES.register("fusion_collector_be", () ->
                    BlockEntityType.Builder.of(FusionCollectorBlockEntity::new, ModBlocks.COLLECTOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FusionCouplerBlockEntity>> FUSION_COUPLER_BE =
            BLOCK_ENTITIES.register("fusion_coupler_be", () ->
                    BlockEntityType.Builder.of(FusionCouplerBlockEntity::new, ModBlocks.COUPLER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FusionBoilerBlockEntity>> FUSION_BOILER_BE =
            BLOCK_ENTITIES.register("fusion_boiler_be", () ->
                    BlockEntityType.Builder.of(FusionBoilerBlockEntity::new, ModBlocks.BOILER_FUSION.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FusionMhdtBlockEntity>> FUSION_MHDT_BE =
            BLOCK_ENTITIES.register("fusion_mhdt_be", () ->
                    BlockEntityType.Builder.of(FusionMhdtBlockEntity::new, ModBlocks.MHDT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FusionPlasmaForgeBlockEntity>> FUSION_PLASMA_FORGE_BE =
            BLOCK_ENTITIES.register("fusion_plasma_forge_be", () ->
                    BlockEntityType.Builder.of(FusionPlasmaForgeBlockEntity::new, ModBlocks.PLASMA_FORGE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<StructTorusCoreBlockEntity>> STRUCT_TORUS_CORE_BE =
            BLOCK_ENTITIES.register("struct_torus_core_be", () ->
                    BlockEntityType.Builder.of(StructTorusCoreBlockEntity::new, ModBlocks.STRUCT_TORUS_CORE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCyclotronBlockEntity>> CYCLOTRON_BE =
            BLOCK_ENTITIES.register("cyclotron_be", () ->
                    BlockEntityType.Builder.of(MachineCyclotronBlockEntity::new, ModBlocks.CYCLOTRON.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineZirnoxBlockEntity>> ZIRNOX_BE =
            BLOCK_ENTITIES.register("zirnox_be", () ->
                    BlockEntityType.Builder.of(MachineZirnoxBlockEntity::new, ModBlocks.ZIRNOX.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineZirnoxDestroyedBlockEntity>> ZIRNOX_DESTROYED_BE =
            BLOCK_ENTITIES.register("zirnox_destroyed_be", () ->
                    BlockEntityType.Builder.of(MachineZirnoxDestroyedBlockEntity::new, ModBlocks.ZIRNOX_DESTROYED.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineArcWelderBlockEntity>> ARC_WELDER_BE =
            BLOCK_ENTITIES.register("arc_welder_be", () ->
                    BlockEntityType.Builder.of(MachineArcWelderBlockEntity::new, ModBlocks.ARC_WELDER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachinePunchLaserBlockEntity>> PUNCH_LASER_BE =
            BLOCK_ENTITIES.register("punch_laser_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachinePunchLaserBlockEntity::new, ModBlocks.PUNCH_LASER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineSolderingStationBlockEntity>> SOLDERING_STATION_BE =
            BLOCK_ENTITIES.register("soldering_station_be", () ->
                    BlockEntityType.Builder.of(MachineSolderingStationBlockEntity::new, ModBlocks.SOLDERING_STATION.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineMixerBlockEntity>> MIXER_BE =
            BLOCK_ENTITIES.register("mixer_be", () ->
                    BlockEntityType.Builder.of(MachineMixerBlockEntity::new, ModBlocks.MIXER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineDerrickBlockEntity>> DERRICK_BE =
            BLOCK_ENTITIES.register("derrick_be", () ->
                    BlockEntityType.Builder.of(MachineDerrickBlockEntity::new, ModBlocks.DERRICK.get()).build(null));


    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineCokerBlockEntity>> COKER_BE =
            BLOCK_ENTITIES.register("coker_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineCokerBlockEntity::new, ModBlocks.COKER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachinePyroOvenBlockEntity>> PYROOVEN_BE =
            BLOCK_ENTITIES.register("pyrooven_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachinePyroOvenBlockEntity::new, ModBlocks.PYROOVEN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSolidifierBlockEntity>> SOLIDIFIER_BE =
            BLOCK_ENTITIES.register("solidifier_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSolidifierBlockEntity::new, ModBlocks.SOLIDIFIER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineAshpitBlockEntity>> ASHPIT_BE =
            BLOCK_ENTITIES.register("ashpit_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineAshpitBlockEntity::new, ModBlocks.ASHPIT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineReactorResearchBlockEntity>> REACTOR_RESEARCH_BE =
            BLOCK_ENTITIES.register("reactor_research_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineReactorResearchBlockEntity::new, ModBlocks.REACTOR_RESEARCH.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineRadGenBlockEntity>> RADGEN_BE =
            BLOCK_ENTITIES.register("radgen_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineRadGenBlockEntity::new, ModBlocks.MACHINE_RADGEN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineCraneInserterBlockEntity>> CRANE_INSERTER_BE =
            BLOCK_ENTITIES.register("crane_inserter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineCraneInserterBlockEntity::new, ModBlocks.CRANE_INSERTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineCraneSplitterBlockEntity>> CRANE_SPLITTER_BE =
            BLOCK_ENTITIES.register("crane_splitter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineCraneSplitterBlockEntity::new, ModBlocks.CRANE_SPLITTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineCraneExtractorBlockEntity>> CRANE_EXTRACTOR_BE =
            BLOCK_ENTITIES.register("crane_extractor_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineCraneExtractorBlockEntity::new, ModBlocks.CRANE_EXTRACTOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineCraneGrabberBlockEntity>> CRANE_GRABBER_BE =
            BLOCK_ENTITIES.register("crane_grabber_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineCraneGrabberBlockEntity::new, ModBlocks.CRANE_GRABBER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineCraneRouterBlockEntity>> CRANE_ROUTER_BE =
            BLOCK_ENTITIES.register("crane_router_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineCraneRouterBlockEntity::new, ModBlocks.CRANE_ROUTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineCraneBoxerBlockEntity>> CRANE_BOXER_BE =
            BLOCK_ENTITIES.register("crane_boxer_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineCraneBoxerBlockEntity::new, ModBlocks.CRANE_BOXER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineCraneUnboxerBlockEntity>> CRANE_UNBOXER_BE =
            BLOCK_ENTITIES.register("crane_unboxer_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineCraneUnboxerBlockEntity::new, ModBlocks.CRANE_UNBOXER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineDroneCrateBlockEntity>> DRONE_CRATE_BE =
            BLOCK_ENTITIES.register("drone_crate_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineDroneCrateBlockEntity::new, ModBlocks.DRONE_CRATE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineDroneWaypointBlockEntity>> DRONE_WAYPOINT_BE =
            BLOCK_ENTITIES.register("drone_waypoint_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineDroneWaypointBlockEntity::new, ModBlocks.DRONE_WAYPOINT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineDroneWaypointRequestBlockEntity>> DRONE_WAYPOINT_REQUEST_BE =
            BLOCK_ENTITIES.register("drone_waypoint_request_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineDroneWaypointRequestBlockEntity::new, ModBlocks.DRONE_WAYPOINT_REQUEST.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.radio.RadioTorchSenderBlockEntity>> RADIO_TORCH_SENDER_BE =
            BLOCK_ENTITIES.register("radio_torch_sender_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.radio.RadioTorchSenderBlockEntity::new, ModBlocks.RADIO_TORCH_SENDER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.radio.RadioTorchReceiverBlockEntity>> RADIO_TORCH_RECEIVER_BE =
            BLOCK_ENTITIES.register("radio_torch_receiver_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.radio.RadioTorchReceiverBlockEntity::new, ModBlocks.RADIO_TORCH_RECEIVER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.radio.RadioTorchLogicBlockEntity>> RADIO_TORCH_LOGIC_BE =
            BLOCK_ENTITIES.register("radio_torch_logic_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.radio.RadioTorchLogicBlockEntity::new, ModBlocks.RADIO_TORCH_LOGIC.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.radio.RadioTorchReaderBlockEntity>> RADIO_TORCH_READER_BE =
            BLOCK_ENTITIES.register("radio_torch_reader_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.radio.RadioTorchReaderBlockEntity::new, ModBlocks.RADIO_TORCH_READER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.radio.RadioTorchControllerBlockEntity>> RADIO_TORCH_CONTROLLER_BE =
            BLOCK_ENTITIES.register("radio_torch_controller_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.radio.RadioTorchControllerBlockEntity::new, ModBlocks.RADIO_TORCH_CONTROLLER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.radio.RadioTorchCounterBlockEntity>> RADIO_TORCH_COUNTER_BE =
            BLOCK_ENTITIES.register("radio_torch_counter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.radio.RadioTorchCounterBlockEntity::new, ModBlocks.RADIO_TORCH_COUNTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineDroneProviderBlockEntity>> DRONE_PROVIDER_BE =
            BLOCK_ENTITIES.register("drone_provider_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineDroneProviderBlockEntity::new, ModBlocks.DRONE_CRATE_PROVIDER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineDroneRequesterBlockEntity>> DRONE_REQUESTER_BE =
            BLOCK_ENTITIES.register("drone_requester_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineDroneRequesterBlockEntity::new, ModBlocks.DRONE_CRATE_REQUESTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.MachineDroneDockBlockEntity>> DRONE_DOCK_BE =
            BLOCK_ENTITIES.register("drone_dock_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.MachineDroneDockBlockEntity::new, ModBlocks.DRONE_DOCK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineStorageDrumBlockEntity>> MACHINE_STORAGE_DRUM_BE =
            BLOCK_ENTITIES.register("machine_storage_drum_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineStorageDrumBlockEntity::new, ModBlocks.MACHINE_STORAGE_DRUM.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSirenBlockEntity>> MACHINE_SIREN_BE =
            BLOCK_ENTITIES.register("machine_siren_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSirenBlockEntity::new, ModBlocks.MACHINE_SIREN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BroadcasterPcBlockEntity>> BROADCASTER_PC_BE =
            BLOCK_ENTITIES.register("broadcaster_pc_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BroadcasterPcBlockEntity::new, ModBlocks.BROADCASTER_PC.get()).build(null));


    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.GlyphidSpawnerBlockEntity>> GLYPHID_SPAWNER_BE =
            BLOCK_ENTITIES.register("glyphid_spawner_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.GlyphidSpawnerBlockEntity::new,
                            ModBlocks.GLYPHID_SPAWNER.get(),
                            ModBlocks.GLYPHID_SPAWNER_INFESTED.get(),
                            ModBlocks.GLYPHID_SPAWNER_RADIOACTIVE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.LanternBehemothBlockEntity>> LANTERN_BEHEMOTH_BE =
            BLOCK_ENTITIES.register("lantern_behemoth_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.LanternBehemothBlockEntity::new, ModBlocks.LANTERN_BEHEMOTH.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.CyberCrabSpawnerBlockEntity>> CYBERCRAB_SPAWNER_BE =
            BLOCK_ENTITIES.register("tileentity_crabs", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.CyberCrabSpawnerBlockEntity::new, ModBlocks.METEOR_SPAWNER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.RefuelerBlockEntity>> REFUELER_BE =
            BLOCK_ENTITIES.register("refueler_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.RefuelerBlockEntity::new, ModBlocks.REFUELER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.PistonInserterBlockEntity>> PISTON_INSERTER_BE =
            BLOCK_ENTITIES.register("piston_inserter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.PistonInserterBlockEntity::new, ModBlocks.PISTON_INSERTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.generic.SupplyCrateBlock.SupplyCrateBlockEntity>> CRATE_SUPPLY_BE =
            BLOCK_ENTITIES.register("crate_supply_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.block.generic.SupplyCrateBlock.SupplyCrateBlockEntity::new, ModBlocks.CRATE_SUPPLY.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.DeuteriumExtractorBlockEntity>> DEUTERIUM_EXTRACTOR_BE =
            BLOCK_ENTITIES.register("deuterium_extractor_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.DeuteriumExtractorBlockEntity::new, ModBlocks.DEUTERIUM_EXTRACTOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.FluidDuctGaugeBlockEntity>> FLUID_DUCT_GAUGE_BE =
            BLOCK_ENTITIES.register("fluid_duct_gauge_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.FluidDuctGaugeBlockEntity::new, ModBlocks.FLUID_DUCT_GAUGE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.SoyuzCapsuleBlockEntity>> SOYUZ_CAPSULE_BE =
            BLOCK_ENTITIES.register("soyuz_capsule_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.SoyuzCapsuleBlockEntity::new, ModBlocks.SOYUZ_CAPSULE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BatteryREDDBlockEntity>> BATTERY_REDD_BE =
            BLOCK_ENTITIES.register("battery_redd_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BatteryREDDBlockEntity::new, ModBlocks.FENSU2.get()).build(null));

    /** 1:1 {@code TileEntityMachineFENSU} ("tileentity_fensu"). */
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFENSUBlockEntity>> MACHINE_FENSU_BE =
            BLOCK_ENTITIES.register("machine_fensu_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFENSUBlockEntity::new, ModBlocks.MACHINE_FENSU.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFanBlockEntity>> FAN_BE =
            BLOCK_ENTITIES.register("fan_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFanBlockEntity::new, ModBlocks.FAN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.RadioboxBlockEntity>> RADIOBOX_BE =
            BLOCK_ENTITIES.register("radiobox_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.RadioboxBlockEntity::new, ModBlocks.RADIOBOX.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.RadioRecBlockEntity>> RADIOREC_BE =
            BLOCK_ENTITIES.register("radiorec_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.RadioRecBlockEntity::new, ModBlocks.RADIOREC.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RadioTelexBlockEntity>> RADIO_TELEX_BE =
            BLOCK_ENTITIES.register("radio_telex_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.RadioTelexBlockEntity::new, ModBlocks.RADIO_TELEX.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RadioAutocalBlockEntity>> RADIO_AUTOCAL_BE =
            BLOCK_ENTITIES.register("radio_autocal_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.RadioAutocalBlockEntity::new, ModBlocks.RADIO_AUTOCAL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineHephaestusBlockEntity>> HEPHAESTUS_BE =
            BLOCK_ENTITIES.register("hephaestus_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineHephaestusBlockEntity::new, ModBlocks.HEPHAESTUS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineRbmkConsoleBlockEntity>> RBMK_CONSOLE_BE =
            BLOCK_ENTITIES.register("rbmk_console_be", () ->
                    BlockEntityType.Builder.of(MachineRbmkConsoleBlockEntity::new, ModBlocks.RBMK_CONSOLE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineFlareStackBlockEntity>> FLARE_STACK_BE =
            BLOCK_ENTITIES.register("flare_stack_be", () ->
                    BlockEntityType.Builder.of(MachineFlareStackBlockEntity::new, ModBlocks.FLARE_STACK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachinePumpjackBlockEntity>> PUMPJACK_BE =
            BLOCK_ENTITIES.register("pumpjack_be", () ->
                    BlockEntityType.Builder.of(MachinePumpjackBlockEntity::new, ModBlocks.PUMPJACK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineRadarBlockEntity>> RADAR_BE =
            BLOCK_ENTITIES.register("radar_be", () ->
                    BlockEntityType.Builder.of(MachineRadarBlockEntity::new, ModBlocks.RADAR.get(), ModBlocks.LARGE_RADAR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineRadarScreenBlockEntity>> RADAR_SCREEN_BE =
            BLOCK_ENTITIES.register("radar_screen_be", () ->
                    BlockEntityType.Builder.of(MachineRadarScreenBlockEntity::new, ModBlocks.RADAR_SCREEN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCrackingTowerBlockEntity>> CRACKING_TOWER_BE =
            BLOCK_ENTITIES.register("cracking_tower_be", () ->
                    BlockEntityType.Builder.of(MachineCrackingTowerBlockEntity::new, ModBlocks.CRACKING_TOWER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_SENTRY_BE =
            BLOCK_ENTITIES.register("turret_sentry_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createSentry, ModBlocks.TURRET_SENTRY.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_CHEKHOV_BE =
            BLOCK_ENTITIES.register("turret_chekhov_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createChekhov, ModBlocks.TURRET_CHEKHOV.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_FRIENDLY_BE =
            BLOCK_ENTITIES.register("turret_friendly_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createFriendly, ModBlocks.TURRET_FRIENDLY.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_JEREMY_BE =
            BLOCK_ENTITIES.register("turret_jeremy_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createJeremy, ModBlocks.TURRET_JEREMY.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_TAUON_BE =
            BLOCK_ENTITIES.register("turret_tauon_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createTauon, ModBlocks.TURRET_TAUON.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_RICHARD_BE =
            BLOCK_ENTITIES.register("turret_richard_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createRichard, ModBlocks.TURRET_RICHARD.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_HOWARD_BE =
            BLOCK_ENTITIES.register("turret_howard_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createHoward, ModBlocks.TURRET_HOWARD.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_MAXWELL_BE =
            BLOCK_ENTITIES.register("turret_maxwell_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createMaxwell, ModBlocks.TURRET_MAXWELL.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_FRITZ_BE =
            BLOCK_ENTITIES.register("turret_fritz_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createFritz, ModBlocks.TURRET_FRITZ.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_SENTRY_DAMAGED_BE =
            BLOCK_ENTITIES.register("turret_sentry_damaged_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createSentryDamaged, ModBlocks.TURRET_SENTRY_DAMAGED.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_HOWARD_DAMAGED_BE =
            BLOCK_ENTITIES.register("turret_howard_damaged_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createHowardDamaged, ModBlocks.TURRET_HOWARD_DAMAGED.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_ARTY_BE =
            BLOCK_ENTITIES.register("turret_arty_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createArty, ModBlocks.TURRET_ARTY.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TurretBaseBlockEntity>> TURRET_HIMARS_BE =
            BLOCK_ENTITIES.register("turret_himars_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TurretBaseBlockEntity::createHimars, ModBlocks.TURRET_HIMARS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.custom.CustomMachineBlockEntity>> CUSTOM_MACHINE_BE =
            BLOCK_ENTITIES.register("custom_machine_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.custom.CustomMachineBlockEntity::new, ModBlocks.CUSTOM_MACHINE.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.custom.CMPortBlockEntity>> CM_PORT_BE =
            BLOCK_ENTITIES.register("cm_port_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.custom.CMPortBlockEntity::new,
                            ModBlocks.CM_PORT.values().stream().map(s -> s.get()).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.CompactLauncherBlockEntity>> COMPACT_LAUNCHER_BE =
            BLOCK_ENTITIES.register("compact_launcher_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.CompactLauncherBlockEntity::new, ModBlocks.COMPACT_LAUNCHER.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.LaunchTableBlockEntity>> LAUNCH_TABLE_BE =
            BLOCK_ENTITIES.register("launch_table_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.LaunchTableBlockEntity::new, ModBlocks.LAUNCH_TABLE.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.machines.StructLauncherCoreBlock.StructBE>> STRUCT_LAUNCHER_CORE_BE =
            BLOCK_ENTITIES.register("struct_launcher_core_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.block.machines.StructLauncherCoreBlock.StructBE::new, ModBlocks.STRUCT_LAUNCHER_CORE.get(), ModBlocks.STRUCT_LAUNCHER_CORE_LARGE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MissileAssemblyBlockEntity>> MISSILE_ASSEMBLY_BE =
            BLOCK_ENTITIES.register("missile_assembly_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MissileAssemblyBlockEntity::new, ModBlocks.MACHINE_MISSILE_ASSEMBLY.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineFractionTowerBlockEntity>> FRACTION_TOWER_BE =
            BLOCK_ENTITIES.register("fraction_tower_be", () ->
                    BlockEntityType.Builder.of(MachineFractionTowerBlockEntity::new, ModBlocks.FRACTION_TOWER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineMiningDrillBlockEntity>> MINING_DRILL_BE =
            BLOCK_ENTITIES.register("mining_drill_be", () ->
                    BlockEntityType.Builder.of(MachineMiningDrillBlockEntity::new, ModBlocks.MINING_DRILL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineFelBlockEntity>> FEL_BE =
            BLOCK_ENTITIES.register("fel_be", () ->
                    BlockEntityType.Builder.of(MachineFelBlockEntity::new, ModBlocks.FEL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineSilexBlockEntity>> SILEX_BE =
            BLOCK_ENTITIES.register("silex_be", () ->
                    BlockEntityType.Builder.of(MachineSilexBlockEntity::new, ModBlocks.SILEX.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<GeigerCounterBlockEntity>> GEIGER_COUNTER_BE =
		BLOCK_ENTITIES.register("geiger_counter_be", () ->
			BlockEntityType.Builder.<GeigerCounterBlockEntity>of(GeigerCounterBlockEntity::new, ModBlocks.GEIGER_COUNTER_BLOCK.get())
				.build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.PedestalBlockEntity>> PEDESTAL_BE =
            BLOCK_ENTITIES.register("pedestal_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.PedestalBlockEntity::new, com.hbm_m.block.ModBlocks.PEDESTAL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.DecoLootBlockEntity>> DECO_LOOT_BE =
            BLOCK_ENTITIES.register("deco_loot_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.DecoLootBlockEntity::new, com.hbm_m.block.ModBlocks.DECO_LOOT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.decorations.DemonLampBlockEntity>> DEMON_LAMP_BE =
            BLOCK_ENTITIES.register("demon_lamp_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.decorations.DemonLampBlockEntity::new, com.hbm_m.block.ModBlocks.LAMP_DEMON.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<DeconBlockEntity>> DECON_BE =
            BLOCK_ENTITIES.register("decon_be", () ->
                    BlockEntityType.Builder.of(DeconBlockEntity::new, ModBlocks.DECON.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineAssemblerBlockEntity>> MACHINE_ASSEMBLER_BE =
		BLOCK_ENTITIES.register("machine_assembler_be", () ->
			BlockEntityType.Builder.<MachineAssemblerBlockEntity>of(MachineAssemblerBlockEntity::new, ModBlocks.MACHINE_ASSEMBLER.get())
				.build(null));

    public static final RegistrySupplier<BlockEntityType<MachineAdvancedAssemblerBlockEntity>> ADVANCED_ASSEMBLY_MACHINE_BE =
		BLOCK_ENTITIES.register("advanced_assembly_machine_be", () ->
			BlockEntityType.Builder.<MachineAdvancedAssemblerBlockEntity>of(MachineAdvancedAssemblerBlockEntity::new, ModBlocks.ADVANCED_ASSEMBLY_MACHINE.get())
				.build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineDifurnaceRtgBlockEntity>> MACHINE_DIFURNACE_RTG_BE =
            BLOCK_ENTITIES.register("machine_difurnace_rtg_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineDifurnaceRtgBlockEntity::new,
                            ModBlocks.MACHINE_DIFURNACE_RTG.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineRtgFurnaceBlockEntity>> MACHINE_RTG_FURNACE_BE =
            BLOCK_ENTITIES.register("machine_rtg_furnace_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineRtgFurnaceBlockEntity::new,
                            ModBlocks.MACHINE_RTG_FURNACE.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineTeleporterBlockEntity>> MACHINE_TELEPORTER_BE =
            BLOCK_ENTITIES.register("machine_teleporter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineTeleporterBlockEntity::new,
                            ModBlocks.MACHINE_TELEPORTER.get()).build(null));


    public static final RegistrySupplier<BlockEntityType<MachineBatteryBlockEntity>> MACHINE_BATTERY_BE =
            BLOCK_ENTITIES.register("machine_battery_be", () -> {
                // Превращаем список RegistrySupplier в массив Block[]
                Block[] validBlocks = ModBlocks.BATTERY_BLOCKS.stream()
                        .map(RegistrySupplier::get)
                        .toArray(Block[]::new);

                return BlockEntityType.Builder.<MachineBatteryBlockEntity>of(MachineBatteryBlockEntity::new, validBlocks)
                        .build(null);
            });

    public static final RegistrySupplier<BlockEntityType<AnvilBlockEntity>> ANVIL_BE =
            BLOCK_ENTITIES.register("anvil_be", () ->
                    BlockEntityType.Builder.<AnvilBlockEntity>of(AnvilBlockEntity::new,
                            ModBlocks.ANVIL_IRON.get(),
                            ModBlocks.ANVIL_LEAD.get(),
                            ModBlocks.ANVIL_STEEL.get(),
                            ModBlocks.ANVIL_DESH.get(),
                            ModBlocks.ANVIL_FERROURANIUM.get(),
                            ModBlocks.ANVIL_SATURNITE.get(),
                            ModBlocks.ANVIL_BISMUTH_BRONZE.get(),
                            ModBlocks.ANVIL_ARSENIC_BRONZE.get(),
                            ModBlocks.ANVIL_SCHRABIDATE.get(),
                            ModBlocks.ANVIL_DNT.get(),
                            ModBlocks.ANVIL_OSMIRIDIUM.get(),
                            ModBlocks.ANVIL_MURKY.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<LandMineBlockEntity>> LANDMINE_BE =
            BLOCK_ENTITIES.register("landmine_be", () ->
                    BlockEntityType.Builder.of(LandMineBlockEntity::new,
                            ModBlocks.MINE_AP.get(),
                            ModBlocks.MINE_HE.get(),
                            ModBlocks.MINE_SHRAP.get(),
                            ModBlocks.MINE_FAT.get(),
                            ModBlocks.MINE_NAVAL.get())
                            .build(null)
            );

    public static final RegistrySupplier<BlockEntityType<NukeFatManBlockEntity>> NUKE_FAT_MAN_BE =
            BLOCK_ENTITIES.register("nuke_fat_man_be", () ->
                    BlockEntityType.Builder.of(NukeFatManBlockEntity::new, ModBlocks.NUKE_FAT_MAN.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.NukeThinManBlockEntity>> NUKE_THIN_MAN_BE =
            BLOCK_ENTITIES.register("nuke_thin_man_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.NukeThinManBlockEntity::new, ModBlocks.NUKE_THIN_MAN.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.NukePrototypeBlockEntity>> NUKE_PROTOTYPE_BE =
            BLOCK_ENTITIES.register("nuke_prototype_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.NukePrototypeBlockEntity::new, ModBlocks.NUKE_PROTOTYPE.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.LargeNukeBlockEntity>> LARGE_NUKE_BE =
            BLOCK_ENTITIES.register("large_nuke_be", () ->
                    BlockEntityType.Builder.of(
                            (pos, state) -> new com.hbm_m.blockentity.bomb.LargeNukeBlockEntity(pos, state,
                                    state.getBlock() instanceof com.hbm_m.block.bomb.LargeNukeBlock b
                                            ? b.type : com.hbm_m.block.bomb.LargeNukeType.GADGET),
                            ModBlocks.NUKE_GADGET.get(),
                            ModBlocks.NUKE_BOY.get(),
                            ModBlocks.NUKE_MIKE.get(),
                            ModBlocks.NUKE_TSAR.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.NukeFleijaBlockEntity>> NUKE_FLEIJA_BE =
            BLOCK_ENTITIES.register("nuke_fleija_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.NukeFleijaBlockEntity::new,
                            ModBlocks.NUKE_FLEIJA.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.NukeSoliniumBlockEntity>> NUKE_SOLINIUM_BE =
            BLOCK_ENTITIES.register("nuke_solinium_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.NukeSoliniumBlockEntity::new,
                            ModBlocks.NUKE_SOLINIUM.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.NukeN2BlockEntity>> NUKE_N2_BE =
            BLOCK_ENTITIES.register("nuke_n2_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.NukeN2BlockEntity::new,
                            ModBlocks.NUKE_N2.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.NukeFstbmbBlockEntity>> NUKE_FSTBMB_BE =
            BLOCK_ENTITIES.register("nuke_fstbmb_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.NukeFstbmbBlockEntity::new,
                            ModBlocks.NUKE_FSTBMB.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.NukeCustomBlockEntity>> NUKE_CUSTOM_BE =
            BLOCK_ENTITIES.register("nuke_custom_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.NukeCustomBlockEntity::new,
                            ModBlocks.NUKE_CUSTOM.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.bomb.BombMultiBlockEntity>> BOMB_MULTI_BE =
            BLOCK_ENTITIES.register("bomb_multi_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.bomb.BombMultiBlockEntity::new,
                            ModBlocks.BOMB_MULTI.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<MachineShredderBlockEntity>> SHREDDER =
            BLOCK_ENTITIES.register("shredder", () ->
                    BlockEntityType.Builder.of(MachineShredderBlockEntity::new,
                            ModBlocks.SHREDDER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineOreSlopperBlockEntity>> ORE_SLOPPER_BE =
            BLOCK_ENTITIES.register("ore_slopper_be", () ->
                    BlockEntityType.Builder.of(MachineOreSlopperBlockEntity::new,
                            ModBlocks.ORE_SLOPPER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineCombinationOvenBlockEntity>> COMBINATION_OVEN_BE =
            BLOCK_ENTITIES.register("combination_oven_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineCombinationOvenBlockEntity::new,
                            ModBlocks.COMBINATION_OVEN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineArcFurnaceBlockEntity>> ARC_FURNACE_BE =
            BLOCK_ENTITIES.register("arc_furnace_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineArcFurnaceBlockEntity::new,
                            ModBlocks.ARC_FURNACE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineAnnihilatorBlockEntity>> ANNIHILATOR_BE =
            BLOCK_ENTITIES.register("annihilator_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineAnnihilatorBlockEntity::new,
                            ModBlocks.ANNIHILATOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineMiningLaserBlockEntity>> MINING_LASER_BE =
            BLOCK_ENTITIES.register("mining_laser_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineMiningLaserBlockEntity::new,
                            ModBlocks.MINING_LASER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineAmmoPressBlockEntity>> AMMO_PRESS_BE =
            BLOCK_ENTITIES.register("ammo_press_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineAmmoPressBlockEntity::new,
                            ModBlocks.AMMO_PRESS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineEPressBlockEntity>> EPRESS_BE =
            BLOCK_ENTITIES.register("epress_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineEPressBlockEntity::new,
                            ModBlocks.EPRESS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineConveyorPressBlockEntity>> CONVEYOR_PRESS_BE =
            BLOCK_ENTITIES.register("conveyor_press_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineConveyorPressBlockEntity::new,
                            ModBlocks.CONVEYOR_PRESS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineAutocrafterBlockEntity>> AUTOCRAFTER_BE =
            BLOCK_ENTITIES.register("autocrafter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineAutocrafterBlockEntity::new,
                            ModBlocks.MACHINE_AUTOCRAFTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFunnelBlockEntity>> FUNNEL_BE =
            BLOCK_ENTITIES.register("funnel_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFunnelBlockEntity::new,
                            ModBlocks.MACHINE_FUNNEL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.machines.SoyuzStructBlock.StructBE>> SOYUZ_STRUCT_BE =
            BLOCK_ENTITIES.register("soyuz_struct_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.block.machines.SoyuzStructBlock.StructBE::new, ModBlocks.STRUCT_SOYUZ_CORE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachinePrecAssBlockEntity>> PRECASS_BE =
            BLOCK_ENTITIES.register("precass_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachinePrecAssBlockEntity::new, ModBlocks.MACHINE_PRECASS.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachinePUREXBlockEntity>> PUREX_BE =
            BLOCK_ENTITIES.register("purex_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachinePUREXBlockEntity::new,
                            ModBlocks.PUREX.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSuperComputerBlockEntity>> SUPERCOMPUTER_BE =
            BLOCK_ENTITIES.register("supercomputer_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSuperComputerBlockEntity::new,
                            ModBlocks.MACHINE_SUPERCOMPUTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.LaunchpadLambdaBlockEntity>> LAUNCHPAD_LAMBDA_BE =
            BLOCK_ENTITIES.register("launchpad_lambda_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.LaunchpadLambdaBlockEntity::new,
                            ModBlocks.LAUNCHPAD_LAMBDA.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineTapeDriveBlockEntity>> TAPE_DRIVE_BE =
            BLOCK_ENTITIES.register("tape_drive_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineTapeDriveBlockEntity::new,
                            ModBlocks.MACHINE_TAPE_DRIVE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineRockMillBlockEntity>> ROCKMILL_BE =
            BLOCK_ENTITIES.register("rockmill_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineRockMillBlockEntity::new,
                            ModBlocks.MACHINE_ROCKMILL.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineCombustionEngineBlockEntity>> COMBUSTION_ENGINE_BE =
            BLOCK_ENTITIES.register("combustion_engine_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineCombustionEngineBlockEntity::new,
                            ModBlocks.COMBUSTION_ENGINE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineDieselGeneratorBlockEntity>> DIESEL_GENERATOR_BE =
            BLOCK_ENTITIES.register("dieselgen_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineDieselGeneratorBlockEntity::new,
                            ModBlocks.DIESELGEN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineReactorControlBlockEntity>> MACHINE_REACTOR_CONTROL_BE =
            BLOCK_ENTITIES.register("machine_reactor_control_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineReactorControlBlockEntity::new,
                            ModBlocks.MACHINE_CONTROLLER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineBigAssTankBlockEntity>> BIGASSTANK_BE =
            BLOCK_ENTITIES.register("bigasstank_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineBigAssTankBlockEntity::new,
                            ModBlocks.MACHINE_BIGASSTANK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.ChargerBlockEntity>> CHARGER_BE =
            BLOCK_ENTITIES.register("charger_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.ChargerBlockEntity::new,
                            ModBlocks.CHARGER.get()).build(null));

    // ── Teilchenbeschleuniger ────────────────────────────────────────────
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.albion.PASourceBlockEntity>> PA_SOURCE_BE =
            BLOCK_ENTITIES.register("pa_source_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.albion.PASourceBlockEntity::new,
                            ModBlocks.PA_SOURCE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.albion.PADetectorBlockEntity>> PA_DETECTOR_BE =
            BLOCK_ENTITIES.register("pa_detector_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.albion.PADetectorBlockEntity::new,
                            ModBlocks.PA_DETECTOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.albion.PABeamlineBlockEntity>> PA_BEAMLINE_BE =
            BLOCK_ENTITIES.register("pa_beamline_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.albion.PABeamlineBlockEntity::new,
                            ModBlocks.BEAMLINE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.albion.PAQuadrupoleBlockEntity>> PA_QUADRUPOLE_BE =
            BLOCK_ENTITIES.register("pa_quadrupole_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.albion.PAQuadrupoleBlockEntity::new,
                            ModBlocks.QUADRUPOLE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.albion.PADipoleBlockEntity>> PA_DIPOLE_BE =
            BLOCK_ENTITIES.register("pa_dipole_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.albion.PADipoleBlockEntity::new,
                            ModBlocks.DIPOLE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.albion.PARFCBlockEntity>> PA_RFC_BE =
            BLOCK_ENTITIES.register("pa_rfc_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.albion.PARFCBlockEntity::new,
                            ModBlocks.RFC.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TeslaBlockEntity>> TESLA_BE =
            BLOCK_ENTITIES.register("tesla_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TeslaBlockEntity::new,
                            ModBlocks.TESLA.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.pneumatic.PneumoTubeBlockEntity>> PNEUMO_TUBE_BE =
            BLOCK_ENTITIES.register("pneumo_tube_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.pneumatic.PneumoTubeBlockEntity::new,
                            ModBlocks.PNEUMATIC_TUBE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.pneumatic.PneumoTubePaintableBlockEntity>> PNEUMO_TUBE_PAINTABLE_BE =
            BLOCK_ENTITIES.register("pneumo_tube_paintable_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.pneumatic.PneumoTubePaintableBlockEntity::new,
                            ModBlocks.PNEUMATIC_TUBE_PAINTABLE.get()).build(null));

    // ── Druckluft-Lagernetz ──
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.pneumatic.PneumoStorageAccessBlockEntity>> PNEUMO_STORAGE_ACCESS_BE =
            BLOCK_ENTITIES.register("pneumo_storage_access_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.pneumatic.PneumoStorageAccessBlockEntity::new,
                            ModBlocks.PNEUMATIC_STORAGE_ACCESS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.pneumatic.PneumoStorageClutterBlockEntity>> PNEUMO_STORAGE_CLUTTER_BE =
            BLOCK_ENTITIES.register("pneumo_storage_clutter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.pneumatic.PneumoStorageClutterBlockEntity::new,
                            ModBlocks.PNEUMATIC_STORAGE_CLUTTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.pneumatic.PneumoStorageMonoBlockEntity>> PNEUMO_STORAGE_MONO_BE =
            BLOCK_ENTITIES.register("pneumo_storage_mono_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.pneumatic.PneumoStorageMonoBlockEntity::new,
                            ModBlocks.PNEUMATIC_STORAGE_MONO.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.pneumatic.PneumoStorageImporterBlockEntity>> PNEUMO_STORAGE_IMPORTER_BE =
            BLOCK_ENTITIES.register("pneumo_storage_importer_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.pneumatic.PneumoStorageImporterBlockEntity::new,
                            ModBlocks.PNEUMATIC_STORAGE_IMPORTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.pneumatic.PneumoStorageExporterBlockEntity>> PNEUMO_STORAGE_EXPORTER_BE =
            BLOCK_ENTITIES.register("pneumo_storage_exporter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.network.pneumatic.PneumoStorageExporterBlockEntity::new,
                            ModBlocks.PNEUMATIC_STORAGE_EXPORTER.get()).build(null));

    // ── Dunkler Fusionskern (DFC) ──
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.dfc.DFCCoreBlockEntity>> DFC_CORE_BE =
            BLOCK_ENTITIES.register("dfc_core_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.dfc.DFCCoreBlockEntity::new,
                            ModBlocks.DFC_CORE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.dfc.DFCStabilizerBlockEntity>> DFC_STABILIZER_BE =
            BLOCK_ENTITIES.register("dfc_stabilizer_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.dfc.DFCStabilizerBlockEntity::new,
                            ModBlocks.DFC_STABILIZER.get()).build(null));

    // ── ICF-Fusion ──
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.icf.ICFStructBlockEntity>> ICF_STRUCT_BE =
            BLOCK_ENTITIES.register("icf_struct_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.icf.ICFStructBlockEntity::new,
                            ModBlocks.STRUCT_ICF_CORE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.icf.MachineICFBlockEntity>> MACHINE_ICF_BE =
            BLOCK_ENTITIES.register("machine_icf_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.icf.MachineICFBlockEntity::new,
                            ModBlocks.ICF.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.icf.MachineICFPressBlockEntity>> MACHINE_ICF_PRESS_BE =
            BLOCK_ENTITIES.register("machine_icf_press_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.icf.MachineICFPressBlockEntity::new,
                            ModBlocks.MACHINE_ICF_PRESS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.icf.ICFControllerBlockEntity>> ICF_CONTROLLER_BE =
            BLOCK_ENTITIES.register("icf_controller_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.icf.ICFControllerBlockEntity::new,
                            ModBlocks.ICF_CONTROLLER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.icf.ICFPhantomBlockEntity>> ICF_PHANTOM_BE =
            BLOCK_ENTITIES.register("icf_phantom_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.icf.ICFPhantomBlockEntity::new,
                            ModBlocks.ICF_BLOCK.get()).build(null));

    // ── Uranmeiler ──
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.PileCoreBlockEntity>> PILE_CORE_BE =
            BLOCK_ENTITIES.register("pile_core_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.PileCoreBlockEntity::new,
                            ModBlocks.PILE_BLOCK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.PileBaseBlockEntity>> PILE_BASE_BE =
            BLOCK_ENTITIES.register("pile_base_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.PileBaseBlockEntity::new,
                            ModBlocks.PILE_BLOCK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.PileLoaderBlockEntity>> PILE_LOADER_BE =
            BLOCK_ENTITIES.register("pile_loader_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.PileLoaderBlockEntity::new,
                            ModBlocks.PILE_LOADER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.PileVentBlockEntity>> PILE_VENT_BE =
            BLOCK_ENTITIES.register("pile_vent_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.PileVentBlockEntity::new,
                            ModBlocks.PILE_VENT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.PileControlBlockEntity>> PILE_CONTROL_BE =
            BLOCK_ENTITIES.register("pile_control_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.PileControlBlockEntity::new,
                            ModBlocks.PILE_CONTROL.get()).build(null));

    // Registry-Name bewusst exakt wie NEXT ("pile_neutrondetector", ohne Projekt-_be-Suffix).
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.BlockEntityPileNeutronDetector>> PILE_NEUTRONDETECTOR =
            BLOCK_ENTITIES.register("pile_neutrondetector", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.BlockEntityPileNeutronDetector::new,
                            ModBlocks.BLOCK_GRAPHITE_DETECTOR.get()).build(null));

    // Registry-Name bewusst exakt wie NEXT ("pile_fuel", ohne Projekt-_be-Suffix).
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.BlockEntityPileFuel>> PILE_FUEL =
            BLOCK_ENTITIES.register("pile_fuel", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.BlockEntityPileFuel::new,
                            ModBlocks.BLOCK_GRAPHITE_FUEL.get()).build(null));

    // Registry-Name bewusst exakt wie NEXT ("pile_breedingfuel", ohne Projekt-_be-Suffix).
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.BlockEntityPileBreedingFuel>> PILE_BREEDINGFUEL =
            BLOCK_ENTITIES.register("pile_breedingfuel", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.BlockEntityPileBreedingFuel::new,
                            ModBlocks.BLOCK_GRAPHITE_LITHIUM.get()).build(null));

    // Registry-Name bewusst exakt wie NEXT ("pile_source", ohne Projekt-_be-Suffix).
    // NEXT legt beide Bloecke als valid ab: Quelle (Flux 1) + gebruetetes Plutonium (Flux 2).
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.pile.BlockEntityPileSource>> PILE_SOURCE =
            BLOCK_ENTITIES.register("pile_source", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.pile.BlockEntityPileSource::new,
                            ModBlocks.BLOCK_GRAPHITE_SOURCE.get(), ModBlocks.BLOCK_GRAPHITE_PLUTONIUM.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.ForceFieldBlockEntity>> FORCE_FIELD_BE =
            BLOCK_ENTITIES.register("force_field_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.ForceFieldBlockEntity::new,
                            ModBlocks.MACHINE_FORCEFIELD.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineRTGBlockEntity>> MACHINE_RTG_BE =
            BLOCK_ENTITIES.register("machine_rtg_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineRTGBlockEntity::new,
                            ModBlocks.MACHINE_RTG.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineChimneyBlockEntity>> CHIMNEY_BE =
            BLOCK_ENTITIES.register("chimney_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineChimneyBlockEntity::new,
                            ModBlocks.CHIMNEY_BRICK.get(), ModBlocks.CHIMNEY_INDUSTRIAL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineBoilerBlockEntity>> BOILER_BE =
            BLOCK_ENTITIES.register("boiler_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineBoilerBlockEntity::new,
                            ModBlocks.BOILER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachinePumpSteamBlockEntity>> MACHINE_PUMP_STEAM_BE =
            BLOCK_ENTITIES.register("machine_pump_steam_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachinePumpSteamBlockEntity::new,
                            ModBlocks.PUMP_STEAM.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachinePumpElectricBlockEntity>> MACHINE_PUMP_ELECTRIC_BE =
            BLOCK_ENTITIES.register("machine_pump_electric_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachinePumpElectricBlockEntity::new,
                            ModBlocks.PUMP_ELECTRIC.get()).build(null));

    // capacitor_bus is the original's TE-less orientation block - only the five real
    // capacitors carry a MachineCapacitorBlockEntity.
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineCapacitorBlockEntity>> MACHINE_CAPACITOR_BE =
            BLOCK_ENTITIES.register("machine_capacitor_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineCapacitorBlockEntity::new,
                            ModBlocks.CAPACITOR_COPPER.get(), ModBlocks.CAPACITOR_GOLD.get(),
                            ModBlocks.CAPACITOR_NIOBIUM.get(), ModBlocks.CAPACITOR_SCHRABIDATE.get(), ModBlocks.CAPACITOR_TANTALIUM.get())
                            .build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.CargoElevatorBlockEntity>> CARGO_ELEVATOR_BE =
            BLOCK_ENTITIES.register("cargo_elevator_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.CargoElevatorBlockEntity::new,
                            ModBlocks.CARGO_ELEVATOR.get()).build(null));


    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineDrainBlockEntity>> MACHINE_DRAIN_BE =
            BLOCK_ENTITIES.register("machine_drain_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineDrainBlockEntity::new,
                            ModBlocks.MACHINE_DRAIN.get()).build(null));


    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineWasteDrumBlockEntity>> MACHINE_WASTE_DRUM_BE =
            BLOCK_ENTITIES.register("machine_waste_drum_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineWasteDrumBlockEntity::new,
                            ModBlocks.MACHINE_WASTE_DRUM.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineKeyforgeBlockEntity>> MACHINE_KEYFORGE_BE =
            BLOCK_ENTITIES.register("machine_keyforge_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineKeyforgeBlockEntity::new,
                            ModBlocks.MACHINE_KEYFORGE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineMassStorageBlockEntity>> MACHINE_MASS_STORAGE_BE =
            BLOCK_ENTITIES.register("mass_storage_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineMassStorageBlockEntity::new,
                            ModBlocks.MASS_STORAGE.get(),
                            ModBlocks.MASS_STORAGE_WOOD.get(),
                            ModBlocks.MASS_STORAGE_IRON.get(),
                            ModBlocks.MASS_STORAGE_DESH.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineElectricHeaterBlockEntity>> ELECTRIC_HEATER_BE =
            BLOCK_ENTITIES.register("electric_heater_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineElectricHeaterBlockEntity::new,
                            ModBlocks.ELECTRIC_HEATER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFireboxBlockEntity>> FIREBOX_BE =
            BLOCK_ENTITIES.register("firebox_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFireboxBlockEntity::new,
                            ModBlocks.FIREBOX.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineOilburnerBlockEntity>> OILBURNER_BE =
            BLOCK_ENTITIES.register("oilburner_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineOilburnerBlockEntity::new,
                            ModBlocks.OILBURNER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineHeatexBlockEntity>> HEATEX_BE =
            BLOCK_ENTITIES.register("heatex_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineHeatexBlockEntity::new,
                            ModBlocks.HEATEX.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSteamEngineBlockEntity>> STEAM_ENGINE_BE =
            BLOCK_ENTITIES.register("steam_engine_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSteamEngineBlockEntity::new,
                            ModBlocks.STEAM_ENGINE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineIndustrialGeneratorBlockEntity>> INDUSTRIAL_GENERATOR_BE =
            BLOCK_ENTITIES.register("industrial_generator_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineIndustrialGeneratorBlockEntity::new,
                            ModBlocks.INDUSTRIAL_GENERATOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineStirlingBlockEntity>> STIRLING_BE =
            BLOCK_ENTITIES.register("stirling_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineStirlingBlockEntity::new,
                            ModBlocks.STIRLING.get(), ModBlocks.STIRLING_STEEL.get(), ModBlocks.STIRLING_CREATIVE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCentrifugeBlockEntity>> MACHINE_CENTRIFUGE_BE =
            BLOCK_ENTITIES.register("machine_centrifuge_be", () ->
                    BlockEntityType.Builder.of(MachineCentrifugeBlockEntity::new,
                            ModBlocks.MACHINE_CENTRIFUGE.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<MachineCentrifugeBlockEntity>> CENTRIFUGE_BE = MACHINE_CENTRIFUGE_BE;

    public static final RegistrySupplier<BlockEntityType<UniversalMachinePartBlockEntity>> UNIVERSAL_MACHINE_PART_BE =
        BLOCK_ENTITIES.register("universal_machine_part_be", () ->
			BlockEntityType.Builder.<UniversalMachinePartBlockEntity>of(UniversalMachinePartBlockEntity::new, ModBlocks.UNIVERSAL_MACHINE_PART.get(),
                    ModBlocks.DOOR_PART_5.get(), ModBlocks.DOOR_PART_10.get(), ModBlocks.DOOR_PART_20.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<WireBlockEntity>> WIRE_BE =
		BLOCK_ENTITIES.register("wire_be", () ->
			BlockEntityType.Builder.<WireBlockEntity>of(WireBlockEntity::new, ModBlocks.WIRE_COATED.get(), ModBlocks.RED_WIRE_COATED.get(), ModBlocks.RED_CABLE.get(), ModBlocks.RED_CABLE_CLASSIC.get(),
					ModBlocks.RED_CABLE_BOX.get(), ModBlocks.RED_CABLE_BOX_1.get(), ModBlocks.RED_CABLE_BOX_2.get(), ModBlocks.RED_CABLE_BOX_3.get(), ModBlocks.RED_CABLE_BOX_4.get())
				.build(null));

	// ══════════ Сеть длинной ЛЭП (порт TileEntityPylonBase-иерархии 1.7.10) ══════════

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RedConnectorBlockEntity>> RED_CONNECTOR_BE =
		BLOCK_ENTITIES.register("red_connector_be", () ->
			BlockEntityType.Builder.<com.hbm_m.blockentity.network.RedConnectorBlockEntity>of(com.hbm_m.blockentity.network.RedConnectorBlockEntity::new, ModBlocks.RED_CONNECTOR.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RedConnectorSuperBlockEntity>> RED_CONNECTOR_SUPER_BE =
		BLOCK_ENTITIES.register("red_connector_super_be", () ->
			BlockEntityType.Builder.<com.hbm_m.blockentity.network.RedConnectorSuperBlockEntity>of(com.hbm_m.blockentity.network.RedConnectorSuperBlockEntity::new, ModBlocks.RED_CONNECTOR_SUPER.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RedPylonBlockEntity>> RED_PYLON_BE =
		BLOCK_ENTITIES.register("red_pylon_be", () ->
			BlockEntityType.Builder.<com.hbm_m.blockentity.network.RedPylonBlockEntity>of(com.hbm_m.blockentity.network.RedPylonBlockEntity::new, ModBlocks.RED_PYLON.get(), ModBlocks.RED_PYLON_STEEL.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RedPylonMediumBlockEntity>> RED_PYLON_MEDIUM_BE =
		BLOCK_ENTITIES.register("red_pylon_medium_be", () ->
			BlockEntityType.Builder.<com.hbm_m.blockentity.network.RedPylonMediumBlockEntity>of(com.hbm_m.blockentity.network.RedPylonMediumBlockEntity::new,
					ModBlocks.RED_PYLON_MEDIUM_WOOD.get(), ModBlocks.RED_PYLON_MEDIUM_WOOD_TRANSFORMER.get(),
					ModBlocks.RED_PYLON_MEDIUM_STEEL.get(), ModBlocks.RED_PYLON_MEDIUM_STEEL_TRANSFORMER.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RedPylonLargeBlockEntity>> RED_PYLON_LARGE_BE =
		BLOCK_ENTITIES.register("red_pylon_large_be", () ->
			BlockEntityType.Builder.<com.hbm_m.blockentity.network.RedPylonLargeBlockEntity>of(com.hbm_m.blockentity.network.RedPylonLargeBlockEntity::new, ModBlocks.RED_PYLON_LARGE.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RedCableGaugeBlockEntity>> RED_CABLE_GAUGE_BE =
		BLOCK_ENTITIES.register("red_cable_gauge_be", () ->
			BlockEntityType.Builder.<com.hbm_m.blockentity.network.RedCableGaugeBlockEntity>of(com.hbm_m.blockentity.network.RedCableGaugeBlockEntity::new, ModBlocks.RED_CABLE_GAUGE.get())
				.build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.network.RedCablePaintableBlockEntity>> RED_CABLE_PAINTABLE_BE =
		BLOCK_ENTITIES.register("red_cable_paintable_be", () ->
			BlockEntityType.Builder.<com.hbm_m.blockentity.network.RedCablePaintableBlockEntity>of(com.hbm_m.blockentity.network.RedCablePaintableBlockEntity::new, ModBlocks.RED_CABLE_PAINTABLE.get())
				.build(null));


	public static final RegistrySupplier<BlockEntityType<LaunchPadBlockEntity>> LAUNCH_PAD_BE =
		BLOCK_ENTITIES.register("launch_pad_be", () ->
			BlockEntityType.Builder.<LaunchPadBlockEntity>of(LaunchPadBlockEntity::new, ModBlocks.LAUNCH_PAD.get())
				.build(null));

    /** 1:1 TileEntityLaunchPadLarge (grosse Startrampe mit Aufrichter). */
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.LaunchPadLargeBlockEntity>> LAUNCH_PAD_LARGE_BE =
        BLOCK_ENTITIES.register("launch_pad_large_be", () ->
            BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.LaunchPadLargeBlockEntity::new,
                    ModBlocks.LAUNCH_PAD_LARGE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MobileLaunchPadBlockEntity>> MOBILE_LAUNCH_PAD_BE =
        BLOCK_ENTITIES.register("mobile_launch_pad_be", () ->
            BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MobileLaunchPadBlockEntity::new,
                    ModBlocks.MOBILE_LAUNCH_PAD.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.TopolLaunchPadBlockEntity>> TOPOL_LAUNCH_PAD_BE =
        BLOCK_ENTITIES.register("topol_launch_pad_be", () ->
            BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.TopolLaunchPadBlockEntity::new,
                    ModBlocks.TOPOL_LAUNCH_PAD.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.PantsirBlockEntity>> PANTSIR_S1_BE =
        BLOCK_ENTITIES.register("pantsir_s1_be", () ->
            BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.PantsirBlockEntity::new,
                    ModBlocks.PANTSIR_S1.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<LaunchPadRustedBlockEntity>> LAUNCH_PAD_RUSTED_BE =
		BLOCK_ENTITIES.register("launch_pad_rusted_be", () ->
			BlockEntityType.Builder.<LaunchPadRustedBlockEntity>of(LaunchPadRustedBlockEntity::new, ModBlocks.LAUNCH_PAD_RUSTED.get())
				.build(null));



    public static final RegistrySupplier<BlockEntityType<SwitchBlockEntity>> SWITCH_BE =
            BLOCK_ENTITIES.register("switch_be", () ->
                    BlockEntityType.Builder.of(SwitchBlockEntity::new, ModBlocks.SWITCH.get())
                            .build(null));

	public static final RegistrySupplier<BlockEntityType<BlastFurnaceBlockEntity>> BLAST_FURNACE_BE =
			BLOCK_ENTITIES.register("blast_furnace_be", () ->
					BlockEntityType.Builder.of(BlastFurnaceBlockEntity::new,
							ModBlocks.BLAST_FURNACE.get()).build(null));

	/** Обновлённая мультиблочная доменная печь 3x7x3 (ориг. TileEntityMachineBlastFurnace). */
	public static final RegistrySupplier<BlockEntityType<MachineBlastFurnaceBlockEntity>> MACHINE_BLAST_FURNACE_BE =
			BLOCK_ENTITIES.register("machine_blast_furnace_be", () ->
					BlockEntityType.Builder.of(MachineBlastFurnaceBlockEntity::new,
							ModBlocks.MACHINE_BLAST_FURNACE.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<MachineElectricFurnaceBlockEntity>> ELECTRIC_FURNACE_BE =
			BLOCK_ENTITIES.register("electric_furnace_be", () ->
					BlockEntityType.Builder.of(MachineElectricFurnaceBlockEntity::new,
							ModBlocks.ELECTRIC_FURNACE.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<MachineFurnaceBrickBlockEntity>> FURNACE_BRICK_BE =
			BLOCK_ENTITIES.register("furnace_brick_be", () ->
					BlockEntityType.Builder.of(MachineFurnaceBrickBlockEntity::new,
							ModBlocks.FURNACE_BRICK.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineMicrowaveBlockEntity>> MICROWAVE_BE =
			BLOCK_ENTITIES.register("microwave_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineMicrowaveBlockEntity::new,
							ModBlocks.MICROWAVE.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineExposureChamberBlockEntity>> EXPOSURE_CHAMBER_BE =
			BLOCK_ENTITIES.register("exposure_chamber_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineExposureChamberBlockEntity::new,
							ModBlocks.EXPOSURE_CHAMBER.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineRadiolysisBlockEntity>> RADIOLYSIS_BE =
			BLOCK_ENTITIES.register("radiolysis_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineRadiolysisBlockEntity::new,
							ModBlocks.RADIOLYSIS.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineElectrolyserBlockEntity>> ELECTROLYSER_BE =
			BLOCK_ENTITIES.register("electrolyser_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineElectrolyserBlockEntity::new,
							ModBlocks.ELECTROLYSER.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineCompressorBlockEntity>> COMPRESSOR_BE =
			BLOCK_ENTITIES.register("compressor_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineCompressorBlockEntity::new,
							ModBlocks.COMPRESSOR.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineCompressorCompactBlockEntity>> COMPRESSOR_COMPACT_BE =
			BLOCK_ENTITIES.register("compressor_compact_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineCompressorCompactBlockEntity::new,
							ModBlocks.COMPRESSOR_COMPACT.get()).build(null));
	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSawmillBlockEntity>> SAWMILL_BE =
			BLOCK_ENTITIES.register("sawmill_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSawmillBlockEntity::new,
							ModBlocks.SAWMILL.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineAutosawBlockEntity>> AUTOSAW_BE =
			BLOCK_ENTITIES.register("autosaw_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineAutosawBlockEntity::new,
							ModBlocks.AUTOSAW.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineThresherBlockEntity>> THRESHER_BE =
			BLOCK_ENTITIES.register("thresher_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineThresherBlockEntity::new,
							ModBlocks.THRESHER.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<MachineFurnaceIronBlockEntity>> FURNACE_IRON_BE =
			BLOCK_ENTITIES.register("furnace_iron_be", () ->
					BlockEntityType.Builder.of(MachineFurnaceIronBlockEntity::new,
							ModBlocks.FURNACE_IRON.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<MachineFurnaceSteelBlockEntity>> FURNACE_STEEL_BE =
			BLOCK_ENTITIES.register("furnace_steel_be", () ->
					BlockEntityType.Builder.of(MachineFurnaceSteelBlockEntity::new,
							ModBlocks.FURNACE_STEEL.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineRotaryFurnaceBlockEntity>> ROTARY_FURNACE_BE =
			BLOCK_ENTITIES.register("rotary_furnace_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineRotaryFurnaceBlockEntity::new,
							ModBlocks.ROTARY_FURNACE.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineStrandCasterBlockEntity>> STRAND_CASTER_BE =
			BLOCK_ENTITIES.register("strand_caster_be", () ->
					BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineStrandCasterBlockEntity::new,
							ModBlocks.STRAND_CASTER.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<MachinePressBlockEntity>> PRESS_BE =
			BLOCK_ENTITIES.register("press_be", () ->
					BlockEntityType.Builder.of(MachinePressBlockEntity::new,
							ModBlocks.PRESS.get()).build(null));

	public static final RegistrySupplier<BlockEntityType<MachineWoodBurnerBlockEntity>> WOOD_BURNER_BE =
			BLOCK_ENTITIES.register("wood_burner_be", () ->
					BlockEntityType.Builder.of(MachineWoodBurnerBlockEntity::new,
							ModBlocks.WOOD_BURNER.get()).build(null));

            public static final RegistrySupplier<BlockEntityType<MachineChemicalPlantBlockEntity>> CHEMICAL_PLANT_BE =
                    BLOCK_ENTITIES.register("chemical_plant_be", () ->
                            BlockEntityType.Builder.of(MachineChemicalPlantBlockEntity::new,
                                    ModBlocks.CHEMICAL_PLANT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineGasCentBlockEntity>> MACHINE_GASCENT_BE =
            BLOCK_ENTITIES.register("machine_gascent_be", () ->
                    BlockEntityType.Builder.of(MachineGasCentBlockEntity::new,
                            ModBlocks.MACHINE_GASCENT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCrucibleBlockEntity>> CRUCIBLE_BE =
            BLOCK_ENTITIES.register("crucible_be", () ->
                    BlockEntityType.Builder.of(MachineCrucibleBlockEntity::new,
                            ModBlocks.CRUCIBLE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFoundryBasinBlockEntity>> FOUNDRY_BASIN_BE =
            BLOCK_ENTITIES.register("foundry_basin_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFoundryBasinBlockEntity::new,
                            ModBlocks.FOUNDRY_BASIN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFoundryChannelBlockEntity>> FOUNDRY_CHANNEL_BE =
            BLOCK_ENTITIES.register("foundry_channel_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFoundryChannelBlockEntity::new,
                            ModBlocks.FOUNDRY_CHANNEL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFoundryMoldBlockEntity>> FOUNDRY_MOLD_BE =
            BLOCK_ENTITIES.register("foundry_mold_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFoundryMoldBlockEntity::new, ModBlocks.FOUNDRY_MOLD.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFoundrySlagtapBlockEntity>> FOUNDRY_SLAGTAP_BE =
            BLOCK_ENTITIES.register("foundry_slagtap_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFoundrySlagtapBlockEntity::new, ModBlocks.FOUNDRY_SLAGTAP.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFoundryTankBlockEntity>> FOUNDRY_TANK_BE =
            BLOCK_ENTITIES.register("foundry_tank_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFoundryTankBlockEntity::new, ModBlocks.FOUNDRY_TANK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.SlagBlockEntity>> SLAG_BE =
            BLOCK_ENTITIES.register("slag_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.SlagBlockEntity::new, ModBlocks.SLAG_DYNAMIC.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineFoundryOutletBlockEntity>> FOUNDRY_OUTLET_BE =
            BLOCK_ENTITIES.register("foundry_outlet_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineFoundryOutletBlockEntity::new,
                            ModBlocks.FOUNDRY_OUTLET.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineFluidTankBlockEntity>> FLUID_TANK_BE =
            BLOCK_ENTITIES.register("fluid_tank_be", () ->
                    BlockEntityType.Builder.of(MachineFluidTankBlockEntity::new,
                            ModBlocks.FLUID_TANK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.Bat9000BlockEntity>> BAT9000_BE =
            BLOCK_ENTITIES.register("bat9000_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.Bat9000BlockEntity::new,
                            ModBlocks.BAT9000.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.OrbusBlockEntity>> ORBUS_BE =
            BLOCK_ENTITIES.register("orbus_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.OrbusBlockEntity::new,
                            ModBlocks.ORBUS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BarrelIronBlockEntity>> BARREL_IRON_BE =
            BLOCK_ENTITIES.register("barrel_iron_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BarrelIronBlockEntity::new,
                            ModBlocks.BARREL_IRON.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BarrelSteelBlockEntity>> BARREL_STEEL_BE =
            BLOCK_ENTITIES.register("barrel_steel_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BarrelSteelBlockEntity::new,
                            ModBlocks.BARREL_STEEL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BarrelTcalloyBlockEntity>> BARREL_TCALLOY_BE =
            BLOCK_ENTITIES.register("barrel_tcalloy_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BarrelTcalloyBlockEntity::new,
                            ModBlocks.BARREL_TCALLOY.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BarrelCorrodedBlockEntity>> BARREL_CORRODED_BE =
            BLOCK_ENTITIES.register("barrel_corroded_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BarrelCorrodedBlockEntity::new,
                            ModBlocks.BARREL_CORRODED.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BarrelPlasticBlockEntity>> BARREL_PLASTIC_BE =
            BLOCK_ENTITIES.register("barrel_plastic_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BarrelPlasticBlockEntity::new,
                            ModBlocks.BARREL_PLASTIC.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.BarrelAntimatterBlockEntity>> BARREL_ANTIMATTER_BE =
            BLOCK_ENTITIES.register("barrel_antimatter_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.BarrelAntimatterBlockEntity::new,
                            ModBlocks.BARREL_ANTIMATTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<BatterySocketBlockEntity>> BATTERY_SOCKET_BE =
            BLOCK_ENTITIES.register("battery_socket_be", () ->
                    BlockEntityType.Builder.of(BatterySocketBlockEntity::new,
                            ModBlocks.MACHINE_BATTERY_SOCKET.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineIndustrialBoilerBlockEntity>> INDUSTRIAL_BOILER_BE =
            BLOCK_ENTITIES.register("industrial_boiler_be", () ->
                    BlockEntityType.Builder.of(MachineIndustrialBoilerBlockEntity::new,
                            ModBlocks.INDUSTRIAL_BOILER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineSolarBoilerBlockEntity>> SOLAR_BOILER_BE =
            BLOCK_ENTITIES.register("solar_boiler_be", () ->
                    BlockEntityType.Builder.of(MachineSolarBoilerBlockEntity::new,
                            ModBlocks.SOLAR_BOILER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.SolarMirrorBlockEntity>> SOLAR_MIRROR_BE =
            BLOCK_ENTITIES.register("solar_mirror_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.SolarMirrorBlockEntity::new,
                            ModBlocks.SOLAR_MIRROR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineWatzPowerplantBlockEntity>> WATZ_POWERPLANT_BE =
            BLOCK_ENTITIES.register("watz_powerplant_be", () ->
                    BlockEntityType.Builder.of(MachineWatzPowerplantBlockEntity::new,
                            ModBlocks.WATZ_POWERPLANT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.PWRControllerBlockEntity>> PWR_CONTROLLER_BE =
            BLOCK_ENTITIES.register("pwr_controller_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.PWRControllerBlockEntity::new,
                            ModBlocks.PWR_CONTROLLER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.PWRPartBlockEntity>> PWR_PART_BE =
            BLOCK_ENTITIES.register("pwr_part_be", () ->
                    BlockEntityType.Builder.of(
                            (pos, state) -> new com.hbm_m.blockentity.machines.PWRPartBlockEntity(pos, state,
                                    com.hbm_m.blockentity.machines.PWRPartBlockEntity.Kind.valueOf(
                                            ((com.hbm_m.block.machines.PWRPartBlock) state.getBlock()).getKind().name())),
                            ModBlocks.PWR_FUEL.get(), ModBlocks.PWR_CONTROL.get(), ModBlocks.PWR_CHANNEL.get(),
                            ModBlocks.PWR_HEATEX.get(), ModBlocks.PWR_HEATSINK.get(), ModBlocks.PWR_NEUTRON_SOURCE.get(),
                            ModBlocks.PWR_CASING.get(), ModBlocks.PWR_REFLECTOR.get(), ModBlocks.PWR_PORT.get())
                            .build(null));

    /** R7r: 1:1 BlockPWR.TileEntityBlockPWR. */
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.PWRBlockEntity>> PWR_BLOCK_BE =
            BLOCK_ENTITIES.register("pwr_block", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.PWRBlockEntity::new, ModBlocks.PWR_BLOCK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineHydrotreaterBlockEntity>> HYDROTREATER_BE =
            BLOCK_ENTITIES.register("hydrotreater_be", () ->
                    BlockEntityType.Builder.of(MachineHydrotreaterBlockEntity::new,
                            ModBlocks.HYDROTREATER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCatalyticReformerBlockEntity>> CATALYTIC_REFORMER_BE =
            BLOCK_ENTITIES.register("catalytic_reformer_be", () ->
                    BlockEntityType.Builder.of(MachineCatalyticReformerBlockEntity::new,
                            ModBlocks.CATALYTIC_REFORMER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineDeuteriumTowerBlockEntity>> DEUTERIUM_TOWER_BE =
            BLOCK_ENTITIES.register("deuterium_tower_be", () ->
                    BlockEntityType.Builder.of(MachineDeuteriumTowerBlockEntity::new,
                            ModBlocks.DEUTERIUM_TOWER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineChemicalFactoryBlockEntity>> CHEMICAL_FACTORY_BE =
            BLOCK_ENTITIES.register("chemical_factory_be", () ->
                    BlockEntityType.Builder.of(MachineChemicalFactoryBlockEntity::new,
                            ModBlocks.CHEMICAL_FACTORY.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineIntakeBlockEntity>> INTAKE_BE =
            BLOCK_ENTITIES.register("intake_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineIntakeBlockEntity::new,
                            ModBlocks.INTAKE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineAssemblyFactoryBlockEntity>> ASSEMBLY_FACTORY_BE =
            BLOCK_ENTITIES.register("assembly_factory_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineAssemblyFactoryBlockEntity::new,
                            ModBlocks.ASSEMBLY_FACTORY.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineSteamTurbineBlockEntity>> STEAM_TURBINE_BE =
            BLOCK_ENTITIES.register("steam_turbine_be", () ->
                    BlockEntityType.Builder.of(MachineSteamTurbineBlockEntity::new,
                            ModBlocks.STEAM_TURBINE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineSteamCondenserBlockEntity>> STEAM_CONDENSER_BE =
            BLOCK_ENTITIES.register("steam_condenser_be", () ->
                    BlockEntityType.Builder.of(MachineSteamCondenserBlockEntity::new,
                            ModBlocks.STEAM_CONDENSER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineLiquefactorBlockEntity>> LIQUEFACTOR_BE =
            BLOCK_ENTITIES.register("liquefactor_be", () ->
                    BlockEntityType.Builder.of(MachineLiquefactorBlockEntity::new,
                            ModBlocks.LIQUEFACTOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCoreEmitterBlockEntity>> CORE_EMITTER_BE =
            BLOCK_ENTITIES.register("core_emitter_be", () ->
                    BlockEntityType.Builder.of(MachineCoreEmitterBlockEntity::new,
                            ModBlocks.CORE_EMITTER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCoreInjectorBlockEntity>> CORE_INJECTOR_BE =
            BLOCK_ENTITIES.register("core_injector_be", () ->
                    BlockEntityType.Builder.of(MachineCoreInjectorBlockEntity::new,
                            ModBlocks.CORE_INJECTOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineCoreReceiverBlockEntity>> CORE_RECEIVER_BE =
            BLOCK_ENTITIES.register("core_receiver_be", () ->
                    BlockEntityType.Builder.of(MachineCoreReceiverBlockEntity::new,
                            ModBlocks.CORE_RECEIVER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineVacuumDistillBlockEntity>> VACUUM_DISTILL_BE =
            BLOCK_ENTITIES.register("vacuum_distill_be", () ->
                    BlockEntityType.Builder.of(MachineVacuumDistillBlockEntity::new,
                            ModBlocks.VACUUM_DISTILL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineTurbofanBlockEntity>> TURBOFAN_BE =
            BLOCK_ENTITIES.register("turbofan_be", () ->
                    BlockEntityType.Builder.of(MachineTurbofanBlockEntity::new,
                            ModBlocks.TURBOFAN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineRefineryBlockEntity>> REFINERY_BE =
            BLOCK_ENTITIES.register("refinery_be", () ->
                    BlockEntityType.Builder.of(MachineRefineryBlockEntity::new,
                            ModBlocks.REFINERY.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineIndustrialTurbineBlockEntity>> INDUSTRIAL_TURBINE_BE =
            BLOCK_ENTITIES.register("industrial_turbine_be", () ->
                    BlockEntityType.Builder.of(MachineIndustrialTurbineBlockEntity::new,
                            ModBlocks.INDUSTRIAL_TURBINE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MachineChungusBlockEntity>> MACHINE_CHUNGUS_BE =
            BLOCK_ENTITIES.register("machine_chungus_be", () ->
                    BlockEntityType.Builder.of(MachineChungusBlockEntity::new,
                            ModBlocks.MACHINE_CHUNGUS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineLargeTurbineBlockEntity>> LARGE_TURBINE_BE =
            BLOCK_ENTITIES.register("large_turbine_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineLargeTurbineBlockEntity::new,
                            ModBlocks.MACHINE_LARGE_TURBINE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineTurbineGasBlockEntity>> TURBINEGAS_BE =
            BLOCK_ENTITIES.register("turbinegas_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineTurbineGasBlockEntity::new,
                            ModBlocks.TURBINEGAS.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineCondenserPoweredBlockEntity>> CONDENSER_POWERED_BE =
            BLOCK_ENTITIES.register("condenser_powered_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineCondenserPoweredBlockEntity::new,
                            ModBlocks.CONDENSER_POWERED.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineLpw2BlockEntity>> LPW2_BE =
            BLOCK_ENTITIES.register("lpw2_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineLpw2BlockEntity::new,
                            ModBlocks.LPW2.get()).build(null));


    public static final RegistrySupplier<BlockEntityType<MachineSubstationBlockEntity>> SUBSTATION_BE =
            BLOCK_ENTITIES.register("substation_be", () ->
                    BlockEntityType.Builder.of(MachineSubstationBlockEntity::new,
                            ModBlocks.SUBSTATION.get()).build(null));

    // ДВЕРИ

    public static final RegistrySupplier<BlockEntityType<DoorBlockEntity>> DOOR_ENTITY =
        BLOCK_ENTITIES.register("door", () -> 
                BlockEntityType.Builder.of(DoorBlockEntity::new,
                // Все блоки дверей, которые используют этот BlockEntity
                        ModBlocks.LARGE_VEHICLE_DOOR.get(),
                        ModBlocks.ROUND_AIRLOCK_DOOR.get(),
                        ModBlocks.FIRE_DOOR.get(),
                        ModBlocks.SLIDE_DOOR.get(),
                        ModBlocks.SLIDING_SEAL_DOOR.get(),
                        ModBlocks.SECURE_ACCESS_DOOR.get(),
                        ModBlocks.QE_SLIDING.get(),
                        ModBlocks.QE_CONTAINMENT.get(),
                        ModBlocks.WATER_DOOR.get(),
                        ModBlocks.SILO_HATCH.get(),
                        ModBlocks.SILO_HATCH_LARGE.get(),
                        ModBlocks.VAULT_DOOR.get(),
                        ModBlocks.CARGO_DOOR.get(),
                        ModBlocks.BLAST_DOOR.get())
                    .build(null));

public static final RegistrySupplier<BlockEntityType<TransitionSealBlockEntity>> TRANSITION_SEAL_BE =
            BLOCK_ENTITIES.register("transition_seal_be", () ->
                    BlockEntityType.Builder.of(TransitionSealBlockEntity::new,
                            ModBlocks.TRANSITION_SEAL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<IronCrateBlockEntity>> IRON_CRATE_BE =
            BLOCK_ENTITIES.register("iron_crate_be", () ->
                    BlockEntityType.Builder.<IronCrateBlockEntity>of(
                            IronCrateBlockEntity::new,
                            ModBlocks.CRATE_IRON.get()
                    ).build(null));

    public static final RegistrySupplier<BlockEntityType<SteelCrateBlockEntity>> STEEL_CRATE_BE =
            BLOCK_ENTITIES.register("steel_crate_be", () ->
                    BlockEntityType.Builder.<SteelCrateBlockEntity>of(
                            SteelCrateBlockEntity::new,
                            ModBlocks.CRATE_STEEL.get()
                    ).build(null));
    public static final RegistrySupplier<BlockEntityType<DeshCrateBlockEntity>> DESH_CRATE_BE =
            BLOCK_ENTITIES.register("desh_crate_be", () ->
                    BlockEntityType.Builder.<DeshCrateBlockEntity>of(
                            DeshCrateBlockEntity::new,
                            ModBlocks.CRATE_DESH.get()
                    ).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.crates.SafeBlockEntity>> SAFE_BE =
            BLOCK_ENTITIES.register("safe_be", () ->
                    BlockEntityType.Builder.<com.hbm_m.blockentity.crates.SafeBlockEntity>of(
                            com.hbm_m.blockentity.crates.SafeBlockEntity::new,
                            ModBlocks.SAFE.get()
                    ).build(null));

    public static final RegistrySupplier<BlockEntityType<TungstenCrateBlockEntity>> TUNGSTEN_CRATE_BE =
            BLOCK_ENTITIES.register("tungsten_crate_be", () ->
                    BlockEntityType.Builder.<TungstenCrateBlockEntity>of(
                            TungstenCrateBlockEntity::new,
                            ModBlocks.CRATE_TUNGSTEN.get()
                    ).build(null));

    public static final RegistrySupplier<BlockEntityType<TemplateCrateBlockEntity>> TEMPLATE_CRATE_BE =
            BLOCK_ENTITIES.register("template_crate_be", () ->
                    BlockEntityType.Builder.<TemplateCrateBlockEntity>of(
                            TemplateCrateBlockEntity::new,
                            ModBlocks.CRATE_TEMPLATE.get()
                    ).build(null));

    public static final RegistrySupplier<BlockEntityType<HeatingOvenBlockEntity>> HEATING_OVEN_BE =
            BLOCK_ENTITIES.register("heating_oven_be", () ->
                    BlockEntityType.Builder.of(HeatingOvenBlockEntity::new,
                            ModBlocks.HEATING_OVEN.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<TestBlockEntity>> TEST_BE =
            BLOCK_ENTITIES.register("test_be", () ->
                    BlockEntityType.Builder.of(TestBlockEntity::new,
                            ModBlocks.TEST_BLOCK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FluidDuctBlockEntity>> FLUID_DUCT_BE =
            BLOCK_ENTITIES.register("fluid_duct_be", () ->
                    BlockEntityType.Builder.of(FluidDuctBlockEntity::new,
                            ModBlocks.FLUID_DUCT.get(),
                            ModBlocks.FLUID_DUCT_COLORED.get(),
                            ModBlocks.FLUID_DUCT_SILVER.get(),
                            ModBlocks.OIL_PIPE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FluidValveBlockEntity>> FLUID_VALVE_BE =
            BLOCK_ENTITIES.register("fluid_valve_be", () ->
                    BlockEntityType.Builder.of(FluidValveBlockEntity::new,
                            ModBlocks.FLUID_VALVE.get(), ModBlocks.FLUID_SWITCH.get(), ModBlocks.FLUID_COUNTER_VALVE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FluidPumpBlockEntity>> FLUID_PUMP_BE =
            BLOCK_ENTITIES.register("fluid_pump_be", () ->
                    BlockEntityType.Builder.of(FluidPumpBlockEntity::new,
                            ModBlocks.FLUID_PUMP.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<FluidExhaustBlockEntity>> FLUID_EXHAUST_BE =
            BLOCK_ENTITIES.register("fluid_exhaust_be", () ->
                    BlockEntityType.Builder.of(FluidExhaustBlockEntity::new,
                            ModBlocks.FLUID_EXHAUST.get()).build(null));

    // ─── RBMK Columns ────────────────────────────────────────────────────────

    public static final RegistrySupplier<BlockEntityType<RBMKRodBlockEntity>> RBMK_ROD_BE =
            BLOCK_ENTITIES.register("rbmk_rod_be", () ->
                    BlockEntityType.Builder.of(RBMKRodBlockEntity::new,
                            ModBlocks.RBMK_ROD.get(), ModBlocks.RBMK_ROD_MOD.get(),
                            ModBlocks.RBMK_ROD_REASIM.get(), ModBlocks.RBMK_ROD_REASIM_MOD.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKControlManualBlockEntity>> RBMK_CONTROL_BE =
            BLOCK_ENTITIES.register("rbmk_control_be", () ->
                    BlockEntityType.Builder.of(RBMKControlManualBlockEntity::new,
                            ModBlocks.RBMK_CONTROL.get(), 
                            
                            ModBlocks.RBMK_CONTROL_MOD.get(),
                            ModBlocks.RBMK_CONTROL_REASIM.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKControlAutoBlockEntity>> RBMK_CONTROL_AUTO_BE =
            BLOCK_ENTITIES.register("rbmk_control_auto_be", () ->
                    BlockEntityType.Builder.of(RBMKControlAutoBlockEntity::new,
                            ModBlocks.RBMK_CONTROL_AUTO.get(), 
                            ModBlocks.RBMK_CONTROL_REASIM_AUTO.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKModeratorBlockEntity>> RBMK_MODERATOR_BE =
            BLOCK_ENTITIES.register("rbmk_moderator_be", () ->
                    BlockEntityType.Builder.of(RBMKModeratorBlockEntity::new,
                            ModBlocks.RBMK_MODERATOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKAbsorberBlockEntity>> RBMK_ABSORBER_BE =
            BLOCK_ENTITIES.register("rbmk_absorber_be", () ->
                    BlockEntityType.Builder.of(RBMKAbsorberBlockEntity::new,
                            ModBlocks.RBMK_ABSORBER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKReflectorBlockEntity>> RBMK_REFLECTOR_BE =
            BLOCK_ENTITIES.register("rbmk_reflector_be", () ->
                    BlockEntityType.Builder.of(RBMKReflectorBlockEntity::new,
                            ModBlocks.RBMK_REFLECTOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKCoolerBlockEntity>> RBMK_COOLER_BE =
            BLOCK_ENTITIES.register("rbmk_cooler_be", () ->
                    BlockEntityType.Builder.of(RBMKCoolerBlockEntity::new,
                            ModBlocks.RBMK_COOLER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKBoilerBlockEntity>> RBMK_BOILER_BE =
            BLOCK_ENTITIES.register("rbmk_boiler_be", () ->
                    BlockEntityType.Builder.of(RBMKBoilerBlockEntity::new,
                            ModBlocks.RBMK_BOILER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKHeaterBlockEntity>> RBMK_HEATER_BE =
            BLOCK_ENTITIES.register("rbmk_heater_be", () ->
                    BlockEntityType.Builder.of(RBMKHeaterBlockEntity::new,
                            ModBlocks.RBMK_HEATER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKOutgasserBlockEntity>> RBMK_OUTGASSER_BE =
            BLOCK_ENTITIES.register("rbmk_outgasser_be", () ->
                    BlockEntityType.Builder.of(RBMKOutgasserBlockEntity::new,
                            ModBlocks.RBMK_OUTGASSER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKStorageBlockEntity>> RBMK_STORAGE_BE =
            BLOCK_ENTITIES.register("rbmk_storage_be", () ->
                    BlockEntityType.Builder.of(RBMKStorageBlockEntity::new,
                            ModBlocks.RBMK_STORAGE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKBlankBlockEntity>> RBMK_BLANK_BE =
            BLOCK_ENTITIES.register("rbmk_blank_be", () ->
                    BlockEntityType.Builder.of(RBMKBlankBlockEntity::new,
                            ModBlocks.RBMK_BLANK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKSteamInletBlockEntity>> RBMK_STEAM_INLET_BE =
            BLOCK_ENTITIES.register("rbmk_steam_inlet_be", () ->
                    BlockEntityType.Builder.of(RBMKSteamInletBlockEntity::new,
                            ModBlocks.RBMK_STEAM_INLET.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKSteamOutletBlockEntity>> RBMK_STEAM_OUTLET_BE =
            BLOCK_ENTITIES.register("rbmk_steam_outlet_be", () ->
                    BlockEntityType.Builder.of(RBMKSteamOutletBlockEntity::new,
                            ModBlocks.RBMK_STEAM_OUTLET.get()).build(null));

    // No RBMK_LOADER_BE: the steam connector (rbmk_loader) is a plain block with no block
    // entity, 1:1 with the original's RBMKLoader. See RBMKLoaderBlock.

    public static final RegistrySupplier<BlockEntityType<RBMKAutoloaderBlockEntity>> RBMK_AUTOLOADER_BE =
            BLOCK_ENTITIES.register("rbmk_autoloader_be", () ->
                    BlockEntityType.Builder.of(RBMKAutoloaderBlockEntity::new,
                            ModBlocks.RBMK_AUTOLOADER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKCraneConsoleBlockEntity>> RBMK_CRANE_CONSOLE_BE =
            BLOCK_ENTITIES.register("rbmk_crane_console_be", () ->
                    BlockEntityType.Builder.of(RBMKCraneConsoleBlockEntity::new,
                            ModBlocks.RBMK_CRANE_CONSOLE.get()).build(null));

    // RBMK_DISPLAY / RBMK_DISPLAY_BLANK stay on the generic no-op panel BE (reactor-status link
    // target only, like the original's console/crane targets - not one of the 7 RTTY devices).
    public static final RegistrySupplier<BlockEntityType<RBMKPanelBlockEntity>> RBMK_PANEL_BE =
            BLOCK_ENTITIES.register("rbmk_panel_be", () ->
                    BlockEntityType.Builder.of(RBMKPanelBlockEntity::new,
                            // rbmk_display now has its own reactor-scanning BE (RBMK_DISPLAY_BE);
                            // only the purely decorative blank panel is left on the generic stub.
                            ModBlocks.RBMK_DISPLAY_BLANK.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKGaugeBlockEntity>> RBMK_GAUGE_BE =
            BLOCK_ENTITIES.register("rbmk_gauge_be", () ->
                    BlockEntityType.Builder.of(RBMKGaugeBlockEntity::new, ModBlocks.RBMK_GAUGE.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKIndicatorBlockEntity>> RBMK_INDICATOR_BE =
            BLOCK_ENTITIES.register("rbmk_indicator_be", () ->
                    BlockEntityType.Builder.of(RBMKIndicatorBlockEntity::new, ModBlocks.RBMK_INDICATOR.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKNumitronBlockEntity>> RBMK_NUMITRON_BE =
            BLOCK_ENTITIES.register("rbmk_numitron_be", () ->
                    BlockEntityType.Builder.of(RBMKNumitronBlockEntity::new, ModBlocks.RBMK_NUMITRON.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKGraphBlockEntity>> RBMK_GRAPH_BE =
            BLOCK_ENTITIES.register("rbmk_graph_be", () ->
                    BlockEntityType.Builder.of(RBMKGraphBlockEntity::new, ModBlocks.RBMK_GRAPH.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKLeverBlockEntity>> RBMK_LEVER_BE =
            BLOCK_ENTITIES.register("rbmk_lever_be", () ->
                    BlockEntityType.Builder.of(RBMKLeverBlockEntity::new, ModBlocks.RBMK_LEVER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKDisplayBlockEntity>> RBMK_DISPLAY_BE =
            BLOCK_ENTITIES.register("rbmk_display_be", () ->
                    BlockEntityType.Builder.of(RBMKDisplayBlockEntity::new, ModBlocks.RBMK_DISPLAY.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKKeyPadBlockEntity>> RBMK_KEYPAD_BE =
            BLOCK_ENTITIES.register("rbmk_keypad_be", () ->
                    BlockEntityType.Builder.of(RBMKKeyPadBlockEntity::new, ModBlocks.RBMK_KEYPAD.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<RBMKTerminalBlockEntity>> RBMK_TERMINAL_BE =
            BLOCK_ENTITIES.register("rbmk_terminal_be", () ->
                    BlockEntityType.Builder.of(RBMKTerminalBlockEntity::new, ModBlocks.RBMK_TERMINAL.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.SoyuzLauncherBlockEntity>> SOYUZ_LAUNCHER_BE =
            BLOCK_ENTITIES.register("soyuz_launcher_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.SoyuzLauncherBlockEntity::new,
                            ModBlocks.SOYUZ_LAUNCHER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity>> LAUNCHPAD_SOYUZ_BE =
            BLOCK_ENTITIES.register("launchpad_soyuz_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity::new,
                            ModBlocks.LAUNCHPAD_SOYUZ.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.block.entity.decorations.SoyuzRocketBlockEntity>> DECO_SOYUZ_ROCKET_BE =
            BLOCK_ENTITIES.register("deco_soyuz_rocket_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.block.entity.decorations.SoyuzRocketBlockEntity::new,
                            ModBlocks.DECO_SOYUZ_ROCKET.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.MachineSatLinkerBlockEntity>> MACHINE_SATLINKER_BE =
            BLOCK_ENTITIES.register("machine_satlinker_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.MachineSatLinkerBlockEntity::new,
                            ModBlocks.MACHINE_SATLINKER.get()).build(null));

    // ─── Restport: Strukturwerkzeuge, Logikbloecke, Dungeon-Spawner ───
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.WandStructureBlockEntity>> WAND_STRUCTURE =
            BLOCK_ENTITIES.register("wand_structure", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.WandStructureBlockEntity::new,
                            ModBlocks.WAND_STRUCTURE_SAVE.get(), ModBlocks.WAND_STRUCTURE_LOAD.get()).build(null));
    /** R9: 1:1 TileEntityWandLoot / TileEntityWandJigsaw / TileEntityWandTandem. */
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.WandLootBlockEntity>> WAND_LOOT =
            BLOCK_ENTITIES.register("wand_loot", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.WandLootBlockEntity::new, ModBlocks.WAND_LOOT.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.WandJigsawBlockEntity>> WAND_JIGSAW =
            BLOCK_ENTITIES.register("wand_jigsaw", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.WandJigsawBlockEntity::new, ModBlocks.WAND_JIGSAW.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.WandTandemBlockEntity>> WAND_TANDEM =
            BLOCK_ENTITIES.register("wand_tandem", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.WandTandemBlockEntity::new, ModBlocks.WAND_TANDEM.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.WandLogicBlockEntity>> WAND_LOGIC =
            BLOCK_ENTITIES.register("wand_logic", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.WandLogicBlockEntity::new, ModBlocks.WAND_LOGIC.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.LogicBlockEntity>> LOGIC_BLOCK =
            BLOCK_ENTITIES.register("logic_block", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.LogicBlockEntity::new,
                            ModBlocks.LOGIC_BLOCK.get(), ModBlocks.LOGIC_BLOCK_INVIS.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.generic.DungeonSpawnerBlockEntity>> DUNGEON_SPAWNER =
            BLOCK_ENTITIES.register("dungeon_spawner", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.generic.DungeonSpawnerBlockEntity::new, ModBlocks.DUNGEON_SPAWNER.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.FlowControlPumpBlockEntity>> FLOW_CONTROL_PUMP_BE =
            BLOCK_ENTITIES.register("flow_control_pump_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.FlowControlPumpBlockEntity::new,
                            ModBlocks.FLOW_CONTROL_PUMP.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<com.hbm_m.blockentity.machines.NetworkSeparatorBlockEntity>> NETWORK_SEPARATOR_BE =
            BLOCK_ENTITIES.register("network_separator_be", () ->
                    BlockEntityType.Builder.of(com.hbm_m.blockentity.machines.NetworkSeparatorBlockEntity::new,
                            ModBlocks.NETWORK_SEPARATOR.get()).build(null));

    public static void init() {
        BLOCK_ENTITIES.register();
    }
}
