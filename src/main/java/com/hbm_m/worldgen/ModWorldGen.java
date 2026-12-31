package com.hbm_m.worldgen;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.lib.RefStrings;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
//? if <26.1
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

public class ModWorldGen {

    // Biome modifiers are Forge-only registry (forge:biome_modifier), not a vanilla registry.
    // Architectury's DeferredRegister cannot access it via RegistrarManager.
    //? if forge {
    public static final net.minecraftforge.registries.DeferredRegister<net.minecraftforge.common.world.BiomeModifier> BIOME_MODIFIERS =
            net.minecraftforge.registries.DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.Keys.BIOME_MODIFIERS, RefStrings.MODID);
    /** Forge 1.20.1 hat kein forge:add_carvers → eigener Typ hbm_m:add_carvers (siehe forge/biome_modifier/add_ntm_terrain.json). */
    public static final net.minecraftforge.registries.DeferredRegister<com.mojang.serialization.Codec<? extends net.minecraftforge.common.world.BiomeModifier>> BIOME_MODIFIER_SERIALIZERS =
            net.minecraftforge.registries.DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, RefStrings.MODID);
    public static final net.minecraftforge.registries.RegistryObject<com.mojang.serialization.Codec<AddCarversBiomeModifier>> ADD_CARVERS =
            BIOME_MODIFIER_SERIALIZERS.register("add_carvers", () -> AddCarversBiomeModifier.CODEC);
    //?}

    //? if >=26.1 {
    /*public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.placement.PlacementModifier>> PLACEMENTS =
            DeferredRegister.create(RefStrings.MODID, Registries.PLACEMENT_MODIFIER_TYPE);
    static {
        PLACEMENTS.register("ore_count", () -> OreCountPlacement.CODEC);
    }
    *///?} else {
    public static final DeferredRegister<net.minecraft.world.level.levelgen.placement.PlacementModifierType<?>> PLACEMENTS =
            DeferredRegister.create(RefStrings.MODID, Registries.PLACEMENT_MODIFIER_TYPE);
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.placement.PlacementModifierType<OreCountPlacement>> ORE_COUNT =
            PLACEMENTS.register("ore_count", () -> () -> OreCountPlacement.CODEC);
    //?}

    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(RefStrings.MODID, Registries.FEATURE);


    /** R9: Weltgen-Teil von NBTStructure (Strukturtyp, Bauteil, Gitterplatzierung). */
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(RefStrings.MODID, Registries.STRUCTURE_TYPE);
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(RefStrings.MODID, Registries.STRUCTURE_PIECE);
    //? if <26.1 {
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType<?>> STRUCTURE_PLACEMENTS =
            DeferredRegister.create(RefStrings.MODID, Registries.STRUCTURE_PLACEMENT);
    //?} else {
    /*public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.structure.placement.StructurePlacement>> STRUCTURE_PLACEMENTS =
            DeferredRegister.create(RefStrings.MODID, Registries.STRUCTURE_PLACEMENT);
    *///?}

    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.StructureType<com.hbm_m.world.gen.nbt.NBTStructureGen.GenStructure>> NTM_STRUCTURE_TYPE =
            STRUCTURE_TYPES.register("ntm", com.hbm_m.world.gen.nbt.NBTStructureGen::structureType);
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> NBT_COMPONENT =
            STRUCTURE_PIECES.register("nbt_component", () -> (net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.ContextlessType) com.hbm_m.world.gen.nbt.NBTStructureGen.Component::new);
    //? if <26.1 {
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType<com.hbm_m.world.gen.nbt.NBTStructureGen.GridPlacement>> NTM_GRID_PLACEMENT =
            STRUCTURE_PLACEMENTS.register("ntm_grid", com.hbm_m.world.gen.nbt.NBTStructureGen::placementType);
    //?} else {
    /*public static final RegistrySupplier<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.structure.placement.StructurePlacement>> NTM_GRID_PLACEMENT =
            STRUCTURE_PLACEMENTS.register("ntm_grid", () -> com.hbm_m.world.gen.nbt.NBTStructureGen.GridPlacement.CODEC);
    *///?}
    /** Issue #254: Zufallsstreuung, die anderen Strukturen ausweicht (siehe {@link com.hbm_m.world.gen.HbmSpreadPlacement}). */
    //? if <26.1 {
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType<com.hbm_m.world.gen.HbmSpreadPlacement>> HBM_SPREAD_PLACEMENT =
            STRUCTURE_PLACEMENTS.register("hbm_spread", com.hbm_m.world.gen.HbmSpreadPlacement::placementType);
    //?} else {
    /*public static final RegistrySupplier<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.structure.placement.StructurePlacement>> HBM_SPREAD_PLACEMENT =
            STRUCTURE_PLACEMENTS.register("hbm_spread", () -> com.hbm_m.world.gen.HbmSpreadPlacement.CODEC);
    *///?}
    /** R9: grosse Altbauwerke (Wuesten-Kraftwerk, Raumschiff, Dschungelverlies, Pyramide). */
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.StructureType<com.hbm_m.world.gen.LegacyDungeonStructure>> LEGACY_DUNGEON_TYPE =
            STRUCTURE_TYPES.register("legacy_dungeon", com.hbm_m.world.gen.LegacyDungeonStructure::structureType);
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> LEGACY_DUNGEON_PIECE =
            STRUCTURE_PIECES.register("legacy_dungeon", () -> (net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.ContextlessType) com.hbm_m.world.gen.LegacyDungeonStructure.Piece::new);

    /** R9: 1.7.10-MapGenBase-Generatoren (Krater, Oelblasen, Grundgestein-Oel) als Carver. */
    //? if <26.1 {
    public static final DeferredRegister<net.minecraft.world.level.levelgen.carver.WorldCarver<?>> CARVERS =
            DeferredRegister.create(RefStrings.MODID, Registries.CARVER);
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.carver.WorldCarver<net.minecraft.world.level.levelgen.carver.CarverConfiguration>> CRATER_CARVER =
            CARVERS.register("crater", () -> new com.hbm_m.world.gen.terrain.MapGenCrater(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec()));
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.carver.WorldCarver<net.minecraft.world.level.levelgen.carver.CarverConfiguration>> OIL_BUBBLE_CARVER =
            CARVERS.register("oil_bubble", () -> new com.hbm_m.world.gen.terrain.MapGenBubble(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec(), false));
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.carver.WorldCarver<net.minecraft.world.level.levelgen.carver.CarverConfiguration>> SAND_OIL_BUBBLE_CARVER =
            CARVERS.register("sand_oil_bubble", () -> new com.hbm_m.world.gen.terrain.MapGenBubble(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec(), true));
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.carver.WorldCarver<net.minecraft.world.level.levelgen.carver.CarverConfiguration>> BEDROCK_OIL_CARVER =
            CARVERS.register("bedrock_oil", () -> new com.hbm_m.world.gen.terrain.MapGenBedrockOil(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec()));
    //?} else {
    /*// 26.x: nur noch Luft-Carver; die MapGen-Generatoren laufen als Feature (siehe LegacyMapGenCarver).
    public static final java.util.function.Supplier<com.hbm_m.world.gen.terrain.MapGenCrater> CRATER_CARVER =
            FEATURES.register("crater", () -> new com.hbm_m.world.gen.terrain.MapGenCrater(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec()));
    public static final java.util.function.Supplier<com.hbm_m.world.gen.terrain.MapGenBubble> OIL_BUBBLE_CARVER =
            FEATURES.register("oil_bubble", () -> new com.hbm_m.world.gen.terrain.MapGenBubble(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec(), false));
    public static final java.util.function.Supplier<com.hbm_m.world.gen.terrain.MapGenBubble> SAND_OIL_BUBBLE_CARVER =
            FEATURES.register("sand_oil_bubble", () -> new com.hbm_m.world.gen.terrain.MapGenBubble(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec(), true));
    public static final java.util.function.Supplier<com.hbm_m.world.gen.terrain.MapGenBedrockOil> BEDROCK_OIL_CARVER =
            FEATURES.register("bedrock_oil", () -> new com.hbm_m.world.gen.terrain.MapGenBedrockOil(net.minecraft.world.level.levelgen.carver.CarverConfiguration.CODEC.codec()));
    *///?}

    public static final DeferredRegister<StructureProcessorType<?>> PROCESSORS =
            DeferredRegister.create(RefStrings.MODID, Registries.STRUCTURE_PROCESSOR);

    //? if <26.1 {
    public static final ResourceKey<ConfiguredFeature<?, ?>> URANIUM_ORE_CONFIGURED_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "ore_uranium"));
    //?}

    public static final RegistrySupplier<StructureProcessorType<StructureFoundationProcessor>>
            FOUNDATION_PROCESSOR = PROCESSORS.register("foundation_processor",
            () -> () -> StructureFoundationProcessor.CODEC);

    /**
     * Процессор, назначающий лут-таблицы сундукам и ящикам HBM при генерации
     * структур. Подключён в {@code worldgen/processor_list/foundation_processor.json},
     * на который ссылается подавляющее большинство структурных template_pool.
     */
    public static final RegistrySupplier<StructureProcessorType<StructureLootProcessor>>
            LOOT_PROCESSOR = PROCESSORS.register("loot_processor",
            () -> () -> StructureLootProcessor.CODEC);

    /**
     * Процессор, фиксирующий соединения решёток/паней после спавна структур
     * (см. {@link StructureConnectionFixProcessor}).
     */
    public static final RegistrySupplier<StructureProcessorType<StructureConnectionFixProcessor>>
            CONNECTION_FIX_PROCESSOR = PROCESSORS.register("connection_fix_processor",
            () -> () -> StructureConnectionFixProcessor.CODEC);

    public static final RegistrySupplier<StructureProcessorType<ReconOutpostProcessor>>
            RECON_OUTPOST_PROCESSOR = PROCESSORS.register("recon_outpost_processor",
            () -> () -> ReconOutpostProcessor.CODEC);

    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> OILCLASTER_SURROUNDED =
            FEATURES.register("oilclaster_surrounded", () -> new OilClasterSurroundedFeature(NoneFeatureConfiguration.CODEC));

    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> BEDROCK_ORE =
            FEATURES.register("ore_bedrock_mineral", () -> new BedrockOreFeature(NoneFeatureConfiguration.CODEC));

    /** Порт незерской бедрок-руды (BedrockOre.weightedOresNether). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> NETHER_BEDROCK_ORE =
            FEATURES.register("nether_bedrock_ore", () -> new NetherBedrockOreFeature(NoneFeatureConfiguration.CODEC));

    /** Порт колтановых месторождений (HbmWorldGen enable528ColtanDeposit, seed-гауссовы центры). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> COLTAN_DEPOSIT =
            FEATURES.register("coltan_deposit", () -> new ColtanDepositFeature());

    /** HbmWorldGen: Glyphidennester (1/hiveSpawn je Chunk). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> GLYPHID_HIVE =
            FEATURES.register("glyphid_hive", () -> new GlyphidHiveFeature(NoneFeatureConfiguration.CODEC));
    /** HbmWorldGen: verrostete Landekapsel am Strand (1/capsuleStructure je Chunk). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> SOYUZ_CAPSULE =
            FEATURES.register("soyuz_capsule", () -> new SoyuzCapsuleFeature(NoneFeatureConfiguration.CODEC));
    /** 1:1 BiomeDecoratorNoMansLand: Sellafit-Flecken des Bioms No Man's Land. */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> NO_MANS_LAND_SPOTS =
            FEATURES.register("no_mans_land_spots", () -> new NoMansLandSpotsFeature(NoneFeatureConfiguration.CODEC));
    /** Wrapper that rejects placements over water / uneven ground before delegating to a jigsaw. */
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.StructureType<SafeSurfaceStructure>> SAFE_SURFACE_TYPE =
            STRUCTURE_TYPES.register("safe_surface", SafeSurfaceStructure::structureType);

    /** R9: 1:1 Ereignis-Generatoren aus MainRegistry (Gneisschiefer, Erzhoehlen, Erzlagen). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> HBM_STRATA =
            FEATURES.register("hbm_strata", () -> new HbmWorldGenFeature(NoneFeatureConfiguration.CODEC, true));
    /** R9: 1:1 HbmWorldGen (IWorldGenerator). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> HBM_WORLDGEN =
            FEATURES.register("hbm_worldgen", () -> new HbmWorldGenFeature(NoneFeatureConfiguration.CODEC, false));

    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> LANTERN_BEHEMOTH =
            FEATURES.register("lantern_behemoth", () -> new LanternBehemothFeature(NoneFeatureConfiguration.CODEC));

    // ===================================================================================== //
    // Пластовые руды (порты SchistStratum / OreCave / OreLayer3D из 1.7.10)
    // ===================================================================================== //

    /**
     * Порт SchistStratum: перлиновая полоса каменного гнейса.
     * Оригинал: scale 0.01, threshold 5, rangeMult 3, maxRange 4, yLevel 30 (4 октавы).
     * Порт: yLevel 30−64 = −34; noiseSpan 10 компенсирует нормированный шум.
     */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> GNEISS_STRATUM =
            FEATURES.register("gneiss_stratum", () -> new PerlinBandFeature(
                    ModBlocks.STONE_GNEISS, PerlinBandFeature.MODE_SOLID,
                    10.0D, 5.0D, 3, 4, -34, 4, 0L, null, null));

    /**
     * Порт OreCave (сера): кожа пещер stone_resource SULFUR на y≈−54..−14.
     * Оригинал: threshold 1.5, rangeMult 20, maxRange 20, yLevel 30, 2 октавы,
     * сид salt = meta*31 + yLevel = 0*31 + 30. Пулы серной кислоты не портируются
     * (в порту нет мирового блока серной кислоты), декор — сталактит/сталагмит.
     */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> SULFUR_CAVE =
            FEATURES.register("sulfur_cave", () -> new PerlinBandFeature(
                    ModBlocks.STONE_RESOURCE_SULFUR, PerlinBandFeature.MODE_SKIN,
                    2.5D, 1.5D, 20, 20, -34, 2, 30L,
                    ModBlocks.STALACTITE_SULFUR, ModBlocks.STALAGMITE_SULFUR));

    /**
     * Порт OreCave (асбест): кожа пещер stone_resource ASBESTOS, yLevel 25 → −39,
     * threshold 1.75, без жидкости.
     */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> ASBESTOS_CAVE =
            FEATURES.register("asbestos_cave", () -> new PerlinBandFeature(
                    ModBlocks.STONE_RESOURCE_ASBESTOS, PerlinBandFeature.MODE_SKIN,
                    2.5D, 1.75D, 20, 20, -39, 2, 56L,
                    ModBlocks.STALACTITE_ASBESTOS, ModBlocks.STALAGMITE_ASBESTOS));

    /**
     * Порт OreLayer3D (гематит): scaleH 0.04, scaleV 0.25, оригинальный порог 230 →
     * откалиброванный 0.10 для нормированного шума (id шумов 0).
     */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> ORE_LAYER_HEMATITE =
            FEATURES.register("ore_layer_hematite", () -> new OreLayer3DFeature(
                    ModBlocks.STONE_RESOURCE_HEMATITE, 0.04D, 0.25D, 0.10D, 0));

    /** Порт OreLayer3D (боксит): scaleH 0.03, scaleV 0.15, порог 300 → 0.18 (id 1). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> ORE_LAYER_BAUXITE =
            FEATURES.register("ore_layer_bauxite", () -> new OreLayer3DFeature(
                    ModBlocks.STONE_RESOURCE_BAUXITE, 0.03D, 0.15D, 0.18D, 1));

    /** Порт OreLayer3D (малахит): scaleH 0.1, scaleV 0.15, порог 275 → 0.14 (id 2). */
    public static final RegistrySupplier<Feature<NoneFeatureConfiguration>> ORE_LAYER_MALACHITE =
            FEATURES.register("ore_layer_malachite", () -> new OreLayer3DFeature(
                    ModBlocks.STONE_RESOURCE_MALACHITE, 0.1D, 0.15D, 0.14D, 2));

    //? if <26.1 {
    public static final ResourceKey<ConfiguredFeature<?, ?>> BEDROCK_ORE_CONFIGURED_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "ore_bedrock_mineral"));
    //?}

    public static final ResourceKey<PlacedFeature> BEDROCK_ORE_PLACED_KEY =
            ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "ore_bedrock_mineral_placed"));

    //? if <26.1 {
    public static final ResourceKey<ConfiguredFeature<?, ?>> BEDROCK_OIL_ORE_CONFIGURED_KEY =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "ore_bedrock_oil"));
    //?}

    public static final ResourceKey<PlacedFeature> BEDROCK_OIL_ORE_PLACED_KEY =
            ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "ore_bedrock_oil_placed"));

    public static final ResourceKey<PlacedFeature> URANIUM_ORE_PLACED_KEY =
            ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "ore_uranium_placed"));

    public static final ResourceKey<PlacedFeature> STRAWBERRY_BUSH_PLACED =
            ResourceKey.create(Registries.PLACED_FEATURE,
                                        ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "strawberry_bush_placed"));


    /** Регистрация worldgen DeferredRegister на всех лоадерах. */
    public static void register() {
        PLACEMENTS.register();
        FEATURES.register();
        PROCESSORS.register();
        STRUCTURE_TYPES.register();
        STRUCTURE_PIECES.register();
        STRUCTURE_PLACEMENTS.register();
        //? if <26.1
        CARVERS.register();
        com.hbm_m.world.gen.component.ComponentTypes.register();
        //? if >=26.1
        /*com.hbm_m.platform.legacy.TicketType.register();*/
    }

    //? if forge {
    /** Регистрация worldgen DeferredRegister на Forge mod event bus (как в старом {@code MainRegistry}). */
    public static void register(net.minecraftforge.eventbus.api.IEventBus modEventBus) {
        BIOME_MODIFIERS.register(modEventBus);
        BIOME_MODIFIER_SERIALIZERS.register(modEventBus);
        register();
    }
    //?}
}
