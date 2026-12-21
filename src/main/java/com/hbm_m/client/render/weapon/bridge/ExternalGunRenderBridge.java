package com.hbm_m.client.render.weapon.bridge;

import com.hbm_m.render.anim.AnimationEnums.GunAnimation;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Client-side SPI allowing an external mod (e.g., a TACZ addon) to take over rendering
 * of individual {@code ItemGunBaseNT} stacks without HBM-Modernized knowing anything
 * about the external mod.
 *
 * <p>The external mod registers its implementation during client initialization via
 * {@link #register(ExternalGunRenderBridge)}; {@link #get()} never returns {@code null}
 * and defaults to a no-op implementation ({@link None}) when unregistered, keeping
 * behavior identical to the pre-bridge baseline.
 *
 * <p>Uses only vanilla and HBM types (no Forge/NeoForge loader or external mod imports)
 * so this class compiles cleanly across all Stonecutter targets.
 */
public abstract class ExternalGunRenderBridge {

    /** Active bridge instance; never {@code null} (defaults to {@link None}). */
    private static ExternalGunRenderBridge current = None.INSTANCE;

    /** Returns the registered bridge, or the no-op default if none is registered. */
    public static ExternalGunRenderBridge get() {
        return current;
    }

    /** Registers the external mod's bridge; {@code null} restores the no-op default. */
    public static void register(ExternalGunRenderBridge bridge) {
        current = bridge == null ? None.INSTANCE : bridge;
    }

    /**
     * Returns {@code true} if the external mod owns a valid display/model for this
     * HBM weapon stack and takes over presentation (rendering, crosshair, scope, FOV).
     * Must safely return {@code false} for arbitrary stacks (including non-weapons).
     */
    public abstract boolean isHandled(ItemStack stack);

    /**
     * Returns the external BEWLR (which delegates to {@code fallback} when
     * {@code !isHandled(stack)}), or {@code fallback} when no bridge is registered.
     */
    public abstract BlockEntityWithoutLevelRenderer resolveCustomRenderer(BlockEntityWithoutLevelRenderer fallback);

    /**
     * Optional direct hook for {@code GunItemRenderer.renderByItem} (third-person, GUI,
     * ground, item frames). Returns {@code true} if the external mod rendered the stack
     * in this context and HBM should skip its own rendering.
     */
    public abstract boolean renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay);

    /**
     * Dispatched by {@code GunClientHooks.handleAnimationPacket} when the server sends
     * {@code HbmAnimationPacket} ({@code CYCLE}, {@code CYCLE_DRY}, {@code RELOAD},
     * {@code RELOAD_CYCLE}, {@code RELOAD_END}, {@code JAMMED}, {@code INSPECT}, {@code EQUIP}).
     * The external mod translates this into its own animation pipeline.
     */
    public abstract void onGunAnimation(ItemStack stack, GunAnimation type, int receiverIndex, int gunIndex);

    /**
     * Returns {@code true} if {@code GunClientHooks.onRenderFrame} should suppress HBM's
     * native camera recoil ({@code recoilVertical}/{@code recoilHorizontal}) for this stack
     * because the external mod applies its own recoil; {@code false} keeps HBM recoil.
     */
    public abstract boolean shouldSuppressNativeRecoil(ItemStack stack);

    /**
     * Returns {@code true} if {@code WeaponRenderRegistry.bindBakedModels} should skip
     * pre-compiling native {@code WeaponPartVboRenderer} VBOs for this weapon model (saving
     * VRAM while the external mod draws it). Must always return {@code false} for
     * {@code casings.obj}, grenades, and non-weapon models.
     */
    public abstract boolean shouldSkipNativeVboBake(ResourceLocation modelLocation);

    /** No-op default active until an external mod registers a bridge. */
    private static final class None extends ExternalGunRenderBridge {

        static final None INSTANCE = new None();

        private None() { }

        @Override
        public boolean isHandled(ItemStack stack) {
            return false;
        }

        @Override
        public BlockEntityWithoutLevelRenderer resolveCustomRenderer(BlockEntityWithoutLevelRenderer fallback) {
            return fallback;
        }

        @Override
        public boolean renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            return false;
        }

        @Override
        public void onGunAnimation(ItemStack stack, GunAnimation type, int receiverIndex, int gunIndex) {
        }

        @Override
        public boolean shouldSuppressNativeRecoil(ItemStack stack) {
            return false;
        }

        @Override
        public boolean shouldSkipNativeVboBake(ResourceLocation modelLocation) {
            return false;
        }
    }
}
