package com.hbm_m.item.grenades_and_activators;

import com.hbm_m.entity.logic.EntityBomber;
import com.hbm_m.item.ITooltipProvider;
import com.hbm_m.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AirstrikeItem extends Item implements ITooltipProvider {

    private static final int MAX_RANGE = 500;

    public enum AirstrikeType {
        NORMAL("normal", (level, player, pos) -> EntityBomber.carpet(level, pos.getX(), pos.getY(), pos.getZ())),
        HEAVY("heavy", (level, player, pos) -> EntityBomber.napalm(level, pos.getX(), pos.getY(), pos.getZ())),
        AGENT("agent", (level, player, pos) -> EntityBomber.orange(level, pos.getX(), pos.getY(), pos.getZ())),
        NUKE("nuke", (level, player, pos) -> EntityBomber.aBomb(level, pos.getX(), pos.getY(), pos.getZ()));

        private final String name;
        private final AirstrikeEntityFactory factory;

        AirstrikeType(String name, AirstrikeEntityFactory factory) {
            this.name = name;
            this.factory = factory;
        }

        public String getName() {
            return name;
        }

        public AirstrikeEntityFactory getFactory() {
            return factory;
        }
    }

    @FunctionalInterface
    public interface AirstrikeEntityFactory {
        Object create(Level level, Player player, BlockPos pos);
    }

    private final AirstrikeType type;

    public AirstrikeItem(Properties properties, AirstrikeType type) {
        super(properties.stacksTo(1));
        this.type = type;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return type == AirstrikeType.NUKE;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.dimension() != Level.OVERWORLD) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        Component.translatable("message.hbm_m.airstrike.overworld_only")
                                .withStyle(ChatFormatting.RED),
                        true
                );
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            BlockHitResult hitResult = getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE);
            BlockPos targetPos = hitResult.getBlockPos();

            EntityBomber airplane = (EntityBomber) type.getFactory().create(level, player, targetPos);
            level.addFreshEntity(airplane);

            player.displayClientMessage(
                    Component.translatable("message.hbm_m.airstrike.called", targetPos.getX(), targetPos.getY(), targetPos.getZ())
                            .withStyle(ChatFormatting.GREEN),
                    true
            );

            ModSounds.TOOL_TECH_BLEEP.ifPresent(soundEvent ->
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            soundEvent, player.getSoundSource(), 1.0F, 1.0F)
            );

            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hbm_m.airstrike.common").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.hbm_m.airstrike." + type.getName()).withStyle(ChatFormatting.GRAY));
    }

    // На 1.21.1 Item.getPlayerPOVHitResult — public; protected дал бы weaker-access error.
    // public совместим с обеими версиями (1.20.1 parent тоже public static).
    public static BlockHitResult getPlayerPOVHitResult(Level pLevel, Player pPlayer, ClipContext.Fluid pFluid) {
        return pLevel.clip(new ClipContext(
                pPlayer.getEyePosition(),
                pPlayer.getEyePosition().add(pPlayer.getViewVector(1.0F).scale(MAX_RANGE)),
                ClipContext.Block.OUTLINE, pFluid, pPlayer));
    }
}
