package com.hbm_m.item.special;

import com.hbm_m.platform.StackNbt;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1:1 {@code com.hbm.items.special.ItemHot}: glows after heating ("heat" in NBT) and cools down by 1 per tick in
 * the inventory; at 0, the NBT is removed completely as in the original. In the inventory, the "_hot" icon is
 * overlaid with opacity = heat ({@code ItemRendererHot}, port: {@code HotItemDecorator}).
 *
 * <p>In the original, {@code heat} is static and overwritten by every constructor; the last constructed
 * ItemHot is {@code ingot_chainsteel} (100). Thus the max heat of 100 applies to all hot items -
 * the port hardcodes this effective value instead of depending on registration order. The
 * constructor parameter is retained as the original value.</p>
 */
public class ItemHot extends Item {

    protected static final int heat = 100;

    /** Texture for the glowing state ({@code getIconString() + "_hot"}). */
    public final ResourceLocation hotTexture;

    public ItemHot(int heat, ResourceLocation hotTexture, Properties properties) {
        super(properties);
        this.hotTexture = hotTexture;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level world, Entity entity, int slot, boolean selected) {

        if (!world.isClientSide && StackNbt.has(stack)) {

            int h = StackNbt.read(stack).getInt("heat");

            if (h > 0) {
                StackNbt.tag(stack).putInt("heat", h - 1);
            } else {
                StackNbt.set(stack, null);
            }
        }
    }

    public static ItemStack heatUp(ItemStack stack) {

        if (!(stack.getItem() instanceof ItemHot))
            return stack;

        // orCreate вместо set(EMPTY)+tag(): на 1.21.1 set() с пустым тегом удаляет компонент
        StackNbt.orCreate(stack).putInt("heat", getMaxHeat(stack));
        return stack;
    }

    public static ItemStack heatUp(ItemStack stack, double d) {

        if (!(stack.getItem() instanceof ItemHot))
            return stack;

        StackNbt.orCreate(stack).putInt("heat", (int) (d * getMaxHeat(stack)));
        return stack;
    }

    public static double getHeat(ItemStack stack) {

        if (!(stack.getItem() instanceof ItemHot))
            return 0;

        if (!StackNbt.has(stack))
            return 0;

        int h = StackNbt.read(stack).getInt("heat");

        return (double) h / (double) heat;
    }

    public static int getMaxHeat(ItemStack stack) {
        return heat;
    }

    /** Max heat for datagen (smelting recipes yield the hot result). */
    public static int maxHeat() {
        return heat;
    }
}
