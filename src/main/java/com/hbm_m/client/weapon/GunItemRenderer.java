package com.hbm_m.client.weapon;

import java.util.HashMap;
import java.util.Map;

import com.hbm_m.client.handler.GunLivingRenderTracker;
import com.hbm_m.client.render.weapon.bridge.ExternalGunRenderBridge;
import com.hbm_m.client.weapon.ItemRenderWeaponBase.ItemRenderType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Bruecke von 1.20-Itemdarstellung zu den 1.7.10-{@link ItemRenderWeaponBase}-Renderern (Original
 * {@code MinecraftForgeClient.registerItemRenderer} in {@code GunFactoryClient}). Die Item-Modelle sind
 * {@code builtin/entity} mit Einheits-Anzeigetransformationen; die Original-Transformationen (Hand, Inventar,
 * Boden) werden hier nachgestellt. Erstperson zeichnet {@link GunClientHooks} ueber das RenderHand-Ereignis.
 */
public class GunItemRenderer extends BlockEntityWithoutLevelRenderer {

    public static final GunItemRenderer INSTANCE = new GunItemRenderer();

    /** Original {@code MinecraftForgeClient.registerItemRenderer(item, renderer)}. */
    public static final Map<Item, ItemRenderWeaponBase> RENDERERS = new HashMap<>();

    public static void register(Item item, ItemRenderWeaponBase renderer) {
        RENDERERS.put(item, renderer);
    }

    public static ItemRenderWeaponBase get(ItemStack stack) {
        return stack.isEmpty() ? null : RENDERERS.get(stack.getItem());
    }

    private GunItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        // Externe Renderer-Bridge (TACZ): wenn der externe Mod diesen Stack hier zeichnet, sofort zurueck.
        if (ExternalGunRenderBridge.get().renderByItem(stack, ctx, ps, buffers, light, overlay)) return;
        ItemRenderWeaponBase renderer = get(stack);
        if (renderer == null) return;
        if (ctx == ItemDisplayContext.GUI && !renderer.hasInventoryModel()) {
            //? if < 26.1 {
            net.minecraft.client.renderer.entity.ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
            net.minecraft.client.resources.model.BakedModel model = itemRenderer.getModel(stack, null, null, 0);
            net.minecraft.client.resources.model.BakedModel guiModel = model.applyTransform(ItemDisplayContext.GUI, new PoseStack(), false);
            itemRenderer.renderModelLists(guiModel, stack, light, overlay, ps,
                    net.minecraft.client.renderer.entity.ItemRenderer.getFoilBufferDirect(
                            buffers, net.minecraft.client.renderer.Sheets.translucentCullBlockSheet(), true, stack.hasFoil()));
            //?}
            // [26.x] Das flache Inventarsymbol waehlt schon die Item-Definition (minecraft:select, display_context=gui).
            return;
        }
        boolean firstPerson = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        if (firstPerson && renderer.customFirstPerson()) return;

        ps.pushPose();
        boolean prevGuiLighting = GunGL.isGuiLighting();
        try {
            ps.translate(0.5, 0.5, 0.5); // ItemRenderer verschiebt vor dem BEWLR um -0.5

            GunGL.begin(ps, buffers, light, overlay);
            ItemRenderWeaponBase.interp = com.hbm_m.platform.RenderHooks.getPartialTickRaw();

            // GUI-Zeichnungen muessen die GUI-Lichtflagge setzen, BEVOR das Modell gezeichnet wird.
            // ItemRenderGrenade & Co. ueberschreiben renderItem() und umgehen damit das
            // setGuiLighting(true) aus ItemRenderWeaponBase.renderItem (INVENTORY-Zweig) - ohne
            // die Flagge nimmt WeaponPartVboRenderer unter Iris/Oculus den Gbuffer-Pfad (zeichnet
            // in den Welt-Gbuffer statt in den GUI-Framepuffer) und das Item bleibt unsichtbar;
            // ausserdem zeigen die Lichtrichtungen in die falsche Richtung. Hier zentral gesetzt,
            // damit jedes ItemRenderWeaponBase-Override abgedeckt ist.
            if (ctx == ItemDisplayContext.GUI) {
                GunGL.setGuiLighting(true);
            }

            switch (ctx) {
                case GUI -> {
                    // 1.7.10-Inventar: Pixelraum 0..16 mit Y nach unten
                    ps.translate(-0.5, 0.5, 0);
                    com.hbm_m.client.render.item.OrigInventoryTransform.scaleSafe(ps, 1F / 16F, -1F / 16F, 1F / 16F); // vJ: Normalen
                    renderer.renderItem(ItemRenderType.INVENTORY, stack);
                }
                case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                    // zurueck in den 1.7.10-Armraum: ItemInHandLayer dreht -90 X, 180 Y und verschiebt (1/16, 1/8, -10/16)
                    boolean left = ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
                    ps.translate((left ? 1 : -1) / 16F, -0.125F, 0.625F);
                    ps.mulPose(Axis.YP.rotationDegrees(-180));
                    ps.mulPose(Axis.XP.rotationDegrees(90));
                    ps.translate(-0.0625F, 0.4375F, 0.0625F);
                    if (renderer.isFull3D()) {
                        // RenderBiped.renderEquippedItems (1.7.10), isFull3D-Zweig (z.B. RedstoneSword)
                        ps.translate(0F, 0.1875F, 0F);
                        ps.scale(0.625F, -0.625F, 0.625F);
                        ps.mulPose(Axis.XP.rotationDegrees(-100));
                        ps.mulPose(Axis.YP.rotationDegrees(45));
                    } else {
                        // RenderBiped.renderEquippedItems (1.7.10), flacher Zweig
                        ps.translate(0.25F, 0.1875F, -0.1875F);
                        ps.scale(0.375F, 0.375F, 0.375F);
                        ps.mulPose(Axis.ZP.rotationDegrees(60));
                        ps.mulPose(Axis.XP.rotationDegrees(-90));
                        ps.mulPose(Axis.ZP.rotationDegrees(20));
                    }
                    // Forge 1.7.10 ForgeHooksClient.renderEquippedItem-Basismatrix (beide Haende, DEF-04)
                    ps.translate(0F, -0.3F, 0F);
                    ps.scale(1.5F, 1.5F, 1.5F);
                    ps.mulPose(Axis.YP.rotationDegrees(50));
                    ps.mulPose(Axis.ZP.rotationDegrees(335));
                    ps.translate(-0.9375F, -0.0625F, 0F);
                    // Halter der dargestellten Waffe (BEWLR hat keinen Entity-Parameter), sonst LocalPlayer
                    LivingEntity holder = GunLivingRenderTracker.current();
                    if (holder == null) holder = Minecraft.getInstance().player;
                    boolean isAkimbo = renderer.isAkimbo(holder);
                    if (left && isAkimbo) {
                        GunGL.pushMatrix();
                        renderer.setupThirdPersonAkimbo(stack);
                        renderer.renderEquippedAkimbo(stack, holder);
                        GunGL.popMatrix();
                    } else {
                        renderer.renderItem(ItemRenderType.EQUIPPED, stack, null, holder);
                    }
                }
                case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                    // Original ItemRenderChainsaw/ItemRenderCrucible setzten player.isSwingInProgress=false und
                    // unterdrueckten damit Schwung-Translation und -Rotationen der 1.7.10-Basismatrix. 1.20/1.21
                    // legt dieselben Transformationen VOR dem BEWLR-Aufruf in die Pose -> hier rechnerisch
                    // zuruecknehmen, sonst liegt der Vanilla-Schwung doppelt auf der eigenen SWING_ROT-Animation.
                    if (renderer.suppressVanillaSwing()) {
                        Player player = Minecraft.getInstance().player;
                        if (player != null) {
                            float swing = player.getAttackAnim(com.hbm_m.platform.RenderHooks.getPartialTickRaw());
                            if (swing > 0.0F) {
                                int side = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1 : 1;
                                float f1 = Mth.sin(swing * swing * (float) Math.PI);
                                float f2 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
                                float f3 = Mth.sin(Mth.sqrt(swing) * (float) (Math.PI * 2.0));
                                float f4 = Mth.sin(swing * (float) Math.PI);
                                ps.mulPose(Axis.YP.rotationDegrees(side * 45F));                 // invers zu YP(-45)
                                ps.mulPose(Axis.XP.rotationDegrees(f2 * 80F));                   // invers zu XP(-80)
                                ps.mulPose(Axis.ZP.rotationDegrees(side * f2 * 20F));            // invers zu ZP(-20)
                                ps.mulPose(Axis.YP.rotationDegrees(side * (f1 * 20F - 45F)));    // invers zu YP(45-20)
                                ps.translate(side * 0.4F * f2, -0.2F * f3, 0.2F * f4);           // invers zu Vanilla-Schwung-Translation
                            }
                        }
                    }
                    // 1.7.10 ItemRenderer.renderItemInFirstPerson -> ItemRenderer.renderItem -> ForgeHooksClient.renderEquippedItem:
                    // Translate (0.56, -0.52, -0.72) + Equip-Progress macht die Vanilla-Hand; hier folgen
                    // rotate 45 Y, scale 0.4 und die ForgeHooksClient.renderEquippedItem-Basismatrix.
                    ps.mulPose(Axis.YP.rotationDegrees(45));
                    ps.scale(0.4F, 0.4F, 0.4F);
                    ps.translate(0F, -0.3F, 0F);
                    ps.scale(1.5F, 1.5F, 1.5F);
                    ps.mulPose(Axis.YP.rotationDegrees(50));
                    ps.mulPose(Axis.ZP.rotationDegrees(335));
                    ps.translate(-0.9375F, -0.0625F, 0F);
                    renderer.renderItem(ItemRenderType.EQUIPPED_FIRST_PERSON, stack, null, Minecraft.getInstance().player);
                }
                case GROUND, FIXED, HEAD, NONE -> {
                    ps.scale(0.5F, 0.5F, 0.5F);
                    renderer.renderItem(ItemRenderType.ENTITY, stack);
                }
                default -> { }
            }
        } finally {
            GunGL.setGuiLighting(prevGuiLighting);
            GunGL.end();
            ps.popPose();
        }
    }
}
