package com.hbm_m.blockentity.machines;

import java.util.List;

import com.hbm_m.api.fluids.IFillableItem;
import com.hbm_m.api.fluids.IFluidPipeMK2;
import com.hbm_m.api.fluids.IFluidReceiverMK2;
import com.hbm_m.armormod.util.ArmorModificationHelper;
import com.hbm_m.block.machines.RefuelerBlock;
import com.hbm_m.blockentity.BaseHbmBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.compat.sbw.SbwCompat;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.ModFluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/**
 * Настенная заправочная станция с прямым потоком без внутреннего буфера:
 * подписывается на подключённые трубы ({@link IFluidPipeMK2}) и передаёт жидкость
 * напрямую в {@link IFillableItem} на игроках рядом или в технику (BRDM-2).
 */
public class RefuelerBlockEntity extends BaseHbmBlockEntity implements IFluidReceiverMK2 {

    private static final EquipmentSlot[] REFUEL_SLOTS = {
        EquipmentSlot.MAINHAND, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    };
    private static final long PLAYER_REFUEL_DEMAND_PER_TICK = 50L;

    public double fillLevel;
    public double prevFillLevel;

    private boolean isOperating = false;
    private boolean refueledThisTick = false;
    private int operatingTime;
    private Fluid activeFluid = ModFluids.NONE.getSource();

    public RefuelerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REFUELER_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RefuelerBlockEntity be) {
        be.update(level, pos, state);
    }

    private void update(Level world, BlockPos pos, BlockState state) {
        Direction dir = state.getValue(RefuelerBlock.FACING).getOpposite();
        Direction rot = dir.getClockWise();

        if (!world.isClientSide) {
            Fluid detectedFluid = ModFluids.NONE.getSource();
            BlockPos neighborPos = pos.relative(dir);
            net.minecraft.world.level.block.entity.BlockEntity neighborBe = world.getBlockEntity(neighborPos);
            if (neighborBe instanceof IFluidPipeMK2 pipe) {
                Fluid pipeFluid = pipe.getFluidType();
                if (isValidFluid(pipeFluid)) {
                    detectedFluid = pipeFluid;
                    trySubscribe(pipeFluid, neighborBe, world, neighborPos, dir);
                }
            }

            boolean wasOperating = isOperating;
            Fluid prevFluid = activeFluid;
            isOperating = refueledThisTick;
            refueledThisTick = false;

            if (!isOperating) {
                activeFluid = detectedFluid;
            }

            if (isOperating) {
                if (operatingTime % 20 == 0) {
                    world.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.2F, 0.5F);
                }
                operatingTime++;
            } else {
                operatingTime = 0;
            }

            if (isOperating != wasOperating || activeFluid != prevFluid || world.getGameTime() % 20 == 0) {
                setChanged();
                world.sendBlockUpdated(pos, state, state, 3);
            }
        } else {
            if (isOperating && isValidFluid(activeFluid)) {
                RandomSource rand = world.random;

                CompoundTag data = new CompoundTag();
                data.putString("type", "fluidfill");
                data.putInt("color", FluidType.forFluid(activeFluid).getColor());
                data.putDouble("posX", pos.getX() + 0.5 + rand.nextDouble() * 0.0625 + dir.getStepX() * 0.5 + rot.getStepX() * 0.25);
                data.putDouble("posZ", pos.getZ() + 0.5 + rand.nextDouble() * 0.0625 + dir.getStepZ() * 0.5 + rot.getStepZ() * 0.25);
                data.putDouble("posY", pos.getY() + 0.375);
                data.putDouble("mX", -dir.getStepX() + rand.nextGaussian() * 0.1);
                data.putDouble("mZ", -dir.getStepZ() + rand.nextGaussian() * 0.1);
                data.putDouble("mY", 0D);

                com.hbm_m.particle.helper.ParticleEffectClient.effectNT(data);
            }

            prevFillLevel = fillLevel;

            double targetFill = isOperating ? 1.0D : 0.0D;
            float f = targetFill > fillLevel || !isOperating ? 0.1F : 0.05F;
            fillLevel = fillLevel + (targetFill - fillLevel) * f;
        }
    }

    private static boolean isValidFluid(Fluid fluid) {
        return fluid != null && fluid != Fluids.EMPTY && fluid != ModFluids.NONE.getSource();
    }

    private static AABB getPlayerRefuelBox(BlockPos pos) {
        return new AABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5).inflate(0.5, 0.0, 0.5);
    }

    private static boolean hasAcceptingPlayerItem(Level world, BlockPos pos, Fluid fluid) {
        for (Player player : world.getEntitiesOfClass(Player.class, getPlayerRefuelBox(pos))) {
            for (EquipmentSlot slot : REFUEL_SLOTS) {
                ItemStack stack = player.getItemBySlot(slot);
                if (stack.isEmpty()) continue;

                if (stack.getItem() instanceof IFillableItem fillable && fillable.acceptsFluid(fluid, stack)) {
                    return true;
                }
                if (stack.getItem() instanceof ArmorItem && ArmorModificationHelper.hasMods(stack)) {
                    for (ItemStack mod : ArmorModificationHelper.pryMods(stack)) {
                        if (mod != null && !mod.isEmpty()
                                && mod.getItem() instanceof IFillableItem fillable
                                && fillable.acceptsFluid(fluid, mod)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static int fillFillable(Fluid fluid, int amount, ItemStack stack) {
        if (amount <= 0) return 0;
        if (stack.getItem() instanceof IFillableItem fillable && fillable.acceptsFluid(fluid, stack)) {
            return fillable.tryFill(fluid, amount, stack);
        }
        return amount;
    }

    @Override
    public boolean canConnect(Fluid fluid, Direction fromDir) {
        return fromDir != null && fromDir == getBlockState().getValue(RefuelerBlock.FACING).getOpposite();
    }

    @Override
    public long getDemand(Fluid fluid, int pressure) {
        if (level == null || level.isClientSide || !isValidFluid(fluid) || pressure != 0) {
            return 0L;
        }
        long demand = SbwCompat.getNearbyVehicleFuelDemand(
                level, worldPosition, getBlockState().getValue(RefuelerBlock.FACING), fluid);
        if (hasAcceptingPlayerItem(level, worldPosition, fluid)) {
            demand += PLAYER_REFUEL_DEMAND_PER_TICK;
        }
        return demand;
    }

    @Override
    public long getReceiverSpeed(Fluid fluid, int pressure) {
        return 50L;
    }

    @Override
    public long transferFluid(Fluid fluid, int pressure, long amount) {
        if (level == null || level.isClientSide || amount <= 0 || !isValidFluid(fluid) || pressure != 0) {
            return amount;
        }
        int available = (int) Math.min(amount, Integer.MAX_VALUE);
        int remaining = available;

        for (Player player : level.getEntitiesOfClass(Player.class, getPlayerRefuelBox(worldPosition))) {
            for (EquipmentSlot slot : REFUEL_SLOTS) {
                if (remaining <= 0) break;
                ItemStack stack = player.getItemBySlot(slot);
                if (stack.isEmpty()) continue;

                remaining = fillFillable(fluid, remaining, stack);

                if (remaining > 0 && stack.getItem() instanceof ArmorItem && ArmorModificationHelper.hasMods(stack)) {
                    for (ItemStack mod : ArmorModificationHelper.pryMods(stack)) {
                        if (mod == null || mod.isEmpty() || remaining <= 0) continue;
                        int after = fillFillable(fluid, remaining, mod);
                        if (after < remaining) {
                            ArmorModificationHelper.applyMod(stack, mod);
                            remaining = after;
                        }
                    }
                }
            }
            if (remaining <= 0) break;
        }

        if (remaining > 0) {
            int acceptedByVehicle = SbwCompat.tryRefuelNearbyVehicles(
                    level, worldPosition, getBlockState().getValue(RefuelerBlock.FACING), fluid, remaining);
            remaining -= acceptedByVehicle;
        }

        if (remaining < available) {
            refueledThisTick = true;
            activeFluid = fluid;
        }

        return amount - (available - remaining);
    }

    public Fluid getActiveFluid() {
        return activeFluid;
    }

    public boolean isOperating() {
        return isOperating;
    }

    @Override
    protected void writeNbtData(CompoundTag nbt, HolderLookup.Provider registries) {
        super.writeNbtData(nbt, registries);
        nbt.putBoolean("isOperating", isOperating);
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(activeFluid);
        if (key != null) {
            nbt.putString("activeFluid", key.toString());
        }
    }

    @Override
    protected void readNbtData(CompoundTag nbt, HolderLookup.Provider registries) {
        super.readNbtData(nbt, registries);
        isOperating = nbt.getBoolean("isOperating");
        if (nbt.contains("activeFluid")) {
            ResourceLocation key = ResourceLocation.tryParse(nbt.getString("activeFluid"));
            Fluid parsed = key != null ? BuiltInRegistries.FLUID.get(key) : null;
            activeFluid = isValidFluid(parsed) ? parsed : ModFluids.NONE.getSource();
        } else {
            activeFluid = ModFluids.NONE.getSource();
        }
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getAllTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[0];
    }
}
