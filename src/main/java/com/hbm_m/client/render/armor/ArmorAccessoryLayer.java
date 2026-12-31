package com.hbm_m.client.render.armor;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.armormod.util.ArmorModificationHelper;
import com.hbm_m.client.render.armor.accessory.CloakAccessoryRenderer;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Unified render layer for 3D armor accessories across all four armor slots,
 * all installed {@code ItemArmorMod} slots, player-specific back accessories,
 * and custom developer/contributor capes. Dispatches all rendering through {@link ArmorAccessoryRegistry}.
 */
public class ArmorAccessoryLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    public ArmorAccessoryLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(@NotNull PoseStack pose, @NotNull MultiBufferSource buffer, int light, @NotNull T entity,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        M parentModel = getParentModel();
        ItemStack chestStack = ItemStack.EMPTY;
        boolean chestHasCloak = false;

        // 1. All 4 armor slots: slot-validated worn accessory + any installed ItemArmorMod with a registered renderer.
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty()) continue;

            if (slot == EquipmentSlot.CHEST) {
                chestStack = stack;
            }

            ArmorAccessoryRenderer worn = ArmorAccessoryRegistry.getWornRenderer(slot, stack);
            if (worn != null) {
                if (slot == EquipmentSlot.CHEST && worn instanceof CloakAccessoryRenderer) {
                    chestHasCloak = true;
                }
                worn.render(pose, buffer, light, entity, parentModel, slot, stack, partialTick);
            }

            if (ArmorModificationHelper.canHaveMods(stack)) {
                ArmorModificationHelper.forEachInstalledMod(
                        stack,
                        ArmorAccessoryRegistry::getArmorModRenderer,
                        ArmorAccessoryRenderer::requiresModStack,
                        (modRenderer, modStack) -> modRenderer.render(
                                pose, buffer, light, entity, parentModel, slot, modStack, partialTick));
            }
        }

        if (!(entity instanceof Player player)) {
            return;
        }

        // 2. Original ModEventHandlerClient.onRenderArmorEvent: player-specific accessories
        //    only when wearing no chestplate and not invisible.
        if (chestStack.isEmpty() && !player.hasEffect(MobEffects.INVISIBILITY)) {
            PlayerAccessoryRenderer special = ArmorAccessoryRegistry.getPlayerSpecialRenderer(player);
            if (special != null) {
                special.render(pose, buffer, light, player, parentModel, partialTick);
            }
        }

        // 3. Developer/contributor capes (original RenderAccessoryUtility.getCloakFromPlayer)
        //    when not already wearing a cape item or elytra.
        if (!chestHasCloak && !RenderHooks.isWearingElytra(chestStack) && !player.isInvisible()) {
            ResourceLocation cape = ArmorAccessoryRegistry.getPlayerCape(player);
            if (cape != null) {
                CloakAccessoryRenderer.renderCloak(pose, buffer, light, player, parentModel, cape, partialTick);
            }
        }
    }
}
