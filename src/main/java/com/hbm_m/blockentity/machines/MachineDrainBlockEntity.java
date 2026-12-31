package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Amat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Port of {@code TileEntityMachineDrain} (1.7.10 Original) - a small fluid-network sink that
 * continuously disposes of whatever fluid is piped into it (used to dump excess/waste fluid
 * instead of storing it). Antimatter still triggers a real explosion, matching the original.
 * <p>
 * <p><b>Disposal has consequences.</b> What goes in here does not simply vanish: half
 * of the tank contents goes into the surroundings each tick as pollution
 * ({@link com.hbm_m.inventory.fluid.trait.FT_Polluting}). For viscous, flammable fluids -
 * such as oil - a <b>puddle</b> also occasionally forms a bit in front of the drain.
 * Anyone dumping waste oil here fouls the area.</p>
 *
 * <p>Antimatter is the exception: it blows up the drain instead of letting itself be disposed of.</p>
 *
 * <p>As in the original, it occupies three blocks in a row
 * ({@code getDimensions {0,0,2,0,0,0}}).</p>
 */
public class MachineDrainBlockEntity extends BaseMachineBlockEntity implements IFluidStandardReceiverMK2 {

    private static final int TANK_CAPACITY = 2_000;

    private final FluidTank tank = new FluidTank(ModFluids.NONE.getSource(), TANK_CAPACITY);

    public MachineDrainBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_DRAIN_BE.get(), pos, state, 0, 0L, 0L, 0L);
    }

    //? if forge {
    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER) {
            return tank.getForgeFluidCapability().cast();
        }
        return super.getCapability(cap, side);
    }
    //?} elif neoforge {
    /*@Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER) {
            return com.hbm_m.platform.LazyCap.ofObj(tank.getCapability()).cast();
        }
        return super.getHbmCapability(cap, side);
    }
    *///?}

    @Override
    public @Nullable Object getFluidHandler(@Nullable Direction side) {
        return tank.getCapability();
    }

    @Override
    public FluidTank[] getAllTanks() { return new FluidTank[] { tank }; }

    @Override
    public FluidTank[] getReceivingTanks() { return new FluidTank[] { tank }; }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    public FluidTank getTank() { return tank; }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineDrainBlockEntity be) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;
        be.serverTick(serverLevel, pos);
    }

    private void serverTick(ServerLevel level, BlockPos pos) {
        if (level.getGameTime() % 20 == 0) {
            for (Direction dir : Direction.values()) {
                if (dir == Direction.UP || dir == Direction.DOWN) continue;
                trySubscribe(tank, level, pos.relative(dir), dir);
            }
        }

        if (tank.getFluidAmountMb() > 0) {
            if (FluidType.getTrait(tank.getStoredFluid(), FT_Amat.class) != null) {
                level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        10.0F, Level.ExplosionInteraction.BLOCK);
                tank.drainMb(tank.getFluidAmountMb());
                setChanged();
                return;
            }

            // 1:1: half per tick, at least one millibucket.
            int toSpill = Math.max(tank.getFluidAmountMb() / 2, 1);
            net.minecraft.world.level.material.Fluid spilled = tank.getStoredFluid();
            tank.drainMb(toSpill);

            com.hbm_m.inventory.fluid.trait.FluidTrait.onRelease(level, pos, spilled, tank,
                    com.hbm_m.inventory.fluid.trait.FluidTrait.FluidReleaseType.SPILL, toSpill);

            // NTM Space FT_Gaseous.release (W-R9A-1): gases go into the body atmosphere (no-op without addon)
            if (FluidType.getTrait(spilled, com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Gaseous.class) != null
                    || FluidType.getTrait(spilled, com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Gaseous_ART.class) != null) {
                com.hbm_m.api.space.SpaceApi.emitGas(level, pos, net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(spilled), toSpill);
            }

            spillPuddle(level, pos, toSpill);

            // Анти-sync-spam: пометка грязного чанка только при фактическом сбросе жидкости.
            setChanged();
        }
    }

    /**
     * 1:1 port of the puddle logic: for larger amounts of viscous, flammable fluid, a ray
     * searches diagonally downward for ground and places an oil puddle there.
     *
     * <p>This only affects oil and related fluids - water leaves nothing behind.</p>
     */
    private void spillPuddle(ServerLevel level, BlockPos pos, int toSpill) {
        if (toSpill < 100 || level.getRandom().nextInt(20) != 0) return;

        var fluid = tank.getStoredFluid();
        if (FluidType.getTrait(fluid, com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Liquid.class) == null) return;
        if (FluidType.getTrait(fluid, com.hbm_m.inventory.fluid.trait.FluidTraitSimple.FT_Viscous.class) == null) return;
        if (FluidType.getTrait(fluid, com.hbm_m.inventory.fluid.trait.FT_Flammable.class) == null) return;

        Direction facing = getBlockState().hasProperty(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)
                ? getBlockState().getValue(
                        net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)
                : Direction.NORTH;

        // Original: the ray starts three blocks behind the drain and goes 25 down.
        net.minecraft.world.phys.Vec3 start = new net.minecraft.world.phys.Vec3(
                pos.getX() + 0.5 - facing.getStepX() * 3,
                pos.getY() + 0.5,
                pos.getZ() + 0.5 - facing.getStepZ() * 3);
        net.minecraft.world.phys.Vec3 end = start.add(
                level.getRandom().nextGaussian() * 5, -25, level.getRandom().nextGaussian() * 5);

        var hit = level.clip(com.hbm_m.platform.LevelHooks.clipContext(start, end, net.minecraft.world.level.ClipContext.Fluid.NONE));

        // A puddle only forms on a top face.
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        if (hit.getDirection() != Direction.UP) return;

        BlockPos above = hit.getBlockPos().above();
        var state = level.getBlockState(above);
        if (!state.getFluidState().isEmpty() || !state.canBeReplaced()) return;

        level.setBlockAndUpdate(above, com.hbm_m.block.ModBlocks.OIL_SPILL.get().defaultBlockState());
    }

    public void retype(net.minecraft.world.level.material.Fluid fluid) {
        tank.setTankType(fluid);
        setChanged();
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.machine_drain");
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
        tag.put("tank", tank.writeNBT(new CompoundTag()));
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        if (tag.contains("tank")) tank.readNBT(tag.getCompound("tank"));
    }
}
