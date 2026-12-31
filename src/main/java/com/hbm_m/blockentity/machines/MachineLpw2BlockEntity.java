package com.hbm_m.blockentity.machines;

import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.api.space.SpaceApi;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.tank.FluidTank;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 {@code TileEntityMachineLPW2}: without an addon it has no logic, only the large render bounding box for the animated
 * {@code Lpw2Renderer} (master state).
 *
 * <p>Space API (W-R6B-1): with active {@link com.hbm_m.api.space.Lpw2Hooks} (NTM Space: station thruster), the
 * block entity ticks and manages the addon's tanks ({@link #tanks}, fluid network via the connector cells), {@link #isOn}, and the
 * animation values {@link #time}/{@link #lastTime}/{@link #speed}; arbitrary extra data in {@link #addonData}, addon runtime object
 * in {@link #addonState}. Saved and synced: tanks, {@code isOn}, {@code addonData}.
 */
public class MachineLpw2BlockEntity extends com.hbm_m.blockentity.BaseHbmBlockEntity implements IFluidStandardReceiverMK2 {

    /** Addon tanks (empty without addon -> no demand in the fluid network). */
    public final FluidTank[] tanks;
    public boolean isOn;
    /** Space-Animation (Client): {@code lastTime = time; time += speed}. */
    public double time, lastTime, speed;
    /** Stored/synced extra data from the addon. */
    public CompoundTag addonData = new CompoundTag();
    /** Non-persisted addon runtime object (e.g. thruster logic, sound). */
    public Object addonState;

    public MachineLpw2BlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LPW2_BE.get(), pos, state);
        FluidTank[] t = SpaceApi.lpw2().active() ? SpaceApi.lpw2().createTanks() : null;
        this.tanks = t != null ? t : new FluidTank[0];
    }

    /** Registered only with active hooks ({@code MachineLpw2Block.getTicker}). */
    public static void tick(Level level, BlockPos pos, BlockState state, MachineLpw2BlockEntity be) {
        if (level.isClientSide) SpaceApi.lpw2().clientTick(be);
        else SpaceApi.lpw2().serverTick(be);
    }

    /** W-R9B4-1: unregister from addon (only when active). */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (SpaceApi.lpw2().active()) SpaceApi.lpw2().onRemoved(this);
    }

    /** W-R9B4-1: Forge {@code IForgeBlockEntity} / NeoForge {@code IBlockEntityExtension}.onChunkUnloaded. */
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (SpaceApi.lpw2().active()) SpaceApi.lpw2().onRemoved(this);
    }

    /** Save + block update to clients (tanks, {@code isOn}, {@code addonData}). */
    public void markForSync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** Animation time for the renderer: {@code lastTime..time} when active, otherwise world time (master). */
    public double animationTime(long worldTime, float interp) {
        if (!SpaceApi.lpw2().active()) return worldTime + interp;
        return lastTime + (time - lastTime) * interp;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        if (tanks.length == 0 && !isOn && addonData.isEmpty()) return;
        for (int i = 0; i < tanks.length; i++) tanks[i].writeToNBT(tag, "t" + i);
        tag.putBoolean("isOn", isOn);
        if (!addonData.isEmpty()) tag.put("addon", addonData);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        for (int i = 0; i < tanks.length; i++) if (tag.contains("t" + i)) tanks[i].readFromNBT(tag, "t" + i);
        isOn = tag.getBoolean("isOn");
        addonData = tag.getCompound("addon");
    }

    @Override
    public FluidTank[] getReceivingTanks() {
        return tanks;
    }

    @Override
    public FluidTank[] getAllTanks() {
        return tanks;
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    private AABB bb = null;

    //? if forge {
    @Override
    //?}
    public AABB getRenderBoundingBox() {
        if (bb == null) bb = new AABB(worldPosition.getX() - 10, worldPosition.getY(), worldPosition.getZ() - 10,
                worldPosition.getX() + 11, worldPosition.getY() + 7, worldPosition.getZ() + 11);
        return bb;
    }
}
