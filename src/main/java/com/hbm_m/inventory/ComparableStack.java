package com.hbm_m.inventory;

import java.util.Objects;
import java.util.function.Supplier;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/**
 * Port of {@code RecipesCommon.ComparableStack} for weapon/recipe logic: an item with count, compared
 * only by item (metadata no longer exists in the port - each original meta is a separate item).
 * The item is resolved lazily on first access so configurations can reference items not yet created
 * during registration.
 */
public class ComparableStack {

    private final Supplier<? extends ItemLike> supplier;
    private Item item;
    public int stacksize;

    public ComparableStack(Supplier<? extends ItemLike> item, int stacksize) {
        this.supplier = item;
        this.stacksize = stacksize;
    }

    public ComparableStack(Supplier<? extends ItemLike> item) {
        this(item, 1);
    }

    public ComparableStack(ItemLike item, int stacksize) {
        this.supplier = null;
        this.item = item == null ? Items.AIR : item.asItem();
        this.stacksize = stacksize;
    }

    public ComparableStack(ItemLike item) {
        this(item, 1);
    }

    public ComparableStack(ItemStack stack) {
        this(stack.isEmpty() ? Items.AIR : stack.getItem(), stack.isEmpty() ? 0 : stack.getCount());
    }

    public Item getItem() {
        if (item == null) {
            ItemLike il = supplier != null ? supplier.get() : null;
            item = il == null ? Items.AIR : il.asItem();
        }
        return item;
    }

    public ItemStack toStack() {
        return new ItemStack(getItem(), stacksize);
    }

    public ComparableStack makeSingular() {
        return new ComparableStack(getItem(), 1);
    }

    public ComparableStack copy() {
        return new ComparableStack(getItem(), stacksize);
    }

    public ComparableStack copy(int stacksize) {
        return new ComparableStack(getItem(), stacksize);
    }

    public boolean matchesRecipe(ItemStack stack, boolean ignoreSize) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() != getItem()) return false;
        return ignoreSize || stack.getCount() >= stacksize;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ComparableStack other)) return false;
        return getItem() == other.getItem() && stacksize == other.stacksize;
    }

    @Override
    public int hashCode() {
        return Objects.hash(getItem(), stacksize);
    }
}
