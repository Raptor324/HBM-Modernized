package com.hbm_m.blockentity.machines;

import java.util.List;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Port of {@code TileEntityMachineTeleporter} (1.7.10 Original) - a fixed-destination area
 * teleporter. Has no GUI in the original (confirmed: {@code ContainerMachineTeleporter} exists but
 * is never wired to a screen anywhere) - the destination is set entirely via {@code ItemTeleLink}
 * (see {@link com.hbm_m.item.ItemTeleLink}), which records a position by sneak-right-clicking any
 * block, then applies it by right-clicking a teleporter.
 * <p>
 * Interdimensional as in the original for players and all other entities (solved there via reflection on
 * EntityTracker/Netty, here via {@code Entity#teleportTo(ServerLevel, ...)}).
 */
public class MachineTeleporterBlockEntity extends BaseMachineBlockEntity {

    private static final long MAX_POWER = 1_500_000L;
    private static final long CONSUMPTION = 1_000_000L;

    public int targetX = 0;
    public int targetY = -1;
    public int targetZ = 0;
    public String targetDim = "minecraft:overworld";

    public MachineTeleporterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_TELEPORTER_BE.get(), pos, state, 0, MAX_POWER, MAX_POWER, 0L);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineTeleporterBlockEntity be) {
        if (level.isClientSide()) {
            // Original: blue reddust particles while a destination is set and sufficient power is available
            if (be.targetY != -1 && be.getEnergyStored() >= CONSUMPTION) {
                double x = pos.getX() + 0.5 + level.random.nextGaussian() * 0.25D;
                double y = pos.getY() + 1 + level.random.nextDouble() * 2D;
                double z = pos.getZ() + 0.5 + level.random.nextGaussian() * 0.25D;
                level.addParticle(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.4F, 0.8F, 1F), 1.0F), x, y, z, 0, 0, 0);
            }
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) return;
        be.ensureNetworkInitialized();
        if (level.getGameTime() % 15 == 0) be.sendUpdateToClient();
        if (be.targetY == -1) return;

        AABB box = new AABB(pos.getX() + 0.25, pos.getY(), pos.getZ() + 0.25,
                pos.getX() + 0.75, pos.getY() + 2, pos.getZ() + 0.75);
        List<Entity> entities = serverLevel.getEntitiesOfClass(Entity.class, box);
        for (Entity e : entities) {
            be.teleport(serverLevel, e);
        }
    }

    private void teleport(ServerLevel level, Entity entity) {
        if (getEnergyStored() < CONSUMPTION) return;

        level.playSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 1.5, worldPosition.getZ() + 0.5, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1.0F, 1.0F);

        // 1.7.10: targetY + 1.5D + entity.getYOffset() (EntityPlayerMP.getYOffset() == -0.5D -> targetY + 1.0D).
        double tx = targetX + 0.5D, ty = targetY + (entity instanceof ServerPlayer ? 1.0D : 1.5D), tz = targetZ + 0.5D;
        ResourceKey<Level> destKey = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.tryParse(targetDim));
        ServerLevel destLevel = level.getServer().getLevel(destKey);
        if (destLevel == null) destLevel = level;

        if (entity instanceof ServerPlayer player) {
            if (destLevel == level) {
                player.teleportTo(tx, ty, tz);
            } else {
                player.teleportTo(destLevel, tx, ty, tz, entity.getYRot(), entity.getXRot());
            }
        } else if (destLevel == level) {
            entity.teleportTo(tx, ty, tz);
        } else {
            entity.teleportTo(destLevel, tx, ty, tz, java.util.Set.of(), entity.getYRot(), entity.getXRot());
        }

        // Original: second sound at the entity's position after the teleport
        level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1.0F, 1.0F);

        setEnergyStored(getEnergyStored() - CONSUMPTION);
        setChanged();
    }

    public void setTarget(int x, int y, int z, String dimensionId) {
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.targetDim = dimensionId;
        setChanged();
    }

    /** Тривиальный геттер для HUD ({@code MachineTeleporter.printHook}): потребление за телепорт. */
    public long getConsumption() {
        return CONSUMPTION;
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.machine_teleporter");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return null;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("targetX", targetX);
        tag.putInt("targetY", targetY);
        tag.putInt("targetZ", targetZ);
        tag.putString("targetDim", targetDim);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        targetX = tag.getInt("targetX");
        targetY = tag.contains("targetY") ? tag.getInt("targetY") : -1;
        targetZ = tag.getInt("targetZ");
        targetDim = tag.contains("targetDim") ? tag.getString("targetDim") : "minecraft:overworld";
    }
}
