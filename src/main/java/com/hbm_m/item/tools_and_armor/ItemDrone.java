package com.hbm_m.item.tools_and_armor;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.drone.EntityDeliveryDrone;
import com.hbm_m.item.ITooltipProvider;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Port of {@code com.hbm.items.tool.ItemDrone} (1.7.10 original). Places an {@link EntityDeliveryDrone} on
 * right-click on top of a block - one of the four "Patrol" variants
 * (Express x/ Chunk-Loading x). The 5th variant (REQUEST, {@code drone_request}) also uses this item:
 * as in the original, right-clicking spawns nothing (only via {@code TileEntityDroneDock}), yet the stack
 * is still decremented. Meta variants are separate items in this port.
 */
public class ItemDrone extends Item implements ITooltipProvider {

    private final boolean express;
    private final boolean chunkLoading;
    private final boolean request;

    public ItemDrone(Properties properties, boolean express, boolean chunkLoading) {
        this(properties, express, chunkLoading, false);
    }

    public ItemDrone(Properties properties, boolean express, boolean chunkLoading, boolean request) {
        super(properties);
        this.express = express;
        this.chunkLoading = chunkLoading;
        this.request = request;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) return InteractionResult.PASS;

        Level level = context.getLevel();
        Player player = context.getPlayer();

        if (!level.isClientSide) {
            // stack.getItemDamage() < 4: only the Patrol variants spawn a drone
            if (!request) {
                BlockPos pos = context.getClickedPos();
                EntityDeliveryDrone drone = EntityDeliveryDrone.create(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, express, chunkLoading);
                level.addFreshEntity(drone);
            }

            if (player != null && !player.getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> list, TooltipFlag flag) {
        if (com.hbm_m.util.StandardInfo.isShiftDown()) {
            String key = "item.hbm_m." + BuiltInRegistries.ITEM.getKey(this).getPath() + ".desc";
            for (String s : Component.translatable(key).getString().split("\\$"))
                list.add(Component.literal(s).withStyle(ChatFormatting.YELLOW));
        } else {
            list.add(Component.literal("Hold <").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)
                    .append(Component.literal("LSHIFT").withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC))
                    .append(Component.literal("> to display more info").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)));
        }
    }
}
