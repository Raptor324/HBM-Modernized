package com.hbm_m.wiaj;

import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.hbm_m.handler.HbmKeybinds;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.wiaj.cannery.CanneryBase;
import com.hbm_m.wiaj.cannery.Jars;
import net.minecraft.core.BlockPos;
import com.hbm_m.wiaj.WiajLayoutVerifier;
import com.mojang.blaze3d.platform.InputConstants;

import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTooltipEvent;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.api.distmarker.Dist;
//? if forge {
import net.minecraftforge.fml.common.Mod;
//?} elif neoforge {
/*import net.neoforged.fml.common.EventBusSubscriber;
*///?}

/**
 * The cannery parts of {@code ModEventHandlerClient} (1.7.10): the tooltip line
 * "[ LSHIFT + F1 for a presentation ]" on items with a demo script, and opening
 * {@link GuiWorldInAJar} when the qmaw key (F1) is held together with shift while
 * hovering a slot in any open container screen.
 * <p>
 * Mirrors {@code com.hbm_m.qmaw.QMAWClient} (the QMAW half of the same 1.7.10 handler);
 * the reflection-based {@code getMouseOverStack} is replaced by
 * {@link AbstractContainerScreen#getSlotUnderMouse()}.
 */
//? if forge {
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = MainRegistry.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
//?} elif neoforge {
/*@EventBusSubscriber(modid = MainRegistry.MOD_ID, value = Dist.CLIENT)
*///?}
public final class CanneryClient {

    private CanneryClient() { }

    //? if forge {
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onClientSetup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
        init();
    }
    //?} elif neoforge {
    /*@net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onClientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        init();
    }
    *///?}

    public static void init() {
        Jars.initJars();

        if (WiajLayoutVerifier.isEnabled()) {
            verifyAllJars();
        }

        //? if < 1.21.1 {
        ClientTooltipEvent.ITEM.register((stack, lines, flag) -> onTooltip(stack, lines));
        //?} else {
        /*ClientTooltipEvent.ITEM.register((stack, lines, context, flag) -> onTooltip(stack, lines));
        *///?}
        ClientTickEvent.CLIENT_POST.register(mc -> onClientTick());
    }

    /**
     * Layout self-check for every registered jar ({@code -Dhbm.wiaj.verify=true}): each jar is built
     * and replayed through {@link WiajLayoutVerifier} - ducts and cables must connect, nothing may
     * run through a machine, machines must not overlap. The report is logged and written to
     * {@code wiaj_layout_report.txt} in the game directory. With {@code -Dhbm.wiaj.verifyExit=true}
     * the client quits right after the check, which makes it a build-time verification:
     * <pre>JAVA_TOOL_OPTIONS="-Dhbm.wiaj.verify=true -Dhbm.wiaj.verifyExit=true" ./gradlew :1.20.1-forge:runClient</pre>
     * (a dedicated GameTest server cannot build the jars - their actor classes are client-only).
     */
    private static void verifyAllJars() {
        Minecraft mc = Minecraft.getInstance();
        java.util.Map<Class<?>, CanneryBase> jars = new java.util.LinkedHashMap<>();
        for (CanneryBase jar : Jars.canneries.values()) {
            jars.putIfAbsent(jar.getClass(), jar);
        }

        String filter = System.getProperty("hbm.wiaj.filter", ".*");
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(filter);
        java.util.List<String> report = new java.util.ArrayList<>();
        int total = 0;
        for (CanneryBase jar : jars.values()) {
            if (!pattern.matcher(jar.getClass().getSimpleName()).find()) continue;
            java.util.List<WiajLayoutVerifier.Violation> violations;
            try {
                violations = WiajLayoutVerifier.verify(jar.createScript(), 640, 360, jar.seeAlso().length);
            } catch (RuntimeException e) {
                violations = java.util.List.of(new WiajLayoutVerifier.Violation(-1, WiajLayoutVerifier.Severity.ERROR,
                        WiajLayoutVerifier.Category.GEOMETRY, "jar could not be built: " + e, BlockPos.ZERO));
            }
            total += violations.size();
            report.add(jar.getName() + " (" + jar.getClass().getSimpleName() + "): " + violations.size() + " violations");
            for (WiajLayoutVerifier.Violation v : violations) {
                report.add("  " + v);
            }
        }

        com.mojang.logging.LogUtils.getLogger().info("[WIAJ] jar layout check: {} jars, {} violations", jars.size(), total);
        for (String line : report) {
            com.mojang.logging.LogUtils.getLogger().info("[WIAJ] {}", line);
        }
        try {
            java.nio.file.Files.write(mc.gameDirectory.toPath().resolve("wiaj_layout_report.txt"), report,
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            com.mojang.logging.LogUtils.getLogger().error("[WIAJ] could not write the layout report", e);
        }

        if (Boolean.getBoolean("hbm.wiaj.verifyExit")) {
            mc.tell(mc::stop);
        }
    }

    /** Original tooltip hook, cannery section (original passed the pre-combined "LSHIFT + <key>" string). */
    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (stack.isEmpty()) return;
        if (Jars.canneries.containsKey(stack.getItem())) {
            lines.add(Component.translatable("cannery.f1", "LSHIFT + " + HbmKeybinds.qmaw.getTranslatedKeyMessage().getString())
                    .withStyle(ChatFormatting.GREEN));
        }
    }

    /** Original {@code clientTick}, cannery section. */
    private static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof AbstractContainerScreen<?> container) || mc.player == null) return;

        long window = mc.getWindow().getWindow();
        InputConstants.Key key = HbmKeybinds.qmaw.getKey();
        if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() == InputConstants.UNKNOWN.getValue()) return;

        if (InputConstants.isKeyDown(window, key.getValue()) && net.minecraft.client.gui.screens.Screen.hasShiftDown()) {

            Slot slot = container.getSlotUnderMouse();
            if (slot == null || !slot.hasItem()) return;

            CanneryBase cannery = Jars.canneries.get(slot.getItem().getItem());
            if (cannery != null) {
                mc.setScreen(new GuiWorldInAJar(WiajLayoutVerifier.finish(cannery.createScript(), mc.font), net.minecraft.locale.Language.getInstance().getOrDefault(cannery.getName()), cannery.getIcon(), cannery.seeAlso()));
            }
        }
    }
}
