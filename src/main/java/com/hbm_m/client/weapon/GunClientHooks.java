package com.hbm_m.client.weapon;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.client.render.weapon.bridge.ExternalGunRenderBridge;
import com.hbm_m.item.weapon.sedna.GunConfig;
import com.hbm_m.item.weapon.sedna.ItemGunBaseNT;
import com.hbm_m.item.weapon.sedna.ItemGunBaseNT.LambdaContext;
import com.hbm_m.item.weapon.sedna.Receiver;
import com.hbm_m.item.weapon.sedna.hud.IHUDComponent;
import com.hbm_m.powerarmor.ArmorTrenchmaster;
import com.hbm_m.render.anim.AnimationEnums.GunAnimation;
import com.hbm_m.render.anim.BusAnimation;
import com.hbm_m.render.anim.HbmAnimations;
import com.hbm_m.render.anim.HbmAnimations.Animation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Client side of the SEDNA weapon system (originally split across {@code ModEventHandlerClient}, {@code ModEventHandlerRenderer},
 * {@code HbmKeybinds}, {@code HbmAnimationPacket.Handler}): animation start, recoil (integrated per frame), view FOV,
 * crosshair/scope/HUD, first-person rendering, suppressing attack and block pick while a weapon is drawn.
 * Forge events are forwarded here by {@code GunClientEventsForge}.
 */
public final class GunClientHooks {

    private GunClientHooks() { }

    /** Timestamp of the previous frame for framerate-independent recoil integration. */
    private static long lastFrameNanos = 0L;

    @Nullable
    public static Player clientPlayer() {
        return Minecraft.getInstance().player;
    }

    /** Original: {@code currentScreen instanceof GUIWeaponTable}. */
    public static boolean isWeaponTableOpen() {
        var screen = Minecraft.getInstance().screen;
        return screen != null && screen.getClass().getSimpleName().equals("GUIWeaponTable");
    }

    /** Original {@code HbmAnimationPacket.Handler.handleSedna}. */
    public static void handleAnimationPacket(int typeOrdinal, int receiverIndex, int gunIndex) {
        Player player = clientPlayer();
        if (player == null) return;
        ItemStack stack = player.getMainHandItem();
        int slot = player.getInventory().selected;
        if (!stack.isEmpty() && stack.getItem() instanceof com.hbm_m.item.IAnimatedItem<?> animated) {
            handleAnimatedItem(animated, stack, slot, typeOrdinal, gunIndex);
            return;
        }
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemGunBaseNT gun)) return;
        if (typeOrdinal < 0 || typeOrdinal >= GunAnimation.values().length) return;
        GunAnimation type = GunAnimation.values()[typeOrdinal];

        // External renderer bridge (TACZ): forward the animation event before HBM sets up its
        // own bus animation (HBM processing remains unchanged).
        ExternalGunRenderBridge.get().onGunAnimation(stack, type, receiverIndex, gunIndex);

        try {
            GunConfig config = gun.getConfig(stack, gunIndex);

            if (type == GunAnimation.CYCLE) {
                if (gunIndex < gun.lastShot.length) gun.lastShot[gunIndex] = System.currentTimeMillis();
                gun.shotRand = player.level().random.nextDouble();
                Receiver[] receivers = config.getReceivers(stack);
                if (receiverIndex >= 0 && receiverIndex < receivers.length) {
                    Receiver rec = receivers[receiverIndex];
                    BiConsumer<ItemStack, LambdaContext> onRecoil = rec.getRecoil(stack);
                    if (onRecoil != null) onRecoil.accept(stack, new LambdaContext(config, player, player.getInventory(), receiverIndex));
                }
            }

            BiFunction<ItemStack, GunAnimation, BusAnimation> anims = config.getAnims(stack);
            if (anims == null) return;
            BusAnimation animation = anims.apply(stack, type);

            if (animation == null && (type == GunAnimation.ALT_CYCLE || type == GunAnimation.CYCLE_EMPTY)) {
                animation = anims.apply(stack, GunAnimation.CYCLE);
            }

            if (animation != null) {
                Minecraft.getInstance().gameRenderer.itemInHandRenderer.itemUsed(net.minecraft.world.InteractionHand.MAIN_HAND);
                boolean isReloadAnimation = type == GunAnimation.RELOAD || type == GunAnimation.RELOAD_CYCLE;
                if (isReloadAnimation && ArmorTrenchmaster.isTrenchMaster(player)) animation.setTimeMult(0.5D);
                if (slot >= 0 && slot < 9 && gunIndex < 8)
                    HbmAnimations.hotbar[slot][gunIndex] = new Animation(HbmAnimations.keyOf(stack), System.currentTimeMillis(), animation, isReloadAnimation && config.getReloadAnimSequential(stack));
            }
        } catch (Exception ignored) { }
    }

    /** Original {@code HbmAnimationPacket.Handler.handleItem} for {@link com.hbm_m.item.IAnimatedItem}. */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void handleAnimatedItem(com.hbm_m.item.IAnimatedItem item, ItemStack stack, int slot, int type, int itemIndex) {
        Enum<?>[] values = (Enum<?>[]) item.getEnum().getEnumConstants();
        if (values == null || values.length == 0) return;
        Enum<?> e = values[Math.abs(type) % values.length];
        BusAnimation animation = item.getAnimation(e, stack);
        if (animation != null && slot >= 0 && slot < 9 && itemIndex >= 0 && itemIndex < 8) {
            HbmAnimations.hotbar[slot][itemIndex] = new Animation(HbmAnimations.keyOf(stack), System.currentTimeMillis(), animation);
        }
    }

    /**
     * Original {@code ModEventHandlerClient} (TickEvent.Phase.END, 1.7.10): recoil with
     * spring rebound. The original math (impulse on offset, exponential decay,
     * rebound spring) remains unchanged, but integration runs per FRAME instead of per
     * tick: a 20 Hz step looks like stuttering at high FPS (same issue as with the
     * earlier screen-recoil version). Like {@link net.minecraft.world.entity.Entity#turn}
     * during mouse look, we write the angle every frame to {@code xRot}/{@code yRot}
     * AND {@code xRotO}/{@code yRotO} — so the kick takes effect without lerp delay and
     * rebound runs exponentially independent of framerate. Projectiles follow the kick
     * as in the original because the actual player rotation changes.
     */
    public static void onRenderFrame() {
        HbmAnimations.tick();

        Player player = clientPlayer();
        if (player == null) {
            lastFrameNanos = 0L;
            return;
        }

        long now = System.nanoTime();
        float dt;
        if (lastFrameNanos == 0L) {
            dt = 1.0F;
        } else {
            dt = Mth.clamp((now - lastFrameNanos) / 50_000_000F, 0.0F, 5.0F);
        }
        lastFrameNanos = now;

        if (!ModClothConfig.get().gunVisualRecoil) {
            ItemGunBaseNT.offsetVertical = 0;
            ItemGunBaseNT.offsetHorizontal = 0;
            ItemGunBaseNT.recoilVertical = 0;
            ItemGunBaseNT.recoilHorizontal = 0;
            return;
        }

        // As in the original: the remaining impulse is applied IN FULL per tick to rotation/offset
        // and then multiplied by recoilDecay. FPS-independent equivalent: each frame applies
        // r * (1-decay^dt)/(1-decay) (at dt=1 exact original value), then r *= decay^dt.
        // The total sum (geometric series = kick/(1-decay)) is thus independent of framerate.
        float decay = Mth.clamp(ItemGunBaseNT.recoilDecay, 0.0F, 0.999F);
        float decayStep = (float) Math.pow(decay, dt);

        // External renderer bridge (TACZ): the external mod owns camera recoil - do not apply
        // HBM kick to rotation. setupRecoil accumulates, so impulses continue decaying here
        // to prevent the static state from growing unbounded.
        ItemStack heldStack = player.getMainHandItem();
        if (heldStack.getItem() instanceof ItemGunBaseNT
                && ExternalGunRenderBridge.get().isHandled(heldStack)
                && ExternalGunRenderBridge.get().shouldSuppressNativeRecoil(heldStack)) {
            ItemGunBaseNT.recoilVertical *= decayStep;
            ItemGunBaseNT.recoilHorizontal *= decayStep;
            return;
        }

        float impulseScale = (1.0F - decayStep) / (1.0F - decay);
        // Not in original: "insane recoil" multiplies the kick by 10
        float crazy = ModClothConfig.get().gunCrazyRecoil ? 10.0F : 1.0F;
        float kickV = ItemGunBaseNT.recoilVertical * impulseScale * crazy;
        float kickH = ItemGunBaseNT.recoilHorizontal * impulseScale * crazy;

        float pitch = player.getXRot();
        float yaw = player.getYRot();
        // Only record the portion of the kick actually applied: at the pitch limit (-90/90)
        // pitch is clamped, otherwise the rebound spring pulled the full kick back down
        // and the player ended up looking lower after firing than before (Issue #268).
        float kicked = Mth.clamp(pitch - kickV, -90.0F, 90.0F);
        ItemGunBaseNT.offsetVertical += pitch - kicked;
        ItemGunBaseNT.offsetHorizontal += kickH;
        pitch = kicked;
        yaw -= kickH;

        ItemGunBaseNT.recoilVertical *= decayStep;
        ItemGunBaseNT.recoilHorizontal *= decayStep;

        // Rebound spring, also framerate-independent (original: offset *= 1-recoilRebound per tick)
        float rebound = 1.0F - (float) Math.pow(1.0F - ItemGunBaseNT.recoilRebound, dt);
        float dV = ItemGunBaseNT.offsetVertical * rebound;
        float dH = ItemGunBaseNT.offsetHorizontal * rebound;
        ItemGunBaseNT.offsetVertical -= dV;
        ItemGunBaseNT.offsetHorizontal -= dH;
        pitch += dV;
        yaw += dH;

        applyRotation(player, pitch, yaw);
    }

    /** Like {@code Entity.turn}: write angles to current AND previous rotation — no lerp lag. */
    private static void applyRotation(Player player, float pitch, float yaw) {
        pitch = Mth.clamp(pitch, -90.0F, 90.0F);
        player.setXRot(pitch);
        player.setYRot(yaw);
        player.xRotO = pitch;
        player.yRotO = yaw;
    }

    public static boolean holdingGun() {
        Player player = clientPlayer();
        // In spectator mode: no weapon HUD, no first-person rendering, no zoom.
        return player != null && !player.isSpectator() && player.getMainHandItem().getItem() instanceof ItemGunBaseNT;
    }

    /** Original {@code setupFOV}: allow the renderer to modify FOV (scope zoom). */
    public static float modifyFov(float fov) {
        Player player = clientPlayer();
        if (player == null) return fov;
        ItemStack held = player.getMainHandItem();
        ItemRenderWeaponBase renderer = GunItemRenderer.get(held);
        return renderer != null ? renderer.getViewFOV(held, fov) : fov;
    }

    /** Original {@code onRenderHand}: first-person is drawn by the weapon renderer; true = cancel vanilla hand. */
    public static boolean renderHand(float partialTicks) {
        Player player = clientPlayer();
        if (player == null) return false;
        ItemStack toRender = player.getMainHandItem();
        // External renderer bridge (TACZ) draws the weapon: false = do not cancel vanilla hand
        // so the external FirstPersonRenderHandler can handle RenderHandEvent.
        if (ExternalGunRenderBridge.get().isHandled(toRender)) return false;
        ItemRenderWeaponBase renderer = GunItemRenderer.get(toRender);
        if (renderer == null || !renderer.customFirstPerson()) return false;
        if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()
                && com.hbm_m.client.render.shader.IrisReflectionBridge.isAfterTranslucentPhase()) {
            return true;
        }
        renderer.setPerspectiveAndRender(toRender, partialTicks, Minecraft.getInstance().renderBuffers().bufferSource());
        return true;
    }

    /** Original {@code renderHUD(CROSSHAIRS)}: true = Vanilla-Fadenkreuz abbrechen. */
    public static boolean renderCrosshair(GuiGraphics g) {
        if (com.hbm_m.client.overlay.FilmingMode.isActive()) return true;
        Player player = clientPlayer();
        if (player == null) return false;
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof ItemGunBaseNT gun)) return false;
        GunConfig config = gun.getConfig(stack, 0);
        if (config.getHideCrosshair(stack) && ItemGunBaseNT.aimingProgress >= 1F) return true;
        GunHud.renderCustomCrosshairs(g, config.getCrosshair(stack));
        return true;
    }

    /** Original {@code renderHUD(HOTBAR)} + Zielfernrohr-Overlay. */
    public static void renderHotbarExtras(GuiGraphics g) {
        Player player = clientPlayer();
        if (player == null) return;
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof ItemGunBaseNT gun)) return;

        if (ItemGunBaseNT.aimingProgress == ItemGunBaseNT.prevAimingProgress && ItemGunBaseNT.aimingProgress == 1F) {
            GunConfig cfg = gun.getConfig(stack, 0);
            // External renderer bridge (TACZ) owns the scope overlay; the HUD components
            // (ammo/durability) remain unchanged below.
            if (cfg.getScopeTexture(stack) != null && !ExternalGunRenderBridge.get().isHandled(stack)) GunHud.renderScope(g, cfg.getScopeTexture(stack));
        }

        if (com.hbm_m.client.overlay.FilmingMode.isActive()) return;

        int confNo = gun.getConfigCount();
        for (int i = 0; i < confNo; i++) {
            IHUDComponent[] components = gun.getConfig(stack, i).getHUDComponents(stack);
            int bottomOffset = 0;
            if (components != null) for (IHUDComponent component : components) {
                component.renderHUDComponent(g, player, stack, bottomOffset, i);
                bottomOffset += component.getComponentHeight(player, stack);
            }
        }
    }
}
