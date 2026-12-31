package com.hbm_m.item.crates;

import com.hbm_m.platform.StackNbt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.crates.BaseCrateBlockEntity;
import com.hbm_m.inventory.menu.BaseCrateMenu;
import com.hbm_m.item.ItemKeyPin;
import com.hbm_m.item.tool.ItemKey;
import com.hbm_m.platform.PlatformHooks;

import dev.architectury.registry.menu.MenuRegistry;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.hbm_m.platform.BlockHooks;

/**
 * 1:1 port of {@code ItemBlockStorageCrate.onItemRightClick} + {@code InventoryCrate}: with
 * {@code CRATE_OPEN_HELD}, a crate opens directly from the hand. Contents remain in the item
 * ({@code BlockEntityTag} just like when mined) and are written back on every change; a lock
 * opens only if a matching key is in the inventory, and spiders jump out at the player.
 */
public final class HeldCrate {

    private HeldCrate() {}

    public static final Random rand = new Random();
    /** Original {@code TileEntityCrateBase.numSpiders}. */
    private static final int NUM_SPIDERS = 3;

    /** Original {@code onItemRightClick} (Server, Stapelgroesse 1). */
    public static void tryOpen(ServerPlayer player, ItemStack stack, Block block) {
        CompoundTag beTag = readBlockEntityTag(stack);

        if (beTag != null && beTag.getBoolean("isLocked")) {
            int lock = beTag.getInt("lock");
            for (ItemStack item : player.getInventory().items) {
                if (item.isEmpty()) continue; // no item
                if (!(item.getItem() instanceof ItemKey)) continue; // no key
                if (!StackNbt.has(item)) continue; // without NBT it opens nothing anyway
                if (ItemKeyPin.getPins(item) == lock) { // passende Stifte
                    spawnSpiders(player, stack);
                    open(player, stack, block);
                    break;
                }
            }
            return; // Locked: stop here
        }

        spawnSpiders(player, stack);
        open(player, stack, block);
    }

    private static void open(ServerPlayer player, ItemStack stack, Block block) {
        if (!(block instanceof EntityBlock entityBlock)) return;
        // outside the world: the client finds no block entity there and builds its empty counterpart
        BlockPos fake = new BlockPos(0, player.level().getMinBuildHeight() - 1, 0);
        BlockEntity be = entityBlock.newBlockEntity(fake, block.defaultBlockState());
        if (!(be instanceof BaseCrateBlockEntity crate)) return;
        crate.setLevel(player.level());

        CompoundTag beTag = readBlockEntityTag(stack);
        if (beTag != null) BlockHooks.loadCustomOnly(crate, beTag, player.level().registryAccess());

        // InventoryCrate: random key when no NBT is present so the open crate does not stack
        if (!StackNbt.has(stack) && beTag == null) {
            StackNbt.putLong(stack, "stacklock", rand.nextLong());
        }

        MenuProvider provider = new MenuProvider() {
            @Override
            public Component getDisplayName() {
                // InventoryCrate.getInventoryName: umbenannte Kiste behaelt ihren Namen
                return StackNbt.hasCustomName(stack) ? stack.getHoverName() : crate.getDisplayName();
            }

            @Override
            public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player p) {
                return crate.createMenu(id, inv, p);
            }
        };

        MenuRegistry.openExtendedMenu(player, provider, buf -> buf.writeBlockPos(fake));
        if (player.containerMenu instanceof BaseCrateMenu menu && menu.getBlockEntity() == crate) {
            menu.bindHeldCrate(stack);
            // ItemInventory.openInventory: open at player, pitch 0.8
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    com.hbm_m.sound.ModSounds.CRATE_OPEN.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.8F);
        }
    }

    /** Original {@code spawnSpiders(player, world, ItemStack)}: three cave spiders around the player. */
    private static void spawnSpiders(ServerPlayer player, ItemStack crate) {
        CompoundTag beTag = readBlockEntityTag(crate);
        if (beTag == null || !beTag.getBoolean("spiders")) return;
        Random random = new Random();

        for (int i = 0; i < NUM_SPIDERS; i++) {
            CaveSpider spider = EntityType.CAVE_SPIDER.create(player.level());
            if (spider == null) continue;
            spider.moveTo(player.getX() + random.nextGaussian() * 2, player.getY() + 1, player.getZ() + random.nextGaussian() * 2, random.nextFloat(), 0);
            spider.setTarget(player);
            player.level().addFreshEntity(spider);
        }

        beTag.remove("spiders");
        writeBlockEntityTag(crate, beTag);
    }

    /** Original {@code InventoryCrate.markDirty}: write contents immediately to item, refresh stack lock. */
    public static void markDirty(BaseCrateBlockEntity crate, ItemStack target) {
        clearBlockEntityTag(target);
        // just like when mined: empty, unlocked crates without spiders carry no contents
        if (!crate.isEmpty() || crate.isLocked() || crate.hasSpiders) crate.saveToItem(target);
        // never remove the entire tag - without it the open crate would become stackable
        removeRootKey(target, "stacklock");
        StackNbt.putLong(target, "stacklock", rand.nextLong());
    }

    /** Original {@code InventoryCrate.closeInventory}: 6 kB check, then stack lock only if data remains. */
    public static void closeInventory(BaseCrateBlockEntity crate, ItemStack target, Player player) {
        markDirty(crate, target);
        checkNBT(crate, target, player);

        removeRootKey(target, "stacklock");
        // no data left -> remove tag, crate stackable again; otherwise new stack lock
        if (StackNbt.has(target) || readBlockEntityTag(target) != null) {
            StackNbt.putLong(target, "stacklock", rand.nextLong());
        }
    }

    /** Original {@code ItemInventory.checkNBT}: if over 6000 bytes compressed, contents are ejected. */
    private static void checkNBT(BaseCrateBlockEntity crate, ItemStack target, Player player) {
        //? if < 1.21.1 {
        CompoundTag nbt = target.getTag();
        //?} else {
        /*CompoundTag nbt = readBlockEntityTag(target);
        *///?}
        if (nbt == null || nbt.isEmpty()) return;

        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(nbt, out);

            if (out.size() > 6000) {
                player.sendSystemMessage(Component.literal("Warning: Container NBT exceeds 6kB, contents will be ejected!").withStyle(ChatFormatting.RED));
                var handler = crate.getItemHandler();
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        Containers.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), stack.copy());
                        handler.setStackInSlot(i, ItemStack.EMPTY);
                    }
                }
                // return null; // Reset.
                StackNbt.set(target, null);
                clearBlockEntityTag(target);
            }
        } catch (IOException ignored) { }
    }

    // ---- Version wrappers for BlockEntityTag ----

    public static @Nullable CompoundTag readBlockEntityTag(ItemStack stack) {
        return com.hbm_m.platform.BlockEntityItemData.read(stack);
    }

    private static void writeBlockEntityTag(ItemStack stack, CompoundTag tag) {
        //? if < 1.21.1 {
        if (tag.isEmpty()) stack.removeTagKey("BlockEntityTag");
        else stack.addTagElement("BlockEntityTag", tag);
        //?} else {
        /*if (tag.isEmpty()) stack.remove(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        else com.hbm_m.platform.BlockEntityItemData.writeBack(stack, tag); // behaelt die Pflicht-"id" (Issue #220)
        *///?}
    }

    private static void clearBlockEntityTag(ItemStack stack) {
        //? if < 1.21.1 {
        stack.removeTagKey("BlockEntityTag");
        //?} else {
        /*stack.remove(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        *///?}
    }

    private static void removeRootKey(ItemStack stack, String key) {
        //? if < 1.21.1 {
        stack.removeTagKey(key);
        //?} else {
        /*CompoundTag t = StackNbt.copy(stack);
        if (t != null && t.contains(key)) { t.remove(key); StackNbt.set(stack, t); }
        *///?}
    }
}
