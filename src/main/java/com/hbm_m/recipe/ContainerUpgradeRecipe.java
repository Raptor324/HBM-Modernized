package com.hbm_m.recipe;

import com.hbm_m.platform.StackNbt;

import com.google.gson.JsonObject;
import com.hbm_m.block.machines.MachineMassStorageBlock;
import com.hbm_m.block.machines.crates.BaseCrateBlock;
import com.hbm_m.item.crates.CrateItem;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import com.hbm_m.platform.BlockEntityItemData;

/**
 * 1:1 port of {@code com.hbm.crafting.handlers.ContainerUpgradeCraftingHandler}: a shaped recipe whose
 * result copies the NBT data of the first crate ({@code BlockStorageCrate}) or first mass storage in the grid
 * - so the contents carry over (original: safe from steel crate).
 *
 * <p>The pattern itself is a regular {@code crafting_shaped} JSON, just with type
 * {@code hbm_m:container_upgrade}. Original note on the safe: "voids the last few slots when placed, because a
 * safe's inventory is smaller than a crate's one" - in the port, the inventory is truncated to the result's
 * slot count right upon crafting, because otherwise the port handler grows back to the old size on load.</p>
 */
public class ContainerUpgradeRecipe extends ShapedRecipe {

    //? if < 1.21.1 {
    public ContainerUpgradeRecipe(ShapedRecipe base) {
        super(base.getId(), base.getGroup(), base.category(), base.getWidth(), base.getHeight(), base.getIngredients(),
                base.getResultItem(null), base.showNotification());
    }

    @Override
    public ItemStack assemble(net.minecraft.world.inventory.CraftingContainer inv, net.minecraft.core.RegistryAccess registries) {
        ItemStack result = super.assemble(inv, registries);
        ItemStack source = firstContainer(inv);
        if (source == null) return result;
        result.setTag(source.getTag() == null ? null : source.getTag().copy());
        trim(result);
        return result;
    }

    /** Original {@code getFirstContainer}: grid row by row, first crate or first mass storage. */
    private static ItemStack firstContainer(net.minecraft.world.inventory.CraftingContainer inv) {
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            Block block = Block.byItem(stack.getItem());
            if (block instanceof BaseCrateBlock || block instanceof MachineMassStorageBlock) return stack;
        }
        return null;
    }
    //?} elif >=26.1 {
    /*// 26.x: Konstruktor aus CommonInfo/BookInfo/Muster/ItemStackTemplate (Accessor-Mixins), assemble ohne Registries.
    public ContainerUpgradeRecipe(ShapedRecipe base) {
        super(((com.hbm_m.platform.legacy.mixin.NormalCraftingRecipeAccessor) base).hbm_m$commonInfo(),
                ((com.hbm_m.platform.legacy.mixin.NormalCraftingRecipeAccessor) base).hbm_m$bookInfo(),
                base.pattern, ((com.hbm_m.platform.legacy.mixin.ShapedRecipeAccessor) base).hbm_m$result());
    }

    @Override
    public ItemStack assemble(net.minecraft.world.item.crafting.CraftingInput inv) {
        ItemStack result = super.assemble(inv);
        ItemStack source = firstContainer(inv);
        if (source == null) return result;
        result = source.transmuteCopy(result.getItem(), result.getCount());
        trim(result);
        return result;
    }

    // Original getFirstContainer: Gitter zeilenweise, erste Kiste oder erster Massenspeicher.
    private static ItemStack firstContainer(net.minecraft.world.item.crafting.CraftingInput inv) {
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            Block block = Block.byItem(stack.getItem());
            if (block instanceof BaseCrateBlock || block instanceof MachineMassStorageBlock) return stack;
        }
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public RecipeSerializer<ShapedRecipe> getSerializer() {
        return (RecipeSerializer) Serializer.INSTANCE.vanilla();
    }
    *///?} else {
    /*public ContainerUpgradeRecipe(ShapedRecipe base) {
        super(base.getGroup(), base.category(), base.pattern, base.getResultItem(null), base.showNotification());
    }

    @Override
    public ItemStack assemble(net.minecraft.world.item.crafting.CraftingInput inv, net.minecraft.core.HolderLookup.Provider registries) {
        ItemStack result = super.assemble(inv, registries);
        ItemStack source = firstContainer(inv);
        if (source == null) return result;
        // setTag(copy): alle Daten der Vorlage, nichts vom Rezeptergebnis
        result = source.transmuteCopy(result.getItem(), result.getCount());
        trim(result);
        return result;
    }

    // Original getFirstContainer: Gitter zeilenweise, erste Kiste oder erster Massenspeicher.
    private static ItemStack firstContainer(net.minecraft.world.item.crafting.CraftingInput inv) {
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            Block block = Block.byItem(stack.getItem());
            if (block instanceof BaseCrateBlock || block instanceof MachineMassStorageBlock) return stack;
        }
        return null;
    }
    *///?}

    /** Truncate crate inventory ({@code BlockEntityTag.inventory}) to the result's slot count. */
    private static void trim(ItemStack result) {
        if (!(result.getItem() instanceof CrateItem crate)) return;
        CompoundTag be = com.hbm_m.platform.BlockEntityItemData.read(result);
        if (be == null) return;
        if (!be.contains("inventory", Tag.TAG_COMPOUND)) return;
        CompoundTag inventory = be.getCompound("inventory");
        int size = crate.getTotalSlots();
        if (inventory.contains("Size", Tag.TAG_INT) && inventory.getInt("Size") > size) inventory.putInt("Size", size);
        if (inventory.contains("Items", Tag.TAG_LIST)) {
            ListTag items = inventory.getList("Items", Tag.TAG_COMPOUND);
            ListTag kept = new ListTag();
            for (int i = 0; i < items.size(); i++) {
                CompoundTag entry = items.getCompound(i);
                if (entry.getInt("Slot") < size) kept.add(entry);
            }
            inventory.put("Items", kept);
        }
        // 1.21.1: BLOCK_ENTITY_DATA is a copy -> write back (1.20.1: live tag, nothing to do)
        com.hbm_m.platform.BlockEntityItemData.writeBack(result, be);
    }

    //? if <26.1 {
    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.CONTAINER_UPGRADE.get();
    }
    //?}

    //? if < 1.21.1 {
    /** Liest/schreibt wie {@code crafting_shaped}. */
    public static class Serializer implements RecipeSerializer<ContainerUpgradeRecipe> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public ContainerUpgradeRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new ContainerUpgradeRecipe(RecipeSerializer.SHAPED_RECIPE.fromJson(id, json));
        }

        @Override
        public ContainerUpgradeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new ContainerUpgradeRecipe(RecipeSerializer.SHAPED_RECIPE.fromNetwork(id, buf));
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ContainerUpgradeRecipe recipe) {
            RecipeSerializer.SHAPED_RECIPE.toNetwork(buf, recipe);
        }
    }
    //?} elif <26.1 {
    /*// Liest/schreibt wie crafting_shaped.
    public static class Serializer implements RecipeSerializer<ContainerUpgradeRecipe> {
        public static final Serializer INSTANCE = new Serializer();
        private static final com.mojang.serialization.MapCodec<ContainerUpgradeRecipe> CODEC =
                ShapedRecipe.Serializer.CODEC.xmap(ContainerUpgradeRecipe::new, r -> r);
        private static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, ContainerUpgradeRecipe> STREAM_CODEC =
                ShapedRecipe.Serializer.STREAM_CODEC.map(ContainerUpgradeRecipe::new, r -> r);

        @Override
        public com.mojang.serialization.MapCodec<ContainerUpgradeRecipe> codec() {
            return CODEC;
        }

        @Override
        public net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, ContainerUpgradeRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
    *///?} else {
    /*// 26.x: RecipeSerializer ist ein finaler Record aus Codec + StreamCodec; INSTANCE liefert ihn über vanilla()
    // (Registrierung über die Regel mc26_recipe_serializer_register).
    public static class Serializer {
        public static final Serializer INSTANCE = new Serializer();
        private static final com.mojang.serialization.MapCodec<ContainerUpgradeRecipe> CODEC =
                ShapedRecipe.MAP_CODEC.xmap(ContainerUpgradeRecipe::new, r -> r);
        private static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, ContainerUpgradeRecipe> STREAM_CODEC =
                ShapedRecipe.STREAM_CODEC.map(ContainerUpgradeRecipe::new, r -> r);
        private static final RecipeSerializer<ContainerUpgradeRecipe> VANILLA = new RecipeSerializer<>(CODEC, STREAM_CODEC);

        public RecipeSerializer<ContainerUpgradeRecipe> vanilla() {
            return VANILLA;
        }
    }
    *///?}
}
