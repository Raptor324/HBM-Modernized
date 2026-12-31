package com.hbm_m.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/**
 * Side separation: client accesses ({@link Minecraft}) for code residing in common classes
 * (blocks, items, BEs, packets). Return types are intentionally the common superclasses
 * ({@link Player} instead of LocalPlayer, {@link Level} instead of ClientLevel): this way the JVM verifier
 * of the calling class never sees a client type, and the dedicated server never loads this class
 * (calls only behind an isClientSide/Dist check or from client-only hooks like animateTick).
 */
public final class ClientAccess {

    private ClientAccess() {}

    /** {@code Minecraft.getInstance().player} */
    public static Player player() {
        return Minecraft.getInstance().player;
    }

    /** {@code Minecraft.getInstance().level} */
    public static Level level() {
        return Minecraft.getInstance().level;
    }

    /** {@code Minecraft.getInstance().hitResult} */
    public static HitResult hitResult() {
        return Minecraft.getInstance().hitResult;
    }

    /** {@code mc.particleEngine.destroy(pos, state)}, only with a loaded world. */
    public static void destroyBlockParticles(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        mc.particleEngine.destroy(pos, state);
    }

    /** UI-Sound wie {@code SimpleSoundInstance.forUI(sound, pitch)}. */
    public static void playUiSound(SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
    }

    public static void showInfoToast(net.minecraft.network.chat.Component text, int ticks, int id, int rgb) {
        if (Minecraft.getInstance().level != null) {
            com.hbm_m.client.overlay.OverlayInfoToast.show(text, ticks, id, rgb);
        }
    }

    public static void showInfoToast(net.minecraft.network.chat.Component text, int ticks, int id) {
        showInfoToast(text, ticks, id, 0xFFFFFF);
    }

    public static boolean hasShiftDown() {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown();
    }
}
