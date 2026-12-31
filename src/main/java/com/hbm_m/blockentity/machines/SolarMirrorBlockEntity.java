package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.BaseHbmBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 {@code TileEntitySolarMirror}: target (tX/tY/tZ) is set by the mirror tool. If the target is not below
 * the mirror and it can see the sky, it heats the solar boiler beneath ({@code tY - 1}) by
 * {@code skyLight - skyDarken - 11} per tick. On the client it registers with the boiler for the light beam.
 */
public class SolarMirrorBlockEntity extends BaseHbmBlockEntity {

    public int tX;
    public int tY;
    public int tZ;
    public boolean isOn;

    public SolarMirrorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SOLAR_MIRROR_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, SolarMirrorBlockEntity be) {
        be.updateEntity(level);
    }

    private void updateEntity(Level world) {
        int xCoord = worldPosition.getX(), yCoord = worldPosition.getY(), zCoord = worldPosition.getZ();

        if (!world.isClientSide) {

            // Original networkPackNT(200) every 20 ticks
            if (world.getGameTime() % 20 == 0)
                this.sendUpdate();

            if (tY < yCoord) {
                isOn = false;
                return;
            }

            int sun = world.getBrightness(LightLayer.SKY, worldPosition) - world.getSkyDarken() - 11;

            if (sun <= 0 || !world.canSeeSky(worldPosition.above())) {
                isOn = false;
                return;
            }

            isOn = true;

            BlockEntity te = world.getBlockEntity(new BlockPos(tX, tY - 1, tZ));

            if (te instanceof MachineSolarBoilerBlockEntity boiler) {
                boiler.heat += sun;
            }
        } else {

            BlockEntity te = world.getBlockEntity(new BlockPos(tX, tY - 1, tZ));

            if (isOn && te instanceof MachineSolarBoilerBlockEntity boiler) {
                boiler.primary.add(new BlockPos(xCoord, yCoord, zCoord));
            }
            // markBlockForUpdate omitted: the mirror is drawn by the BER, not baked into the chunk
        }
    }

    private void sendUpdate() {
        if (level != null && !level.isClientSide && !isRemoved()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public void setTarget(int x, int y, int z) {
        tX = x;
        tY = y;
        tZ = z;
        this.setChanged();
        this.sendUpdate();
    }

    @Override
    protected void writeNbtData(@NotNull CompoundTag nbt, @Nullable net.minecraft.core.HolderLookup.Provider registries) {
        nbt.putInt("targetX", tX);
        nbt.putInt("targetY", tY);
        nbt.putInt("targetZ", tZ);
        // Original only in packet (serialize); here the packet goes through NBT
        nbt.putBoolean("isOn", isOn);
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag nbt, @Nullable net.minecraft.core.HolderLookup.Provider registries) {
        tX = nbt.getInt("targetX");
        tY = nbt.getInt("targetY");
        tZ = nbt.getInt("targetZ");
        isOn = nbt.getBoolean("isOn");
    }

    private AABB bb = null;

    //? if forge {
    @Override
    //?}
    public AABB getRenderBoundingBox() {
        if (bb == null) {
            int xCoord = worldPosition.getX(), yCoord = worldPosition.getY(), zCoord = worldPosition.getZ();
            bb = new AABB(xCoord - 25, yCoord - 25, zCoord - 25, xCoord + 25, yCoord + 25, zCoord + 25);
        }
        return bb;
    }
}
