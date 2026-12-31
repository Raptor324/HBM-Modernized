package com.hbm_m.powerarmor.overlay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
//? if forge {
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
//?}
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.hbm_m.powerarmor.ModPowerArmorItem;
import com.mojang.blaze3d.systems.RenderSystem;
// рендер полосок энергии брони
@OnlyIn(Dist.CLIENT)
public class OverlayPowerArmor {

    public static void render(GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        int defaultLeftHeight = (mc.player != null && !mc.player.isCreative()) ? 39 : 26;
        renderWithLeftHeight(guiGraphics, partialTick, screenWidth, screenHeight, defaultLeftHeight);
    }

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    };

    private record Bar(float value, int color) {}

    private static void addBars(java.util.List<Bar> bars, ItemStack stack, boolean hasFsbPower, boolean isHev) {
        if (!isHev && hasFsbPower && stack.getItem() instanceof com.hbm_m.powerarmor.ModArmorFSBPowered powered) {
            long max = powered.getMaxCharge(stack);
            if (max > 0) {
                float charge = net.minecraft.util.Mth.clamp((float) powered.getCharge(stack) / (float) max, 0F, 1F);
                bars.add(new Bar(charge, 0x00FF00));
            }
        }
        if (stack.getItem() instanceof com.hbm_m.armormod.item.JetpackFueledBase jetpack && jetpack.maxFuel > 0) {
            float fuel = net.minecraft.util.Mth.clamp(
                    (float) com.hbm_m.armormod.item.JetpackFueledBase.getFuel(stack) / (float) jetpack.maxFuel, 0F, 1F);
            bars.add(new Bar(fuel, com.hbm_m.inventory.fluid.FluidType.forFluid(jetpack.fuel.get()).getColor()));
        }
        if (stack.getItem() instanceof com.hbm_m.armormod.item.jetpack.JetpackModular) {
            var tank = com.hbm_m.armormod.item.jetpack.JetpackModular.getInstalledTank(stack);
            int max = com.hbm_m.armormod.item.jetpack.JetpackModular.getMaxFuel(stack);
            if (tank != null && tank.tankType != null && max > 0) {
                float fuel = net.minecraft.util.Mth.clamp(
                        (float) com.hbm_m.armormod.item.jetpack.JetpackModular.getFuel(stack) / (float) max, 0F, 1F);
                bars.add(new Bar(fuel, com.hbm_m.inventory.fluid.FluidType.forFluid(tank.tankType.get()).getColor()));
            }
        }
    }

    public static int renderWithLeftHeight(GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight, int leftHeight) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null || mc.options.hideGui || player.isCreative() || player.isSpectator()) {
            return 0;
        }

        boolean hasFsbPower = com.hbm_m.powerarmor.ModArmorFSB.hasFSBArmorIgnoreCharge(player);
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean isHev = chest.getItem() == com.hbm_m.item.ModItems.HEV_PLATE.get();

        java.util.List<java.util.List<Bar>> barsList = new java.util.ArrayList<>(4);
        for (EquipmentSlot slot : SLOTS) {
            java.util.List<Bar> bars = new java.util.ArrayList<>();
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                addBars(bars, stack, hasFsbPower, isHev);
                if (com.hbm_m.armormod.util.ArmorModificationHelper.hasMods(stack)) {
                    for (ItemStack mod : com.hbm_m.armormod.util.ArmorModificationHelper.pryMods(stack)) {
                        if (!mod.isEmpty()) {
                            addBars(bars, mod, hasFsbPower, isHev);
                        }
                    }
                }
            }
            barsList.add(bars);
        }

        int left = screenWidth / 2 - 91;
        int rows = 0;

        for (java.util.List<Bar> bars : barsList) {
            if (bars.isEmpty()) continue;

            int top = screenHeight - leftHeight + 7;

            for (int i = 0; i < bars.size(); i++) {
                float val = bars.get(i).value();
                int hstart, hend;

                if (i == 0) {
                    hstart = left;
                    hend = hstart + (bars.size() == 1 ? 81 : 40);
                } else {
                    int bl = (int) Math.ceil(40F / (bars.size() - 1));
                    hstart = left + 41 + bl * (i - 1);
                    hend = (i == bars.size() - 1) ? left + 81 : hstart + bl;
                    if (i != 1) hstart += 1;
                }

                guiGraphics.fill(hstart, top - 1, hend, top + 2, 0xFF404040);
                int valx = (int) (hstart + (hend - hstart - 1) * val);
                if (valx > hstart + 1) {
                    guiGraphics.fill(hstart + 1, top, valx, top + 1, 0xFF000000 | (bars.get(i).color() & 0xFFFFFF));
                }
            }

            leftHeight += 4;
            rows++;
        }

        ItemStack wornJetpack = com.hbm_m.armormod.item.jetpack.JetpackPart.getWornJetpack(player);
        if (!wornJetpack.isEmpty()) {
            renderModularJetpackHud(guiGraphics, player, wornJetpack);
        }

        return rows * 4;
    }

    private static void renderModularJetpackHud(GuiGraphics guiGraphics, LocalPlayer player, ItemStack jetpack) {
        Minecraft mc = Minecraft.getInstance();
        var font = mc.font;
        var props = com.hbm_m.extprop.HbmPlayerProps.getData(player);
        int x = 8, y = 8, inset = 4, yOff = 4;
        int lineHeight = 10, width = 128;

        int modeCount = 0;
        for (var mode : com.hbm_m.armormod.item.jetpack.JetpackModular.JetpackMode.values()) {
            if (com.hbm_m.armormod.item.jetpack.JetpackModular.supportsMode(jetpack, mode)) {
                modeCount++;
                String name = net.minecraft.network.chat.Component.translatable("jetpack." + mode.name().toLowerCase(java.util.Locale.US)).getString();
                width = Math.max(width, font.width(name) + 12);
            }
        }

        var tank = com.hbm_m.armormod.item.jetpack.JetpackModular.getInstalledTank(jetpack);
        var wings = com.hbm_m.armormod.item.jetpack.JetpackModular.getInstalledFlightModel(jetpack);
        com.hbm_m.item.weapon.sedna.mags.IMagazine mag = null;
        if (wings == com.hbm_m.armormod.item.jetpack.JetpackPart.EnumJetpackPart.WINGS_LMG) mag = com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack.MAG_LMG;
        else if (wings == com.hbm_m.armormod.item.jetpack.JetpackPart.EnumJetpackPart.WINGS_HMG) mag = com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack.MAG_HMG;
        else if (wings == com.hbm_m.armormod.item.jetpack.JetpackPart.EnumJetpackPart.WINGS_LASER) mag = com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack.MAG_LASER;
        else if (wings == com.hbm_m.armormod.item.jetpack.JetpackPart.EnumJetpackPart.WINGS_ROCKET) mag = com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack.MAG_ROCKET;
        else if (wings == com.hbm_m.armormod.item.jetpack.JetpackPart.EnumJetpackPart.WINGS_BOMB) mag = com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack.MAG_BOMB;

        int height = lineHeight * (4 + modeCount) + 10 + (tank != null ? 14 : 0) + (mag != null ? 20 : 0);

        guiGraphics.fill(x, y, x + width, y + height, 0x80000000);
        guiGraphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0xFF000000);
        guiGraphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, 0xFF000000);
        guiGraphics.fill(x + 1, y + 1, x + 2, y + height - 1, 0xFF000000);
        guiGraphics.fill(x + width - 2, y + 1, x + width - 1, y + height - 1, 0xFF000000);

        String toggleKey = "[" + com.hbm_m.handler.HbmKeybinds.jetpackKey.getTranslatedKeyMessage().getString() + "]";
        guiGraphics.drawString(font, toggleKey, x + inset, y + yOff, 0xFFFFFF, true);
        guiGraphics.drawString(font, props.enableBackpack ? "Jetpack Enabled" : "Jetpack Disabled",
                x + inset + font.width(toggleKey) + 4, y + yOff, props.enableBackpack ? 0x00FF00 : 0xFF0000, true);
        yOff += lineHeight;

        String tDown = "[" + com.hbm_m.handler.HbmKeybinds.jetpackThrottleDown.getTranslatedKeyMessage().getString() + "]";
        String tUp = "[" + com.hbm_m.handler.HbmKeybinds.jetpackThrottleUp.getTranslatedKeyMessage().getString() + "]";
        guiGraphics.drawString(font, tDown, x + inset, y + yOff, 0xFFFFFF, true);
        int tStart = x + inset + font.width(tDown) + 4;
        int tLen = (int) Math.round(com.hbm_m.armormod.item.jetpack.JetpackModular.getThrottle(jetpack) * 40);
        guiGraphics.fill(tStart, y + yOff, tStart + 40, y + yOff + 7, 0xFF000000);
        guiGraphics.fill(tStart, y + yOff, tStart + tLen, y + yOff + 7, 0xFFFFFFFF);
        guiGraphics.drawString(font, tUp, tStart + 44, y + yOff, 0xFFFFFF, true);
        yOff += lineHeight;

        double speedMs = player.getDeltaMovement().length() * 20D;
        guiGraphics.drawString(font, String.format(java.util.Locale.US, "Speed: %.2f m/s", speedMs), x + inset, y + yOff, 0xFFFFFF, true);
        yOff += lineHeight + 2;

        if (mag != null) {
            guiGraphics.fill(x + 1, y + yOff - 2, x + width - 1, y + yOff - 1, 0xFF000000);
            ItemStack icon = mag.getIconForHUD(jetpack, player);
            if (!icon.isEmpty()) guiGraphics.renderItem(icon, x + inset, y + yOff);
            String ammoText = mag.reportAmmoStateForHUD(jetpack, player);
            int ammoCol = mag.getAmount(jetpack, player.getInventory()) > 0 ? 0xFFFFFF : 0xFF0000;
            guiGraphics.drawString(font, ammoText, x + inset + 22, y + yOff + 4, ammoCol, true);
            yOff += 20;
        }

        if (tank != null && tank.tankType != null) {
            guiGraphics.fill(x + 1, y + yOff - 2, x + width - 1, y + yOff - 1, 0xFF000000);
            int max = Math.max(1, com.hbm_m.armormod.item.jetpack.JetpackModular.getMaxFuel(jetpack));
            int pct = (int) Math.round(com.hbm_m.armormod.item.jetpack.JetpackModular.getFuel(jetpack) * 100D / max);
            int col = pct > 25 ? 0x00FF00 : pct > 10 ? 0xFFFF00 : 0xFF0000;
            guiGraphics.drawString(font, "Fuel: " + pct + "%", x + inset, y + yOff + 1, col, true);
            yOff += 14;
        }

        String cycleKey = "[" + com.hbm_m.handler.HbmKeybinds.jetpackCycleKey.getTranslatedKeyMessage().getString() + "]";
        guiGraphics.drawString(font, cycleKey, x + inset, y + yOff, 0xFFFFFF, true);
        guiGraphics.drawString(font, "Jetpack Modes", x + inset + font.width(cycleKey) + 4, y + yOff, 0xFF8000, true);
        yOff += lineHeight;

        var activeMode = com.hbm_m.armormod.item.jetpack.JetpackModular.getMode(jetpack);
        for (var mode : com.hbm_m.armormod.item.jetpack.JetpackModular.JetpackMode.values()) {
            if (com.hbm_m.armormod.item.jetpack.JetpackModular.supportsMode(jetpack, mode)) {
                String name = net.minecraft.network.chat.Component.translatable("jetpack." + mode.name().toLowerCase(java.util.Locale.US)).getString();
                guiGraphics.drawString(font, name, x + inset, y + yOff, activeMode == mode ? 0xFFFF00 : 0xFFFFFF, true);
                yOff += lineHeight;
            }
        }
    }

    //? if forge {
    public static void onRenderOverlay(ForgeGui gui, GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        int leftHeight = gui != null ? gui.leftHeight : 39;
        int added = renderWithLeftHeight(guiGraphics, partialTick, screenWidth, screenHeight, leftHeight);
        if (gui != null && added > 0) {
            gui.leftHeight += added;
        }
    }

    public static final IGuiOverlay POWER_ARMOR_OVERLAY = OverlayPowerArmor::onRenderOverlay;
    //?} elif neoforge {
    /*/^* NeoForge-Gegenstueck zu onRenderOverlay: leftHeight liegt an Minecraft.gui. ^/
    public static void renderNeo(GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        int leftHeight = mc.gui != null ? mc.gui.leftHeight : 39;
        int added = renderWithLeftHeight(guiGraphics, partialTick, screenWidth, screenHeight, leftHeight);
        if (mc.gui != null && added > 0) {
            mc.gui.leftHeight += added;
        }
    }
    *///?}
}