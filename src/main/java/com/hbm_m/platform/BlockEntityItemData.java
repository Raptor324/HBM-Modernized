package com.hbm_m.platform;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * Block entity data on items (Phase C, P3).
 * 1.20.1: {@code BlockEntityTag} sub-tag in item NBT (loaded by vanilla BlockItem on placement).
 * 1.21.1: {@code DataComponents.BLOCK_ENTITY_DATA} component (with "id"; loaded by vanilla BlockItem on placement).
 * Legacy 1.21.1 stacks with {@code BlockEntityTag} in CUSTOM_DATA continue to be recognized when reading.
 */
public final class BlockEntityItemData {
    private BlockEntityItemData() {}

    public static final String KEY = "BlockEntityTag";
    public static final String STATE_KEY = "BlockStateTag";

    /**
     * Block state on items ({@code BlockStateTag}; formerly BlockStateItemData).
     * 1.20.1: {@code BlockStateTag} sub-tag in item NBT; vanilla BlockItem applies it on placement.
     * 1.21.1: the same sub-tag remains in CUSTOM_DATA (custom readers, recipes), alongside the
     * {@code DataComponents.BLOCK_STATE} component. Scalars go through {@link StackNbt#scalarToString}
     * (getAsString on NumericTag produces "1b" suffixes that BlockItemStateProperties does not parse).
     */
    public static void putState(ItemStack stack, CompoundTag bst) {
        StackNbt.edit(stack, tag -> tag.put(STATE_KEY, bst.copy()));
        //? if >= 1.21.1 {
        /*java.util.Map<String, String> props = new java.util.LinkedHashMap<>();
        for (String k : bst.getAllKeys()) props.put(k, StackNbt.scalarToString(bst.get(k)));
        stack.set(net.minecraft.core.component.DataComponents.BLOCK_STATE, new net.minecraft.world.item.component.BlockItemStateProperties(props));
        *///?}
    }

    /**
     * BE data or {@code null}. 1.20.1: live sub-tag ({@code getTagElement}); 1.21.1: copy -
     * call {@link #writeBack} after modifications.
     */
    @Nullable
    public static CompoundTag read(ItemStack stack) {
        //? if < 1.21.1 {
        return stack.getTagElement(KEY);
        //?} elif <26.1 {
        /*net.minecraft.world.item.component.CustomData data = stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        if (data != null) return data.copyTag();
        CompoundTag custom = StackNbt.read(stack);
        return custom != null && custom.contains(KEY, net.minecraft.nbt.Tag.TAG_COMPOUND) ? custom.getCompound(KEY).copy() : null;
        *///?} else {
        /*// 26.x: BLOCK_ENTITY_DATA ist TypedEntityData (Typ + Tag); die alte Kopie samt "id".
        net.minecraft.world.item.component.TypedEntityData<BlockEntityType<?>> typed = stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        if (typed != null) return typed.getUnsafe().copy();
        CompoundTag custom26 = StackNbt.read(stack);
        return custom26 != null && custom26.contains(KEY) ? custom26.getCompound(KEY).copy() : null;
        *///?}
    }

    public static boolean has(ItemStack stack) {
        return read(stack) != null;
    }

    /** After modifying a tag obtained via {@link #read}. 1.20.1: no-op (tag is live). */
    public static void writeBack(ItemStack stack, CompoundTag tag) {
        //? if >= 26.1 {
        /*net.minecraft.world.item.component.TypedEntityData<BlockEntityType<?>> typed = stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        if (typed != null) {
            CompoundTag t = tag.copy();
            t.remove("id");
            stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.TypedEntityData.of(typed.type(), t));
        } else {
            CompoundTag custom = StackNbt.read(stack);
            if (custom != null && custom.contains(KEY)) StackNbt.orCreate(stack).put(KEY, tag.copy());
        }
        *///?} elif >= 1.21.1 {
        /*net.minecraft.world.item.component.CustomData old = stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        if (old != null) {
            CompoundTag t = tag.copy();
            if (!t.contains("id")) {
                CompoundTag o = old.copyTag();
                if (o.contains("id")) t.putString("id", o.getString("id"));
            }
            stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.CustomData.of(t));
        } else {
            CompoundTag custom = StackNbt.read(stack);
            if (custom != null && custom.contains(KEY)) StackNbt.orCreate(stack).put(KEY, tag.copy());
        }
        *///?}
    }

    /**
     * Set BE data to be loaded into the block entity {@code type} when placing the block.
     * 1.20.1: {@code BlockEntityTag} in item NBT (same as previous {@code StackNbt.orCreate(stack).put(..)}).
     */
    public static void write(ItemStack stack, BlockEntityType<?> type, CompoundTag tag) {
        //? if < 1.21.1 {
        StackNbt.orCreate(stack).put(KEY, tag);
        //?} elif <26.1 {
        /*net.minecraft.world.item.BlockItem.setBlockEntityData(stack, type, tag);
        *///?} else {
        /*CompoundTag t = tag.copy();
        t.remove("id");
        stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.TypedEntityData.of(type, t));
        *///?}
    }
}
