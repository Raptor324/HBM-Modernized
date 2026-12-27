package com.hbm_m.client;

import com.hbm_m.client.overlay.DoorAnimationDelayHelper;
import com.hbm_m.client.missile.track.MissileTrackClient;
import com.hbm_m.client.missile.track.MissileTrackWorldRender;
import com.hbm_m.client.render.DoorChunkInvalidationHelper;
import com.hbm_m.client.render.culling.InstancedRenderFrame;
import com.hbm_m.client.render.shader.IrisRenderBatch;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.event.HazardTooltipHandler;
import com.hbm_m.item.ITooltipProvider;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.particle.helper.ParticleEffectClient;

import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTooltipEvent;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import net.minecraftforge.fml.common.Mod;
//?} elif neoforge {
/*import net.neoforged.fml.common.EventBusSubscriber;
*///?}

//? if forge {
@Mod.EventBusSubscriber(modid = RefStrings.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
//?} elif neoforge {
/*@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
*///?}
@SuppressWarnings({"UnstableApiUsage", "removal"})
public class ClientModEvents {

    private static boolean initialized = false;

    public static void init() {
        if (initialized) return;
        initialized = true;

        // Induced radioactivity from a neutron flux gets its own tooltip line; kept as its own
        // handler because - unlike the block below - it must also apply to armour.
        NeutronActivationTooltip.init();

        dev.architectury.event.events.client.ClientLifecycleEvent.CLIENT_LEVEL_LOAD.register(level -> {
            com.hbm_m.client.render.NucleusDispatcherBypass.clearPresence();
        });

        // Версионно-зависимая регистрация тултипов: на 1.20.1 Architectury даёт 3-параметровый
        // callback (stack, lines, flag), на 1.21.1+ — 4-параметровый с Item.TooltipContext.
        // Тело вынесено в handleItemTooltip, чтобы логика не дублировалась.
        //? if < 1.21.1 {
        ClientTooltipEvent.ITEM.register((stack, lines, flag) ->
                handleItemTooltip(stack, Minecraft.getInstance().level, lines, flag));
        //?} else {
        /*ClientTooltipEvent.ITEM.register((stack, lines, context, flag) ->
                handleItemTooltip(stack, context.level(), lines, flag));
        *///?}

        // ModEventHandlerClient.onClientTick (START): Aschezaehler der Digamma-Asche abbauen
        if ("true".equalsIgnoreCase(System.getenv("HBM_RESOURCE_SMOKE"))) {
            long deadline = System.nanoTime() + 180_000_000_000L;
            int[] titleTicks = {0};
            ClientTickEvent.CLIENT_POST.register(client -> {
                if (!(client.screen instanceof net.minecraft.client.gui.screens.TitleScreen)) titleTicks[0] = 0;
                else titleTicks[0]++;
                if (titleTicks[0] == 100) {
                    var path = ResourceLocation.tryParse("hbm_m:lang/en_us.json");
                    if (client.getResourceManager().getResource(path).isEmpty()) {
                        throw new IllegalStateException("Missing HBM language resource");
                    }
                    com.mojang.logging.LogUtils.getLogger().info("HBM resource smoke passed at title screen");
                    client.stop();
                } else if (System.nanoTime() > deadline) {
                    throw new IllegalStateException("Resource smoke timed out before title screen: " + client.screen);
                }
            });
        }
        ClientTickEvent.CLIENT_PRE.register(client -> {
            com.hbm_m.client.render.debug.NucleusRenderProfiler.onClientTickStart();
            if (client.level != null && client.player != null) com.hbm_m.block.generic.BlockAshes.clientTick();
        });

        ClientTickEvent.CLIENT_POST.register(client -> {
            if (client.getSingleplayerServer() == null) com.hbm_m.client.render.CraterGpu.tick(false);
            try {
                // Порт onClientTickLast (1.7.10): Leitstern-Raycast alle 200 мс, только Обызвездный мир.
                if (client.level != null && client.level.dimension() == Level.OVERWORLD) {
                    com.hbm_m.client.render.world.RenderNTMSkybox.updateLodeStar(client, client.level);
                }
                com.hbm_m.client.overlay.OverlayInfoToast.tick();
                // Порт ModEventHandlerClient:919 (1.7.10): метка в статус-стеке (ID_FILTER),
                // обновляемая каждый тик, пока надета маска без фильтра.
                if (client.player != null && com.hbm_m.util.ArmorUtil.isWearingEmptyMask(client.player)) {
                    com.hbm_m.client.overlay.OverlayInfoToast.show(
                            Component.translatable("hud.hbm_m.mask.noFilter").withStyle(ChatFormatting.RED),
                            20, com.hbm_m.client.overlay.OverlayInfoToast.ID_FILTER,
                            com.hbm_m.client.overlay.OverlayInfoToast.rgbFromFormatting(ChatFormatting.RED));
                }
                DoorAnimationDelayHelper.processQueue();
                DoorChunkInvalidationHelper.processPendingInvalidations();
                ShaderCompatibilityDetector.processPendingChunkInvalidation();
                com.hbm_m.client.stress.NucleusStressManager.clientTick(client);
                ClientRenderHandler.onClientTickEnd();
                if (client.player != null) {
                    ParticleEffectClient.tickRadiationAura(client.player);
                }
                DuckKeyHandler.tick(client);
            } finally {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.onClientTickEnd();
            }
        });
    }

    /**
     * Центральный обработчик предметных тултипов. Вызывается из версионно-зависимой
     * регистрации {@code ClientTooltipEvent.ITEM} (см. {@link #init()}).
     *
     * <p>Сначала делегирует в {@link ITooltipProvider} — версионно-независимый механизм
     * тултипов предмета (замена переопределению {@code Item.appendHoverText}). Затем,
     * для не-брони, добавляет hazard-тултипы и список тегов.
     */
    private static void handleItemTooltip(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        if (stack.isEmpty()) return;

        // Completion status
        com.hbm_m.util.CompletionStatus status = com.hbm_m.util.CompletionTracker.getStatus(
                BuiltInRegistries.ITEM.getKey(stack.getItem()));
        if (status != null) {
            lines.add(status.getTooltip());
        }

        if (stack.is(com.hbm_m.block.ModBlocks.BRDM_WRECK.get().asItem())) {
            lines.add(Component.translatable("tooltip.hbm_m.brdm_wreck")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (com.hbm_m.compat.sbw.SbwCompat.isLoaded() && "superbwarfare".equals(itemId.getNamespace())
                    && ("container".equals(itemId.getPath()) || "small_container".equals(itemId.getPath()))) {
                net.minecraft.nbt.CompoundTag beTag = com.hbm_m.platform.BlockEntityItemData.read(stack);
                if (beTag != null && "hbm_m:brdm_2".equals(beTag.getString("EntityType"))) {
                    lines.add(Component.translatable("tooltip.hbm_m.brdm2.nbc_1")
                            .withStyle(net.minecraft.ChatFormatting.GREEN));
                    lines.add(Component.translatable("tooltip.hbm_m.brdm2.nbc_2")
                            .withStyle(net.minecraft.ChatFormatting.GOLD));
                    if (beTag.contains("Entity", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                        net.minecraft.nbt.CompoundTag entityTag = beTag.getCompound("Entity");
                        if (entityTag.contains("BrdmFuelAmount")) {
                            int fuelAmt = entityTag.getInt("BrdmFuelAmount");
                            String fluidId = entityTag.getString("BrdmFuelFluid");
                            ResourceLocation rl = fluidId.isEmpty() ? null : ResourceLocation.tryParse(fluidId);
                            net.minecraft.world.level.material.Fluid f = rl != null
                                    ? BuiltInRegistries.FLUID.get(rl)
                                    : net.minecraft.world.level.material.Fluids.EMPTY;
                            if (fuelAmt > 0 && f != net.minecraft.world.level.material.Fluids.EMPTY) {
                                Component fName = com.hbm_m.inventory.fluid.FluidType.forFluid(f).getLocalizedName();
                                lines.add(Component.translatable("tooltip.hbm_m.brdm2.fuel", fName, fuelAmt, 16000)
                                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
                            } else {
                                lines.add(Component.translatable("hud.hbm_m.brdm.no_fuel")
                                        .withStyle(net.minecraft.ChatFormatting.RED));
                            }
                        }
                    }
                    if (Screen.hasShiftDown()) {
                        List<Component> shiftLines = java.util.List.of(
                                Component.translatable("tooltip.hbm_m.brdm2.shift_1")
                                        .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC),
                                Component.translatable("tooltip.hbm_m.brdm2.shift_2")
                                        .withStyle(net.minecraft.ChatFormatting.DARK_GRAY),
                                Component.translatable("tooltip.hbm_m.brdm2.shift_3")
                                        .withStyle(net.minecraft.ChatFormatting.YELLOW),
                                Component.empty(),
                                Component.translatableWithFallback("info.hbm_m.mod_id", "NTM Modernized")
                                        .withStyle(net.minecraft.ChatFormatting.ITALIC, net.minecraft.ChatFormatting.AQUA)
                        );
                        int promptIdx = -1;
                        for (int i = 0; i < lines.size(); i++) {
                            if (lines.get(i).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                                    && "des.superbwarfare.container.info".equals(tc.getKey())) {
                                promptIdx = i;
                                break;
                            }
                        }
                        if (promptIdx >= 0) {
                            lines.remove(promptIdx);
                            lines.addAll(promptIdx, shiftLines);
                        } else {
                            lines.addAll(Math.min(1, lines.size()), shiftLines);
                        }
                    }
                }
            }
        }

        // Версионно-независимые предметные тултипы.
        if (stack.getItem() instanceof ITooltipProvider provider) {
            provider.appendHbmTooltip(stack, level, lines, flag);
        }

        // Original ItemBlockLore / ItemBlockBlastInfo / BlockMassStorage.addInformation
        com.hbm_m.item.block.ItemBlockLore.appendTooltip(stack, lines);

        // Hazard-тултипы и теги не применяются к броне (у неё свой обработчик).
        if (stack.getItem() instanceof ArmorItem) {
            return;
        }

        HazardTooltipHandler.appendHazardTooltips(stack, Minecraft.getInstance().player, lines);

        // Original ClientConfig.ITEM_TOOLTIP_SHOW_OREDICT (Ore-Dictionary -> Tags)
        boolean hasTags = com.hbm_m.config.ClientConfig.itemTooltipShowOredict && stack.getTags().findAny().isPresent();
        if (hasTags) {
            if (Screen.hasShiftDown()) {
                lines.add(Component.empty());
                lines.add(Component.translatable("tooltip.hbm_m.tags").withStyle(ChatFormatting.GRAY));
                stack.getTags()
                        .map(TagKey::location)
                        .sorted(ResourceLocation::compareTo)
                        .forEach(location -> {
                            lines.add(
                                    Component.literal("  - " + location.toString())
                                            .withStyle(ChatFormatting.DARK_GRAY)
                            );
                        });
            } else {
                lines.add(
                        Component.translatable("tooltip.hbm_m.hold_shift_for_details")
                                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                );
            }
        }

        /// CUSTOM NUKE /// (Original ClientConfig.ITEM_TOOLTIP_SHOW_CUSTOM_NUKE, TileEntityNukeCustom.entries)
        if (com.hbm_m.config.ClientConfig.itemTooltipShowCustomNuke) {
            com.hbm_m.explosion.CustomNukeExplosion.CustomNukeEntry entry = com.hbm_m.explosion.CustomNukeExplosion.entries().get(stack.getItem());

            if (entry != null) {

                if (!lines.isEmpty())
                    lines.add(Component.empty());

                // entry.type() is EnumBombType: on 1.21.1 TranslatableContents rejects
                // non-whitelisted args (only Component/Number/Boolean/String) and throws
                // (crash on hover). toString() = display name, identical rendering on both targets.
                ChatFormatting stageColor = entry.type() == com.hbm_m.explosion.CustomNukeExplosion.EnumBombType.FREAKY
                        ? ChatFormatting.GREEN : ChatFormatting.GOLD;

                if (entry.entry() == com.hbm_m.explosion.CustomNukeExplosion.EnumEntryType.ADD)
                    lines.add(Component.translatable("tooltip.hbm_m.custom_nuke.add", entry.value(), entry.type().toString()).withStyle(stageColor));

                if (entry.entry() == com.hbm_m.explosion.CustomNukeExplosion.EnumEntryType.MULT)
                    lines.add(Component.translatable("tooltip.hbm_m.custom_nuke.mult", entry.value(), entry.type().toString()).withStyle(stageColor));
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        // KHR_debug-колбэк (первый кадр, render thread): ловит сообщения драйвера
        // о битом GL-состоянии в момент проблемного вызова. Диагностика
        // «чёрного экрана» трек-рендера — см. GlDebugProbe.
        com.hbm_m.client.render.GlDebugProbe.enableOnce();
        // РЕГРЕССИЯ СТОП: ПРЕДОТВРАЩЕНИЕ УТЕЧКИ SHADOW PASS:
        // Если в системе остался активен батч теней, но сам проход теней уже завершен (мы в основном кадре),
        // немедленно закрываем его. Это восстановит оригинальный VAO, фазу Iris и очистит шейдер до того,
        // как начнется отрисовка неба, ландшафта, энтити, обводки блоков и руки игрока.
        if (IrisRenderBatch.isActive()) {
            var activeBatch = IrisRenderBatch.active();
            if (activeBatch.isShadowPass() && !ShaderCompatibilityDetector.isRenderingShadowPass()) {
                IrisRenderBatch.closePersistentIfActive();
            }
        }

        // ВАТЧДОГ program-desync (Oculus без пака): если RS-шейдер числится, а
        // фактическая GL-программа = 0 (сырой сброс), сбросить кеш — иначе ваниль
        // пропустит честный бинд и кадр перестанет перерисовываться до появления
        // любого другого честного apply (симптом «чёрный экран после смерти ракеты,
        // лечится только появлением машин»). Вызывается на КАЖДОЙ стадии кадра.
        com.hbm_m.client.render.shader.ShaderBindResync.enforceGlProgramConsistency();
        // ВОССТАНОВЛЕНИЕ ТЕКСТУРНЫХ ЮНИТОВ: px.pad.* показала, что к фазе BER
        // физические units=[0/0/0] при «живом» кеше — ванильные дро но-опятся и
        // рисуют чёрное до первого block_lit (пусковая лечит кадр). Первое наше
        // событие в кадре — AFTER_SKY: восстанавливаем троицу до энтити/BER.
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            long profT0 = com.hbm_m.client.render.debug.NucleusRenderProfiler.isRecording() ? System.nanoTime() : 0L;
            com.hbm_m.client.render.shader.ShaderBindResync.restoreVanillaTextureBindings();
            // Original RenderNTMSkyboxChainloader / RenderNTMSkyboxImpact: Zusaetze direkt nach dem Himmel
            com.hbm_m.client.render.world.RenderNTMSkybox.renderAfterSky(event.getPoseStack(),
                    com.hbm_m.platform.RenderHooks.getPartialTickRaw());
            MissileTrackClient.beginRenderFrame();
            com.hbm_m.client.render.entity.NucleusEntityPartVbo.beginEntities();
            com.hbm_m.client.render.implementations.RebarRenderer.beginFrame();
            logShadowBerDiagnostics();
            if (profT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainAfterSkyUs((System.nanoTime() - profT0) / 1000L);
            }
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            // Diagram capture pass (Simulated): the deferred Nucleus pipeline is
            // fully disengaged there - no frame-basis stamping, no frame
            // bookkeeping, no instanced collect; the vanilla BER + immediate
            // per-part path serves the capture (see DiagramRenderCompat).
            // Early return is safe: the stage ifs below cannot match this event.
            if (com.hbm_m.compat.simulated.DiagramRenderCompat.isRenderingDiagram()) {
                return;
            }
            ModClothConfig cfg = ModClothConfig.get();
            Minecraft mc = Minecraft.getInstance();
            com.hbm_m.client.render.entity.NucleusEntityPartVbo.finishEntities();
            // Level pose basis (R_cam*bob on 1.20.1): records are built bob-stripped,
            // the bob is re-applied at draw time via FrameViewState.viewMatrix() -
            // without this the roster asserts / bake memcmp freeze records at a
            // stale bob phase and animated parts float while walking.
            com.hbm_m.client.render.FrameViewState.noteFrameBasis(event.getPoseStack().last().pose());
            var cameraPos = mc.gameRenderer.getMainCamera().getPosition();
            var frustum = cfg.getEffectiveOcclusionCullingMode() == ModClothConfig.OcclusionCullingMode.CPU
                    ? event.getFrustum() : null;
            boolean prof = com.hbm_m.client.render.debug.NucleusRenderProfiler.isRecording();
            long profBeforeBeT0 = prof ? System.nanoTime() : 0L;
            // Match the live projection used by buffered BER overlays, including
            // view bob and any shader-pack projection adjustments.
            InstancedRenderFrame.onBeforeBlockEntities(
                    com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix(), cameraPos, frustum);
            if (profBeforeBeT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainBeforeBeUs((System.nanoTime() - profBeforeBeT0) / 1000L);
            }

            // Байпас диспетчера: машины Nucleus рисуются плоским обходом ЗДЕСЬ
            // (до обхода BE), диспетчер их потом только отменяет. poseStack
            // события = базис диспетчера (R_cam без трансляции, 1.20.1).
            long profCollectT0 = prof ? System.nanoTime() : 0L;
            com.hbm_m.client.render.NucleusDispatcherBypass.collectMain(
                    event.getPoseStack(), mc.renderBuffers().bufferSource(),
                    com.hbm_m.platform.RenderHooks.getPartialTick(),
                    event.getFrustum());
            if (profCollectT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainCollectUs((System.nanoTime() - profCollectT0) / 1000L);
            }

            // РЕГРЕССИЯ-СТОП (двойная отрисовка): меши ракет рисуются ТОЛЬКО
            // в EngineHandler на AFTER_WEATHER (renderFiltered) — единый
            // painter-порядок far->near с NT-частицами для обоих случаев
            // (DH активен / нет). Второй проход здесь давал фантомную копию
            // под другой проекцией и удвоенные draw/GL-ошибки.
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            Minecraft mc = Minecraft.getInstance();
            var cameraPos = mc.gameRenderer.getMainCamera().getPosition();
            ClientRenderHandler.onRenderWorldLate(
                    mc.renderBuffers().bufferSource(),
                    event.getPoseStack(),
                    cameraPos);
            // Retained instanced/MDI flush is main-pass-only: a diagram pass bound
            // to its own FBO with an ortho projection must neither consume the main
            // batch nor present records collected during the capture (none survive
            // - collect is gated off for that pass).
            if (!com.hbm_m.compat.simulated.DiagramRenderCompat.isRenderingDiagram()) {
                long profPresentT0 = com.hbm_m.client.render.debug.NucleusRenderProfiler.isRecording() ? System.nanoTime() : 0L;
                InstancedRenderFrame.presentAfterBlockEntities(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix(), cameraPos);
                if (profPresentT0 != 0L) {
                    com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainPresentTotalUs((System.nanoTime() - profPresentT0) / 1000L);
                }
            }
            com.hbm_m.client.RebarPlacerPreview.render(event.getPoseStack(), cameraPos);
            return;
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (!com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()) {
                com.hbm_m.client.render.shader.PackAdditiveQueue.drainAndClear();
            }
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            long profAfterLevelT0 = com.hbm_m.client.render.debug.NucleusRenderProfiler.isRecording() ? System.nanoTime() : 0L;
            com.hbm_m.client.render.shader.ShaderBindResync.forceIrisDepthColorEnabled();
            InstancedRenderFrame.onRenderSliceEnd();
            com.hbm_m.client.compat.dh.DhClientState.onAfterLevel();
            if (net.minecraft.client.Minecraft.getInstance().getSingleplayerServer() != null
                    && !ShaderCompatibilityDetector.isRenderingShadowPass()) {
                com.hbm_m.client.render.CraterGpu.tick(true);
            }
            if (profAfterLevelT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainAfterLevelUs((System.nanoTime() - profAfterLevelT0) / 1000L);
            }
        }
    }

    //? if forge {
    /**
     * Original GuiScreen.drawHoveringText: alle Zeilen ausser dem Namen bekommen "§7" - Zeilen ohne eigenen
     * Farbcode sind grau. Laeuft zuletzt (LOWEST), damit alle Tooltip-Quellen (appendHoverText, ITooltipProvider,
     * PersistentInfoTooltips, Hazard ...) erfasst sind; nur Gegenstaende dieses Mods.
     */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onItemTooltipLegacyGray(net.minecraftforge.event.entity.player.ItemTooltipEvent event) {
        if (com.hbm_m.util.TooltipUtil.isHbmStack(event.getItemStack())) {
            com.hbm_m.util.TooltipUtil.applyLegacyGray(event.getToolTip());
        }
    }

    @SubscribeEvent
    public static void onTooltipColor(net.minecraftforge.client.event.RenderTooltipEvent.Color event) {
        int[] border = com.hbm_m.inventory.gui.element.GUIElements.ACTIVE_TOOLTIP_BORDER.get();
        if (border != null) {
            event.setBorderStart(border[0]);
            event.setBorderEnd(border[1]);
        }
    }
    //?} elif neoforge {
    /*@SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onItemTooltipLegacyGray(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        if (com.hbm_m.util.TooltipUtil.isHbmStack(event.getItemStack())) {
            com.hbm_m.util.TooltipUtil.applyLegacyGray(event.getToolTip());
        }
    }

    @SubscribeEvent
    public static void onTooltipColor(net.neoforged.neoforge.client.event.RenderTooltipEvent.Color event) {
        int[] border = com.hbm_m.inventory.gui.element.GUIElements.ACTIVE_TOOLTIP_BORDER.get();
        if (border != null) {
            event.setBorderStart(border[0]);
            event.setBorderEnd(border[1]);
        }
    }
    *///?}

    //? if forge {
    @SubscribeEvent
    public static void onRenderGuiPre(net.minecraftforge.client.event.RenderGuiEvent.Pre event) {
        // Виньетка использует multiply-блендинг (ZERO/ONE_MINUS_SRC_COLOR) и
        // молча ломается при расхождении кеша факторов блендинга с физикой
        // (GlStateManager._blendFuncSeparate но-опятся при «совпадении»).
        // Форсируем честный блендинг ДО Gui.render.
        com.hbm_m.client.render.shader.ShaderBindResync.forceHonestBlendState();
    }

    /** Прицельный HUD блоков {@link com.hbm_m.interfaces.ILookOverlay} (ориг. TooltipHandler). */
    @SubscribeEvent
    public static void onBlockLookOverlay(net.minecraftforge.client.event.RenderGuiEvent.Pre event) {
        com.hbm_m.client.overlay.BlockLookOverlayHud.render(event.getGuiGraphics());
    }

    /** Секция движка рендера Nucleus на F3-экране (левая панель). */
    @SubscribeEvent
    public static void onNucleusDebugText(net.minecraftforge.client.event.CustomizeGuiOverlayEvent.DebugText event) {
        if (!com.hbm_m.platform.RenderHooks.isDebugScreenVisible()) {
            return;
        }
        com.hbm_m.client.render.NucleusDebug.appendDebugLines(event.getLeft());
    }
    //?} elif neoforge {
    /*@SubscribeEvent
    public static void onRenderGuiPre(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre event) {
        // Виньетка использует multiply-блендинг (ZERO/ONE_MINUS_SRC_COLOR) и
        // молча ломается при расхождении кеша факторов блендинга с физикой
        // (GlStateManager._blendFuncSeparate но-опятся при «совпадении»).
        // Форсируем честный блендинг ДО Gui.render.
        com.hbm_m.client.render.shader.ShaderBindResync.forceHonestBlendState();
    }

    @SubscribeEvent
    public static void onBlockLookOverlay(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre event) {
        // Паритет с Forge: прицельный HUD блоков ILookOverlay (раньше был только на 1.20.1).
        com.hbm_m.client.overlay.BlockLookOverlayHud.render(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onNucleusDebugText(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.DebugText event) {
        if (!com.hbm_m.platform.RenderHooks.isDebugScreenVisible()) {
            return;
        }
        com.hbm_m.client.render.NucleusDebug.appendDebugLines(event.getLeft());
    }
    *///?}

    /**
     * Instanced flush — только {@link com.hbm_m.client.render.culling.InstancedRenderFrame#presentAfterBlockEntities}
     * на {@code AFTER_BLOCK_ENTITIES}. {@code RenderTickEvent.END} / отложенный flush → белые модели.
     */

    // ── Диагностика shadow pass (1.21.1: машины не отбрасывают теней) ──
    /** Предыдущее значение счётчика; логируем только первое значение и смены 0↔N. */
    private static int lastLoggedShadowBerCount = -2;

    private static void logShadowBerDiagnostics() {
        if (!ShaderCompatibilityDetector.isExternalShaderActive()) {
            return;
        }
        int count = com.hbm_m.client.render.AbstractPartBasedRenderer.drainShadowBerInvocations();
        boolean zero = count == 0;
        boolean wasZero = lastLoggedShadowBerCount == 0;
        if (lastLoggedShadowBerCount == -2 || zero != wasZero) {
            com.hbm_m.main.MainRegistry.LOGGER.info(
                    "[HBM] Iris shadow pass: {} block-entity renderer invocations last frame{}",
                    count,
                    zero ? " - BERs are NOT called in the shadow pass (empty shadow BE list / terrain-mod interop), shadows impossible"
                         : " - shadow draw path active");
            lastLoggedShadowBerCount = count;
        }
    }

    //? if forge {
    @SubscribeEvent
    public static void onClientLevelUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel) {
            com.hbm_m.client.render.NucleusDispatcherBypass.clearPresence();
        }
    }
    //?} elif neoforge {
    /*@SubscribeEvent
    public static void onClientLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel) {
            com.hbm_m.client.render.NucleusDispatcherBypass.clearPresence();
        }
    }
    *///?}

    private static boolean brdmPlayerScaled = false;

    private static boolean isWearingPowerArmor(net.minecraft.world.entity.player.Player player) {
        for (net.minecraft.world.item.ItemStack stack : player.getArmorSlots()) {
            if (!stack.isEmpty() && stack.getItem() instanceof com.hbm_m.powerarmor.ModArmorFSB) {
                return true;
            }
        }
        return false;
    }

    private static void applyBrdmPlayerPose(net.minecraft.world.entity.player.Player player,
                                            com.mojang.blaze3d.vertex.PoseStack ps,
                                            float partialTicks) {
        net.minecraft.world.entity.Entity vehicle = player.getVehicle();
        double offX = 0.0D;
        double offZ = 0.0D;
        boolean powerArmor = isWearingPowerArmor(player);
        float scale = 0.78F;
        double liftY = 0.24D;
        if (vehicle != null) {
            double dx = vehicle.getX() - player.getX();
            double dz = vehicle.getZ() - player.getZ();
            float rad = (float) Math.toRadians(vehicle.getYRot());
            double fwdX = -Math.sin(rad);
            double fwdZ = Math.cos(rad);
            double rightX = Math.cos(rad);
            double rightZ = Math.sin(rad);
            double sideSign = Math.signum(dx * rightX + dz * rightZ);
            double inward = powerArmor ? 0.14D : 0.12D;
            double back = powerArmor ? 0.20D : 0.22D;
            offX = rightX * sideSign * inward - fwdX * back;
            offZ = rightZ * sideSign * inward - fwdZ * back;
        }
        ps.pushPose();
        if (vehicle != null) {
            com.hbm_m.compat.sbw.SbwCompat.applyBrdmPassengerPoseTransform(vehicle, player, partialTicks, ps);
        }
        ps.translate(offX, liftY, offZ);
        ps.scale(scale, scale, scale);
        brdmPlayerScaled = true;
    }

    private static boolean isSbwVehicleSightOverlay(ResourceLocation id) {
        if (id == null || !"superbwarfare".equals(id.getNamespace())) {
            return false;
        }
        String path = id.getPath();
        return path.endsWith("vehicle_crosshair")
                || path.endsWith("vehicle_main_weapon_hud");
    }

    //? if forge {
    private static boolean jetpackPlayerRotated = false;

    @SubscribeEvent
    public static void onRenderPlayerPre(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        if (!event.isCanceled() && com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(event.getEntity())) {
            applyBrdmPlayerPose(event.getEntity(), event.getPoseStack(), event.getPartialTick());
        }
        if (!event.isCanceled()) {
            var props = com.hbm_m.extprop.HbmPlayerProps.getData(event.getEntity());
            if (props.wasFlying && props.lastJetpackMode != null) {
                event.getPoseStack().pushPose();
                props.lastJetpackMode.flightModel.handleRotationRendering(event.getEntity(), event.getPoseStack(), event.getPartialTick());
                jetpackPlayerRotated = true;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        if (jetpackPlayerRotated) {
            event.getPoseStack().popPose();
            jetpackPlayerRotated = false;
        }
        if (brdmPlayerScaled) {
            event.getPoseStack().popPose();
            brdmPlayerScaled = false;
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST, receiveCanceled = true)
    public static void onRenderGuiOverlayHotbar(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
        if (com.hbm_m.client.overlay.FilmingMode.isActive()) {
            return;
        }
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || !com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(mc.player)
                || com.hbm_m.client.compat.sbw.Brdm2ClientHelper.isLocalAimActive()) {
            return;
        }
        if (event.getOverlay() == net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.type()) {
            event.setCanceled(false);
        } else if (isSbwVehicleSightOverlay(event.getOverlay().id())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(
            //? if forge {
            net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event
            //?} elif neoforge {
            /*net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event
            *///?}
    ) {
        float roll = com.hbm_m.compat.sbw.SbwCompat.getBrdmCameraRoll((float) event.getPartialTick());
        if (Math.abs(roll) > 0.001F) {
            event.setRoll(event.getRoll() + roll);
        }
    }
    //?} elif neoforge && <26.1 {
    /*private static boolean jetpackPlayerRotated = false;

    @SubscribeEvent
    public static void onRenderPlayerPre(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        if (!event.isCanceled() && com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(event.getEntity())) {
            applyBrdmPlayerPose(event.getEntity(), event.getPoseStack(), event.getPartialTick());
        }
        if (!event.isCanceled()) {
            var props = com.hbm_m.extprop.HbmPlayerProps.getData(event.getEntity());
            if (props.wasFlying && props.lastJetpackMode != null) {
                event.getPoseStack().pushPose();
                props.lastJetpackMode.flightModel.handleRotationRendering(event.getEntity(), event.getPoseStack(), event.getPartialTick());
                jetpackPlayerRotated = true;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(net.neoforged.neoforge.client.event.RenderPlayerEvent.Post event) {
        if (jetpackPlayerRotated) {
            event.getPoseStack().popPose();
            jetpackPlayerRotated = false;
        }
        if (brdmPlayerScaled) {
            event.getPoseStack().popPose();
            brdmPlayerScaled = false;
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST, receiveCanceled = true)
    public static void onRenderGuiLayerHotbar(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (com.hbm_m.client.overlay.FilmingMode.isActive()) {
            return;
        }
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || !com.hbm_m.compat.sbw.SbwCompat.isRidingBrdm(mc.player)
                || com.hbm_m.client.compat.sbw.Brdm2ClientHelper.isLocalAimActive()) {
            return;
        }
        if (event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR)) {
            event.setCanceled(false);
        } else if (isSbwVehicleSightOverlay(event.getName())) {
            event.setCanceled(true);
        }
    }
    *///?}
}
