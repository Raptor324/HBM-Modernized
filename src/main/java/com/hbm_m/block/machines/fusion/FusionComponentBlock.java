package com.hbm_m.block.machines.fusion;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 1:1 port of the tool behavior of {@code BlockFusionComponent} / {@code BlockToolConversion}
 * (1.7.10): a blowtorch welds the raw BSCCO coil into the finished component when the
 * player has a cast steel plate.
 *
 * <p>In the original, these are four metadata variants of one block; in this port, the variants have
 * always existed as separate blocks, so conversion sets the adjacent block instead of metadata.
 * The conversion table is 1:1 in {@code BlockToolConversion.registerRecipes()}:
 * {@code ToolType.TORCH + fusion_component:0 + STEEL.plateCast() -> fusion_component:1}.</p>
 */
public class FusionComponentBlock extends Block implements com.hbm_m.interfaces.ILookOverlay, com.hbm_m.api.block.IToolable {

    /**
     * 1:1 port of {@code BlockToolConversion.printHook}: while the player holds the blowtorch in
     * hand, the crosshair HUD shows the conversion cost. Without this display, there is no
     * hint in-game that the raw coil needs to be welded at all -
     * and the torus core only accepts the welded variant.
     */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        Player player = com.hbm_m.client.ClientAccess.player();
        if (player == null) return;
        if (!isTorch(player.getMainHandItem()) && !isTorch(player.getOffhandItem())) return;

        ItemStack plate = ModMaterialItems.stack(ModMaterials.STEEL, MaterialShape.PLATE_CAST, 1);

        java.util.List<net.minecraft.network.chat.Component> text = new java.util.ArrayList<>();
        text.add(net.minecraft.network.chat.Component.literal("Requires:")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        text.add(net.minecraft.network.chat.Component.literal("- ")
                .withStyle(net.minecraft.ChatFormatting.BLUE)
                .append(new ItemStack(ModItems.BLOWTORCH.get()).getHoverName()));
        text.add(net.minecraft.network.chat.Component.literal("- ")
                .append(plate.getHoverName())
                .append(net.minecraft.network.chat.Component.literal(" x1")));

        com.hbm_m.interfaces.ILookOverlay.printGeneric(guiGraphics,
                net.minecraft.network.chat.Component.translatable(getDescriptionId()),
                0xffff00, 0x404000, text);
    }

    public FusionComponentBlock(Properties properties) {
        super(properties);
    }

    private static boolean isTorch(ItemStack stack) {
        return stack.is(ModItems.BLOWTORCH.get()) || stack.is(ModItems.ACETYLENE_TORCH.get());
    }

    /** 1:1 {@code BlockToolConversion.onScrew}: TORCH + STEEL.plateCast() -> verschweisste Spule. */
    @Override
    public boolean onScrew(Level level, Player player, BlockPos pos, net.minecraft.core.Direction side, float fX, float fY, float fZ,
                           InteractionHand hand, com.hbm_m.api.block.IToolable.ToolType tool) {
        if (level.isClientSide()) return false;
        if (tool != com.hbm_m.api.block.IToolable.ToolType.TORCH) return false;

        // Original: InventoryUtil.doesPlayerHaveAStacks(player, list, true) - material is consumed.
        if (!consumePlate(player)) return false;

        level.setBlock(pos, ModBlocks.FUSION_COMPONENT_BSCCO_WELDED.get().defaultBlockState(), 3);
        return true;
    }

    private static boolean consumePlate(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_CAST))) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }
}
