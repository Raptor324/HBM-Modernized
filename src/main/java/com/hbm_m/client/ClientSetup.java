package com.hbm_m.client;

import com.hbm_m.particle.custom.MissileContrailParticle;
import com.hbm_m.particle.ModParticleTypes;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.NotNull;

import com.google.common.collect.ImmutableMap;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import dev.architectury.registry.client.rendering.ColorHandlerRegistry;
import dev.architectury.registry.menu.MenuRegistry;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.entity.doors.DoorDeclRegistry;
import com.hbm_m.blockentity.ModBlockEntities;
//? if <26.1 {
import com.hbm_m.client.loader.BoxCableModelLoader;
import com.hbm_m.client.loader.DoorModelLoader;
import com.hbm_m.client.loader.DaeModelLoader;
import com.hbm_m.client.loader.MachinePartsModelLoader;
import com.hbm_m.client.loader.MissileModelLoader;
import com.hbm_m.client.loader.TemplateModelLoader;
import net.minecraft.client.GraphicsStatus;
//?}
import com.hbm_m.client.model.ConfiguredMultipartBakedModel;
import com.hbm_m.client.render.machine.MachineRenderRegistry;
// import com.hbm_m.client.loader.TestModelLoader;
import com.hbm_m.client.model.ConnectedDecoBlockBakedModel;
import com.hbm_m.client.overlay.OverlayGeiger;
import com.hbm_m.client.overlay.OverlayInfoToast;
import com.hbm_m.client.overlay.OverlayRadiationVisuals;
import com.hbm_m.client.render.EmptyEntityRenderer;
import com.hbm_m.client.render.MeshRenderCache;
import com.hbm_m.client.render.shader.ModShaders;
import com.hbm_m.client.render.culling.OcclusionCullingHelper;
import com.hbm_m.client.render.effect.FleijaSphereMesh;
import com.hbm_m.client.render.effect.RenderBlackHole;
import com.hbm_m.client.render.effect.RenderQuasar;
import com.hbm_m.client.render.effect.RenderCloudFleija;
import com.hbm_m.client.render.effect.RenderFallout;
import com.hbm_m.client.render.effect.RubbleEntityRenderer;
import com.hbm_m.client.render.implementations.AirBombProjectileEntityRenderer;
import com.hbm_m.client.render.implementations.MachinePrecAssRenderer;
import com.hbm_m.client.render.implementations.ZirnoxDebrisRenderer;
import com.hbm_m.client.render.implementations.AirNukeBombProjectileEntityRenderer;
import com.hbm_m.client.render.implementations.AirstrikeEntityRenderer;
import com.hbm_m.client.render.implementations.AirstrikeNukeEntityRenderer;
import com.hbm_m.client.render.implementations.MachineDoorRenderer;
import com.hbm_m.client.render.implementations.HeaterRenderers;
import com.hbm_m.client.render.implementations.MachineFluidTankRenderer;
import com.hbm_m.client.render.implementations.MachineFoundryRenderer;
import com.hbm_m.client.render.implementations.MachineFoundryTankRenderer;
import com.hbm_m.client.render.implementations.BarrelTankRenderer;
import com.hbm_m.client.render.implementations.MachineCargoElevatorRenderer;
import com.hbm_m.client.render.implementations.MachinePumpjackRenderer;
import com.hbm_m.client.render.implementations.MachinePetrochemRenderer;
import com.hbm_m.client.render.implementations.MachineTankRenderer;
import com.hbm_m.client.render.implementations.MachineSolidifierRenderer;
import com.hbm_m.client.render.implementations.MachineEngineRenderer;
import com.hbm_m.client.render.implementations.MachineWoodBurnerRenderer;
import com.hbm_m.client.render.implementations.MachineTurbineRenderer;
import com.hbm_m.client.render.implementations.MachineBoilerRenderer;
import com.hbm_m.client.render.implementations.MachinePowerRenderer;
import com.hbm_m.client.render.implementations.MachineWorkbenchRenderer;
import com.hbm_m.client.render.implementations.MachineFurnaceRenderer;
import com.hbm_m.client.render.implementations.MachinePressGroupRenderer;
import com.hbm_m.client.render.implementations.MachineFactoryRenderer;
import com.hbm_m.client.render.implementations.MachineSawmillRenderer;
import com.hbm_m.client.render.implementations.MachineMetallurgyMiscRenderer;
import com.hbm_m.client.render.implementations.MachineChemistryRenderer;
import com.hbm_m.client.render.implementations.MachineSeparationRenderer;
import com.hbm_m.client.render.implementations.MachineCentrifugeRenderer;
import com.hbm_m.client.render.implementations.MachineReactorResearchRenderer;
import com.hbm_m.client.render.implementations.MachineAcceleratorRenderer;
import com.hbm_m.client.render.implementations.MachineDFCRenderers;
import com.hbm_m.client.render.implementations.MachinePileRenderers;
import com.hbm_m.client.render.implementations.MachineRbmkControlRenderer;
import com.hbm_m.client.render.implementations.MachineRbmkDisplayRenderer;
import com.hbm_m.client.render.implementations.MachineResearchFacilityRenderer;
import com.hbm_m.client.render.implementations.MachineFusionComplexRenderer;
import com.hbm_m.client.render.implementations.MachineLaserResearchRenderer;
import com.hbm_m.client.render.implementations.MachineAerospaceRenderer;
import com.hbm_m.client.render.implementations.LaunchPadMissileRenderer;
import com.hbm_m.client.render.implementations.MachineAdvancedAssemblerRenderer;
import com.hbm_m.client.render.implementations.MachineAssemblerRenderer;
import com.hbm_m.client.render.implementations.MachineChemicalPlantRenderer;
import com.hbm_m.client.render.implementations.MachineChemicalFactoryRenderer;
import com.hbm_m.client.render.implementations.MachineFoundryChannelRenderer;
import com.hbm_m.client.render.implementations.MachineZirnoxDestroyedRenderer;
import com.hbm_m.client.render.implementations.MachineZirnoxRenderer;
import com.hbm_m.client.render.implementations.CrucibleRenderer;
import com.hbm_m.client.render.implementations.MachineCoolingTowerRenderer;
import com.hbm_m.client.render.implementations.MachineMiningDrillRenderer;
import com.hbm_m.client.render.implementations.MachineOreSlopperRenderer;
import com.hbm_m.client.render.implementations.MachineArcFurnaceRenderer;
import com.hbm_m.client.render.implementations.SoyuzRocketRenderer;
import com.hbm_m.client.render.implementations.MachineCrystallizerRenderer;
import com.hbm_m.client.render.implementations.MachineHydraulicFrackiningTowerRenderer;
import com.hbm_m.client.render.implementations.SoyuzLauncherRenderer;
import com.hbm_m.client.render.implementations.MachinePressRenderer;
import com.hbm_m.client.render.implementations.MachineTurbofanRenderer;
import com.hbm_m.client.render.implementations.MachineRadarRenderer;
import com.hbm_m.client.render.implementations.MachineRBMKColumnRenderer;
import com.hbm_m.client.render.implementations.MachineRBMKPanelRenderers;
import com.hbm_m.client.render.implementations.MissileEntityRenderer;
import com.hbm_m.client.render.entity.mob.RenderCreeperUniversal;
import com.hbm_m.client.render.implementations.NoloEntityRenderer;
import com.hbm_m.client.render.shader.ShaderReloadListener;
import com.hbm_m.client.tooltip.CrateContentsTooltipComponent;
import com.hbm_m.client.tooltip.CrateContentsTooltipComponentRenderer;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.config.ModConfigKeybindHandler;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.inventory.gui.GUIAnvil;
import com.hbm_m.inventory.gui.GUIArmorTable;
import com.hbm_m.inventory.gui.GUIBatterySocket;
import com.hbm_m.inventory.gui.GUIBlastFurnace;
import com.hbm_m.inventory.gui.GUIDeshCrate;
import com.hbm_m.inventory.gui.GUIHeatingOven;
import com.hbm_m.inventory.gui.GUIIronCrate;
import com.hbm_m.inventory.gui.GUILaunchPadLarge;
import com.hbm_m.inventory.gui.GUILaunchPadRusted;
import com.hbm_m.inventory.gui.GUIMachineAdvancedAssembler;
import com.hbm_m.inventory.gui.GUIMachineAssembler;
import com.hbm_m.inventory.gui.GUIMachineBattery;
import com.hbm_m.inventory.gui.GUIMachineCentrifuge;
import com.hbm_m.inventory.gui.GUIMachineCyclotron;
import com.hbm_m.inventory.gui.GUIMachineArcWelder;
import com.hbm_m.inventory.gui.GUIMachineBreeder;
import com.hbm_m.inventory.gui.GUIMachineCrackingTower;
import com.hbm_m.inventory.gui.GUIMachineCrucible;
import com.hbm_m.inventory.gui.GUIMachineDerrick;
import com.hbm_m.inventory.gui.GUIMachineFel;
import com.hbm_m.inventory.gui.GUIMachineFlareStack;
import com.hbm_m.inventory.gui.GUIMachineGasCent;
import com.hbm_m.inventory.gui.GUIMachineIndustrialBoiler;
import com.hbm_m.inventory.gui.GUIMachineFractionTower;
import com.hbm_m.inventory.gui.GUIMachineMixer;
import com.hbm_m.inventory.gui.GUIMachineMiningDrill;
import com.hbm_m.inventory.gui.GUIMachinePumpjack;
import com.hbm_m.inventory.gui.GUIMachineRadarNT;
import com.hbm_m.inventory.gui.GUIMachineRadarNTSlots;
import com.hbm_m.inventory.gui.GUIMachineRefinery;
import com.hbm_m.inventory.gui.GUIMachineRbmkConsole;
import com.hbm_m.inventory.gui.GUIRBMKRod;
import com.hbm_m.inventory.gui.GUIRBMKControl;
import com.hbm_m.inventory.gui.GUIRBMKBoiler;
import com.hbm_m.inventory.gui.GUIRBMKHeater;
import com.hbm_m.inventory.gui.GUIRBMKStorage;
import com.hbm_m.inventory.gui.GUIRBMKAutoloader;
import com.hbm_m.inventory.gui.GUIRBMKOutgasser;
import com.hbm_m.inventory.gui.GUIMachineSilex;
import com.hbm_m.inventory.gui.GUIMachineSolderingStation;
import com.hbm_m.inventory.gui.GUIMachineSubstation;
import com.hbm_m.inventory.gui.GUIMachineSteamTurbine;
import com.hbm_m.inventory.gui.GUIMachineZirnox;
import com.hbm_m.inventory.gui.GUIMachineChemicalPlant;
import com.hbm_m.inventory.gui.GUIMachineChemicalFactory;
import com.hbm_m.inventory.gui.GUIMachineFluidTank;
import com.hbm_m.inventory.gui.GUIMachineFrackingTower;
import com.hbm_m.inventory.gui.GUIMachinePress;
import com.hbm_m.inventory.gui.GUIMachineOreSlopper;
import com.hbm_m.inventory.gui.GUIMachineCombinationOven;
import com.hbm_m.inventory.gui.GUIMachineArcFurnace;
import com.hbm_m.inventory.gui.GUIMachineShredder;
import com.hbm_m.inventory.gui.GUIMachineWoodBurner;
import com.hbm_m.inventory.gui.GUISteelCrate;
import com.hbm_m.inventory.gui.GUITemplateCrate;
import com.hbm_m.inventory.gui.GUITungstenCrate;
import com.hbm_m.inventory.menu.ModMenuTypes;
import com.hbm_m.item.BlockAbsorberItem;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.industrial.ItemAssemblyTemplate;
import com.hbm_m.item.industrial.ItemBlueprints;
import com.hbm_m.item.tags_and_tiers.ModTags;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.particle.explosions.basic.CameraShakeHandler;
import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.powerarmor.layer.ModModelLayers;
import com.hbm_m.powerarmor.layer.PowerArmorEmptyModel;
import com.hbm_m.powerarmor.overlay.HbmThermalHandler;
import com.hbm_m.powerarmor.overlay.OverlayPowerArmor;
import com.hbm_m.recipe.AssemblerRecipe;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import com.hbm_m.platform.LoaderHooks;
import com.hbm_m.platform.RenderHooks;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;

//? if forge {
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import com.hbm_m.client.render.missile.MissileItemModelDefinitions;
//?} elif neoforge {
/*import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import com.hbm_m.client.render.missile.MissileItemModelDefinitions;
*///?}

//? if forge {
@Mod.EventBusSubscriber(modid = RefStrings.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
//?} elif neoforge {
/*@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
*///?}
@SuppressWarnings({"UnstableApiUsage", "removal"})
public class ClientSetup {

    private static boolean initialized = false;

    /**
     * Единая точка ранней клиентской регистрации: частицы, цветовые тинты, рендереры сущностей.
     * Вызывается из MainRegistry.init() (фаза конструктора мода, Env.CLIENT), потому что
     * на NeoForge 1.21.1 мод-шиночные Register-события стреляют РАНЬШЕ FMLClientSetupEvent —
     * регистрация из client setup опоздала бы. Architectury-реестры буферизуют записи
     * и применяют их на соответствующем событии лоадера на обеих платформах.
     */
    public static void registerCommonClientContent() {
        OptiFineDetector.abortIfOptiFinePresent();
        // Датаген запускается в client-dist БЕЗ окна (Env/Dist не различает!): Architectury
        // ColorHandlerRegistry сразу тянет Minecraft.getItemColors() → NPE, на dedicated
        // server клиентские классы вообще отсутствуют → NoClassDefFoundError. На реальном
        // клиенте оба вызова валидны — поэтому честный try/catch, а не проверка Env.
        // Jeder Schritt einzeln: scheitert einer (z.B. Farben), duerfen die Entity-Renderer nicht ausfallen -
        // sonst NPE "renderer is null" beim ersten Rendern einer Mod-Entity.
        runEarlyClientStep("particles", ClientParticleHandler::init);
        runEarlyClientStep("colors", ClientSetup::registerColors);
        runEarlyClientStep("entity renderers", ClientSetup::registerEntityRenderersCommon);
        MainRegistry.LOGGER.info("Registered early client content (particles, colors, entity renderers).");
    }

    private static void runEarlyClientStep(String name, Runnable step) {
        try {
            step.run();
        } catch (NullPointerException | NoClassDefFoundError e) {
            MainRegistry.LOGGER.warn("Skipping early client content '{}' (datagen/dedicated server?)", name, e);
        }
    }

    /**
     * Loader-agnostic клиентская инициализация.
     */
    public static synchronized void initClient() {
        if (initialized) return;
        initialized = true;

        ModPacketHandler.registerClientReceivers();
        // com.hbm_m.client.render.debug.CraterProfiler.install();
        // if (com.hbm_m.client.dev.Mk5ClientBench.ENABLED) com.hbm_m.client.dev.Mk5ClientBench.install();
        if (Boolean.getBoolean("hbm.multiblockAudit")
                || "true".equalsIgnoreCase(System.getenv("HBM_MULTIBLOCK_AUDIT"))) {
            try {
                Class.forName("com.hbm_m.client.dev.MultiblockBoundsAuditHook")
                        .getMethod("install")
                        .invoke(null);
            } catch (ClassNotFoundException | NoClassDefFoundError ignored) {
                // Dev-only hook stripped from production jars by ModPlatformPlugin
            } catch (ReflectiveOperationException e) {
                MainRegistry.LOGGER.warn("Failed to install MultiblockBoundsAuditHook", e);
            }
        }
        if (Boolean.getBoolean("hbm.glSmokeTest")
                || "true".equalsIgnoreCase(System.getenv("HBM_GL_SMOKE_TEST"))) {
            try {
                Class.forName("com.hbm_m.client.dev.GlSmokeTestHook")
                        .getMethod("install")
                        .invoke(null);
            } catch (ClassNotFoundException | NoClassDefFoundError ignored) {
                // Dev-only hook stripped from production jars by ModPlatformPlugin
            } catch (ReflectiveOperationException e) {
                MainRegistry.LOGGER.warn("Failed to install GlSmokeTestHook", e);
            }
        }

        // Key mappings регистрируются в ModConfigKeybindHandler.init() через Architectury/обвязку.
        ModConfigKeybindHandler.init();
        // DH: официальный API-мост (рендер дальних ракет/гриба внутри DH FBO).
        // ВАЖНО: сам класс DhRenderBridge наследует DH-класс — его НЕЛЬЗЯ грузить
        // без DH (упадёт ClassNotFound ещё до проверки внутри tryRegister),
        // поэтому guard строго ДО первого упоминания класса.
        //? if <26.1 {
        if (com.hbm_m.compat.dh.DhCompat.isModPresent()
                && com.hbm_m.config.ModClothConfig.get().enableDhRenderBridge) {
            com.hbm_m.client.compat.dh.DhRenderBridge.tryRegister();
        }
        //?}
        ClientModEvents.init();
        // NT particle engine: Architectury quit/tick вместо loader-обработчиков.
        com.hbm_m.client.particle.EngineHandler.init();
        // Тултип взрывостойкости модульных блоков (на 1.21.1 он был мёртв).
        com.hbm_m.util.explosions.nuclear.BlockExplosionDefense.initClientTooltip();
        com.hbm_m.client.missile.track.MissileTrackClientEvents.register();
        CameraShakeHandler.initClient();
        // Power armor step/jump/fall sounds are handled via ModArmorFSB in HbmForgeEvents/HbmNeoForgeEvents

        // Клиентские тикеры станков фабрики Nucleus (общий механизм без рефлексии:
        // common-BE дергает IClientTicker, рендерер кастует к конкретному классу).
        // Новый станок с клиентским тикером = одна строка здесь.
        com.hbm_m.util.ClientTickerRegistry.register(
                com.hbm_m.blockentity.ModBlockEntities.ADVANCED_ASSEMBLY_MACHINE_BE.get(),
                be -> new com.hbm_m.client.machine.AdvancedAssemblerClientTicker(
                        (com.hbm_m.blockentity.machines.MachineAdvancedAssemblerBlockEntity) be));
        com.hbm_m.util.ClientTickerRegistry.register(
                com.hbm_m.blockentity.ModBlockEntities.LAUNCHPAD_SOYUZ_BE.get(),
                be -> new com.hbm_m.client.machine.LaunchpadSoyuzClientTicker(
                        (com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity) be));
        // Мост клиентских звуков: одна установка вместо рефлексии на каждый вызов
        // (все машины: циклы, дверные звуки, one-shot, танк/турбовентилятор).
        com.hbm_m.sound.ClientSoundBootstrap.install(new com.hbm_m.client.sound.ClientSoundBridge());

        // MOTD при входе в мир — решение принимает клиент (client.json -> enableMOTD).
        com.hbm_m.client.ClientMotdHandler.register();

        // Подсказки «tip of the day» для экрана загрузки (tips/<lang>.txt с нашего GitHub).
        com.hbm_m.client.ClientTipsHandler.fetchAsync();

        // Debug-дамп клиентских параметров при входе в мир (серверные приходят отдельно,
        // с первым ConfigSyncS2CPacket — см. ConfigDebugLogger).
        dev.architectury.event.events.client.ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(
                player -> com.hbm_m.config.ConfigDebugLogger.dumpSide(com.hbm_m.config.schema.ConfigSide.CLIENT));

        dev.architectury.event.events.client.ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> {
            com.hbm_m.config.ModClothConfig.reloadServer();
            com.hbm_m.config.ConfigDebugLogger.resetClientSession();
            ClientRadiationData.clearAll();
            com.hbm_m.client.stress.NucleusStressManager.reset();
        });

        // Экраны меню: на Forge регистрируются напрямую, на NeoForge 1.21.1+ — через RegisterMenuScreensEvent ниже.
        //? if forge {
        registerScreens();
        //?}

        // Рендереры (entity + block entity).
        registerRenderersCommon();

        // Клиентские тэги/настройки рендера.
        OcclusionCullingHelper.setTransparentBlocksTag(ModTags.Blocks.NON_OCCLUDING);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        MainRegistry.LOGGER.info("FMLClientSetupEvent fired. Initializing client.");
        initClient();

        // Регистрация тик/рендер-хендлеров на game event bus (Forge/NeoForge).
        //? if forge {
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::onClientDisconnect);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::registerDebugClientCommands);
        //?} elif neoforge {
        /*NeoForge.EVENT_BUS.addListener(ClientSetup::onClientDisconnect);
        NeoForge.EVENT_BUS.addListener(ClientSetup::registerDebugClientCommands);
        *///?}

        event.enqueueWork(ClientSetup::registerRadAbsorberItemProperties);
        // SEDNA: Original GunFactoryClient.init() + Client-Empfaenger der Orchestras
        event.enqueueWork(() -> {
            com.hbm_m.item.weapon.sedna.factory.GunFactory.init();
            com.hbm_m.client.weapon.OrchestrasClient.init();
            com.hbm_m.client.weapon.GunFactoryClient.init();
        });
        event.enqueueWork(ClientSetup::registerAlexandriteItemProperties);
        event.enqueueWork(ClientSetup::registerR4ItemProperties);
        event.enqueueWork(ClientSetup::registerPolaroidItemProperties);
        event.enqueueWork(() -> {
            for (var b : new net.minecraft.world.level.block.Block[] { ModBlocks.BRICK_FORGOTTEN.get(), ModBlocks.BRICK_FORGOTTEN_LOCK.get() })
                net.minecraft.client.renderer.item.ItemProperties.register(b.asItem(), ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "meta"),
                        (stack, level, entity, seed) -> { try { return Integer.parseInt(com.hbm_m.block.generic.JungleBricks.stateOf(stack, "meta")); } catch (NumberFormatException e) { return 0; } });
        });
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(ModBlocks.BRICK_JUNGLE_GLYPH.get().asItem(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "glyph"),
                (stack, level, entity, seed) -> { try { return Integer.parseInt(com.hbm_m.block.generic.JungleBricks.stateOf(stack, "glyph")); } catch (NumberFormatException e) { return 0; } }));
        event.enqueueWork(ClientSetup::registerBlueprintItemProperties);
        event.enqueueWork(ClientSetup::registerPipetteItemProperties);
        event.enqueueWork(ClientSetup::registerRbmkPelletItemProperties);
        event.enqueueWork(ClientSetup::registerRenderLayers);
    }

    /**
     * Exposes an RBMK pellet's depletion/xenon state (the original's item damage 0-9) to its model,
     * reproducing ItemRBMKPellet's enrichment/xenon overlay render passes as model layers.
     */
    private static void registerRbmkPelletItemProperties() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "pellet_state");
        for (com.hbm_m.item.rbmk.RBMKPelletItem pellet : com.hbm_m.item.rbmk.RBMKPelletItem.pellets) {
            net.minecraft.client.renderer.item.ItemProperties.register(pellet, id,
                    (stack, level, entity, seed) -> com.hbm_m.item.rbmk.RBMKPelletItem.getState(stack));
        }
    }

    //? if forge {
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onRegisterKeyMappings(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
        ModConfigKeybindHandler.registerAll(event::register);
    }
    //?} elif neoforge {
    /*@SubscribeEvent
    public static void onRegisterKeyMappings(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        ModConfigKeybindHandler.registerAll(event::register);
    }
    *///?}

    //? if neoforge {
    /*@SubscribeEvent
    public static void onRegisterMenuScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        MainRegistry.LOGGER.info("RegisterMenuScreensEvent fired. Registering HBM screens.");
        registerScreens();
    }

    @SubscribeEvent
    public static void onRegisterClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        com.hbm_m.client.render.armor.ArmorClientExtensions.registerAllNeoForgeExtensions(event);

        registerFluidClientExtensions(event);
    }

    *///?}

    //? if >=26.1 {
    /*// [26.x] Texturen und Tönung stehen im FluidModel (platform/legacy/client/render/LegacyFluidModels).
    private static void registerFluidClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {}
    *///?}

    //? if neoforge && <26.1 {
    /*private static void registerFluidClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        for (net.minecraft.world.level.material.Fluid fluid : net.minecraft.core.registries.BuiltInRegistries.FLUID) {
            net.minecraft.resources.ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid);
            // Addon world fluids also need sprites in NeoForge's fluid cache.
            var visuals = fluid instanceof com.hbm_m.inventory.fluid.HbmFlowingFluid.Source source ? source.visuals()
                    : fluid instanceof com.hbm_m.inventory.fluid.HbmFlowingFluid.Flowing flow ? flow.visuals() : null;
            boolean external = visuals != null && key != null && !key.getNamespace().equals(MainRegistry.MOD_ID);
            if (key != null && (key.getNamespace().equals(MainRegistry.MOD_ID) || external)) {
                try {
                    net.neoforged.neoforge.fluids.FluidType type = fluid.getFluidType();
                    if (type != null && !event.isFluidTypeRegistered(type)) {
                        type.initializeClient(clientExt -> event.registerFluidType(clientExt, type));
                        if (!event.isFluidTypeRegistered(type)) {
                            final String name = key.getPath();
                            final String baseName = name.endsWith("_flowing") ? name.substring(0, name.length() - 8) : name;
                            final net.minecraft.resources.ResourceLocation still = external ? visuals.getSourceTexture() : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(key.getNamespace(), "block/fluid/" + baseName + "_still");
                            final net.minecraft.resources.ResourceLocation flowing = external ? visuals.getFlowingTexture() : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(key.getNamespace(), "block/fluid/" + baseName + "_flowing");
                            final int tint = external ? visuals.getColor() : com.hbm_m.inventory.fluid.ModFluids.getTintColor(baseName);
                            event.registerFluidType(new net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions() {
                                @Override
                                public net.minecraft.resources.ResourceLocation getStillTexture() { return still; }
                                @Override
                                public net.minecraft.resources.ResourceLocation getFlowingTexture() { return flowing; }
                                @Override
                                public int getTintColor() { return tint; }
                            }, type);
                        }
                    }
                } catch (Throwable t) {
                    MainRegistry.LOGGER.error("Failed to register client extensions for fluid " + key, t);
                }
            }
        }
    }
    *///?}

    private static void registerDebugClientCommands(RegisterClientCommandsEvent event) {
        // Стресс-тест рендера Nucleus (/nucleus stress): spawn/clear/anims.
        com.hbm_m.client.stress.NucleusStressCommand.register(event.getDispatcher());
        event.getDispatcher().register(
            net.minecraft.commands.Commands.literal("debug_ntm_m_transition_seal")
                .executes(context -> {
                    if (Minecraft.getInstance().player != null) {
                        Minecraft.getInstance().player.displayClientMessage(
                            Component.literal(MachineDoorRenderer.getSealDebugInfo()), false);
                    }
                    return 1;
                })
        );
        // Original ClientCommandHandler: /ntmclient, /dumpthreadsandcrashgame
        com.hbm_m.commands.HbmClientCommandsNT.register(event.getDispatcher());
    }

    // RegisterClientCommandsEvent is a GAME-bus event on Forge 1.20.1; the
    // listener is added to MinecraftForge.EVENT_BUS in onClientSetup (the
    // NeoForge branch does the same on NeoForge.EVENT_BUS).

    @SuppressWarnings("removal")
    private static void registerRenderLayers() {
        // 26.x: der Chunk-Layer folgt aus dem Textur-Material, ItemBlockRenderTypes gibt es nicht mehr.
        //? if <26.1 {
        net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                ModBlocks.TRANSITION_SEAL.get(), RenderType.cutout());
        // Original: BlockGasClorine.getRenderBlockPass() == 1 - Chlorgas ist der einzige Gasblock,
        // der ueberhaupt gerendert wird, und zwar durchscheinend.
        net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                ModBlocks.CHLORINE_GAS.get(), RenderType.translucent());
        // Welt-Fluessigkeiten: BlockFluidBase.getRenderBlockPass() == 1 (durchscheinend), ausser den
        // Bloecken, die im Original auf Pass 0 ueberschreiben (Schrabidiumsaeure, beide Laven).
        for (var e : new com.hbm_m.inventory.fluid.WorldFluids.Entry[] {
                com.hbm_m.inventory.fluid.WorldFluids.MUD, com.hbm_m.inventory.fluid.WorldFluids.ACID,
                com.hbm_m.inventory.fluid.WorldFluids.TOXIC, com.hbm_m.inventory.fluid.WorldFluids.SULFURIC_ACID }) {
            net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(e.getSource(), RenderType.translucent());
            net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(e.getFlowing(), RenderType.translucent());
        }
        //?}
    }

    private static void registerRadAbsorberItemProperties() {
        net.minecraft.client.renderer.item.ItemProperties.register(
                ModBlocks.RAD_ABSORBER.get().asItem(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "tier"),
                (stack, level, entity, seed) -> BlockAbsorberItem.readTier(stack).ordinal()
        );
    }

    private static void registerR4ItemProperties() {
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.COLTAN_TOOL.get(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "angle"),
                (stack, level, entity, seed) -> {
                    net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                    if (mc.level == null || mc.player == null)
                        return com.hbm_m.item.tool.ItemColtanCompass.needleFrame(null, 0, 0, 0, 32) / 32F;
                    return com.hbm_m.item.tool.ItemColtanCompass.needleFrame(mc.level, mc.player.getX(), mc.player.getZ(), mc.player.getYRot(), 32) / 32F;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.TOOLBOX.get(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "open"),
                (stack, level, entity, seed) -> com.hbm_m.platform.StackNbt.has(stack) && com.hbm_m.platform.StackNbt.read(stack).getBoolean("isOpen") ? 1F : 0F);
        // Original ItemAmmoArty#getIconIndex: Frachtgranate mit Ladung
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.AMMO_ARTY_CARGO.get(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "cargo"),
                (stack, level, entity, seed) -> com.hbm_m.item.weapon.ItemAmmoArty.hasCargo(stack) ? 1F : 0F);
        // Original RenderStirling: Item-Schaden 1 = Motor ohne Zahnrad
        for (net.minecraft.world.level.ItemLike s : new net.minecraft.world.level.ItemLike[] { ModBlocks.STIRLING.get(), ModBlocks.STIRLING_STEEL.get() })
            net.minecraft.client.renderer.item.ItemProperties.register(s.asItem(),
                    ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "no_cog"),
                    (stack, level, entity, seed) -> com.hbm_m.block.machines.MachineStirlingBlock.isNoCog(stack) ? 1F : 0F);
    }

    private static void registerAlexandriteItemProperties() {
        net.minecraft.client.renderer.item.ItemProperties.register(
                ModItems.GEM_ALEXANDRITE.get(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "light"),
                (stack, level, entity, seed) -> {
                    net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                    if (mc.level == null || mc.player == null) return 0F;
                    return mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, mc.player.blockPosition()) / 15F;
                }
        );
    }

    /** Original setTextureName("polaroid_" / "glitch_" + MainRegistry.polaroidID). */
    private static void registerPipetteItemProperties() {
        for (var item : new net.minecraft.world.item.Item[] { ModItems.PIPETTE.get(), ModItems.PIPETTE_BORON.get(), ModItems.PIPETTE_LABORATORY.get() }) {
            net.minecraft.client.renderer.item.ItemProperties.register(item,
                    ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "filled"),
                    (stack, level, entity, seed) -> com.hbm_m.platform.StackNbt.has(stack) && com.hbm_m.platform.StackNbt.read(stack).getShort("fill") > 0 ? 1F : 0F);
        }
    }

    private static void registerBlueprintItemProperties() {
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.BLUEPRINTS.get(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "blueprint"),
                (stack, level, entity, seed) -> com.hbm_m.item.industrial.ItemBlueprints.iconIndex(stack));
    }

    private static void registerPolaroidItemProperties() {
        for (var item : new net.minecraft.world.item.Item[] { ModItems.POLAROID.get(), ModItems.GLITCH.get() }) {
            net.minecraft.client.renderer.item.ItemProperties.register(item,
                    ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "polaroid"),
                    (stack, level, entity, seed) -> com.hbm_m.main.Polaroid.id() / 18F);
        }
    }

    private static void registerScreens() {
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRYSTALLIZER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCrystallizer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BREEDER_MENU.get(), GUIMachineBreeder::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CYCLOTRON_MENU.get(), GUIMachineCyclotron::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ZIRNOX_MENU.get(), GUIMachineZirnox::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.WATZ_POWERPLANT_MENU.get(), com.hbm_m.inventory.gui.GUIMachineWatzPowerplant::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PWR_CONTROLLER_MENU.get(), com.hbm_m.inventory.gui.GUIMachinePWRController::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ARC_WELDER_MENU.get(), GUIMachineArcWelder::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PUNCH_LASER_MENU.get(), com.hbm_m.inventory.gui.GUIMachinePunchLaser::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SOLDERING_STATION_MENU.get(), GUIMachineSolderingStation::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MIXER_MENU.get(), GUIMachineMixer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DERRICK_MENU.get(), GUIMachineDerrick::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.COKER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCoker::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PYROOVEN_MENU.get(), com.hbm_m.inventory.gui.GUIMachinePyroOven::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SOLIDIFIER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineSolidifier::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ASHPIT_MENU.get(), com.hbm_m.inventory.gui.GUIMachineAshpit::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.REACTOR_RESEARCH_MENU.get(), com.hbm_m.inventory.gui.GUIMachineReactorResearch::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RADGEN_MENU.get(), com.hbm_m.inventory.gui.GUIMachineRadGen::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRANE_INSERTER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCraneInserter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRANE_EXTRACTOR_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCraneExtractor::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRANE_GRABBER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCraneGrabber::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRANE_ROUTER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCraneRouter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRANE_BOXER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCraneBoxer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRANE_UNBOXER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCraneUnboxer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DRONE_CRATE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineDroneCrate::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DRONE_PROVIDER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineDroneProvider::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DRONE_REQUESTER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineDroneRequester::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DRONE_DOCK_MENU.get(), com.hbm_m.inventory.gui.GUIMachineDroneDock::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RADIO_TORCH_COUNTER_MENU.get(), com.hbm_m.inventory.gui.radio.GUIRadioTorchCounter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_STORAGE_DRUM_MENU.get(), com.hbm_m.inventory.gui.GUIMachineStorageDrum::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_SIREN_MENU.get(), com.hbm_m.inventory.gui.GUIMachineSiren::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_FIREBOX_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFirebox::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_KEYFORGE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineKeyforge::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_MASS_STORAGE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineMassStorage::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_CONSOLE_MENU.get(), GUIMachineRbmkConsole::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_ROD_MENU.get(), GUIRBMKRod::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_CONTROL_MENU.get(), GUIRBMKControl::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_CONTROL_AUTO_MENU.get(), com.hbm_m.inventory.gui.GUIRBMKControlAuto::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_BOILER_MENU.get(), GUIRBMKBoiler::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_HEATER_MENU.get(), GUIRBMKHeater::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_STORAGE_MENU.get(), GUIRBMKStorage::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_AUTOLOADER_MENU.get(), GUIRBMKAutoloader::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RBMK_OUTGASSER_MENU.get(), GUIRBMKOutgasser::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FLARE_STACK_MENU.get(), GUIMachineFlareStack::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CORE_EMITTER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCoreEmitter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CORE_RECEIVER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCoreReceiver::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.OILBURNER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineOilburner::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.HEATEX_MENU.get(), com.hbm_m.inventory.gui.GUIMachineHeatex::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PUMPJACK_MENU.get(), GUIMachinePumpjack::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RADAR_MENU.get(), GUIMachineRadarNT::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RADAR_SLOTS_MENU.get(), GUIMachineRadarNTSlots::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRACKING_TOWER_MENU.get(), GUIMachineCrackingTower::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FRACTION_TOWER_MENU.get(), GUIMachineFractionTower::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MINING_DRILL_MENU.get(), GUIMachineMiningDrill::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FEL_MENU.get(), GUIMachineFel::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SILEX_MENU.get(), GUIMachineSilex::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_GASCENT_MENU.get(), GUIMachineGasCent::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.INDUSTRIAL_BOILER_MENU.get(), GUIMachineIndustrialBoiler::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LARGE_TURBINE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineLargeTurbine::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TURBINEGAS_MENU.get(), com.hbm_m.inventory.gui.GUIMachineTurbineGas::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.STEAM_TURBINE_MENU.get(), GUIMachineSteamTurbine::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SUBSTATION_MENU.get(), GUIMachineSubstation::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CRUCIBLE_MENU.get(), GUIMachineCrucible::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ARMOR_TABLE_MENU.get(), GUIArmorTable::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_ASSEMBLER_MENU.get(), GUIMachineAssembler::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ADVANCED_ASSEMBLY_MACHINE_MENU.get(), GUIMachineAdvancedAssembler::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_DIFURNACE_RTG_MENU.get(), com.hbm_m.inventory.gui.GUIMachineDifurnaceRtg::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_BATTERY_MENU.get(), GUIMachineBattery::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BATTERY_SOCKET_MENU.get(), GUIBatterySocket::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BLAST_FURNACE_MENU.get(), GUIBlastFurnace::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_BLAST_FURNACE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineBlastFurnace::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.HEATING_OVEN_MENU.get(), GUIHeatingOven::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PRESS_MENU.get(), GUIMachinePress::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SHREDDER_MENU.get(), GUIMachineShredder::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ORE_SLOPPER_MENU.get(), GUIMachineOreSlopper::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.COMBINATION_OVEN_MENU.get(), GUIMachineCombinationOven::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ARC_FURNACE_MENU.get(), GUIMachineArcFurnace::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ANNIHILATOR_MENU.get(), com.hbm_m.inventory.gui.GUIMachineAnnihilator::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MINING_LASER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineMiningLaser::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.AMMO_PRESS_MENU.get(), com.hbm_m.inventory.gui.GUIMachineAmmoPress::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.EPRESS_MENU.get(), com.hbm_m.inventory.gui.GUIMachineEPress::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.AUTOCRAFTER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineAutocrafter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.INDUSTRIAL_GENERATOR_MENU.get(), com.hbm_m.inventory.gui.GUIMachineIndustrialGenerator::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DIESEL_GENERATOR_MENU.get(), com.hbm_m.inventory.gui.GUIMachineDieselGenerator::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.COMBUSTION_ENGINE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCombustionEngine::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TURBOFAN_MENU.get(), com.hbm_m.inventory.gui.GUIMachineTurbofan::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FUNNEL_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFunnel::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PUREX_MENU.get(), com.hbm_m.inventory.gui.GUIMachinePUREX::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.WOOD_BURNER_MENU.get(), GUIMachineWoodBurner::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TURRET_MENU.get(), com.hbm_m.inventory.gui.GUITurret::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MISSILE_ASSEMBLY_MENU.get(), com.hbm_m.inventory.gui.GUIMissileAssembly::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ANVIL_MENU.get(), GUIAnvil::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_CENTRIFUGE_MENU.get(), GUIMachineCentrifuge::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.IRON_CRATE_MENU.get(), GUIIronCrate::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.STEEL_CRATE_MENU.get(), GUISteelCrate::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DESH_CRATE_MENU.get(), GUIDeshCrate::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TUNGSTEN_CRATE_MENU.get(), GUITungstenCrate::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TEMPLATE_CRATE_MENU.get(), GUITemplateCrate::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FLUID_TANK_MENU.get(), GUIMachineFluidTank::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BAT9000_MENU.get(), com.hbm_m.inventory.gui.GUIBat9000::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BOOK_MENU.get(), com.hbm_m.inventory.gui.GUIBook::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ORBUS_MENU.get(), com.hbm_m.inventory.gui.GUIFluidTank::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_WASTE_DRUM_MENU.get(), com.hbm_m.inventory.gui.GUIMachineWasteDrum::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BARREL_IRON_MENU.get(), com.hbm_m.inventory.gui.GUIBarrelIron::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BARREL_STEEL_MENU.get(), com.hbm_m.inventory.gui.GUIBarrelSteel::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BARREL_TCALLOY_MENU.get(), com.hbm_m.inventory.gui.GUIFluidTank::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BARREL_CORRODED_MENU.get(), com.hbm_m.inventory.gui.GUIFluidTank::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BARREL_PLASTIC_MENU.get(), com.hbm_m.inventory.gui.GUIFluidTank::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BARREL_ANTIMATTER_MENU.get(), com.hbm_m.inventory.gui.GUIFluidTank::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CHEMICAL_PLANT_MENU.get(), GUIMachineChemicalPlant::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CHEMICAL_FACTORY_MENU.get(), GUIMachineChemicalFactory::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SOYUZ_LAUNCHER_MENU.get(), com.hbm_m.inventory.gui.GUISoyuzLauncher::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LAUNCHPAD_SOYUZ_MENU.get(), com.hbm_m.inventory.gui.GUILaunchpadSoyuz::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_SATLINKER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineSatLinker::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FRACTURING_TOWER_MENU.get(), GUIMachineFrackingTower::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.REFINERY_MENU.get(), GUIMachineRefinery::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LAUNCH_PAD_LARGE_MENU.get(), GUILaunchPadLarge::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LAUNCH_PAD_RUSTED_MENU.get(), GUILaunchPadRusted::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_FAT_MAN_MENU.get(), com.hbm_m.inventory.gui.GUINukeFatMan::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_THIN_MAN_MENU.get(), com.hbm_m.inventory.gui.GUINukeThinMan::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_PROTOTYPE_MENU.get(), com.hbm_m.inventory.gui.GUINukePrototype::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LARGE_NUKE_MENU.get(), com.hbm_m.inventory.gui.GUINukeLarge::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_FLEIJA_MENU.get(), com.hbm_m.inventory.gui.GUINukeFleija::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_SOLINIUM_MENU.get(), com.hbm_m.inventory.gui.GUINukeSolinium::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_N2_MENU.get(), com.hbm_m.inventory.gui.GUINukeN2::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_FSTBMB_MENU.get(), com.hbm_m.inventory.gui.GUINukeFstbmb::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.NUKE_CUSTOM_MENU.get(), com.hbm_m.inventory.gui.GUINukeCustom::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BOMB_MULTI_MENU.get(), com.hbm_m.inventory.gui.GUIBombMulti::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.VACUUM_DISTILL_MENU.get(), com.hbm_m.inventory.gui.GUIMachineVacuumDistill::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.HYDROTREATER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineHydrotreater::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CORE_INJECTOR_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCoreInjector::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CATALYTIC_REFORMER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCatalyticReformer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LIQUEFACTOR_MENU.get(), com.hbm_m.inventory.gui.GUIMachineLiquefactor::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FURNACE_IRON_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFurnaceIron::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FURNACE_STEEL_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFurnaceSteel::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ROTARY_FURNACE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineRotaryFurnace::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.STRAND_CASTER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineStrandCaster::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MICROWAVE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineMicrowave::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.EXPOSURE_CHAMBER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineExposureChamber::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RADIOLYSIS_MENU.get(), com.hbm_m.inventory.gui.GUIMachineRadiolysis::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ELECTROLYSER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineElectrolyser::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.COMPRESSOR_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCompressor::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ELECTRIC_FURNACE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineElectricFurnace::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FURNACE_BRICK_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFurnaceBrick::new);

        // Restore of FFA merge loss (merge ab86420b9 dropped these): FFA registered 185 screen
        // factories, the merge kept only the machines list. Menus exist and are opened by
        // gameplay code, but without a factory the client silently fails to open the GUI.
        MenuRegistry.registerScreenFactory(ModMenuTypes.HELD_ITEM_MENU.get(), com.hbm_m.inventory.gui.GUIHeldItem::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SAFE_MENU.get(), com.hbm_m.inventory.gui.GUISafe::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FILE_CABINET_MENU.get(), com.hbm_m.inventory.gui.GUIFileCabinet::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CART_CRATE_MENU.get(), com.hbm_m.inventory.gui.GUICartScreens.Crate::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CART_DESTROYER_MENU.get(), com.hbm_m.inventory.gui.GUICartScreens.Destroyer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.WEAPON_TABLE_MENU.get(), com.hbm_m.inventory.gui.GUIWeaponTable::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PRECASS_MENU.get(), com.hbm_m.inventory.gui.GUIMachinePrecAss::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ROCKMILL_MENU.get(), com.hbm_m.inventory.gui.GUIMachineRockMill::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SUPERCOMPUTER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineSuperComputer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ASSEMBLY_FACTORY_MENU.get(), com.hbm_m.inventory.gui.GUIMachineAssemblyFactory::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ELECTROLYSER_FLUID_MENU.get(), com.hbm_m.inventory.gui.GUIElectrolyserFluid::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.ELECTROLYSER_METAL_MENU.get(), com.hbm_m.inventory.gui.GUIElectrolyserMetal::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.REACTOR_CONTROL_MENU.get(), com.hbm_m.inventory.gui.GUIReactorControl::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FORCE_FIELD_MENU.get(), com.hbm_m.inventory.gui.GUIForceField::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.BATTERY_REDD_MENU.get(), com.hbm_m.inventory.gui.GUIBatteryREDD::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.RTG_MENU.get(), com.hbm_m.inventory.gui.GUIMachineRTG::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_RTG_FURNACE_MENU.get(), com.hbm_m.inventory.gui.GUIRtgFurnace::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FUSION_BREEDER_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFusionBreeder::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FUSION_KLYSTRON_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFusionKlystron::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FUSION_PLASMA_FORGE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFusionPlasmaForge::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.FUSION_TORUS_MENU.get(), com.hbm_m.inventory.gui.GUIMachineFusionTorus::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DFC_CORE_MENU.get(), com.hbm_m.inventory.gui.GUIDFCCore::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.DFC_STABILIZER_MENU.get(), com.hbm_m.inventory.gui.GUIDFCStabilizer::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_ICF_MENU.get(), com.hbm_m.inventory.gui.GUIMachineICF::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.MACHINE_ICF_PRESS_MENU.get(), com.hbm_m.inventory.gui.GUIMachineICFPress::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PA_SOURCE_MENU.get(), com.hbm_m.inventory.gui.GUIPASource::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PA_DETECTOR_MENU.get(), com.hbm_m.inventory.gui.GUIPADetector::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PA_DIPOLE_MENU.get(), com.hbm_m.inventory.gui.GUIPADipole::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PA_QUADRUPOLE_MENU.get(), com.hbm_m.inventory.gui.GUIPAQuadrupole::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PA_RFC_MENU.get(), com.hbm_m.inventory.gui.GUIPARFC::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PNEUMO_TUBE_MENU.get(), com.hbm_m.inventory.gui.GUIPneumoTube::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PNEUMO_STORAGE_ACCESS_MENU.get(), com.hbm_m.inventory.gui.GUIPneumoStorageAccess::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PNEUMO_STORAGE_CLUTTER_MENU.get(), com.hbm_m.inventory.gui.GUIPneumoStorageClutter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PNEUMO_STORAGE_IMPORTER_MENU.get(), com.hbm_m.inventory.gui.GUIPneumoStorageImporter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PNEUMO_STORAGE_EXPORTER_MENU.get(), com.hbm_m.inventory.gui.GUIPneumoStorageExporter::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.PNEUMO_STORAGE_MONO_MENU.get(), com.hbm_m.inventory.gui.GUIPneumoStorageMono::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CUSTOM_LAUNCHER_MENU.get(), com.hbm_m.inventory.gui.GUICustomLauncher::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.CUSTOM_MACHINE_MENU.get(), com.hbm_m.inventory.gui.GUIMachineCustom::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LAUNCHPAD_LAMBDA_MENU.get(), com.hbm_m.inventory.gui.GUILaunchpadLambda::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SAT_DOCK_MENU.get(), com.hbm_m.inventory.gui.GUISatDock::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.SOYUZ_CAPSULE_MENU.get(), com.hbm_m.inventory.gui.GUISoyuzCapsule::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.LEMEGETON_MENU.get(), com.hbm_m.inventory.gui.GUILemegeton::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TAPE_DRIVE_MENU.get(), com.hbm_m.inventory.gui.GUITapeDrive::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.REBAR_MENU.get(), com.hbm_m.inventory.gui.GUIRebar::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TRAIN_CARGO_TRAM_MENU.get(), com.hbm_m.inventory.gui.GUITrainCargoTram::new);
        MenuRegistry.registerScreenFactory(ModMenuTypes.TRAIN_CARGO_TRAM_TRAILER_MENU.get(), com.hbm_m.inventory.gui.GUITrainCargoTramTrailer::new);
    }

    private static void registerRenderersCommon() {

        ModEntities.SOYUZ.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.implementations.SoyuzEntityRenderer::new));
        ModEntities.SOYUZ_CAPSULE.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.implementations.SoyuzCapsuleEntityRenderer::new));
        ModEntities.ZIRNOX_DEBRIS.ifPresent(entityType -> EntityRenderers.register(entityType, ZirnoxDebrisRenderer::new));
        ModEntities.RBMK_DEBRIS.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.rbmk.RBMKDebrisRenderer::new));
        ModEntities.MOVING_CONVEYOR_ITEM.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.entity.MovingConveyorRenderers.Item::new));
        ModEntities.MOVING_CONVEYOR_PACKAGE.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.entity.MovingConveyorRenderers.Package::new));
        ModEntities.DELIVERY_DRONE.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.implementations.DeliveryDroneRenderer::new));
        ModEntities.REQUEST_DRONE.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.implementations.DeliveryDroneRenderer::new));
        ModEntities.TURRET_BULLET.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.TURRET_ROCKET.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADE_NUC_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADE_IF_FIRE_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADE_IF_SLIME_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADE_IF_HE_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADE_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADEHE_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADEFIRE_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADESMART_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADESLIME_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.GRENADE_IF_PROJECTILE.ifPresent(entityType -> EntityRenderers.register(entityType, ThrownItemRenderer::new));
        ModEntities.MISSILE_TEST.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_ANTI_BALLISTIC.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_MICRO.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_SCHRABIDIUM.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_BHOLE.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_TAINT.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_EMP.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_GENERIC.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_INCENDIARY.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_CLUSTER.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_BUSTER.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_DECOY.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_STEALTH.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_STRONG.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_INCENDIARY_STRONG.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_CLUSTER_STRONG.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_BUSTER_STRONG.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_EMP_STRONG.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_BURST.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_INFERNO.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_RAIN.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_DRILL.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_SHUTTLE.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_NUCLEAR.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_NUCLEAR_CLUSTER.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_VOLCANO.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_DOOMSDAY.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.MISSILE_DOOMSDAY_RUSTED.ifPresent(entityType -> EntityRenderers.register(entityType, MissileEntityRenderer::new));
        ModEntities.CLUSTER_ROCKET.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.projectile.ClusterRocketEntityRenderer::new));
        ModEntities.SHRAPNEL.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.effect.ShrapnelRenderer::new));
        ModEntities.EMP_PULSE.ifPresent(entityType -> EntityRenderers.register(entityType, EmptyEntityRenderer::new));
        ModEntities.BLACK_HOLE.ifPresent(entityType -> EntityRenderers.register(entityType, RenderBlackHole::new));
        ModEntities.VORTEX.ifPresent(entityType -> EntityRenderers.register(entityType, RenderBlackHole::new));
        ModEntities.RAGING_VORTEX.ifPresent(entityType -> EntityRenderers.register(entityType, RenderBlackHole::new));
        ModEntities.DIGAMMA_QUASAR.ifPresent(entityType -> EntityRenderers.register(entityType, RenderQuasar::new));
        ModEntities.DIGAMMA_SPEAR.ifPresent(entityType -> EntityRenderers.register(entityType, com.hbm_m.client.render.effect.SpearRenderer::new));
        ModEntities.RUBBLE.ifPresent(entityType -> EntityRenderers.register(entityType, RubbleEntityRenderer::new));

        // Сеть длинной ЛЭП: один рендерер кабелей для всех пилонов/коннекторов.
        {
            net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<com.hbm_m.blockentity.network.PylonBaseBlockEntity> wireRenderer =
                    com.hbm_m.client.render.implementations.RedPylonWireRenderer::new;
            BlockEntityRenderers.register(ModBlockEntities.RED_CONNECTOR_BE.get(), wireRenderer);
            BlockEntityRenderers.register(ModBlockEntities.RED_CONNECTOR_SUPER_BE.get(), wireRenderer);
            BlockEntityRenderers.register(ModBlockEntities.RED_PYLON_BE.get(), wireRenderer);
            BlockEntityRenderers.register(ModBlockEntities.RED_PYLON_MEDIUM_BE.get(), wireRenderer);
            BlockEntityRenderers.register(ModBlockEntities.RED_PYLON_LARGE_BE.get(), wireRenderer);
        BlockEntityRenderers.register(ModBlockEntities.SUBSTATION_BE.get(), wireRenderer);
            BlockEntityRenderers.register(ModBlockEntities.RED_CABLE_PAINTABLE_BE.get(), com.hbm_m.client.render.implementations.RedCablePaintableRenderer::new);
            BlockEntityRenderers.register(ModBlockEntities.FLUID_DUCT_PAINTABLE.get(), com.hbm_m.client.render.implementations.PaintableDuctRenderer::new);
        }

        // Petrochem & Energy
        MachinePumpjackRenderer.register();
        MachinePetrochemRenderer.register();
        MachineTankRenderer.register();
        MachineSolidifierRenderer.register();
        MachineEngineRenderer.register();
        MachineWoodBurnerRenderer.register();
        MachineTurbineRenderer.register();
        MachineBoilerRenderer.register();
        MachinePowerRenderer.register();

        // Metallurgy & Chemistry
        MachineWorkbenchRenderer.register();
        com.hbm_m.client.render.implementations.MachinePunchLaserRenderer.register();
        MachineFurnaceRenderer.register();
        MachinePressGroupRenderer.register();
        MachineFactoryRenderer.register();
        MachineSawmillRenderer.register();
        MachineMetallurgyMiscRenderer.register();
        MachineChemistryRenderer.register();
        MachineSeparationRenderer.register();
        MachineCentrifugeRenderer.register();

        // Nuclear & Research
        MachineReactorResearchRenderer.register();
        MachineAcceleratorRenderer.register();
        MachineDFCRenderers.register();
        MachinePileRenderers.register();
        MachineRbmkControlRenderer.register();
        MachineResearchFacilityRenderer.register();
        MachineFusionComplexRenderer.register();
        MachineLaserResearchRenderer.register();
        MachineAerospaceRenderer.register();

        MachineAdvancedAssemblerRenderer.register();
        MachineAssemblerRenderer.register();
        MachinePrecAssRenderer.register();
        MachineDoorRenderer.register();
        BlockEntityRenderers.register(ModBlockEntities.PEDESTAL_BE.get(), com.hbm_m.client.render.implementations.PedestalRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.DECO_LOOT_BE.get(), com.hbm_m.client.render.implementations.DecoLootRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.DEMON_LAMP_BE.get(), com.hbm_m.client.render.implementations.DemonLampRenderer::new);
        MachinePressRenderer.register();
        MachineTurbofanRenderer.register();
        MachineChemicalPlantRenderer.register();
        MachineChemicalFactoryRenderer.register();
        MachineZirnoxRenderer.register();
        MachineZirnoxDestroyedRenderer.register();
        MachineHydraulicFrackiningTowerRenderer.register();
        SoyuzLauncherRenderer.register();
        com.hbm_m.client.render.implementations.LaunchpadSoyuzRenderer.register();
        SoyuzRocketRenderer.register();
        BlockEntityRenderers.register(ModBlockEntities.SOYUZ_CAPSULE_BE.get(), com.hbm_m.client.render.implementations.SoyuzCapsuleRenderer::new);
        HeaterRenderers.register();
        MachineCrystallizerRenderer.register();
        MachineFluidTankRenderer.register();
        BarrelTankRenderer.register();
        MachineCargoElevatorRenderer.register();
        BlockEntityRenderers.register(ModBlockEntities.LAUNCH_PAD_BE.get(), LaunchPadMissileRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.LAUNCH_PAD_RUSTED_BE.get(), LaunchPadMissileRenderer::new);
        MachineCoolingTowerRenderer.register();
        MachineMiningDrillRenderer.register();
        MachineOreSlopperRenderer.register();
        MachineArcFurnaceRenderer.register();
        com.hbm_m.client.render.implementations.MachineTurretRenderer.register();
        MachineRadarRenderer.register();
        BlockEntityRenderers.register(ModBlockEntities.RADAR_SCREEN_BE.get(), com.hbm_m.client.render.implementations.MachineRadarScreenRenderer::new);
        CrucibleRenderer.register();
        com.hbm_m.client.render.implementations.StrandCasterRenderer.register();
        MachineFoundryRenderer.register(); // basin + mold, Nucleus factory
        MachineFoundryChannelRenderer.register();
        MachineFoundryTankRenderer.register(); // tank melt, Nucleus factory
        // ─── RBMK column renderers ─────
        // Nucleus: 12 column specs (one per column BE type) in MachineRBMKColumnRenderer, with
        // the geometry as dynamic parts (body quads, OBJ fuel-channel internals, rod cap joint,
        // per-instance rod tint); the Cherenkov haze stays the one immediate hook. The
        // rbmk_autoloader spec lives in MachineRbmkControlRenderer (baked parts).
        MachineRBMKColumnRenderer.register();
        // The 7 RTTY panel devices each get their own renderer, ported 1:1 from the original's
        // RenderRBMK* tile entity special renderers.
        // Nucleus: the display mini-map is a hook-only spec (the panel body is the static block model).
        MachineRbmkDisplayRenderer.register();
        // Nucleus: the remaining 7 panel devices are hook-only specs in MachineRBMKPanelRenderers
        // (the default factory block transform reproduces the legacy facing rotation).
        MachineRBMKPanelRenderers.register();
        // Steam inlet/outlet are floor blocks (not columns) — rendered via MODEL + JSON

        // Renderer registrations restored after merge:
        // BARREL_*_BE: no legacy TankRenderers.Barrel here - it would overwrite the
        // Nucleus BER from BarrelTankRenderer.register() (spec draws body via VBO,
        // legacy BER only draws nozzles/diamonds => barrel would be invisible).
        BlockEntityRenderers.register(ModBlockEntities.CHARGE.get(), com.hbm_m.client.render.implementations.ChargeRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.COMPACT_LAUNCHER_BE.get(), com.hbm_m.client.render.implementations.CustomLauncherRenderers.Compact::new);
        BlockEntityRenderers.register(ModBlockEntities.CRASHED_BOMB.get(), com.hbm_m.client.render.implementations.CrashedBombRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.CUSTOM_MACHINE_BE.get(), com.hbm_m.client.render.implementations.CustomMachineRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.DECO_BLOCK.get(), com.hbm_m.client.render.implementations.DecoBlockRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.DECO_EMITTER.get(), com.hbm_m.client.render.implementations.EmitterRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FILE_CABINET.get(), com.hbm_m.client.render.implementations.FileCabinetRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FLOODLIGHT.get(), com.hbm_m.client.render.implementations.FloodlightRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FUSION_KLYSTRON_BE.get(), com.hbm_m.client.render.implementations.FusionKlystronRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FUSION_KLYSTRON_CREATIVE_BE.get(), com.hbm_m.client.render.implementations.FusionKlystronCreativeRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FUSION_MHDT_BE.get(), com.hbm_m.client.render.implementations.FusionMhdtRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.ICF_CONTROLLER_BE.get(), com.hbm_m.client.render.implementations.ICFControllerRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.ICF_STRUCT_BE.get(), com.hbm_m.client.render.implementations.ICFStructRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.LANTERN_BEHEMOTH_BE.get(), com.hbm_m.client.render.implementations.LanternBehemothRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.LANTERN.get(), com.hbm_m.client.render.implementations.LanternRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.LAUNCH_TABLE_BE.get(), com.hbm_m.client.render.implementations.CustomLauncherRenderers.Table::new);
        BlockEntityRenderers.register(ModBlockEntities.LAUNCHPAD_LAMBDA_BE.get(), com.hbm_m.client.render.implementations.LaunchpadLambdaRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.LOGIC_BLOCK.get(), com.hbm_m.client.render.implementations.LogicBlockRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.ANNIHILATOR_BE.get(), com.hbm_m.client.render.implementations.AnnihilatorRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.MACHINE_CHUNGUS_BE.get(), com.hbm_m.client.render.implementations.ChungusRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.CONDENSER_POWERED_BE.get(), com.hbm_m.client.render.implementations.CondenserPoweredRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.MACHINE_FENSU_BE.get(), com.hbm_m.client.render.implementations.FENSURenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FAN_BE.get(), com.hbm_m.client.render.implementations.FanRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.HEPHAESTUS_BE.get(), com.hbm_m.client.render.implementations.HephaestusRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.INTAKE_BE.get(), com.hbm_m.client.render.implementations.IntakeRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.MACHINE_PUMP_ELECTRIC_BE.get(), com.hbm_m.client.render.implementations.PumpRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.MACHINE_PUMP_STEAM_BE.get(), com.hbm_m.client.render.implementations.PumpRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RADGEN_BE.get(), com.hbm_m.client.render.implementations.RadGenRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.SATLINK_BE.get(), com.hbm_m.client.render.implementations.SatLinkRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.TAPE_DRIVE_BE.get(), com.hbm_m.client.render.implementations.TapeDriveRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.MISSILE_ASSEMBLY_BE.get(), com.hbm_m.client.render.implementations.MissileAssemblyRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.NUKE_FSTBMB_BE.get(), com.hbm_m.client.render.implementations.NukeFstbmbRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.OBJ_TESTER.get(), com.hbm_m.client.render.implementations.ObjTesterRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.PIPE_ANCHOR.get(), com.hbm_m.client.render.implementations.PipeAnchorRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.PIPE_ANCHOR_PNEUMATIC.get(), ctx -> new com.hbm_m.client.render.implementations.PipeAnchorRenderer<>(ctx, com.hbm_m.client.render.implementations.PipeAnchorRenderer.TEX_PNEUMATIC));
        BlockEntityRenderers.register(ModBlockEntities.PIPE_ANCHOR_EXHAUST.get(), ctx -> new com.hbm_m.client.render.implementations.PipeAnchorRenderer<>(ctx, com.hbm_m.client.render.implementations.PipeAnchorRenderer.TEX_EXHAUST));
        BlockEntityRenderers.register(ModBlockEntities.PISTON_INSERTER_BE.get(), com.hbm_m.client.render.implementations.PistonInserterRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.PNEUMO_TUBE_BE.get(), com.hbm_m.client.render.implementations.PneumoTubeRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.PNEUMO_TUBE_PAINTABLE_BE.get(), com.hbm_m.client.render.implementations.PneumoTubePaintableRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RADIOBOX_BE.get(), com.hbm_m.client.render.implementations.RadioboxRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RAIL_SWITCH.get(), com.hbm_m.client.render.implementations.RailSwitchRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.REBAR_BE.get(), com.hbm_m.client.render.implementations.RebarRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.SKELETON_HOLDER.get(), com.hbm_m.client.render.implementations.SkeletonHolderRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.SLAG_BE.get(), com.hbm_m.client.render.implementations.SlagRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.SOLAR_MIRROR_BE.get(), com.hbm_m.client.render.implementations.SolarMirrorRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.STATUE_ELB_F.get(), com.hbm_m.client.render.implementations.StatueRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.STRUCT_LAUNCHER_CORE_BE.get(), com.hbm_m.client.render.implementations.CustomLauncherRenderers.Struct::new);
        BlockEntityRenderers.register(ModBlockEntities.STRUCT_WATZ_CORE.get(), com.hbm_m.client.render.implementations.StructWatzCoreRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.STRUCT_TORUS_CORE_BE.get(), com.hbm_m.client.render.implementations.StructTorusCoreRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.TRINKET.get(), com.hbm_m.client.render.implementations.TrinketRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.VENDING_MACHINE.get(), com.hbm_m.client.render.implementations.VendingMachineRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.WAND_STRUCTURE.get(), com.hbm_m.client.render.implementations.WandStructureRenderer::new);
        // Follow-up one-liners (same merge loss): renderer classes that already live in the tree
        // TOWER_SMALL_BE is registered on Nucleus in MachineCoolingTowerRenderer.register()
        BlockEntityRenderers.register(ModBlockEntities.BATTERY_REDD_BE.get(), com.hbm_m.client.render.implementations.BatteryREDDRenderer::new);
    }

    private static void clearClientCachesDeferred() {
        // Единая точка инвалидации: см. RenderCacheManager
        com.hbm_m.client.render.cache.RenderCacheManager.invalidateAll(
                com.hbm_m.client.render.cache.RenderCacheManager.Reason.SESSION_END);
    }

    public static void addBlueprintsClient(java.util.function.Consumer<ItemStack> acceptor) {
        var level = Minecraft.getInstance().level;
        if (level != null) ItemBlueprints.getSubItems(level, acceptor);
    }

    public static void addTemplatesClient(java.util.function.Consumer<ItemStack> acceptor) {
        if (Minecraft.getInstance().level != null) {
            RecipeManager recipeManager = Minecraft.getInstance().level.getRecipeManager();
            List<AssemblerRecipe> recipes = RecipeHooks.getAllRecipes(recipeManager, AssemblerRecipe.Type.INSTANCE);

            for (AssemblerRecipe recipe : recipes) {
                ItemStack templateStack = new ItemStack(ModItems.ASSEMBLY_TEMPLATE.get());
                ItemAssemblyTemplate.writeRecipeOutput(templateStack, recipe.getResultItemSafe());
                acceptor.accept(templateStack);
            }

            if (ModClothConfig.get().enableDebugLogging) {
                MainRegistry.LOGGER.info("Added {} templates to NTM Templates tab", recipes.size());
            }
        } else {
            if (ModClothConfig.get().enableDebugLogging) {
                MainRegistry.LOGGER.warn("Could not populate templates tab: Minecraft level is null.");
            }
        }
    }

    //? if <26.1 {
    // 26.x: Blätter-Layer (cutout/solid) folgt aus Material und Grafik-Preset; kein Wrapper nötig.
    @SubscribeEvent
    public static void onModelBake(ModelEvent.ModifyBakingResult event) {
        java.util.Map modelRegistry = event.getModels();
        if (ModClothConfig.get().renderRebarSimple) {
            ResourceLocation simpleId = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/rebar_simple");
            //? if < 1.21.1 {
            Object simpleKey = simpleId;
            //?} else {
            /*Object simpleKey = LoaderHooks.createModelLocation(simpleId, "standalone");
            *///?}
            Object simple = modelRegistry.get(simpleKey);
            if (simple != null) modelRegistry.put(LoaderHooks.createModelLocation(ModBlocks.REBAR.getId(), ""), simple);
        }
        Object leavesLocation = LoaderHooks.createModelLocation(ModBlocks.WASTE_LEAVES.getId(), "");
        BakedModel originalModel = (BakedModel) modelRegistry.get(leavesLocation);
        
        if (originalModel != null) {
            LeavesModelWrapper wrappedModel = new LeavesModelWrapper(originalModel);
            modelRegistry.put(leavesLocation, wrappedModel);
            if (ModClothConfig.get().enableDebugLogging) {
                MainRegistry.LOGGER.debug("Successfully wrapped waste_leaves model for dynamic render types.");
            }
        } else {
            if (ModClothConfig.get().enableDebugLogging) {
                MainRegistry.LOGGER.warn("Could not find model for waste_leaves to wrap.");
            }
        }
    }
    //?}

    //? if forge {
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBakingCompletedDisplayGuards(ModelEvent.BakingCompleted event) {
        com.hbm_m.client.compat.itemtransformhelper.ItemTransformHelperCompat.installDisplayTransformGuards(
                event.getModelBakery().getBakedTopLevelModels());
    }
    //?}
    
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onModelBakeUnwrapContinuity(ModelEvent.ModifyBakingResult event) {
        java.util.Map models = event.getModels();
        java.util.Map replacements = new java.util.HashMap<>();

        for (Object entryObj : models.entrySet()) {
            java.util.Map.Entry entry = (java.util.Map.Entry) entryObj;
            ResourceLocation keyLoc = LoaderHooks.getModelId(entry.getKey());
            
            if (!RefStrings.MODID.equals(keyLoc.getNamespace())) continue;
            BakedModel original = (BakedModel) entry.getValue();
            BakedModel unwrapped = com.hbm_m.client.render.AbstractPartBasedRenderer
                    .unwrapFabricForwardingModels(original);
            if (unwrapped != original) {
                replacements.put(entry.getKey(), unwrapped);
                if (ModClothConfig.get().enableDebugLogging) {
                    MainRegistry.LOGGER.debug(
                            "[HBM] Unwrapped Continuity model: {} ({} → {})",
                            keyLoc,
                            original.getClass().getSimpleName(),
                            unwrapped.getClass().getSimpleName());
                }
            }
        }

        if (!replacements.isEmpty()) {
            models.putAll(replacements);
            MainRegistry.LOGGER.info("[HBM] Unwrapped {} Continuity model wrappers from HBM models.",
                    replacements.size());
        }

        wrapConnectedDecoCtTerrainModels(models);
        wrapPileCtTerrainModels(models);
        wrapIcfCtTerrainModels(models);
        wrapPwrCtTerrainModels(models);
        wrapHadronCoilCtTerrainModels(models);
        wrapBoxDuctModels(models);
        // R6e: RenderReeds - Schilf bis zum Gewaessergrund
        {
            Object loc = LoaderHooks.createModelLocation(ModBlocks.PLANT_REEDS.getId(), "");
            BakedModel baked = (BakedModel) models.get(loc);
            if (baked != null && !(baked instanceof com.hbm_m.client.model.ReedsBakedModel)) models.put(loc, new com.hbm_m.client.model.ReedsBakedModel(baked));
        }
        // checkTilt: gekippte Maschinen (Absenkung wie in den Originalrenderern)
        // BIGASSTANK и ZIRNOX без wrapTilted: их multipart-модель обязана остаться
        // ConfiguredMultipartBakedModel для биндинга спеки; наклон применяют
        // MachineTankRenderer.registerBigAssTank() и MachineZirnoxRenderer.
        wrapTilted(models, ModBlocks.MACHINE_BLAST_FURNACE.get(), 0.25D);
        wrapTilted(models, ModBlocks.FLARE_STACK.get(), 0.25D);
        wrapTilted(models, ModBlocks.REFINERY.get(), 0.25D);

        //? if forge {
        @SuppressWarnings("unchecked")
        Map<ResourceLocation, BakedModel> typedModels = (Map<ResourceLocation, BakedModel>) models;
        // 1:1 ItemRendererMeteorSword: eingefaerbter Glanz der Meteoritenschwerter
        com.hbm_m.client.model.MeteorSwordGlintModel.wrapAll(typedModels);
        com.hbm_m.client.compat.itemtransformhelper.ItemTransformHelperCompat.installDisplayTransformGuards(typedModels);
        //?} elif neoforge && <26.1 {
        /*@SuppressWarnings("unchecked")
        Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> typedModels =
                (Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel>) models;
        // 1:1 ItemRendererMeteorSword: eingefaerbter Glanz der Meteoritenschwerter
        com.hbm_m.client.model.MeteorSwordGlintModel.wrapAll(typedModels);
        com.hbm_m.client.compat.itemtransformhelper.ItemTransformHelperCompat.installDisplayTransformGuards(typedModels);
        *///?}
    }

    private static ResourceLocation ctTex(String name) {
        return ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/ported/" + name);
    }

    /**
     * 1:1-Port von {@code BlockPile.getFragments}: Deckel und Boden tragen ein anderes Texturpaar
     * als die Seiten, und Ein-, Auslass, Steuerung und Kern noch einmal ein eigenes. Verbunden wird
     * mit jedem anderen Meilerblock, gleich welcher Sorte.
     */
    private static void wrapPileCtTerrainModels(java.util.Map models) {
        var block = ModBlocks.PILE_BLOCK.get();
        java.util.function.BiPredicate<net.minecraft.world.level.block.Block,
                net.minecraft.world.level.block.Block> connects = (a, b) -> b == block;

        ResourceLocation sideFull = ctTex("pile_block");
        ResourceLocation topFull = ctTex("pile_block_top");

        for (net.minecraft.world.level.block.state.BlockState state : block.getStateDefinition().getPossibleStates()) {
            var type = state.getValue(com.hbm_m.block.machines.pile.PileBlock.TYPE);

            // Oben und unten: die Steuerung hat einen eigenen Deckel, alle anderen den gewoehnlichen.
            ResourceLocation topCt = ctTex(type == com.hbm_m.block.machines.pile.PileBlockType.CONTROL
                    ? "pile_block_control_top_ct" : "pile_block_top_ct");

            // An den Seiten: Einlass, Auslass, Kern - sonst die glatte Ziegelwand.
            ResourceLocation[] side = switch (type) {
                case FUEL_IN, AIR_IN -> new ResourceLocation[] { sideFull, ctTex("pile_block_input_ct") };
                case FUEL_OUT, AIR_OUT -> new ResourceLocation[] { sideFull, ctTex("pile_block_output_ct") };
                // Original: der Kern nimmt hier ausdruecklich die Deckeltextur als Grundlage.
                case CORE -> new ResourceLocation[] { topFull, ctTex("pile_block_core_ct") };
                default -> new ResourceLocation[] { sideFull, ctTex("pile_block_ct") };
            };
            ResourceLocation[] top = { topFull, topCt };

            java.util.function.Function<net.minecraft.core.Direction, ResourceLocation[]> perSide =
                    dir -> dir.getAxis().isVertical() ? top : side;

            Object loc = LoaderHooks.createModelLocation(ModBlocks.PILE_BLOCK.getId(),
                    "type=" + type.getSerializedName());
            BakedModel baked = (BakedModel) models.get(loc);
            if (baked == null || baked instanceof ConnectedDecoBlockBakedModel) continue;

            models.put(loc, new ConnectedDecoBlockBakedModel(baked, side[0], side[1], perSide, connects));
        }
    }

    /** 1:1 {@code BlockHadronCoil.canConnect}: jede Spule verbindet sich mit jeder anderen Spule. */
    private static void wrapHadronCoilCtTerrainModels(java.util.Map models) {
        java.util.function.BiPredicate<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.Block> connects =
                (a, b) -> b instanceof com.hbm_m.block.machines.HadronCoilBlock;
        for (RegistrySupplier<Block> coil : List.of(ModBlocks.HADRON_COIL_ALLOY, ModBlocks.HADRON_COIL_GOLD, ModBlocks.HADRON_COIL_NEODYMIUM,
                ModBlocks.HADRON_COIL_MAGTUNG, ModBlocks.HADRON_COIL_SCHRABIDIUM, ModBlocks.HADRON_COIL_SCHRABIDATE, ModBlocks.HADRON_COIL_STARMETAL,
                ModBlocks.HADRON_COIL_CHLOROPHYTE, ModBlocks.HADRON_COIL_MESE)) {
            Object loc = LoaderHooks.createModelLocation(coil.getId(), "");
            BakedModel baked = (BakedModel) models.get(loc);
            if (baked == null || baked instanceof ConnectedDecoBlockBakedModel) continue;
            String base = coil.getId().getPath();
            models.put(loc, new ConnectedDecoBlockBakedModel(baked, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/" + base),
                    ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/" + base + "_ct"), null, connects));
        }
    }

    /** 1:1 {@code BlockPWR.getFragments}: Huelle und Anschluss je mit eigener CT-Textur, verbunden mit Traeger und Controller. */
    private static void wrapPwrCtTerrainModels(java.util.Map models) {
        var block = ModBlocks.PWR_BLOCK.get();
        var controller = ModBlocks.PWR_CONTROLLER.get();
        java.util.function.BiPredicate<net.minecraft.world.level.block.Block,
                net.minecraft.world.level.block.Block> connects = (a, b) -> b == block || b == controller;

        for (net.minecraft.world.level.block.state.BlockState state : block.getStateDefinition().getPossibleStates()) {
            boolean port = state.getValue(com.hbm_m.block.machines.PWRBlock.PORT);
            ResourceLocation full = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, port ? "block/pwr_casing_port" : "block/pwr_block");
            ResourceLocation ct = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, port ? "block/pwr_casing_port_ct" : "block/pwr_block_ct");

            Object loc = LoaderHooks.createModelLocation(ModBlocks.PWR_BLOCK.getId(), "port=" + port);
            BakedModel baked = (BakedModel) models.get(loc);
            if (baked == null || baked instanceof ConnectedDecoBlockBakedModel) continue;

            models.put(loc, new ConnectedDecoBlockBakedModel(baked, full, ct, null, connects));
        }
    }

    private static void wrapIcfCtTerrainModels(java.util.Map models) {
        var block = ModBlocks.ICF_BLOCK.get();
        var controller = ModBlocks.ICF_CONTROLLER.get();
        java.util.function.BiPredicate<net.minecraft.world.level.block.Block,
                net.minecraft.world.level.block.Block> connects = (a, b) -> b == block || b == controller;

        for (net.minecraft.world.level.block.state.BlockState state : block.getStateDefinition().getPossibleStates()) {
            boolean port = state.getValue(com.hbm_m.block.machines.icf.ICFPhantomBlock.PORT);

            ResourceLocation full = port
                    ? ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/icf_block_port")
                    : ctTex("icf_block");
            ResourceLocation ct = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID,
                    port ? "block/icf_block_port_ct" : "block/icf_block_ct");

            Object loc = LoaderHooks.createModelLocation(ModBlocks.ICF_BLOCK.getId(), "port=" + port);
            BakedModel baked = (BakedModel) models.get(loc);
            if (baked == null || baked instanceof ConnectedDecoBlockBakedModel) continue;

            models.put(loc, new ConnectedDecoBlockBakedModel(baked, full, ct, null, connects));
        }
    }

    /** R7i: Kastenrohre - jeder Blockzustand und das Gegenstandsmodell bekommen das RenderBoxDuct-Modell. */
    @SuppressWarnings("unchecked")
    private static void wrapTilted(java.util.Map models, Block block, double drop) {
        // Phase C: auch 1.21.1 (Modelle und Schluessel gibt es dort genauso; vorher fehlten Kippung/Kastenrohre)
        for (net.minecraft.world.level.block.state.BlockState st : block.getStateDefinition().getPossibleStates()) {
            Object loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
            BakedModel baked = (BakedModel) models.get(loc);
            if (baked != null && !(baked instanceof com.hbm_m.client.model.TiltedBakedModel))
                models.put(loc, new com.hbm_m.client.model.TiltedBakedModel(baked, drop));
        }
    }

    private static void wrapBoxDuctModels(java.util.Map models) {
        // Phase C: auch 1.21.1 (Modelle und Schluessel gibt es dort genauso; vorher fehlten Kippung/Kastenrohre)
        for (RegistrySupplier<Block> sup : List.of(ModBlocks.FLUID_DUCT_BOX, ModBlocks.FLUID_DUCT_EXHAUST, ModBlocks.RED_CABLE_BOX)) {
            com.hbm_m.block.network.BoxDuctBlock block = (com.hbm_m.block.network.BoxDuctBlock) sup.get();
            BakedModel shared = null;
            for (net.minecraft.world.level.block.state.BlockState st : block.getStateDefinition().getPossibleStates()) {
                Object loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
                BakedModel orig = (BakedModel) models.get(loc);
                if (orig == null || orig instanceof com.hbm_m.client.model.BoxDuctBakedModel) continue;
                if (shared == null) shared = new com.hbm_m.client.model.BoxDuctBakedModel(block.kind, orig);
                models.put(loc, shared);
            }
            Object itemLoc = new net.minecraft.client.resources.model.ModelResourceLocation(sup.getId(), "inventory");
            BakedModel itemOrig = (BakedModel) models.get(itemLoc);
            if (itemOrig != null && !(itemOrig instanceof com.hbm_m.client.model.BoxDuctBakedModel.Item))
                models.put(itemLoc, new com.hbm_m.client.model.BoxDuctBakedModel.Item(block.kind, itemOrig));
        }
    }

    /**
     * Связывание спек станков с запечёнными multipart-моделями: berWorld /
     * item-части / render types вливаются в ConfiguredMultipartBakedModel.
     * LOWEST + последним: работаем по ФИНАЛЬным инстансам моделей в карте.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onModelBakeBindMachineModels(ModelEvent.ModifyBakingResult event) {
        // 26.x: Maschinen-/Waffenmodelle liefert NMeshPartRegistry lazy; die gebackene Map enthält sie nicht.
        // TODO(26.x): Maschinen-Spezifikationen (Item-Teile, Render-Typen) an die NMesh-Modelle binden.
        //? if <26.1 {
        MachineRenderRegistry.bindBakedModels(event.getModels());
        com.hbm_m.client.render.weapon.WeaponRenderRegistry.bindBakedModels(event.getModels());
        //?}
    }

    private static void wrapConnectedDecoCtTerrainModels(java.util.Map models) {
        record CtEntry(RegistrySupplier<Block> block, String textureBase) {}

        CtEntry[] entries = {
                new CtEntry(ModBlocks.DECO_STEEL, "deco_steel"),
                new CtEntry(ModBlocks.DECO_RUSTY_STEEL, "deco_rusty_steel"),
                new CtEntry(ModBlocks.DECO_TUNGSTEN, "deco_tungsten"),
                new CtEntry(ModBlocks.DECO_RED_COPPER, "deco_red_copper"),
                new CtEntry(ModBlocks.DECO_ALUMINUM, "deco_aluminum"),
                new CtEntry(ModBlocks.DECO_BERYLLIUM, "deco_beryllium"),
                new CtEntry(ModBlocks.DECO_LEAD, "deco_lead"),
                new CtEntry(ModBlocks.GLASS_BORON, "glass_boron"),
                new CtEntry(ModBlocks.GLASS_LEAD, "glass_lead"),
                new CtEntry(ModBlocks.GLASS_URANIUM, "glass_uranium"),
                new CtEntry(ModBlocks.GLASS_TRINITITE, "glass_trinitite"),
                new CtEntry(ModBlocks.GLASS_POLONIUM, "glass_polonium"),
                new CtEntry(ModBlocks.GLASS_ASH, "glass_ash"),
                new CtEntry(ModBlocks.GLASS_QUARTZ, "glass_quartz"),
                new CtEntry(ModBlocks.GLASS_POLARIZED, "glass_polarized"),
                new CtEntry(ModBlocks.REINFORCED_LAMINATE, "reinforced_laminate"),
                new CtEntry(ModBlocks.PLATEMETAL_BASE, "platemetal_base"),
                new CtEntry(ModBlocks.PLATEMETAL_BLACK, "platemetal_black"),
                new CtEntry(ModBlocks.PLATEMETAL_WHITE, "platemetal_white"),
                new CtEntry(ModBlocks.PLATEMETAL_RED, "platemetal_red"),
                new CtEntry(ModBlocks.PLATEMETAL_GREEN, "platemetal_green"),
                new CtEntry(ModBlocks.PLATEMETAL_LIGHT_GRAY, "platemetal_light_gray"),
                new CtEntry(ModBlocks.PLATEMETAL_BLUE, "platemetal_blue"),
                new CtEntry(ModBlocks.PLATEMETAL_PURPLE, "platemetal_purple"),
                new CtEntry(ModBlocks.PLATEMETAL_CYAN, "platemetal_cyan"),
                new CtEntry(ModBlocks.PLATEMETAL_PINK, "platemetal_pink"),
                new CtEntry(ModBlocks.PLATEMETAL_LIME, "platemetal_lime"),
                new CtEntry(ModBlocks.PLATEMETAL_YELLOW, "platemetal_yellow"),
                new CtEntry(ModBlocks.PLATEMETAL_LIGHT_BLUE, "platemetal_light_blue"),
                new CtEntry(ModBlocks.PLATEMETAL_MAGENTA, "platemetal_magenta"),
                new CtEntry(ModBlocks.PLATEMETAL_ORANGE, "platemetal_orange"),
                new CtEntry(ModBlocks.REINFORCED_GLASS, "reinforced_glass"),
                // Коатированный красномедный провод (1.7.10 WireCoated implements IBlockCT) — соединяется только с собой
                new CtEntry(ModBlocks.RED_WIRE_COATED, "red_wire_coated"),
        };

        for (CtEntry e : entries) {
            Object loc = LoaderHooks.createModelLocation(e.block.getId(), "");
            BakedModel baked = (BakedModel) models.get(loc);
            if (baked == null || baked instanceof ConnectedDecoBlockBakedModel) {
                continue;
            }
            
            ResourceLocation full = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/" + e.textureBase);
            ResourceLocation ct = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/" + e.textureBase + "_ct");
            models.put(loc, new ConnectedDecoBlockBakedModel(baked, full, ct));
        }
    }

    @SubscribeEvent
    public static void onModelRegisterAdditional(ModelEvent.RegisterAdditional event) {
        // ClientConfig.RENDER_REBAR_SIMPLE: nur drei Staebe
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/rebar_simple"));
        // Weapon models (Milestone M1)
        com.hbm_m.client.render.weapon.WeaponRenderRegistry.onModelRegisterAdditional(event);


        // B92 "Star Blaster": die Icon-Modell-Datei gehoert zu keinem registrierten Item, ohne diese
        // Registrierung gibt es keinen BakedModel-Schluessel (1.20.1 "#inventory", 1.21.1 "#standalone")
        // und das GUI rendert das MissingModel statt des flachen Icons.
        LoaderHooks.registerItemModel(event, com.hbm_m.client.render.item.GunB92ItemRenderer.ICON_BAKE_ID);

        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/round_airlock_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/crystallizer_fluid"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/crystallizer_spinner"));

        // mining_drill
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/mining_drill_bit"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/mining_drill_shaft"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/mining_drill_crusher1"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/mining_drill_crusher2"));

        // ore_slopper
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/ore_slopper_fan"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/ore_slopper_blades_left"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/ore_slopper_blades_right"));

        // arc_furnace
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/arc_furnace_electrodes_cold"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/machines/arc_furnace_electrodes_hot"));

        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/deco_soyuz_rocket"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/soyuz_rocket_luna"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/soyuz_rocket_authentic"));

        for (String part : new String[] {
                "chekhov_base", "chekhov_base_friendly", "chekhov_base_rusted", "chekhov_connectors",
                "chekhov_carriage", "chekhov_carriage_friendly", "chekhov_body", "chekhov_barrels",
                "jeremy_gun", "tauon_cannon", "tauon_rotor", "richard_launcher",
                "howard_carriage", "howard_body", "howard_barrelstop", "howard_barrelsbottom",
                "howard_damaged_carriage", "howard_damaged_body", "howard_damaged_barrelstop", "howard_damaged_barrelsbottom",
                "fritz_gun", "maxwell_microwave",
                "arty_base", "arty_carriage", "arty_cannon", "arty_barrel",
                "himars_carriage", "himars_launcher", "himars_crane",
                "sentry_base", "sentry_pivot", "sentry_body", "sentry_drum", "sentry_barrell", "sentry_barrelr",
                "sentry_damaged_base", "sentry_damaged_pivot", "sentry_damaged_body", "sentry_damaged_drum", "sentry_damaged_barrell", "sentry_damaged_barrelr"
        }) {
            LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/turret_parts/" + part));
        }

        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/round_airlock_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/round_airlock_door_modern_clean"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/round_airlock_door_modern_green"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/large_vehicle_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/large_vehicle_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/large_vehicle_door_modern_rad"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/large_vehicle_door_modern_clean"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/fire_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/fire_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/fire_door_modern_black"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/fire_door_modern_orange"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/fire_door_modern_trefoil"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/fire_door_modern_yellow"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/secure_access_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/secure_access_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/secure_access_door_modern_gray"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/secure_access_door_modern_yellow"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/secure_access_door_modern_black"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/water_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/water_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/water_door_clean"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_containment_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_containment_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_containment_door_modern_trefoil"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_containment_door_modern_trefoil_yellow"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_sliding_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_sliding_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_blast_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_blast_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_blast_door_modern_variant1"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_blast_door_modern_variant2"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_blast_door_modern_industrial"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_seal_door_legacy"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_seal_door_modern"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_seal_door_modern_clean"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_seal_door_modern_trefoil"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/sliding_seal_door_modern_skull"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_sliding_door_modern_black"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_sliding_door_modern_grid"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_sliding_door_modern_plate"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/qe_sliding_door_modern_white"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/large_vehicle_door_modern_black"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/large_vehicle_door_modern_blue"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/large_vehicle_door_modern_red"));

        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/vault_door_skin_2"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/vault_door_skin_81"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/vault_door_skin_87"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/vault_door_skin_99"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/vault_door_skin_101"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/vault_door_skin_106"));
        LoaderHooks.registerAdditionalModel(event, ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block/doors/vault_door_skin_111"));

        // Меши ракет НЕ регистрируются через RegisterAdditional: их item-модели
        // (models/item/missile_*.json, loader hbm_m:missile_loader) запекаются автоматически
        // как item-MRL зарегистрированных предметов, а MissileRenderHelper читает их по
        // MRL(itemId, "inventory"). Регистрация же плоского meshId (models/<path>.json)
        // вела только к 44 предупреждениям "Unable to load model".

        MainRegistry.LOGGER.debug("Registered door and missile variant models for loading");
    }

    //? if >=26.1 {
    /*// 26.x: Nucleus lädt Modelle nur noch über den NMesh-Pfad; alle hbm_m-Loader-IDs zeigen auf
    // NMeshModelLoader26, die alten IGeometryLoader-Klassen sind auf 26.x nicht im Build.
    @SubscribeEvent
    public static void onModelRegister(net.neoforged.neoforge.client.event.ModelEvent.RegisterLoaders event) {
        MainRegistry.LOGGER.info("DoorDeclRegistry initialized with {} doors", DoorDeclRegistry.getAll().size());
        com.hbm_m.platform.legacy.client.model.NMeshModelLoader26.register(event);
        event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("forge", "composite"),
                net.neoforged.neoforge.client.model.CompositeUnbakedModel.Loader.INSTANCE);
        event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("forge", "obj"),
                net.minecraftforge.client.model.obj.ObjLoader.INSTANCE);
        MainRegistry.LOGGER.info("Registered NMesh model loaders (26.x)");
    }
    *///?} else {
    @SubscribeEvent
    public static void onModelRegister(ModelEvent.RegisterGeometryLoaders event) {
        MainRegistry.LOGGER.info("DoorDeclRegistry initialized with {} doors", DoorDeclRegistry.getAll().size());

        // Станки используют единый machine_parts_loader; конфиг — в JSON модели.
        LoaderHooks.registerGeometryLoader(event, "battery_pack", new com.hbm_m.client.loader.BatteryPackModelLoader());
        LoaderHooks.registerGeometryLoader(event, "door", new DoorModelLoader());
        LoaderHooks.registerGeometryLoader(event, "dae", new DaeModelLoader());
        LoaderHooks.registerGeometryLoader(event, "template_loader", new TemplateModelLoader());
        LoaderHooks.registerGeometryLoader(event, "box_cable", new BoxCableModelLoader());
        LoaderHooks.registerGeometryLoader(event, "missile_loader", new MissileModelLoader());
        LoaderHooks.registerGeometryLoader(event, "machine_parts_loader", new MachinePartsModelLoader<ConfiguredMultipartBakedModel>());
        // LoaderHooks.registerGeometryLoader(event, "test", new TestModelLoader());

        // Milestone M3: .nmesh-backed whole-mesh loader for the ~800 static block/item models that
        // used to declare "forge:obj". Raw .obj/.mtl are excluded from the packaged jar, so the stock
        // ObjLoader cannot serve them; hbm_m:nmesh_obj bakes the compiled .nmesh binary instead
        // (see com.hbm_m.client.loader.NMeshObjModelLoader).
        LoaderHooks.registerGeometryLoader(event, "nmesh_obj", new com.hbm_m.client.loader.NMeshObjModelLoader());

        // Weapon OBJ loader (Milestone M1)
        com.hbm_m.client.loader.WeaponPartsModelLoader weaponLoader = new com.hbm_m.client.loader.WeaponPartsModelLoader();
        LoaderHooks.registerGeometryLoader(event, "weapon_obj_parts", weaponLoader);
        LoaderHooks.registerGeometryLoader(event, "weapon_parts_loader", weaponLoader);

        registerNeoBuiltinAliases(event);
        
        LoaderHooks.registerGeometryLoader(event, "soyuz_rocket_loader", new com.hbm_m.client.loader.SoyuzRocketModelLoader());


        MainRegistry.LOGGER.info("Registered geometry loaders successfully");
    }
    //?}

    // Ausgelagert, damit oben keine verschachtelten Stonecutter-Blöcke entstehen.
    //? if neoforge && <26.1 {
    /*private static void registerNeoBuiltinAliases(ModelEvent.RegisterGeometryLoaders event) {
        event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("forge", "composite"), net.neoforged.neoforge.client.model.CompositeModel.Loader.INSTANCE);
        event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("forge", "obj"), net.minecraftforge.client.model.obj.ObjLoader.INSTANCE);
    }
    *///?} else if <26.1 {
    private static void registerNeoBuiltinAliases(ModelEvent.RegisterGeometryLoaders event) {
    }
    //?}

    // 1.21.1: тинт применяется как полный ARGB (альфа тоже умножается), а HBM-тинты хранятся
    // как RGB без альфы → 0x00RRGGBB делал иконку полностью прозрачной. Форсируем непрозрачную альфу.
    private static int opaqueTint(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    // Фрагменты бедрок-руды: в 1.7.10 (ItemAutogen.registerIcons) текстура
    // bedrock_ore_fragment.png мутировалась RGBMutatorInterpolatedComponentRemap
    // (0xFFFFFF -> mat.solidColorLight, 0x505050 -> mat.solidColorDark).
    // В порте эти иконки ЗАПЕЧЕНЫ в отдельные текстуры bedrock_ore_fragment_<мат>.png
    // скриптом scripts/bake_autogen_icons.py с точным мутатором оригинала, поэтому
    // vanilla ItemColor-тинт больше не нужен (в оригинале getColorFromItemStack
    // возвращал 0xffffff для кастомных иконок).

    /**
     * Цветовые тинты предметов и блоков через Architectury ColorHandlerRegistry — единый путь
     * для Forge/NeoForge вместо дублированных @SubscribeEvent-обработчиков
     * RegisterColorHandlersEvent. Вызывается из {@link #registerCommonClientContent()} (фаза
     * конструктора мода): на NeoForge 1.21.1 Register-события стреляют раньше
     * FMLClientSetupEvent, а Architectury буферизует supplier'ы и резолвит их на событии лоадера,
     * поэтому здесь нельзя ни вызывать .get(), ни откладывать регистрацию до client setup.
     */
    @SuppressWarnings("unchecked")
    private static void registerColors() {
        // Original ItemCassette.getColorFromItemStack: Overlay in Trackfarbe
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> opaqueTint(com.hbm_m.item.machine.ItemCassette.getColor(stack, tintIndex)),
                ModItems.CASSETTES.toArray(new RegistrySupplier[0]));
        // Original ItemBookLore.getColorFromItemStack: Schicht 1 Einband, Schicht 2 Titel
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> opaqueTint(com.hbm_m.item.special.ItemBookLore.getColor(stack, tintIndex)), ModItems.BOOK_LORE);
        // Original ItemKitCustom.getColorFromItemStack: Pass 1/2 aus dem NBT
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> opaqueTint(com.hbm_m.item.special.ItemKitCustom.getRenderColor(stack, tintIndex)), ModItems.KIT_CUSTOM);
        // R6e: BlockNTMFlower/BlockTallPlant - Tabak und Hanf: im Inventar Grasfarbe (0.5, 1.0), in der Welt Laubfarbe
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> tintIndex == 0 ? opaqueTint(net.minecraft.world.level.GrassColor.get(0.5D, 1.0D)) : opaqueTint(0xFFFFFF),
                ModBlocks.PLANT_FLOWER_TOBACCO, ModBlocks.PLANT_FLOWER_WEED, ModBlocks.PLANT_TALL_WEED);
        ColorHandlerRegistry.registerBlockColors((state, level, pos, tintIndex) -> level != null && pos != null
                ? net.minecraft.client.renderer.BiomeColors.getAverageFoliageColor(level, pos)
                : net.minecraft.world.level.GrassColor.get(0.5D, 1.0D),
                ModBlocks.PLANT_FLOWER_TOBACCO, ModBlocks.PLANT_FLOWER_WEED, ModBlocks.PLANT_TALL_WEED);
        // 1:1 CraneRouter.colorMultiplier: Seite 0-5 rot, orange, gelb, gruen, blau, violett
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> opaqueTint(tintIndex >= 0 && tintIndex < 6
                ? com.hbm_m.block.machines.MachineCraneRouterBlock.SIDE_COLORS[tintIndex] : 0xFFFFFF), ModBlocks.CRANE_ROUTER);
        ColorHandlerRegistry.registerBlockColors((state, level, pos, tintIndex) -> tintIndex >= 0 && tintIndex < 6
                ? com.hbm_m.block.machines.MachineCraneRouterBlock.SIDE_COLORS[tintIndex] : 0xFFFFFF, ModBlocks.CRANE_ROUTER);
        // R6c: Balefire.colorMultiplier (dunkler mit steigendem Alter)
        ColorHandlerRegistry.registerBlockColors((state, level, pos, tintIndex) -> com.hbm_m.block.bomb.BalefireBlock.color(state), ModBlocks.BALEFIRE);
        // R7i: FluidDuctBox.colorMultiplier - weisse Kastenrohre in (aufgehellter) Fluessigkeitsfarbe
        ColorHandlerRegistry.registerBlockColors((state, level, pos, tintIndex) -> {
            if (tintIndex != 0 || level == null || pos == null || state.getValue(com.hbm_m.block.network.BoxDuctBlock.META) % 3 != 2) return 0xFFFFFF;
            if (!(level.getBlockEntity(pos) instanceof com.hbm_m.blockentity.network.PaintableDuctBlockEntity pipe)) return 0xFFFFFF;
            net.minecraft.world.level.material.Fluid f = pipe.getFluidType();
            if (f == null || f == net.minecraft.world.level.material.Fluids.EMPTY) f = com.hbm_m.inventory.fluid.ModFluids.NONE.getSource();
            int c = com.hbm_m.api.fluids.HbmFluidRegistry.getTintColor(f);
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            r = (int) (r + (255 - r) * 0.25D); g = (int) (g + (255 - g) * 0.25D); b = (int) (b + (255 - b) * 0.25D);
            return (r << 16) | (g << 8) | b;
        }, ModBlocks.FLUID_DUCT_BOX);
        // Мета-предметы вкладки Parts (PartTabMetaItems): тинт базовой текстуры цветом
        // материала/красителя (аппроксимация ItemAutogen/ItemChemicalDye оригинала).
        // Двухслойные (dye/crayon) тинтуруются только на layer1 (оверлей).
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) ->
                opaqueTint(com.hbm_m.item.PartTabMetaItems.tintFor(stack.getItem(), tintIndex)),
                com.hbm_m.item.PartTabMetaItems.tintedSuppliers());
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            if (tintIndex == 0) return opaqueTint(0xFFFFFF);
            return opaqueTint(com.hbm_m.item.liquids.FluidIdentifierItem.getTintColor(stack));
        }, ModItems.FLUID_IDENTIFIER);
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) ->
                tintIndex == 0 ? opaqueTint(0xA60000) : opaqueTint(0xFFFFFF),
                ModBlocks.RBMK_KEYPAD);
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            int[] colors = com.hbm_m.block.machines.MachineCraneRouterBlock.SIDE_COLORS;
            return (tintIndex >= 0 && tintIndex < colors.length) ? opaqueTint(colors[tintIndex]) : opaqueTint(0xFFFFFF);
        }, ModBlocks.CRANE_ROUTER);
        ColorHandlerRegistry.registerBlockColors((state, level, pos, tintIndex) -> {
            int[] colors = com.hbm_m.block.machines.MachineCraneRouterBlock.SIDE_COLORS;
            return (tintIndex >= 0 && tintIndex < colors.length) ? opaqueTint(colors[tintIndex]) : opaqueTint(0xFFFFFF);
        }, ModBlocks.CRANE_ROUTER);
        // Жидкостные ёмкости (ItemFluidTank: канистры, газовые баллоны, баки, бочки, упакованные контейнеры, распылители)
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            if (tintIndex < 0) return opaqueTint(0xFFFFFF);
            if (stack.getItem() instanceof com.hbm_m.item.liquids.ItemFluidTank tank) {
                return opaqueTint(tank.getColor(stack, tintIndex));
            }
            return opaqueTint(0xFFFFFF);
        }, ModItems.CANISTER_FULL, ModItems.GAS_FULL, ModItems.FLUID_TANK_FULL, ModItems.FLUID_TANK_LEAD_FULL,
           ModItems.FLUID_BARREL_FULL, ModItems.FLUID_PACK_FULL, ModItems.DISPERSER_CANISTER, ModItems.GLYPHID_GLAND);

        // Пипетки (ItemPipette: слой 1 окрашивается в цвет жидкости при заполнении)
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            if (tintIndex <= 0) return opaqueTint(0xFFFFFF);
            if (stack.getItem() instanceof com.hbm_m.item.tool.ItemPipette pipette) {
                return opaqueTint(pipette.getColor(stack, tintIndex));
            }
            return opaqueTint(0xFFFFFF);
        }, ModItems.PIPETTE, ModItems.PIPETTE_BORON, ModItems.PIPETTE_LABORATORY);

        // Топливные капсулы термоядерного реактора (ItemICFPellet: слой 0 — фоновое кольцо с цветом смеси)
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            if (tintIndex == 0) {
                return opaqueTint(com.hbm_m.item.machine.ItemICFPellet.getMixedColor(stack));
            }
            return opaqueTint(0xFFFFFF);
        }, ModItems.ICF_PELLET);
        // Fluid Duct - tint overlay layer with fluid color
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            if (tintIndex == 0) return opaqueTint(0xFFFFFF);
            return opaqueTint(com.hbm_m.item.liquids.FluidDuctItem.getTintColor(stack));
        }, ModItems.FLUID_DUCT, ModItems.FLUID_DUCT_COLORED, ModItems.FLUID_DUCT_SILVER);
        // Mineral Pipes - tint layer0 with the pipe's mineral color
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            if (stack.getItem() instanceof com.hbm_m.item.MineralPipeItem pipe) {
                return opaqueTint(pipe.getTintColor());
            }
            return opaqueTint(0xFFFFFF);
        }, ModItems.PIPE_IRON, ModItems.PIPE_COPPER, ModItems.PIPE_GOLD,
           ModItems.PIPE_LEAD, ModItems.PIPE_STEEL, ModItems.PIPE_TUNGSTEN,
           ModItems.PIPE_TITANIUM, ModItems.PIPE_ALUMINUM, ModItems.PIPE_DURA_STEEL);

        net.minecraft.client.color.block.BlockColor sellafiteTint = (state, level, pos, tintIndex) -> {
            if (tintIndex != 0) return 0xFFFFFF;
            int levelValue = state.getValue(com.hbm_m.block.generic.BlockSellafieldSlaked.COLOR_LEVEL);
            return java.awt.Color.HSBtoRGB(0F, 0F, 1F - levelValue / 15F);
        };
        ColorHandlerRegistry.registerBlockColors(sellafiteTint,
                com.hbm_m.block.ModBlocks.SELLAFIELD_BEDROCK,
                com.hbm_m.block.ModBlocks.ORE_SELLAFIELD_DIAMOND,
                com.hbm_m.block.ModBlocks.ORE_SELLAFIELD_EMERALD,
                com.hbm_m.block.ModBlocks.ORE_SELLAFIELD_URANIUM_SCORCHED,
                com.hbm_m.block.ModBlocks.ORE_SELLAFIELD_SCHRABIDIUM,
                com.hbm_m.block.ModBlocks.ORE_SELLAFIELD_RADGEM);

        // Fluid Duct block - tint with the fluid's color from the BlockEntity
        ColorHandlerRegistry.registerBlockColors((state, level, pos, tintIndex) -> {
            if (tintIndex == 0) return opaqueTint(0xFFFFFF);
            if (tintIndex != 1 || level == null || pos == null) return opaqueTint(0xFFFFFF);
            var be = level.getBlockEntity(pos);
            if (be instanceof com.hbm_m.blockentity.machines.FluidDuctBlockEntity ductBe) {
                var fluid = ductBe.getFluidType();
                if (fluid != net.minecraft.world.level.material.Fluids.EMPTY) {
                    return opaqueTint(com.hbm_m.api.fluids.HbmFluidRegistry.getTintColor(fluid));
                }
            }
            return opaqueTint(0xFFFFFF);
        }, com.hbm_m.block.ModBlocks.FLUID_DUCT,
                com.hbm_m.block.ModBlocks.FLUID_DUCT_COLORED,
                com.hbm_m.block.ModBlocks.FLUID_DUCT_SILVER);
    }

    /**
     * Рендереры сущностей через Architectury EntityRendererRegistry — единый путь для
     * Forge/NeoForge вместо @SubscribeEvent-обработчика EntityRenderersEvent.
     * Вызывается из {@link #registerCommonClientContent()} (фаза конструктора мода):
     * supplier'ы резолвятся Architectury лениво, на событии лоадера.
     */
    private static void registerEntityRenderersCommon() {
        EntityRendererRegistry.register(ModEntities.AIRNUKEBOMB_PROJECTILE, AirNukeBombProjectileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.AIRBOMB_PROJECTILE, AirBombProjectileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.AIRSTRIKE_NUKE_ENTITY, AirstrikeNukeEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.AIRSTRIKE_ENTITY, AirstrikeEntityRenderer::new);
        // Issue #272: diese drei hatten keinen Renderer - der Client stuerzt ab, sobald so ein Entity in
        // Sicht kommt, und weil es mit der Welt gespeichert wird, bei jedem Laden erneut (Softlock).
        EntityRendererRegistry.register(ModEntities.AIRSTRIKE_HEAVY_ENTITY, AirstrikeEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.CLOUD_FX, ctx -> new com.hbm_m.client.render.entity.MultiCloudRenderer<>(ctx, "cloud"));
        EntityRendererRegistry.register(ModEntities.PILE_DEBRIS, com.hbm_m.client.render.effect.PileDebrisRenderer::new);
        EntityRendererRegistry.register(ModEntities.AIRSTRIKE_AGENT_ENTITY, AirstrikeEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.NUKE_FALLOUT_RAIN, RenderFallout::new);
        EntityRendererRegistry.register(ModEntities.NUKE_MK3, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.SOLINIUM_EXPLOSION, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.BALEFIRE_EXPLOSION, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.TOM_METEOR, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.TOM_BLAST, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.CLOUD_FLEIJA, RenderCloudFleija::new);
        EntityRendererRegistry.register(ModEntities.NUKE_MK5, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.FALLING_SELLAFIT_ENTITY_TYPE, FallingBlockRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_TEST, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_ANTI_BALLISTIC, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_MICRO, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_SCHRABIDIUM, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_BHOLE, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_TAINT, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_EMP, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_GENERIC, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_INCENDIARY, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_CLUSTER, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_BUSTER, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_DECOY, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_STEALTH, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_STRONG, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_INCENDIARY_STRONG, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_CLUSTER_STRONG, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_BUSTER_STRONG, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_EMP_STRONG, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_BURST, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_INFERNO, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_RAIN, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_DRILL, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_SHUTTLE, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_NUCLEAR, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_NUCLEAR_CLUSTER, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_VOLCANO, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_DOOMSDAY, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MISSILE_DOOMSDAY_RUSTED, MissileEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.CLUSTER_ROCKET, com.hbm_m.client.render.projectile.ClusterRocketEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.SHRAPNEL, com.hbm_m.client.render.effect.ShrapnelRenderer::new);
        EntityRendererRegistry.register(ModEntities.EMP_PULSE, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.BLACK_HOLE, RenderBlackHole::new);
        EntityRendererRegistry.register(ModEntities.VORTEX, RenderBlackHole::new);
        EntityRendererRegistry.register(ModEntities.RAGING_VORTEX, RenderBlackHole::new);
        EntityRendererRegistry.register(ModEntities.DIGAMMA_QUASAR, RenderQuasar::new);
        EntityRendererRegistry.register(ModEntities.DIGAMMA_SPEAR, com.hbm_m.client.render.effect.SpearRenderer::new);
        EntityRendererRegistry.register(ModEntities.RUBBLE, RubbleEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.RAD_BEAST, com.hbm_m.client.render.mob.RADBeastRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOT_PRIME_HEAD, com.hbm_m.client.render.mob.BOTPrimeRenderer::head);
        EntityRendererRegistry.register(ModEntities.BOT_PRIME_BODY, com.hbm_m.client.render.mob.BOTPrimeRenderer::body);
        EntityRendererRegistry.register(ModEntities.UFO, com.hbm_m.client.render.mob.UFORenderer::new);
        EntityRendererRegistry.register(ModEntities.BOMBER, com.hbm_m.client.render.plane.BomberRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOMBLET_ZETA, com.hbm_m.client.render.projectile.BombletThetaRenderer::new);
        EntityRendererRegistry.register(ModEntities.MASKMAN, com.hbm_m.client.render.mob.MaskManRenderer::new);
        EntityRendererRegistry.register(ModEntities.NOLO, NoloEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.ENTITY_MOB_TAINTED_CREEPER, RenderCreeperUniversal::tainted);
        EntityRendererRegistry.register(ModEntities.ENTITY_MOB_VOLATILE_CREEPER, RenderCreeperUniversal::volatileCreeper);
        EntityRendererRegistry.register(ModEntities.ENTITY_MOB_PHOSGENE_CREEPER, RenderCreeperUniversal::phosgene);
        EntityRendererRegistry.register(ModEntities.ENTITY_MIST, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.ENTITY_MOB_GOLD_CREEPER, RenderCreeperUniversal::goldCreeper);
        EntityRendererRegistry.register(ModEntities.ENTITY_MOB_NUCLEAR_CREEPER, RenderCreeperUniversal::nuclear);

        // Renderer registrations restored after merge:
        EntityRendererRegistry.register(ModEntities.CHLORINE_FX, ctx -> new com.hbm_m.client.render.entity.MultiCloudRenderer<>(ctx, "chlorine"));
        EntityRendererRegistry.register(ModEntities.ORANGE_FX, ctx -> new com.hbm_m.client.render.entity.MultiCloudRenderer<>(ctx, "orange"));
        EntityRendererRegistry.register(ModEntities.COG, com.hbm_m.client.render.effect.CogRenderer::new);
        EntityRendererRegistry.register(ModEntities.ARTILLERY_ROCKET, com.hbm_m.client.render.projectile.RenderArtilleryRocket::new);
        EntityRendererRegistry.register(ModEntities.ARTILLERY_SHELL, com.hbm_m.client.render.projectile.RenderArtilleryShell::new);
        EntityRendererRegistry.register(ModEntities.B92_BEAM, com.hbm_m.client.render.projectile.B92BeamRenderer::new);
        EntityRendererRegistry.register(ModEntities.BLOCK_SPIDER, com.hbm_m.client.render.mob.MiscMobRenderers.BlockSpider::new);
        EntityRendererRegistry.register(ModEntities.BOAT_RUBBER, com.hbm_m.client.render.implementations.BoatRubberRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOBMAZON, com.hbm_m.client.render.implementations.BobmazonRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOXCAR, com.hbm_m.client.render.implementations.BoxcarRenderer::new);
        EntityRendererRegistry.register(ModEntities.BUILDING, com.hbm_m.client.render.implementations.FallingProjectileRenderer::new);
        EntityRendererRegistry.register(ModEntities.BULLET, com.hbm_m.client.render.projectile.BulletRenderer::new);
        EntityRendererRegistry.register(ModEntities.BULLET_MK4, com.hbm_m.client.weapon.BulletRenderers.MK4::new);
        EntityRendererRegistry.register(ModEntities.BULLET_MK4_CL, com.hbm_m.client.weapon.BulletRenderers.MK4::new);
        EntityRendererRegistry.register(ModEntities.BULLET_BASE_NT, com.hbm_m.client.render.projectile.RenderBulletNT::new);
        EntityRendererRegistry.register(ModEntities.BULLET_BEAM, com.hbm_m.client.weapon.BulletRenderers.Beam::new);
        EntityRendererRegistry.register(ModEntities.BURNING_FOEQ, com.hbm_m.client.render.projectile.BurningFOEQRenderer::new);
        EntityRendererRegistry.register(ModEntities.C130, com.hbm_m.client.render.entity.C130Renderers.C130Renderer::new);
        EntityRendererRegistry.register(ModEntities.CHOPPER_MINE, com.hbm_m.client.render.projectile.ChopperMineRenderer::new);
        EntityRendererRegistry.register(ModEntities.CLOUD_FLEIJA_RAINBOW, com.hbm_m.client.render.effect.RenderCloudRainbow::new);
        EntityRendererRegistry.register(ModEntities.CLOUD_SOLINIUM, com.hbm_m.client.render.effect.RenderCloudSolinium::new);
        EntityRendererRegistry.register(ModEntities.CLOUD_TOM, com.hbm_m.client.render.effect.TomRenderers.CloudTom::new);
        EntityRendererRegistry.register(ModEntities.CYBER_CRAB, com.hbm_m.client.render.mob.CrabRenderers.Cyber::new);
        EntityRendererRegistry.register(ModEntities.CHEMICAL, com.hbm_m.client.render.projectile.ChemicalRenderer::new);
        EntityRendererRegistry.register(ModEntities.FREAKY_ALIEN_FACE, com.hbm_m.client.render.effect.FreakyAlienFaceRenderer::new);
        EntityRendererRegistry.register(ModEntities.FREAKY_UFO, com.hbm_m.client.render.effect.FreakyUfoRenderer::new);
        EntityRendererRegistry.register(ModEntities.DEATH_BLAST, com.hbm_m.client.render.effect.OrbitalStrikeRenderer::deathBlast);
        EntityRendererRegistry.register(ModEntities.DUCHESS_GAMBIT, com.hbm_m.client.render.implementations.FallingProjectileRenderer::new);
        EntityRendererRegistry.register(ModEntities.DUCK, com.hbm_m.client.render.mob.DuckRenderer::new);
        EntityRendererRegistry.register(ModEntities.TEST_DUMMY, com.hbm_m.client.render.mob.MiscMobRenderers.Dummy::new);
        EntityRendererRegistry.register(ModEntities.EMP_BLAST, com.hbm_m.client.render.entity.EMPBlastRenderer::new);
        EntityRendererRegistry.register(ModEntities.FBI, com.hbm_m.client.render.mob.FBIRenderers.FBI::new);
        EntityRendererRegistry.register(ModEntities.FBI_DRONE, com.hbm_m.client.render.mob.FBIRenderers.Drone::new);
        EntityRendererRegistry.register(ModEntities.FALLING_NUKE, com.hbm_m.client.render.projectile.FallingNukeRenderer::new);
        EntityRendererRegistry.register(ModEntities.FIREWORKS, ctx -> new EmptyEntityRenderer<>(ctx));
        EntityRendererRegistry.register(ModEntities.FOG_FX, com.hbm_m.client.render.entity.FogRenderer::new);
        EntityRendererRegistry.register(ModEntities.GHOST, com.hbm_m.client.render.mob.MiscMobRenderers.Ghost::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_BEHEMOTH, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_BLASTER, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_BOMBARDIER, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_BRAWLER, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_BRENDA, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_DIGGER, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_NUCLEAR, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GLYPHID_SCOUT, com.hbm_m.client.render.mob.GlyphidRenderer::new);
        EntityRendererRegistry.register(ModEntities.GRENADE_UNIVERSAL, com.hbm_m.client.weapon.render.RenderGrenadeUniversal::new);
        EntityRendererRegistry.register(ModEntities.HUNTER_CHOPPER, com.hbm_m.client.render.mob.HunterChopperRenderer::new);
        EntityRendererRegistry.register(ModEntities.ITEM_BUOYANT, net.minecraft.client.renderer.entity.ItemEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.METEOR, com.hbm_m.client.render.implementations.MeteorRenderer::new);
        EntityRendererRegistry.register(ModEntities.CART_CRATE, com.hbm_m.client.render.entity.NeoCartRenderer::new);
        EntityRendererRegistry.register(ModEntities.CART_DESTROYER, com.hbm_m.client.render.entity.NeoCartRenderer::new);
        EntityRendererRegistry.register(ModEntities.CART_ORE, com.hbm_m.client.render.entity.NeoCartRenderer::new);
        EntityRendererRegistry.register(ModEntities.CART_POWDER, com.hbm_m.client.render.entity.NeoCartRenderer::new);
        EntityRendererRegistry.register(ModEntities.CART_SEMTEX, com.hbm_m.client.render.entity.NeoCartRenderer::new);
        EntityRendererRegistry.register(ModEntities.MINECART_TEST, com.hbm_m.client.render.entity.RenderMinecartTest::new);
        EntityRendererRegistry.register(ModEntities.MINER_ROCKET, com.hbm_m.client.render.implementations.MinerRocketRenderer::new);
        EntityRendererRegistry.register(ModEntities.PARACHUTE_CRATE, com.hbm_m.client.render.entity.C130Renderers.ParachuteCrateRenderer::new);
        com.hbm_m.compat.sbw.SbwCompat.registerClientRenderers();
        EntityRendererRegistry.register(ModEntities.PARASITE_MAGGOT, com.hbm_m.client.render.mob.ParasiteMaggotRenderer::new);
        EntityRendererRegistry.register(ModEntities.PIGEON, com.hbm_m.client.render.mob.MiscMobRenderers.Pigeon::new);
        EntityRendererRegistry.register(ModEntities.PLASTIC_BAG, com.hbm_m.client.render.mob.MiscMobRenderers.PlasticBag::new);
        EntityRendererRegistry.register(ModEntities.QUACKOS, com.hbm_m.client.render.mob.MiscMobRenderers.Quackos::new);
        EntityRendererRegistry.register(ModEntities.SIEGE_CRAFT, com.hbm_m.client.render.mob.SiegeCraftRenderer::new);
        EntityRendererRegistry.register(ModEntities.SIEGE_LASER, com.hbm_m.client.render.projectile.SiegeLaserRenderer::new);
        EntityRendererRegistry.register(ModEntities.SIEGE_TUNNELER, com.hbm_m.client.render.mob.SiegeTunnelerRenderer::new);
        EntityRendererRegistry.register(ModEntities.ENTITY_MASS, com.hbm_m.client.render.mob.MassRenderer::new);
        EntityRendererRegistry.register(ModEntities.TAINT_CRAB, com.hbm_m.client.render.mob.CrabRenderers.Taint::new);
        EntityRendererRegistry.register(ModEntities.TESLA_CRAB, com.hbm_m.client.render.mob.CrabRenderers.Tesla::new);
        EntityRendererRegistry.register(ModEntities.TORPEDO, com.hbm_m.client.render.implementations.FallingProjectileRenderer::new);
        EntityRendererRegistry.register(ModEntities.UNDEAD_SOLDIER, com.hbm_m.client.render.entity.UndeadSoldierRenderer::new);
        EntityRendererRegistry.register(ModEntities.WASTE_PEARL, com.hbm_m.client.render.entity.WhiteBoxRenderer::new);
        EntityRendererRegistry.register(ModEntities.ROCKET_LAMBDA, com.hbm_m.client.render.entity.LambdaRocketRenderer::new);
        EntityRendererRegistry.register(ModEntities.SATELLITE_POD, com.hbm_m.client.render.entity.SatellitePodRenderer::new);
        EntityRendererRegistry.register(ModEntities.SAWBLADE, com.hbm_m.client.render.effect.SawbladeRenderer::new);
        EntityRendererRegistry.register(ModEntities.TRAIN_CARGO_TRAM, com.hbm_m.client.render.entity.RenderTrainCargoTram::new);
        EntityRendererRegistry.register(ModEntities.TRAIN_CARGO_TRAM_TRAILER, com.hbm_m.client.render.entity.RenderTrainCargoTramTrailer::new);
        // Follow-up one-liners (same merge loss): renderer classes that already live in the tree
        EntityRendererRegistry.register(ModEntities.MISSILE_CUSTOM, com.hbm_m.client.render.entity.MissileCustomRenderer::new);
        EntityRendererRegistry.register(ModEntities.TNT_PRIMED_BASE, com.hbm_m.client.render.entity.TNTPrimedBaseRenderer::new);
        EntityRendererRegistry.register(ModEntities.ORBITAL_LASER, com.hbm_m.client.render.effect.OrbitalStrikeRenderer::orbitalLaser);
        EntityRendererRegistry.register(ModEntities.PINK_CLOUD_FX, ctx -> new com.hbm_m.client.render.entity.MultiCloudRenderer<>(ctx, "pc"));
        EntityRendererRegistry.register(ModEntities.ACID_BOMB, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.DISPERSER_CANISTER, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.GRENADE_BOUNCY_GENERIC, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.COIN, com.hbm_m.client.render.entity.RenderCoin::new);
        EntityRendererRegistry.register(ModEntities.FIRE_LINGERING, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.WAYPOINT, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.TRAIN_BOUNDING_DUMMY, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.TRAIN_SEAT_DUMMY, EmptyEntityRenderer::new);
    }

    //? if >=26.1 {
    /*// [26.x] AddClientReloadListenersEvent: Listener brauchen eine ID; der neue reload(...) hat andere Parameter,
    // deshalb läuft der Cache-Reset als ResourceManagerReloadListener (Apply-Phase auf dem Render-Thread).
    @SubscribeEvent
    public static void onResourceReload(AddClientReloadListenersEvent event) {
        event.addListener(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "shaders"), new ShaderReloadListener());
        event.addListener(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "thermal"), HbmThermalHandler.INSTANCE);
        event.addListener(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "door_models"),
                com.hbm_m.client.model.variant.DoorModelRegistry.getInstance());
        event.addListener(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "dae_models"),
                new com.hbm_m.client.loader.dae.DaeModelReloader());
        event.addListener(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "render_caches"),
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) resourceManager -> {
                    FleijaSphereMesh.reload(resourceManager);
                    com.hbm_m.client.render.projectile.ClusterSubmunitionMesh.reload(resourceManager);
                    com.hbm_m.client.render.cache.RenderCacheManager.invalidateAll(
                            com.hbm_m.client.render.cache.RenderCacheManager.Reason.RESOURCE_RELOAD);
                });
    }
    *///?} else {
    @SubscribeEvent
    public static void onResourceReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new ShaderReloadListener());
        event.registerReloadListener(HbmThermalHandler.INSTANCE);
        event.registerReloadListener(com.hbm_m.client.model.variant.DoorModelRegistry.getInstance());
        event.registerReloadListener(new com.hbm_m.client.loader.dae.DaeModelReloader());
        event.registerReloadListener((preparationBarrier, resourceManager,
                preparationsProfiler, reloadProfiler,
                backgroundExecutor, gameExecutor) -> {
            return preparationBarrier.wait(null).thenRunAsync(() -> {
                FleijaSphereMesh.reload(resourceManager);
                com.hbm_m.client.render.projectile.ClusterSubmunitionMesh.reload(resourceManager);
                // Единая точка инвалидации: см. RenderCacheManager
                com.hbm_m.client.render.cache.RenderCacheManager.invalidateAll(
                        com.hbm_m.client.render.cache.RenderCacheManager.Reason.RESOURCE_RELOAD);
            }, gameExecutor);
        });
    }
    //?}

    public static void onClientDisconnect(
            //? if forge {
            net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event
            //?} elif neoforge {
            /*net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event
            *///?}
    ) {
        // com.hbm_m.client.render.debug.CraterProfiler.disconnect();
        clearClientCachesDeferred();
    }

    //? if forge {
    @SubscribeEvent
    public static void onRegisterGuiOverlays(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event) {
        MainRegistry.LOGGER.info("Registering GUI overlays...");
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.id(), "geiger_counter_hud", OverlayGeiger.GEIGER_HUD_OVERLAY);
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.ARMOR_LEVEL.id(), "power_armor_hud", OverlayPowerArmor.POWER_ARMOR_OVERLAY);
        // Original RenderScreenOverlay.renderDashBar / renderShieldBar
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.id(), "dash_bar", com.hbm_m.client.overlay.OverlayDashShield.DASH_OVERLAY);
        event.registerBelow(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.ARMOR_LEVEL.id(), "shield_bar", com.hbm_m.client.overlay.OverlayDashShield.SHIELD_OVERLAY);
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.PORTAL.id(), "radiation_pixels", OverlayRadiationVisuals.RADIATION_PIXELS_OVERLAY);
        event.registerBelow(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.CROSSHAIR.id(), "info_toast", OverlayInfoToast.OVERLAY);
        // event.registerAboveAll("crater_profiler", (gui, gfx, partialTick, width, height) ->
        //         com.hbm_m.client.render.debug.CraterProfiler.draw(gfx));
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.CROSSHAIR.id(), "tool_ability_indicator", ToolAbilityClient.OVERLAY);
        event.registerAboveAll("nucleus_debug_cull", (gui, gfx, partialTick, width, height) ->
                com.hbm_m.client.render.debug.NucleusDebugCullOverlay.renderHud(gfx, width, height));
        // Оверлей маски рисуется ПОД HUD (сразу после ванильного HELMET, до FROSTBITE/PORTAL/HOTBAR/CROSSHAIR).
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HELMET.id(), "gas_mask_overlay", com.hbm_m.client.overlay.OverlayGasMask.OVERLAY);
        event.registerAboveAll("thermal_overlay", com.hbm_m.powerarmor.ModEventHandlerClient.THERMAL_OVERLAY);
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.id(), "brdm_fuel_hud",
                (gui, gfx, partialTick, width, height) -> com.hbm_m.compat.sbw.SbwCompat.renderBrdmFuelHud(gfx, width, height));
        MainRegistry.LOGGER.info("GUI overlays registered.");
    }

    /** Original ItemRendererHot (Glut) und BrokenItem (Riss): Zusatzbild ueber dem Gegenstand im Inventar. */
    @SubscribeEvent
    public static void onRegisterItemDecorations(net.minecraftforge.client.event.RegisterItemDecorationsEvent event) {
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof com.hbm_m.item.special.ItemHot) event.register(item, HotItemDecorator.INSTANCE);
        }
        event.register(ModItems.BROKEN_ITEM.get(), BrokenItemDecorator.INSTANCE);
    }
    //?} elif neoforge {
    /*@SubscribeEvent
    public static void onRegisterGuiOverlays(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) {
        MainRegistry.LOGGER.info("Registering GUI overlays...");
        
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "geiger_counter_hud"), (guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(true);
                OverlayGeiger.render(guiGraphics, tickDelta, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });
        
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.ARMOR_LEVEL, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "power_armor_hud"), (guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(true);
                OverlayPowerArmor.renderNeo(guiGraphics, tickDelta, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });
        // Original RenderScreenOverlay.renderDashBar / renderShieldBar
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "dash_bar"), (guiGraphics, deltaTracker) -> com.hbm_m.client.overlay.OverlayDashShield.renderDashNeo(guiGraphics, guiGraphics.guiHeight()));
        event.registerBelow(net.neoforged.neoforge.client.gui.VanillaGuiLayers.ARMOR_LEVEL, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "shield_bar"), (guiGraphics, deltaTracker) -> com.hbm_m.client.overlay.OverlayDashShield.renderShieldNeo(guiGraphics, guiGraphics.guiWidth(), guiGraphics.guiHeight()));
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "brdm_fuel_hud"), (guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                com.hbm_m.compat.sbw.SbwCompat.renderBrdmFuelHud(guiGraphics, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });
        
        event.registerAboveAll(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "radiation_pixels"), (guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(true);
                OverlayRadiationVisuals.render(guiGraphics, tickDelta, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });
        
        event.registerBelow(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "info_toast"), (guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(true);
                OverlayInfoToast.render(guiGraphics, tickDelta, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });
        
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "tool_ability_indicator"), (guiGraphics, deltaTracker) ->
                ToolAbilityClient.renderHUD(guiGraphics, Minecraft.getInstance().getWindow().getGuiScaledWidth(), Minecraft.getInstance().getWindow().getGuiScaledHeight()));

        // Оверлей маски рисуется ПОД HUD (сразу после CAMERA_OVERLAYS, до CROSSHAIR и HOTBAR).
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CAMERA_OVERLAYS, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "gas_mask_overlay"), (guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                com.hbm_m.client.overlay.OverlayGasMask.render(guiGraphics);
            }
        });

        event.registerAboveAll(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "nucleus_debug_cull"), (guiGraphics, deltaTracker) -> {
            // com.hbm_m.client.render.debug.CraterProfiler.draw(guiGraphics);
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                com.hbm_m.client.render.debug.NucleusDebugCullOverlay.renderHud(
                        guiGraphics, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });

        event.registerAboveAll(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "thermal_overlay"), (guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                com.hbm_m.powerarmor.ModEventHandlerClient.renderThermalOverlayHud(
                        guiGraphics, deltaTracker.getGameTimeDeltaPartialTick(true),
                        mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });
        
        MainRegistry.LOGGER.info("GUI overlays registered.");
    }

    /^* Original ItemRendererHot (Glut) und BrokenItem (Riss): Zusatzbild ueber dem Gegenstand im Inventar. ^/
    @SubscribeEvent
    public static void onRegisterItemDecorations(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent event) {
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof com.hbm_m.item.special.ItemHot) event.register(item, HotItemDecorator.INSTANCE);
        }
        event.register(ModItems.BROKEN_ITEM.get(), BrokenItemDecorator.INSTANCE);
    }
    *///?}
    
    @SubscribeEvent
    public static void registerTooltipFactories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(CrateContentsTooltipComponent.class, CrateContentsTooltipComponentRenderer::new);
    }

    // 26.x: RegisterShadersEvent gibt es nicht mehr -> platform/legacy/client/render/ModShaderLoader26.
    //? if <26.1 {
    @SubscribeEvent
    public static void onRegisterShaders(
            //? if forge {
            net.minecraftforge.client.event.RegisterShadersEvent event
            //?} elif neoforge {
            /*net.neoforged.neoforge.client.event.RegisterShadersEvent event
            *///?}
    ) throws IOException {
        MainRegistry.LOGGER.info("Registering optimized shaders...");

        //? if < 1.21.1 {
        VertexFormat blockLitSimpleFormat = new VertexFormat(
            ImmutableMap.<String, VertexFormatElement>builder()
                .put("Position", DefaultVertexFormat.ELEMENT_POSITION)
                .put("Normal",   DefaultVertexFormat.ELEMENT_NORMAL)
                .put("UV0",      DefaultVertexFormat.ELEMENT_UV0)
                .build()
        );
        //?} else {
        /*VertexFormat blockLitSimpleFormat = VertexFormat.builder()
                .add("Position", com.mojang.blaze3d.vertex.VertexFormatElement.POSITION)
                .add("Normal",   com.mojang.blaze3d.vertex.VertexFormatElement.NORMAL)
                .add("UV0",      com.mojang.blaze3d.vertex.VertexFormatElement.UV0)
                .build();
        *///?}

        //? if < 1.21.1 {
        VertexFormat blockLitInstancedFormat = new VertexFormat(
            ImmutableMap.<String, VertexFormatElement>builder()
                .put("Position", DefaultVertexFormat.ELEMENT_POSITION)
                .put("Normal",   DefaultVertexFormat.ELEMENT_NORMAL)
                .put("UV0",      DefaultVertexFormat.ELEMENT_UV0)
                .put("BoneId", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.INT, VertexFormatElement.Usage.GENERIC, 1))
                .put("InstPos", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 3))
                .put("InstRot", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .put("InstBboxMin", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 3))
                .put("InstBboxSize", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .put("InstLightC01", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .put("InstLightC23", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .put("InstLightC45", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .put("InstLightC67", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .build()
        );
        //?} else {
        /*VertexFormat blockLitInstancedFormat = VertexFormat.builder()
                .add("Position", com.mojang.blaze3d.vertex.VertexFormatElement.POSITION)
                .add("Normal",   com.mojang.blaze3d.vertex.VertexFormatElement.NORMAL)
                .add("UV0",      com.mojang.blaze3d.vertex.VertexFormatElement.UV0)
                .add("BoneId", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.INT, VertexFormatElement.Usage.GENERIC, 1))
                .add("InstPos", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 3))
                .add("InstRot", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .add("InstBboxMin", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 3))
                .add("InstBboxSize", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .add("InstLightC01", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .add("InstLightC23", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .add("InstLightC45", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .add("InstLightC67", RenderHooks.createVertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4))
                .build();
        *///?}

        ResourceLocation virtualInstancedVsh = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "shaders/core/block_lit_instanced.vsh");

        com.hbm_m.client.render.shader.modification.ShaderModification instancingDefine =
            com.hbm_m.client.render.shader.modification.ShaderModification.builder()
                .define("USE_INSTANCING")
                .define("USE_VERTEX_BONE_ID");

        // Патчим РЕАЛЬНЫЙ файл block_lit_instanced.vsh defines'ами. Исторический
        // wrapRedirect(... -> block_lit.vsh) остался с времён, когда файла
        // block_lit_instanced.vsh не существовало; теперь он полноценный исходник
        // (InstUvRect/InstColor/GradParams + фоллофф), и редирект на block_lit.vsh
        // молча выкидывал все пер-инстанс атрибуты из компиляции — на фордже из-за
        // этого не работал тинт частей и шеринг скинов дверей (атрибут uvRect
        // отсутствовал в программе).
        net.minecraft.server.packs.resources.ResourceProvider instancedProvider =
            com.hbm_m.client.render.shader.modification.ShaderPreDefinitions.wrap(
                event.getResourceProvider(), virtualInstancedVsh, instancingDefine);

        event.registerShader(
            new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block_lit_simple"),
                blockLitSimpleFormat
            ),
            ModShaders::setBlockLitSimpleShader
        );
        MainRegistry.LOGGER.info("Successfully registered block_lit_simple shader");

        // Weapon viewmodel mesh shader (WeaponPartVboRenderer / WeaponRenderRegistry, audit firearms parity §7.4 Phase 1):
        // same Position/Normal/UV0 layout as block_lit_simple, but Sampler0 = weapon
        // texture, uColor = per-part tint, constant lightmap UV from packedLight.
        event.registerShader(
            new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "weapon_lit"),
                blockLitSimpleFormat
            ),
            ModShaders::setWeaponLitShader
        );
        MainRegistry.LOGGER.info("Successfully registered weapon_lit shader");

        // block_lit_instanced.vsh requires GLSL 3.30 (layout(location) + floatBitsToUint).
        // On pure OpenGL 3.2 Core (GLSL 1.50), skip it gracefully so machines degrade to
        // block_lit_simple instead of aborting mod loading during RegisterShadersEvent.
        org.lwjgl.opengl.GLCapabilities glCaps = null;
        try {
            glCaps = org.lwjgl.opengl.GL.getCapabilities();
        } catch (Throwable ignored) {}
        if (glCaps == null || glCaps.OpenGL33) {
            try {
                event.registerShader(
                    new ShaderInstance(
                        instancedProvider,
                        ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "block_lit_instanced"),
                        blockLitInstancedFormat
                    ),
                    ModShaders::setBlockLitInstancedShader
                );
                MainRegistry.LOGGER.info("Successfully registered block_lit_instanced shader");
            } catch (Throwable t) {
                MainRegistry.LOGGER.warn("block_lit_instanced shader unavailable on this GL driver (falling back to block_lit_simple): {}", t.toString());
            }
        } else {
            MainRegistry.LOGGER.warn("OpenGL < 3.3 detected - skipping GLSL 3.30 block_lit_instanced shader (falling back to block_lit_simple)");
        }

        //? if < 1.21.1 {
        VertexFormat nukeCloudFormat = new VertexFormat(
            ImmutableMap.<String, VertexFormatElement>builder()
                .put("Position", DefaultVertexFormat.ELEMENT_POSITION)
                .put("UV0",      DefaultVertexFormat.ELEMENT_UV0)
                .put("Color",    DefaultVertexFormat.ELEMENT_COLOR)
                .build()
        );
        //?} else {
        /*VertexFormat nukeCloudFormat = VertexFormat.builder()
                .add("Position", com.mojang.blaze3d.vertex.VertexFormatElement.POSITION)
                .add("UV0",      com.mojang.blaze3d.vertex.VertexFormatElement.UV0)
                .add("Color",    com.mojang.blaze3d.vertex.VertexFormatElement.COLOR)
                .build();
        *///?}

        event.registerShader(
            new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "nuke_cloud"),
                nukeCloudFormat
            ),
            ModShaders::setNukeCloudShader
        );
        MainRegistry.LOGGER.info("Successfully registered nuke_cloud shader");

        event.registerShader(
            new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "nuke_add"),
                nukeCloudFormat
            ),
            ModShaders::setNukeAddShader
        );
        MainRegistry.LOGGER.info("Successfully registered nuke_add shader");

        event.registerShader(
            new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "gun_additive"),
                DefaultVertexFormat.NEW_ENTITY
            ),
            ModShaders::setGunAdditiveShader
        );
        MainRegistry.LOGGER.info("Successfully registered gun_additive shader");

        // Vanilla position_color_tex_lightmap clone: NT particle render types
        // (gas flame, cooling tower, ashes) bind OUR instance so the pack's
        // translucent material treatment never replaces the vanilla look.
        event.registerShader(
            new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "nt_color_tex_lightmap"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP
            ),
            ModShaders::setNtColorTexLightmapShader
        );
        MainRegistry.LOGGER.info("Successfully registered nt_color_tex_lightmap shader");

        // Копия DH-глубины в главный z-buffer (окклюзия дальних мешей против LOD).
        event.registerShader(
            new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "dh_depth_blit"),
                DefaultVertexFormat.POSITION
            ),
            ModShaders::setDhDepthBlitShader
        );
        MainRegistry.LOGGER.info("Successfully registered dh_depth_blit shader");
    }
    //?}

    //? if <26.1 {
    private static class LeavesModelWrapper extends BakedModelWrapper<BakedModel> {

        public LeavesModelWrapper(BakedModel originalModel) {
            super(originalModel);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data) {
            GraphicsStatus graphics = Minecraft.getInstance().options.graphicsMode().get();
            if (graphics == GraphicsStatus.FANCY || graphics == GraphicsStatus.FABULOUS) {
                return ChunkRenderTypeSet.of(RenderType.cutoutMipped());
            }
            return ChunkRenderTypeSet.of(RenderType.solid());
        }
    }
    //?}

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ModModelLayers.POWER_ARMOR, PowerArmorEmptyModel::createBodyLayer);
        event.registerLayerDefinition(ModModelLayers.GAS_MASK, com.hbm_m.client.model.GasMaskModels::createGasMask);
        event.registerLayerDefinition(com.hbm_m.client.render.armor.ArmorAccessoryModels.GOGGLES, com.hbm_m.client.render.armor.ArmorAccessoryModels::createGoggles);
        event.registerLayerDefinition(com.hbm_m.client.render.armor.ArmorAccessoryModels.JETPACK, com.hbm_m.client.render.armor.ArmorAccessoryModels::createJetpack);
        event.registerLayerDefinition(ModModelLayers.M65, com.hbm_m.client.model.GasMaskModels::createM65);
    }
}
