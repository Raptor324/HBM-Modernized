package com.hbm_m.inventory.gui;
import com.hbm_m.client.GuiCompat;

import com.hbm_m.blockentity.machines.MachineBlastFurnaceBlockEntity;
import com.hbm_m.inventory.menu.MachineBlastFurnaceMenu;
// GUI для доменной печи (обновлённая версия): вертикальный индикатор топлива+прогресса,
// датчики дутья и дымовых газов, тултип скорости.
import com.hbm_m.main.MainRegistry;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.List;
import java.util.Optional;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class GUIMachineBlastFurnace extends AbstractContainerScreen<MachineBlastFurnaceMenu> {
    private static final ResourceLocation GUI_TEXTURE =
                        ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/gui/gui_blast_furnace.png");

    public GUIMachineBlastFurnace(MachineBlastFurnaceMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 222;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 128;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 0;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 128;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = (width - imageWidth) / 2;
        int y = (height - imageHeight) / 2;

        guiGraphics.blit(GUI_TEXTURE, x, y, 0, 0, imageWidth, imageHeight);

        // Вертикальный столб: топливо снизу, прогресс над ним (как в оригинале)
        int fuelHeight = (int) Math.round(menu.getFuel() * 26D / MachineBlastFurnaceBlockEntity.MAX_FUEL);
        int progressHeight = (int) Math.round(menu.getProgressFraction() * (88D - fuelHeight));
        if (progressHeight > 0) {
            guiGraphics.blit(GUI_TEXTURE,
                    x + 62, y + 106 - progressHeight - fuelHeight,
                    176, 102 - progressHeight - fuelHeight, 56, progressHeight);
        }
        if (fuelHeight > 0) {
            guiGraphics.blit(GUI_TEXTURE,
                    x + 62, y + 106 - fuelHeight,
                    176, 128 - fuelHeight, 56, fuelHeight);
        }

        // Пламя
        if (menu.isProgressing()) {
            guiGraphics.blit(GUI_TEXTURE, x + 81, y + 64, 176, 0, 14, 14);
        }

        // Круглые манометры со стрелкой (1:1 с 1.7.10 GUIElements.drawSmoothGauge)
        drawSmoothGauge(guiGraphics, x + 34, y + 80,
                (double) menu.getAir() / MachineBlastFurnaceBlockEntity.AIR_CAPACITY_MB, 5, 2, 1, 0xFF800000, 0xFF000000);
        drawSmoothGauge(guiGraphics, x + 34, y + 26,
                (double) menu.getFlue() / MachineBlastFurnaceBlockEntity.FLUE_CAPACITY_MB, 5, 2, 1, 0xFF800000, 0xFF000000);
    }

    /**
     * Port of 1.7.10 {@code GUIElements.drawSmoothGauge}: rotates the needle triangle
     * clockwise from bottom-left (-45 deg) across 270 deg to bottom-right and rasterizes
     * via {@link GuiGraphics#fill} (version-agnostic across 1.20.1 / 1.21.1 / 26.3).
     */
    private static void drawSmoothGauge(GuiGraphics g, int cx, int cy, double progress,
                                        double tipLength, double backLength, double backSide,
                                        int innerColor, int outerColor) {
        double p = Mth.clamp(progress, 0D, 1D);
        double angle = Math.toRadians(-p * 270D - 45D);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);

        // Vec3NT.rotateAroundZRad: x' = x*cos + y*sin, y' = y*cos - x*sin
        double tipX = tipLength * sin;
        double tipY = tipLength * cos;
        double leftX = backSide * cos - backLength * sin;
        double leftY = -backLength * cos - backSide * sin;
        double rightX = -backSide * cos - backLength * sin;
        double rightY = -backLength * cos + backSide * sin;

        double mult = 1.5D;
        fillTriangle(g, cx + tipX * mult, cy + tipY * mult,
                cx + leftX * mult, cy + leftY * mult,
                cx + rightX * mult, cy + rightY * mult, outerColor);
        fillTriangle(g, cx + tipX, cy + tipY,
                cx + leftX, cy + leftY,
                cx + rightX, cy + rightY, innerColor);
    }

    private static void fillTriangle(GuiGraphics g, double x0, double y0, double x1, double y1,
                                     double x2, double y2, int color) {
        int minY = (int) Math.floor(Math.min(y0, Math.min(y1, y2)));
        int maxY = (int) Math.ceil(Math.max(y0, Math.max(y1, y2)));
        int minX = (int) Math.floor(Math.min(x0, Math.min(x1, x2)));
        int maxX = (int) Math.ceil(Math.max(x0, Math.max(x1, x2)));

        for (int py = minY; py <= maxY; py++) {
            double sampleY = py + 0.5D;
            int spanStart = Integer.MAX_VALUE;
            int spanEnd = Integer.MIN_VALUE;
            for (int px = minX; px <= maxX; px++) {
                double sampleX = px + 0.5D;
                double d1 = edgeSign(sampleX, sampleY, x0, y0, x1, y1);
                double d2 = edgeSign(sampleX, sampleY, x1, y1, x2, y2);
                double d3 = edgeSign(sampleX, sampleY, x2, y2, x0, y0);
                boolean hasNeg = (d1 < 0D) || (d2 < 0D) || (d3 < 0D);
                boolean hasPos = (d1 > 0D) || (d2 > 0D) || (d3 > 0D);
                if (!(hasNeg && hasPos)) {
                    if (px < spanStart) spanStart = px;
                    if (px > spanEnd) spanEnd = px;
                }
            }
            if (spanStart <= spanEnd) {
                g.fill(spanStart, py, spanEnd + 1, py + 1, color);
            }
        }
    }

    private static double edgeSign(double px, double py, double ax, double ay, double bx, double by) {
        return (px - bx) * (ay - by) - (ax - bx) * (py - by);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
        GuiCompat.renderBackground(this, guiGraphics, mouseX, mouseY, delta);
        super.render(guiGraphics, mouseX, mouseY, delta);
        renderTooltips(guiGraphics, mouseX, mouseY);
        renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title,
                (this.imageWidth - this.font.width(this.title)) / 2, 6, 0x404040, false);
        guiGraphics.drawString(this.font, this.playerInventoryTitle,
                8, 128, 0x404040, false);
    }

    /** Тултипы: модификаторы топлива на пустом слоте 0, скорость на пламени, объёмы баков на манометрах. */
    private void renderTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (!this.menu.getCarried().isEmpty()) {
            return;
        }
        Slot fuelSlot = this.menu.slots.get(this.menu.getMachineSlotOffset());
        if (fuelSlot != null && !fuelSlot.hasItem() && isHovering(fuelSlot.x, fuelSlot.y, 16, 16, mouseX, mouseY)) {
            List<Component> desc = MachineBlastFurnaceBlockEntity.BURN_MODULE.getDesc();
            if (!desc.isEmpty()) {
                guiGraphics.renderComponentTooltip(this.font, desc, mouseX, mouseY);
                return;
            }
        }
        if (isHoveringArea(79, 62, 18, 18, mouseX, mouseY)) {
            Component tooltip = Component.translatable("gui.hbm_m.blast_furnace.speed",
                    Math.round(menu.getSpeed() * 100D)).withStyle(ChatFormatting.YELLOW);
            guiGraphics.renderTooltip(this.font, tooltip, mouseX, mouseY);
        } else if (isHoveringArea(25, 71, 18, 18, mouseX, mouseY)) {
            guiGraphics.renderTooltip(this.font, List.of(
                    Component.translatable("fluid.hbm_m.airblast"),
                    Component.literal(menu.getAir() + "/" + MachineBlastFurnaceBlockEntity.AIR_CAPACITY_MB + " mB")),
                    Optional.empty(), mouseX, mouseY);
        } else if (isHoveringArea(25, 17, 18, 18, mouseX, mouseY)) {
            guiGraphics.renderTooltip(this.font, List.of(
                    Component.translatable("fluid.hbm_m.flue"),
                    Component.literal(menu.getFlue() + "/" + MachineBlastFurnaceBlockEntity.FLUE_CAPACITY_MB + " mB")),
                    Optional.empty(), mouseX, mouseY);
        }
    }

    private boolean isHoveringArea(int relX, int relY, int areaWidth, int areaHeight, int mouseX, int mouseY) {
        int x = (width - imageWidth) / 2;
        int y = (height - imageHeight) / 2;
        return mouseX >= x + relX && mouseX < x + relX + areaWidth
                && mouseY >= y + relY && mouseY < y + relY + areaHeight;
    }
}
