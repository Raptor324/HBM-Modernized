package com.hbm_m.inventory.gui;

import java.util.List;

import com.hbm_m.client.GuiCompat;
import com.hbm_m.entity.vehicle.VehicleEntity;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.VehicleMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Fahrzeug-GUI. Jedes Fahrzeug hat andere Waffen und Schaltflaechen, darum ist die Flaeche gezeichnet statt als
 * Textur hinterlegt.
 */
public class GUIVehicle extends GuiInfoScreen<VehicleMenu> {

    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADE = 0xFF555555;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int SLOT_SHADE = 0xFF373737;
    private static final int TEXT = 0x404040;

    private static final int TANK_X = 8;
    private static final int TANK_Y = 18;
    private static final int TANK_W = 16;
    private static final int TANK_H = 52;
    private static final int HEALTH_X = 8;
    private static final int HEALTH_Y = 79;
    private static final int HEALTH_W = 160;
    private static final int HEALTH_H = 8;
    private static final int BUTTON_Y = 92;

    private FluidTank gauge;

    public GUIVehicle(VehicleMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 206;
    }

    @Override
    protected void init() {
        super.init();
        VehicleEntity vehicle = menu.getVehicle();
        if (vehicle == null) {
            return;
        }
        this.gauge = new FluidTank(vehicle.fuelType(), vehicle.fuelCapacity());
        List<String> actions = vehicle.actions();
        int width = actions.isEmpty() ? 0 : (HEALTH_W - 4 * (actions.size() - 1)) / actions.size();
        for (int i = 0; i < actions.size(); i++) {
            int id = i;
            addRenderableWidget(Button.builder(Component.translatable(actions.get(i)), button -> press(id))
                    .bounds(this.leftPos + HEALTH_X + i * (width + 4), this.topPos + BUTTON_Y, width, 16).build());
        }
    }

    private void press(int id) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    /** Rahmen, dessen Licht von oben links kommt. Mit vertauschten Farben wirkt er eingelassen. */
    private static void bevel(GuiGraphics g, int x, int y, int width, int height, int fill, int topLeft, int bottomRight) {
        g.fill(x, y, x + width, y + height, fill);
        g.fill(x, y, x + width - 1, y + 1, topLeft);
        g.fill(x, y, x + 1, y + height - 1, topLeft);
        g.fill(x + 1, y + height - 1, x + width, y + height, bottomRight);
        g.fill(x + width - 1, y + 1, x + width, y + height, bottomRight);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(this.leftPos - 1, this.topPos - 1, this.leftPos + this.imageWidth + 1, this.topPos + this.imageHeight + 1, 0xFF000000);
        bevel(g, this.leftPos, this.topPos, this.imageWidth, this.imageHeight, PANEL, LIGHT, SHADE);
        for (Slot slot : menu.slots) {
            bevel(g, this.leftPos + slot.x - 1, this.topPos + slot.y - 1, 18, 18, SLOT, SLOT_SHADE, LIGHT);
        }
        VehicleEntity vehicle = menu.getVehicle();
        if (vehicle == null || this.gauge == null) {
            return;
        }

        bevel(g, this.leftPos + TANK_X - 1, this.topPos + TANK_Y - 1, TANK_W + 2, TANK_H + 2, 0xFF2B2B2B, SLOT_SHADE, LIGHT);
        this.gauge.setFluid(vehicle.fuelType(), vehicle.getFuel());
        this.gauge.renderTank(g, this.leftPos + TANK_X, this.topPos + TANK_Y, TANK_W, TANK_H);
        for (int mark = 1; mark < 4; mark++) {
            int y = this.topPos + TANK_Y + TANK_H * mark / 4;
            g.fill(this.leftPos + TANK_X, y, this.leftPos + TANK_X + 5, y + 1, 0xFFB0B0B0);
        }

        bevel(g, this.leftPos + HEALTH_X - 1, this.topPos + HEALTH_Y - 1, HEALTH_W + 2, HEALTH_H + 2, 0xFF2B2B2B, SLOT_SHADE, LIGHT);
        float health = vehicle.getHealthFraction();
        int color = health > 0.6F ? 0xFF4E9A34 : health > 0.3F ? 0xFFC9A227 : 0xFFB03026;
        g.fill(this.leftPos + HEALTH_X, this.topPos + HEALTH_Y, this.leftPos + HEALTH_X + Math.round(HEALTH_W * health),
                this.topPos + HEALTH_Y + HEALTH_H, color);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, this.title, this.imageWidth / 2 - this.font.width(this.title) / 2, 5, TEXT, false);
        g.drawString(this.font, this.playerInventoryTitle, 8, VehicleMenu.INVENTORY_Y - 11, TEXT, false);
        VehicleEntity vehicle = menu.getVehicle();
        if (vehicle == null) {
            return;
        }
        for (int i = 0; i < vehicle.weapons().size(); i++) {
            VehicleEntity.Weapon weapon = vehicle.weapons().get(i);
            g.drawString(this.font, weapon.label() + ": " + vehicle.getAmmo(i), VehicleMenu.AMMO_X,
                    VehicleMenu.AMMO_Y - 11 + i * VehicleMenu.AMMO_ROW, TEXT, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        GuiCompat.renderBackground(this, g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
        VehicleEntity vehicle = menu.getVehicle();
        if (vehicle != null && this.gauge != null) {
            this.gauge.renderTankInfo(g, this.font, mouseX, mouseY, this.leftPos + TANK_X, this.topPos + TANK_Y, TANK_W, TANK_H);
            drawCustomInfoStat(g, mouseX, mouseY, HEALTH_X, HEALTH_Y, HEALTH_W, HEALTH_H, mouseX, mouseY,
                    Component.literal(Math.round(vehicle.getHealth()) + " / " + Math.round(vehicle.maxHealth()) + " HP"),
                    Component.translatable("gui.hbm_m.vehicle.repair"));
            drawAmmoInfo(g, mouseX, mouseY, vehicle);
        }
        this.renderTooltip(g, mouseX, mouseY);
    }

    /** Leere Munitionsplaetze sagen, was hineingehoert. */
    private void drawAmmoInfo(GuiGraphics g, int mouseX, int mouseY, VehicleEntity vehicle) {
        if (!menu.getCarried().isEmpty() || this.hoveredSlot == null || this.hoveredSlot.hasItem()) {
            return;
        }
        for (int i = 0; i < vehicle.weapons().size(); i++) {
            int first = vehicle.firstSlot(i);
            int index = menu.slots.indexOf(this.hoveredSlot);
            if (index >= first && index < first + vehicle.weapons().get(i).slots()) {
                Component[] lines = vehicle.weapons().get(i).ammo().stream()
                        .map(item -> Component.translatable(item.getDescriptionId())).toArray(Component[]::new);
                g.renderComponentTooltip(this.font, List.of(lines), mouseX, mouseY);
            }
        }
    }
}
