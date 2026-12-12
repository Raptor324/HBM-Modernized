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

        return rows * 4;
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