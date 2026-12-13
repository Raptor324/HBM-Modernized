package com.hbm_m.inventory.gui;

import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity;
import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity.SoyuzStatus;
import com.hbm_m.client.GuiCompat;
import com.hbm_m.inventory.menu.LaunchpadSoyuzMenu;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.network.NBTControlPacket;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 1:1 {@code GUILaunchpadSoyuz}: Tanks fuer Kerosin und Sauerstoff, Energiesaeule, drei Bereitschafts-LEDs, Schalter
 * Fracht/Satellit, Statuslampen fuer Rakete, Satellit, Landemodul und Zielgeraet, Startknopf und Statusanzeige
 * (Leerlauf, Laden, Betanken, Bereit oder Countdown).
 */
public class GUILaunchpadSoyuz extends GuiInfoScreen<LaunchpadSoyuzMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/machine/gui_launchpad_soyuz.png");

    private final LaunchpadSoyuzBlockEntity launcher;

    public GUILaunchpadSoyuz(LaunchpadSoyuzMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.launcher = menu.getBlockEntity();
        this.imageWidth = 194;
        this.imageHeight = 244;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        GuiCompat.renderBackground(this, g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);

        if (launcher != null) {
            launcher.tanks[0].renderTankInfo(g, this.font, mouseX, mouseY, leftPos + 152, topPos + 44, 16, 52);
            launcher.tanks[1].renderTankInfo(g, this.font, mouseX, mouseY, leftPos + 170, topPos + 44, 16, 52);
            drawElectricityInfo(g, mouseX, mouseY, 134, 44, 16, 52, launcher.getEnergyStored(), LaunchpadSoyuzBlockEntity.MAX_POWER);

            drawCustomInfoStat(g, mouseX, mouseY, 79, 52, 18, 18, mouseX, mouseY, resolveKeyArray("desc.gui.soyuz.cargo"));
            drawCustomInfoStat(g, mouseX, mouseY, 97, 52, 18, 18, mouseX, mouseY, resolveKeyArray("desc.gui.soyuz.satellite"));
        }

        this.renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (launcher != null) {
            CompoundTag data = null;
            int mx = (int) x, my = (int) y;

            if (isPointInRect(79, 52, 18, 18, mx, my)) {
                data = new CompoundTag();
                data.putBoolean("cargo", true);
            }
            if (isPointInRect(97, 52, 18, 18, mx, my)) {
                data = new CompoundTag();
                data.putBoolean("cargo", false);
            }
            if (isPointInRect(88, 97, 18, 18, mx, my) && launcher.soyuzStatus == SoyuzStatus.READY) {
                data = new CompoundTag();
                data.putBoolean("launch", true);
            }

            if (data != null) {
                playClickSound();
                NBTControlPacket.sendToServer(launcher.getBlockPos(), data);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        String name = this.title.getString();
        g.drawString(this.font, name, this.imageWidth / 2 - this.font.width(name) / 2, 4, 0xffffff, false);
        g.drawString(this.font, this.playerInventoryTitle, 17, this.imageHeight - 96 + 2, 4210752, false);
        if (launcher == null) return;

        if (launcher.soyuzStatus == SoyuzStatus.LAUNCHING) {
            int countdown = launcher.countdown;
            String secs = "" + countdown / 20;
            String cents = "" + (countdown % 20) * 5;
            if (secs.length() == 1) secs = "0" + secs;
            if (cents.length() == 1) cents += "0";
            g.drawString(this.font, secs + ":" + cents, 85, 121, 0xff0000, false);
        } else if (launcher.soyuzStatus == SoyuzStatus.ABSENT) {
            drawConstrainedLabel(g, Component.translatable("desc.gui.soyuz.idle").getString(), 97, 125, 0xff0000);
        } else if (launcher.soyuzStatus == SoyuzStatus.LOADING) {
            drawConstrainedLabel(g, Component.translatable("desc.gui.soyuz.loading").getString(), 97, 125, 0xff8000);
        } else if (launcher.soyuzStatus == SoyuzStatus.FUELING) {
            drawConstrainedLabel(g, Component.translatable("desc.gui.soyuz.fueling").getString(), 97, 125, 0xffff00);
        } else if (launcher.soyuzStatus == SoyuzStatus.READY) {
            drawConstrainedLabel(g, Component.translatable("desc.gui.soyuz.ready").getString(), 97, 125, 0x00ff00);
        }
    }

    /** Original {@code drawConstrainedLabel}: auf hoechstens 22 px Breite verkleinert, um (x, y) zentriert. */
    private void drawConstrainedLabel(GuiGraphics g, String label, int x, int y, int color) {
        int width = Math.max(1, this.font.width(label));
        float scale = Math.min(1F, 22F / width);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1F);
        g.drawString(this.font, label, (int) (x / scale - width / 2F), (int) (y / scale - this.font.lineHeight / 2F), color, false);
        g.pose().popPose();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (launcher == null) return;

        int power = (int) (launcher.getEnergyStored() * 52 / LaunchpadSoyuzBlockEntity.MAX_POWER);
        g.blit(TEXTURE, leftPos + 134, topPos + 96 - power, 194, 52 - power, 16, power);

        g.blit(TEXTURE, leftPos + 97 - (launcher.cargoMode ? 18 : 0), topPos + 52, 228 - (launcher.cargoMode ? 18 : 0), 26, 18, 18);

        g.blit(TEXTURE, leftPos + 157, topPos + 31, launcher.hasJetFuel() ? 210 : 216, 0, 6, 8);
        g.blit(TEXTURE, leftPos + 175, topPos + 31, launcher.hasOxidizer() ? 210 : 216, 0, 6, 8);
        g.blit(TEXTURE, leftPos + 139, topPos + 31, launcher.getEnergyStored() >= LaunchpadSoyuzBlockEntity.CONSUMPTION ? 210 : 216, 0, 6, 8);

        int l = launcher.orbital();
        if (l > 0) g.blit(TEXTURE, leftPos + 79, topPos + 25, 210 + (l - 1) * 18, 8, 18, 18);

        g.blit(TEXTURE, leftPos + 97, topPos + 79, launcher.loadedType == -1 ? 210 : 228, 8, 18, 18);

        var inv = launcher.getInventory();
        if (!launcher.cargoMode) {
            g.blit(TEXTURE, leftPos + 97, topPos + 25, inv.getStackInSlot(LaunchpadSoyuzBlockEntity.SLOT_SATELLITE).isEmpty() ? 210 : 228, 8, 18, 18);
        } else {
            g.blit(TEXTURE, leftPos + 79, topPos + 79, inv.getStackInSlot(LaunchpadSoyuzBlockEntity.SLOT_DESIGNATOR).isEmpty() ? 210 : 228, 8, 18, 18);
        }

        if (launcher.soyuzStatus == SoyuzStatus.LAUNCHING)
            g.blit(TEXTURE, leftPos + 88, topPos + 97, 210, 44, 18, 18);

        launcher.tanks[0].renderTank(g, leftPos + 152, topPos + 96 - 52, 16, 52);
        launcher.tanks[1].renderTank(g, leftPos + 170, topPos + 96 - 52, 16, 52);
    }
}
