package com.hbm_m.item.tool;

import java.util.function.Supplier;

import com.hbm_m.entity.vehicle.VehicleEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Stellt ein Fahrzeug auf den angeklickten Block. Der Bug zeigt in Blickrichtung des Spielers, ihm gehoert es auch. */
public class ItemVehicle extends Item {

    private final Supplier<? extends EntityType<? extends VehicleEntity>> type;

    public ItemVehicle(Supplier<? extends EntityType<? extends VehicleEntity>> type, Properties properties) {
        super(properties);
        this.type = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        VehicleEntity vehicle = this.type.get().create(level);
        if (vehicle == null) {
            return InteractionResult.FAIL;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        Player player = context.getPlayer();
        vehicle.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, player != null ? player.getYRot() : 0.0F, 0.0F);
        if (player != null) {
            vehicle.setOwner(player.getUUID());
            if (!player.getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
        }
        level.addFreshEntity(vehicle);
        return InteractionResult.CONSUME;
    }
}
