package com.hbm_m.client.compat.sbw;

import java.util.Locale;

import com.atsuishio.superbwarfare.config.client.DisplayConfig;
import com.hbm_m.compat.sbw.Brdm2Entity;
import com.hbm_m.compat.sbw.BrdmFuelRegistry;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.StackNbt;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Renders the yellow liquid fuel bar and compact fuel status above it in the bottom-left
 * corner of the BRDM-2 HUD (replacing SBW's white FE energy bar).
 */
public final class Brdm2FuelHudOverlay {

    private static final ResourceLocation FUEL_ICON =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/brdm_fuel_icon.png");
    private static final ResourceLocation VALUE_FRAME =
            ResourceLocation.fromNamespaceAndPath("superbwarfare", "textures/overlay/vehicle/base/value_frame.png");
    private static final ResourceLocation VALUE_BAR =
            ResourceLocation.fromNamespaceAndPath("superbwarfare", "textures/overlay/vehicle/base/value_bar.png");

    private Brdm2FuelHudOverlay() { }

    public static void render(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        if (!(player.getVehicle() instanceof Brdm2Entity brdm) || brdm.isWreck()) {
            return;
        }

        int compatHeight = getArmorPlateCompatHeight(player);
        int fuelAmt = brdm.getFuelAmount();
        int maxFuel = brdm.getMaxFuelAmount();
        float frac = maxFuel > 0 ? Math.min(1.0F, Math.max(0.0F, (float) fuelAmt / maxFuel)) : 0.0F;

        Fluid fuelFluid = brdm.getFuelFluid();
        BrdmFuelRegistry.FuelProfile profile = (fuelAmt > 0 && fuelFluid != Fluids.EMPTY)
                ? BrdmFuelRegistry.resolve(fuelFluid).profile()
                : null;

        float r = 1.0F;
        float g = 0.82F;
        float b = 0.08F;
        if (profile != null && profile.isBalefire()) {
            r = 1.0F;
            g = 0.45F;
            b = 0.05F;
        } else if (frac > 0.0F && frac < 0.15F) {
            boolean pulse = (mc.level != null && (mc.level.getGameTime() / 6) % 2 == 0);
            if (pulse) {
                r = 1.0F;
                g = 0.30F;
                b = 0.08F;
            }
        }

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, 100.0F);

        RenderSystem.setShaderColor(r, g, b, 1.0F);
        guiGraphics.blit(FUEL_ICON, 10, screenHeight - 22 - compatHeight, 0.0F, 0.0F, 8, 8, 8, 8);

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        guiGraphics.blit(VALUE_FRAME, 20, screenHeight - 21 - compatHeight, 0.0F, 0.0F, 60, 6, 60, 6);

        int barWidth = (int) (60.0F * frac);
        if (barWidth > 0) {
            RenderSystem.setShaderColor(r, g, b, 1.0F);
            guiGraphics.blit(VALUE_BAR, 20, screenHeight - 21 - compatHeight, 0.0F, 0.0F, barWidth, 6, 60, 6);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        guiGraphics.pose().popPose();

        // Compact fuel label directly above the yellow bar
        int textY = screenHeight - 32 - compatHeight;
        if (fuelAmt <= 0 || fuelFluid == Fluids.EMPTY) {
            String noFuel = Component.translatable("hud.hbm_m.brdm.no_fuel").getString();
            guiGraphics.drawString(mc.font, noFuel, 10, textY, 0xFFFF4444, true);
        } else {
            String bucketsCur = String.format(Locale.ROOT, "%.1f", fuelAmt / 1000.0F);
            String bucketsMax = String.format(Locale.ROOT, "%.1f", maxFuel / 1000.0F);
            String label = Brdm2Entity.getFluidDisplayName(fuelFluid).getString()
                    + " · " + bucketsCur + "/" + bucketsMax + " B";
            int textColor = (profile != null && profile.isBalefire()) ? 0xFFFF8833 : 0xFFFFD84D;
            guiGraphics.drawString(mc.font, label, 10, textY, textColor, true);

            if (brdm.isOverheating()) {
                boolean blink = mc.level == null || (mc.level.getGameTime() / 5) % 2 == 0;
                if (blink) {
                    String overheat = Component.translatable("hud.hbm_m.brdm.overheat").getString();
                    guiGraphics.drawString(mc.font, overheat, 10, textY - 10, 0xFFFF3333, true);
                }
            } else if (frac < 0.15F) {
                String lowFuel = Component.translatable("hud.hbm_m.brdm.low_fuel").getString();
                guiGraphics.drawString(mc.font, lowFuel, 10, textY - 10, 0xFFFF8833, true);
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    public static int getPassengerHudLift() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !(player.getVehicle() instanceof Brdm2Entity brdm) || brdm.isWreck()) {
            return 0;
        }
        int compatHeight = getArmorPlateCompatHeight(player);
        int fuelAmt = brdm.getFuelAmount();
        int maxFuel = brdm.getMaxFuelAmount();
        float frac = maxFuel > 0 ? (float) fuelAmt / maxFuel : 0.0F;
        boolean hasWarning = fuelAmt > 0 && (brdm.isOverheating() || frac < 0.15F);
        return (hasWarning ? 24 : 14) + compatHeight;
    }

    private static int getArmorPlateCompatHeight(LocalPlayer player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty()) {
            return 0;
        }
        CompoundTag tag = StackNbt.read(chest);
        if (tag == null || !tag.contains("ArmorPlate")) {
            return 0;
        }
        return Boolean.TRUE.equals(DisplayConfig.ARMOR_PLATE_HUD.get()) ? 9 : 0;
    }
}
