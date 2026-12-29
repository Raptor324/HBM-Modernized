package com.hbm_m.platform.legacy.client.dev;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Entwickler-Prüfung auf 26.x, nur mit {@code HBM_CONTENT_CHECK}. Öffnet die Welt "hbm_bench".
 *
 * <p>{@code items}: zeichnet alle Items der Mod-Tabs und der Registry seitenweise als Raster vor einfarbigem Grund und
 * legt je Seite ein Bild ab; {@code logs/content_items.tsv} nennt zu jedem Feld das Item. Ein leeres Feld im Bild ist
 * ein unsichtbares Item.
 *
 * <p>{@code guis}: setzt jeden Block mit Bedienung einzeln vor den Spieler, macht einen echten Rechtsklick und hält fest,
 * welcher Bildschirm aufgeht oder ob der Spieler aus der Welt fliegt. {@code nutzen}: dasselbe mit jedem Item, das eine
 * eigene Rechtsklick-Funktion hat (Klick in die Luft).
 */
public final class ContentCheck {

    private static final String MODE = System.getenv("HBM_CONTENT_CHECK");
    private static final String LABEL = System.getenv().getOrDefault("HBM_NUCLEUS_BENCH_LABEL", "check");
    /** Nur Ids, die diesen Text enthalten. */
    private static final String FILTER = System.getenv().getOrDefault("HBM_CONTENT_FILTER", "");
    private static final int FROM = Integer.parseInt(System.getenv().getOrDefault("HBM_CONTENT_FROM", "0"));
    private static final int COLUMNS = 24, ROWS = 14, CELL = 18;
    private static final int BACKGROUND = 0xFF3C3C5A;
    /** Ticks bis zum Klick; frisch gesetzte Mehrblock-Maschinen schlucken ihn sonst ({@code MultiblockClickGuard}). */
    private static final int CLICK = 26;
    private static final net.minecraft.core.BlockPos PLACE = new net.minecraft.core.BlockPos(0, 190, 3);

    private enum Phase { TITLE, LOADING, SETTLE, RUN, DONE }

    private record Entry(String tab, ItemStack stack) {}

    private static Phase phase = Phase.TITLE;
    private static int ticks;
    private static final List<Entry> items = new ArrayList<>();
    private static final List<Block> blocks = new ArrayList<>();
    private static final List<Item> usables = new ArrayList<>();
    private static int index = FROM;
    private static int opened, silent, kicked;
    private static volatile String click = "-", serverMenu = "-";

    private ContentCheck() {}

    public static boolean enabled() {
        return MODE != null && !MODE.isBlank();
    }

    public static void tick(Minecraft mc) {
        if (phase == Phase.DONE) return;
        ticks++;
        if (phase.ordinal() > Phase.LOADING.ordinal() && mc.level == null) {
            // Rauswurf: merken und mit dem nächsten Block weitermachen.
            kicked++;
            log("RAUSWURF " + (index < blocks.size() ? id(blocks.get(index)) : index < usables.size() ? usables.get(index) : "?"));
            index++;
            mc.gui.setScreen(new TitleScreen());
            next(Phase.TITLE);
            return;
        }
        if (mc.player != null && phase.ordinal() > Phase.LOADING.ordinal()) {
            mc.player.getAbilities().flying = true;
            mc.player.setDeltaMovement(Vec3.ZERO);
            mc.player.setPos(0.5D, 190.0D, 0.5D);
            mc.player.setYRot(0.0F);
            mc.player.setXRot(20.0F);
        }
        switch (phase) {
            case TITLE -> {
                if (ticks > 40 && mc.gui.screen() instanceof net.neoforged.neoforge.client.gui.LoadingErrorScreen warnings) {
                    warnings.onClose();
                    if (mc.gui.screen() == warnings) mc.gui.setScreen(new TitleScreen());
                }
                if (mc.level == null && ticks > 40 && mc.gui.screen() instanceof TitleScreen) {
                    mc.options.pauseOnLostFocus = false;
                    mc.createWorldOpenFlows().openWorld("hbm_bench", () -> {});
                    next(Phase.LOADING);
                }
            }
            case LOADING -> {
                if (mc.player != null && mc.level != null && mc.gui.screen() == null) {
                    onServer(mc, sp -> {
                        sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                        sp.getInventory().clearContent();
                        sp.getAbilities().flying = true;
                        sp.onUpdateAbilities();
                        sp.teleportTo(0.5D, 190.0D, 0.5D);
                    });
                    next(Phase.SETTLE);
                }
            }
            case SETTLE -> {
                if (ticks < 60) return;
                if (MODE.equals("items")) {
                    if (items.isEmpty()) collectItems(mc);
                } else if (MODE.equals("nutzen")) {
                    if (usables.isEmpty()) collectUsables();
                } else if (blocks.isEmpty()) {
                    collectBlocks();
                }
                next(Phase.RUN);
            }
            case RUN -> {
                if (MODE.equals("items")) itemsTick(mc);
                else if (MODE.equals("nutzen")) usablesTick(mc);
                else guisTick(mc);
            }
            default -> {}
        }
    }

    // -- Items -----------------------------------------------------------------------------

    private static void collectItems(Minecraft mc) {
        for (Item control : new Item[] {Items.STONE, Items.DIAMOND, Items.CHEST, Items.SHIELD}) add("vanilla", new ItemStack(control));
        CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
        java.util.Set<Item> seen = new java.util.HashSet<>();
        BuiltInRegistries.CREATIVE_MODE_TAB.entrySet().forEach(e -> {
            if (!e.getKey().identifier().getNamespace().equals(RefStrings.MODID)) return;
            for (ItemStack stack : e.getValue().getDisplayItems()) {
                add(e.getKey().identifier().getPath(), stack.copy());
                seen.add(stack.getItem());
            }
        });
        for (Item item : BuiltInRegistries.ITEM) {
            if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(RefStrings.MODID) && !seen.contains(item)) {
                add("-", new ItemStack(item));
            }
        }
        StringBuilder out = new StringBuilder("nr\tseite\tspalte\tzeile\ttab\tid\trenderer\n");
        int page = COLUMNS * ROWS;
        for (int i = 0; i < items.size(); i++) {
            Entry e = items.get(i);
            out.append(i).append('\t').append(i / page).append('\t').append(i % page % COLUMNS).append('\t')
                    .append(i % page / COLUMNS).append('\t').append(e.tab()).append('\t')
                    .append(BuiltInRegistries.ITEM.getKey(e.stack().getItem())).append('\t').append(rendererOf(e.stack().getItem())).append('\n');
        }
        write(mc, "content_items_" + LABEL + ".tsv", out);
        log("Items: " + items.size());
    }

    /** Alter Item-Renderer (BEWLR) des Items; seine Item-Definition muss dann auf {@code hbm_m:legacy_bewlr} zeigen. */
    private static String rendererOf(Item item) {
        try {
            var renderer = com.hbm_m.platform.legacy.client.item.LegacyItemRenderers.rendererFor(item);
            return renderer == null ? "-" : renderer.getClass().getSimpleName();
        } catch (RuntimeException e) {
            return "FEHLER " + e;
        }
    }

    private static void add(String tab, ItemStack stack) {
        if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains(FILTER)) items.add(new Entry(tab, stack));
    }

    private static void itemsTick(Minecraft mc) {
        int pages = (items.size() + COLUMNS * ROWS - 1) / (COLUMNS * ROWS);
        if (index >= pages) {
            finish(mc, "Items fertig: " + pages + " Seiten");
            return;
        }
        if (ticks == 1) {
            mc.gui.setScreen(new Grid(index));
        } else if (ticks == 24) {
            shot(mc, "items_" + LABEL + "_" + String.format("%02d", index) + ".png");
        } else if (ticks == 28) {
            index++;
            next(Phase.RUN);
        }
    }

    private static final class Grid extends Screen {
        private final int page;

        Grid(int page) {
            super(Component.literal("Items " + page));
            this.page = page;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            g.fill(0, 0, this.width, this.height, BACKGROUND);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            int first = this.page * COLUMNS * ROWS;
            for (int i = 0; i < COLUMNS * ROWS && first + i < items.size(); i++) {
                g.item(items.get(first + i).stack(), 1 + i % COLUMNS * CELL, 1 + i / COLUMNS * CELL);
            }
        }
    }

    // -- GUIs ------------------------------------------------------------------------------

    private static void collectBlocks() {
        for (Block block : BuiltInRegistries.BLOCK) {
            String id = id(block);
            if (id.startsWith(RefStrings.MODID + ":") && id.contains(FILTER) && usable(block)) blocks.add(block);
        }
        log("Blöcke mit Bedienung: " + blocks.size());
    }

    private static void collectUsables() {
        for (Item item : BuiltInRegistries.ITEM) {
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (id.startsWith(RefStrings.MODID + ":") && id.contains(FILTER) && usable(item)) usables.add(item);
        }
        log("Items mit Rechtsklick: " + usables.size());
    }

    private static void usablesTick(Minecraft mc) {
        if (index >= usables.size()) {
            finish(mc, "Items fertig: " + usables.size() + ", " + opened + " mit GUI, " + silent + " ohne, " + kicked + " Rauswürfe");
            return;
        }
        Item item = usables.get(index);
        if (ticks == 1) {
            onServer(mc, sp -> sp.getInventory().setItem(sp.getInventory().getSelectedSlot(), new ItemStack(item)));
        } else if (ticks == 4) {
            mc.player.setXRot(-60.0F);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        } else if (ticks == 10) {
            Screen screen = mc.gui.screen();
            if (screen == null) {
                silent++;
            } else {
                opened++;
                log("GUI " + item + " " + screen.getClass().getSimpleName());
                shot(mc, "nutzen_" + LABEL + "_" + BuiltInRegistries.ITEM.getKey(item).getPath() + ".png");
            }
        } else if (ticks == 13) {
            if (mc.gui.screen() != null) mc.gui.screen().onClose();
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
            mc.player.stopUsingItem();
        } else if (ticks == 14) {
            onServer(mc, sp -> {
                sp.stopUsingItem();
                sp.getInventory().clearContent();
                sp.setHealth(sp.getMaxHealth());
                sp.removeAllEffects();
                sp.level().getEntities(sp, sp.getBoundingBox().inflate(300.0D)).forEach(net.minecraft.world.entity.Entity::discard);
            });
        } else if (ticks >= 16) {
            index++;
            next(Phase.RUN);
        }
    }

    /** Überschreibt eine unserer Klassen einen der Rechtsklick-Wege? */
    private static boolean usable(Object target) {
        for (Class<?> c = target.getClass(); c != null && c.getName().startsWith("com.hbm_m"); c = c.getSuperclass()) {
            for (var m : c.getDeclaredMethods()) {
                if (m.getName().equals("useWithoutItem") || m.getName().equals("useItemOn") || m.getName().equals("use")) return true;
            }
        }
        return false;
    }

    private static void guisTick(Minecraft mc) {
        if (index >= blocks.size()) {
            finish(mc, "GUIs fertig: " + blocks.size() + " Blöcke, " + opened + " mit GUI, " + silent + " ohne, " + kicked + " Rauswürfe");
            return;
        }
        Block block = blocks.get(index);
        if (ticks == 1) {
            onServer(mc, sp -> {
                try {
                    sp.level().setBlockAndUpdate(PLACE.below(), Blocks.STONE.defaultBlockState()); // Ambosse fallen sonst
                    sp.level().setBlockAndUpdate(PLACE, block.defaultBlockState());
                } catch (RuntimeException e) {
                    log("SETZEN " + id(block) + " " + e);
                }
            });
        } else if (ticks == CLICK) {
            if (mc.level.getBlockState(PLACE).isAir()) {
                log("WEG " + id(block));
            } else {
                click = String.valueOf(mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(PLACE).add(0.0D, 0.0D, -0.5D), Direction.NORTH, PLACE, false)));
            }
        } else if (ticks == CLICK + 2) {
            onServer(mc, sp -> serverMenu = sp.containerMenu.getClass().getSimpleName() + " " + sp.level().getBlockState(PLACE));
        } else if (ticks == CLICK + 8) {
            Screen screen = mc.gui.screen();
            if (screen == null) {
                silent++;
                log("OHNE " + id(block) + " Klick=" + click + " Server=" + serverMenu);
            } else {
                opened++;
                log("GUI " + id(block) + " " + screen.getClass().getSimpleName());
                shot(mc, "gui_" + LABEL + "_" + id(block).substring(RefStrings.MODID.length() + 1) + ".png");
            }
        } else if (ticks == CLICK + 11) {
            if (mc.gui.screen() != null) mc.gui.screen().onClose();
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
        } else if (ticks == CLICK + 12) {
            onServer(mc, sp -> {
                for (var pos : net.minecraft.core.BlockPos.betweenClosed(PLACE.offset(-6, -4, -2), PLACE.offset(6, 8, 10))) {
                    if (!sp.level().getBlockState(pos).isAir()) sp.level().setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                sp.getInventory().clearContent();
                sp.setHealth(sp.getMaxHealth());
            });
        } else if (ticks >= CLICK + 15) {
            index++;
            next(Phase.RUN);
        }
    }

    // -- Hilfen ----------------------------------------------------------------------------

    private static String id(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    private static void onServer(Minecraft mc, java.util.function.Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp != null) action.accept(sp);
        });
    }

    private static void shot(Minecraft mc, String name) {
        try {
            Files.deleteIfExists(mc.gameDirectory.toPath().resolve("screenshots").resolve(name));
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget( ), 1, msg -> {});
        } catch (IOException | RuntimeException e) {
            log("Bild fehlgeschlagen: " + e);
        }
    }

    private static void write(Minecraft mc, String name, CharSequence text) {
        try {
            Path file = mc.gameDirectory.toPath().resolve("logs").resolve(name);
            Files.writeString(file, text);
        } catch (IOException e) {
            log("Datei fehlgeschlagen: " + e);
        }
    }

    private static void finish(Minecraft mc, String message) {
        log(message);
        next(Phase.DONE);
        mc.stop();
    }

    private static void next(Phase p) {
        phase = p;
        ticks = 0;
    }

    private static void log(String msg) {
        MainRegistry.LOGGER.info("[HBM Bench] {}", msg);
    }
}
