package com.hbm_m.inventory.gui;


import org.jetbrains.annotations.NotNull;

import com.hbm_m.block.bomb.ThinManCharge;
import com.hbm_m.blockentity.bomb.NukeThinManBlockEntity;
import com.hbm_m.client.GuiCompat;
import com.hbm_m.inventory.menu.NukeThinManMenu;
import com.hbm_m.lib.RefStrings;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** Thin Man: cutaway with the loaded parts, and a purity gauge showing the risk of a fizzle. */
@OnlyIn(Dist.CLIENT)
public class GUINukeThinMan extends GuiInfoScreen<NukeThinManMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/gui/weapon/thin_man_schematic.png");

    /** Gauge in the texture: x 8..168 stands for 0..30 % Pu-240. */
    private static final int GAUGE_X = 8;
    private static final int GAUGE_Y = 84;
    private static final int GAUGE_WIDTH = 160;
    private static final float GAUGE_MAX = 0.30F;

    private final NukeThinManBlockEntity be;

    public GUINukeThinMan(NukeThinManMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.be = menu.be;
        this.imageWidth = 176;
        this.imageHeight = 204;
    }

    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        GuiCompat.renderBackground(this, guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);

        this.drawCustomInfoStat(guiGraphics, mouseX, mouseY, -16, 16, 16, 16, leftPos - 8, topPos + 32,
                Component.translatable("gui.hbm_m.nuke_thin_man.requires").withStyle(ChatFormatting.DARK_BLUE),
                Component.translatable("gui.hbm_m.nuke_thin_man.line_propellant").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.hbm_m.nuke_thin_man.line_igniter").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.hbm_m.nuke_thin_man.line_plutonium").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.hbm_m.nuke_thin_man.line_purity").withStyle(ChatFormatting.GRAY));
    }

    private boolean loaded(int slot) {
        return be.canPlaceItem(slot, be.slots.get(slot));
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        guiGraphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);

        if (be != null) { // may be missing in a Flashback replay
            if (loaded(NukeThinManBlockEntity.SLOT_IGNITER)) guiGraphics.blit(TEXTURE, leftPos + 124, topPos + 33, 176, 28, 6, 10);
            if (loaded(NukeThinManBlockEntity.SLOT_PROPELLANT)) guiGraphics.blit(TEXTURE, leftPos + 112, topPos + 33, 176, 16, 11, 10);
            for (int i = 0; i < NukeThinManBlockEntity.PLUTONIUM_SLOTS; i++) {
                if (!loaded(NukeThinManBlockEntity.FIRST_PLUTONIUM + i)) continue;
                // half of the charge waits at the tail end of the barrel, the other half in the nose
                int x = i < 3 ? 28 + i * 8 : 64 + i * 8;
                guiGraphics.blit(TEXTURE, leftPos + x, topPos + 34, 176, 40, 7, 8);
            }
            if (be.isReady()) guiGraphics.blit(TEXTURE, leftPos + 158, topPos + 18, 176, 52, 8, 8);

            float share = be.getPu240Share();
            if (share >= 0F) {
                int offset = Math.round(Math.min(share, GAUGE_MAX) / GAUGE_MAX * GAUGE_WIDTH);
                guiGraphics.blit(TEXTURE, leftPos + GAUGE_X + offset - 2, topPos + GAUGE_Y - 2, 176, 0, 5, 12);
            }
        }

        this.drawInfoPanel(guiGraphics, -16, 16, PanelType.LARGE_BLUE_INFO);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.imageWidth / 2 - this.font.width(this.title) / 2, 6, 4210752, false);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, 8, this.imageHeight - 93, 4210752, false);

        float share = be == null ? -1F : be.getPu240Share();
        if (share < 0F) {
            guiGraphics.drawString(this.font, Component.translatable("gui.hbm_m.nuke_thin_man.empty"), 8, 97, 4210752, false);
            return;
        }
        float chance = ThinManCharge.fizzleChance(share);
        Component purity = Component.translatable("gui.hbm_m.nuke_thin_man.pu240", Math.round(share * 100F));
        Component risk = Component.translatable("gui.hbm_m.nuke_thin_man.fizzle", Math.round(chance * 100F));
        int color = chance <= 0F ? 0x206020 : chance < 1F ? 0x805000 : 0x901010;
        guiGraphics.drawString(this.font, purity, 8, 97, 4210752, false);
        guiGraphics.drawString(this.font, risk, 168 - this.font.width(risk), 97, color, false);
    }
}
