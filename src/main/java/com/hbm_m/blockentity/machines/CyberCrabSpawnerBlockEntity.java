package com.hbm_m.blockentity.machines;

import java.util.List;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.mob.EntityCyberCrab;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 {@code TileEntityCyberCrab}: every 200 ticks, if there is air above, a player within 25 blocks, and
 * fewer than 5 crabs nearby, spawns one crab (1/5 chance for a Tesla crab). The counter is not saved.
 */
public class CyberCrabSpawnerBlockEntity extends BlockEntity {

    int age = 0;

    public CyberCrabSpawnerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CYBERCRAB_SPAWNER_BE.get(), pos, state);
    }

    public static void tick(Level world, BlockPos pos, BlockState state, CyberCrabSpawnerBlockEntity be) {

        be.age++;
        int xCoord = pos.getX(), yCoord = pos.getY(), zCoord = pos.getZ();
        if (be.age > 200 && world.getBlockState(pos.above()).isAir() && world.getNearestPlayer(xCoord + 0.5, yCoord + 1, zCoord + 0.5, 25, false) != null) {
            List<EntityCyberCrab> entities = world.getEntitiesOfClass(EntityCyberCrab.class,
                    new AABB(xCoord - 5, yCoord - 2, zCoord - 5, xCoord + 6, yCoord + 4, zCoord + 6));

            if (entities.size() < 5) {

                EntityCyberCrab crab;

                if (world.random.nextInt(5) == 0)
                    crab = ModEntities.TESLA_CRAB.get().create(world);
                else
                    crab = ModEntities.CYBER_CRAB.get().create(world);

                if (crab != null) {
                    crab.setPos(xCoord + 0.5, yCoord + 1, zCoord + 0.5);
                    world.addFreshEntity(crab);
                }
            }

            be.age = 0;
        }
    }
}
