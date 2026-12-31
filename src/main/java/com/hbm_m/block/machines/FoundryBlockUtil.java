package com.hbm_m.block.machines;

import com.hbm_m.blockentity.machines.MachineFoundryBaseBlockEntity;
import com.hbm_m.inventory.material.Mats.MaterialStack;
import com.hbm_m.item.material.ItemScraps;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.Level;

/** Shared interactions for the original's foundry blocks (shovel empties contents, breaking drops contents as scrap). */
public final class FoundryBlockUtil {

    private FoundryBlockUtil() { }

    /** Original: {@code ItemTool} with tool class "shovel". */
    public static boolean isShovel(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ShovelItem || stack.is(ItemTags.SHOVELS));
    }

    /** Original {@code onBlockActivated} with shovel: give contents as scrap to the player, otherwise drop nearby. */
    public static void shovelOut(Level world, BlockPos pos, Player player, MachineFoundryBaseBlockEntity cast, double maxY) {
        if (cast.amount > 0 && cast.type != null) {
            ItemStack scrap = ItemScraps.create(new MaterialStack(cast.type, cast.amount));
            if (!player.getInventory().add(scrap)) {
                world.addFreshEntity(new ItemEntity(world, pos.getX() + 0.5, pos.getY() + maxY, pos.getZ() + 0.5, scrap));
            } else {
                player.inventoryMenu.broadcastChanges();
            }
            cast.amount = 0;
            cast.type = null;
            cast.markForUpdate();
        }
    }

    /** Original {@code breakBlock}: remaining material drops as scrap. */
    public static void dropContents(Level world, BlockPos pos, MachineFoundryBaseBlockEntity cast, double maxY) {
        if (cast.amount > 0 && cast.type != null) {
            ItemStack scrap = ItemScraps.create(new MaterialStack(cast.type, cast.amount));
            if (!scrap.isEmpty()) world.addFreshEntity(new ItemEntity(world, pos.getX() + 0.5, pos.getY() + maxY, pos.getZ() + 0.5, scrap));
            cast.amount = 0; //just for safety
        }
    }
}
