package com.hbm_m.item;

import java.util.Set;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/**
 * Audit 7: simple block item whose original item renderer (ItemRenderBase) animates over time
 * (Stirling gear, saw, thresher, ...). Rendered via builtin/entity + AnimatedMachineItemRenderer.
 * Multiblock machines get the same behavior via {@link com.hbm_m.multiblock.MultiblockBlockItem}.
 */
public class AnimatedBlockItem extends BlockItem {

    /** Registry names of simple blocks with animated items. */
    public static final Set<String> NAMES = Set.of("autosaw", "thresher", "pump_steam", "pump_electric", "turret_sentry", "turret_sentry_damaged", "machine_precass"); // vJ: Sentry-Icon 1:1 RenderTurretSentry#getRenderer // Stirling ist jetzt Mehrblock (MultiblockBlockItem) // machine_precass: 4 манипулятора как в 1.7.10 renderArm×4 (PrecAssItemRenderer)

    public AnimatedBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    //? if forge {
    @Override
@SuppressWarnings("removal")
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.hbm_m.client.render.item.AnimatedMachineItemRenderer.instance();
            }
        });
    }
    //?} elif neoforge {
    /*@Override
@SuppressWarnings("removal")
    public void initializeClient(java.util.function.Consumer<net.neoforged.neoforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.hbm_m.client.render.item.AnimatedMachineItemRenderer.instance();
            }
        });
    }
    *///?}
}
