package com.hbm_m.client.overlay;

import java.util.List;

import com.hbm_m.interfaces.ILookOverlay;
import com.hbm_m.interfaces.LookOverlaySink;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/**
 * Loader-agnostic crosshair HUD hook for blocks implementing {@link ILookOverlay}.
 *
 * Forge: typically called from RenderGuiEvent.
 * Fabric: called from HudRenderCallback.
 */
@OnlyIn(Dist.CLIENT)
public final class BlockLookOverlayHud {
    private BlockLookOverlayHud() {}

    public static void render(GuiGraphics guiGraphics) {
        if (FilmingMode.isActive()) return;
        // Original: der ganze Look-Overlay-Hook steht unter "DODD DIAG HOOK FOR RBMK" (ClientConfig.DODD_RBMK_DIAGNOSTIC).
        if (!com.hbm_m.config.ClientConfig.doddRbmkDiagnostic) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        HitResult hr = mc.hitResult;
        Level level = mc.level;
        if (hr == null || level == null) return;

        if (hr.getType() != HitResult.Type.BLOCK) return;
        BlockHitResult bhr = (BlockHitResult) hr;
        LookOverlaySink sink = new ClientSink(guiGraphics, mc, bhr.getBlockPos());

        if (mc.player.getMainHandItem().getItem() instanceof ILookOverlay held) {
            held.printHook(sink, level, bhr.getBlockPos());
        } else if (level.getBlockState(bhr.getBlockPos()).getBlock() instanceof ILookOverlay ilo) {
            ilo.printHook(sink, level, bhr.getBlockPos());
        }
    }

    private static final class ClientSink implements LookOverlaySink {
        private final GuiGraphics guiGraphics;
        private final Minecraft mc;
        private final BlockPos aimedPos;

        private ClientSink(GuiGraphics guiGraphics, Minecraft mc, BlockPos aimedPos) {
            this.guiGraphics = guiGraphics;
            this.mc = mc;
            this.aimedPos = aimedPos;
        }

        @Override
        public Player player() {
            return mc.player;
        }

        @Override
        public BlockPos aimedPos() {
            return aimedPos;
        }

        @Override
        public boolean isHudVisible() {
            Options options = mc.options;
            if (!options.getCameraType().isFirstPerson()) {
                return false;
            }
            if (options.hideGui) {
                return false;
            }
            return mc.gameMode == null || mc.gameMode.getPlayerMode() != GameType.SPECTATOR;
        }

        @Override
        public void drawString(String text, int dx, int dy, int color, boolean shadow) {
            int pX = mc.getWindow().getGuiScaledWidth() / 2 + 8;
            int pZ = mc.getWindow().getGuiScaledHeight() / 2;
            guiGraphics.drawString(mc.font, text, pX + dx, pZ + dy, color, shadow);
        }

        @Override
        public void drawString(Component text, int dx, int dy, int color, boolean shadow) {
            int pX = mc.getWindow().getGuiScaledWidth() / 2 + 8;
            int pZ = mc.getWindow().getGuiScaledHeight() / 2;
            guiGraphics.drawString(mc.font, text, pX + dx, pZ + dy, color, shadow);
        }

        @Override
        public void printGeneric(Component title, int titleCol, int bgCol, List<Component> text) {
            if (!isHudVisible()) {
                return;
            }
            int pX = mc.getWindow().getGuiScaledWidth() / 2 + 8;
            int pZ = mc.getWindow().getGuiScaledHeight() / 2;
            Font font = mc.font;

            guiGraphics.drawString(font, title.getString(), pX + 1, pZ - 9, bgCol, false);
            guiGraphics.drawString(font, title.getString(), pX, pZ - 10, titleCol, false);

            for (Component line : text) {
                // Preserve per-segment sibling colors on Component lines; drawString(Font, Component, ...) respects Style colors.
                guiGraphics.drawString(font, line, pX, pZ, 0xFFFFFF, true);
                pZ += 10;
            }
        }
    }
}

