package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.machines.MachineCoreEmitterBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.ILaserable;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;
import com.hbm_m.platform.MobHooks;

/**
 * 1:1 port of {@code TileEntityCoreEmitter} (1.7.10): the emitter of the Dark Fusion Core reactor.
 *
 * <p>It draws energy from the grid, converts it into a laser beam, and fires it up to
 * {@value #RANGE} blocks. How much it processes is controlled by the wattage slider: consumption
 * is {@code maxPower * watts / 2000}, output is {@code watts * 100} - both linear, so the slider
 * acts purely as a throttle without efficiency loss.</p>
 *
 * <p><b>The beam passes through the core.</b> If it hits a
 * {@link com.hbm_m.blockentity.machines.dfc.DFCCoreBlockEntity fusion core}, the core consumes the
 * energy and returns a multiple, with which the beam continues - hence {@code continue}
 * rather than {@code break}. This is the exact mechanism generating the reactor's net gain.</p>
 *
 * <p><b>The beam is dangerous.</b> Any living entity in its path takes 50 damage and
 * burns for 10 seconds. Fluids evaporate with a hiss, and solid blocks below
 * {@value #BEAM_BLOCK_RESISTANCE} blast resistance break with a 1-in-20 chance
 * per tick - so a misaimed setup slowly eats through the
 * terrain. Only truly hard blocks hold up permanently.</p>
 *
 * <p><b>And it requires cooling.</b> While firing, 20 mB of cryogel is consumed per tick;
 * if the tank runs dry, the emitter itself turns into flowing lava. This is not a quirk,
 * but the main reason a DFC setup needs a coolant supply.</p>
 */
public class MachineCoreEmitterBlockEntity extends BaseMachineBlockEntity
        implements ILaserable, com.hbm_m.api.redstoneoverradio.IRORInteractive,
                   com.hbm_m.api.fluids.IFluidStandardReceiverMK2 {

    /** Original: {@code maxPower = 1000000000L}. */
    public static final long MAX_POWER = 1_000_000_000L;
    /** Original: {@code range = 50}. */
    public static final int RANGE = 50;
    /** Original: {@code tank.setFill(tank.getFill() - 20)}. */
    public static final int COOLANT_PER_TICK_MB = 20;
    public static final int COOLANT_CAPACITY_MB = 64_000;

    /** Original: blast resistance threshold at which a block withstands the beam. */
    public static final float BEAM_BLOCK_RESISTANCE = 6000F;

    private final FluidTank coolantTank = new FluidTank(ModFluids.CRYOGEL.getSource(), COOLANT_CAPACITY_MB);

    /** Original: {@code watts} - 1 bis 100 Prozent. */
    private int watts = 1;
    /** Original: {@code beam} - how far the beam last reached. */
    private int beam;
    /** Original: {@code joules} - energy passing through the beam during this tick. */
    private long joules;
    /** Original: {@code prev} - value from the previous tick displayed by the GUI. */
    private long prev;
    /** Original: {@code isOn} - the switch in the GUI. */
    private boolean isOn;

    public MachineCoreEmitterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CORE_EMITTER_BE.get(), pos, state, 4, MAX_POWER, MAX_POWER, 0L);
    }

    public FluidTank getCoolantTank() { return coolantTank; }
    public int getBeamLength()        { return beam; }
    public int getWatts()             { return watts; }
    public long getOutput()           { return prev; }
    public boolean isOn()             { return isOn; }

    /** Original: {@code MathHelper.clamp_int(watts, 1, 100)}. */
    public void setWatts(int watts) {
        this.watts = Math.max(1, Math.min(100, watts));
        setChanged();
    }

    public void toggle() {
        this.isOn = !this.isOn;
        setChanged();
    }

    /** Original: {@code demand = maxPower * watts / 2000}. */
    public long getDemand() {
        return MAX_POWER * watts / 2000L;
    }

    //? if forge {
    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER) {
            return coolantTank.getForgeFluidCapability().cast();
        }
        return super.getCapability(cap, side);
    }
    //?} elif neoforge {
    /*@Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.FLUID_HANDLER) {
            return com.hbm_m.platform.LazyCap.ofObj(coolantTank.getCapability()).cast();
        }
        return super.getHbmCapability(cap, side);
    }
    *///?}

    public static void tick(Level level, BlockPos pos, BlockState state, MachineCoreEmitterBlockEntity be) {
        // A receiver only joins a duct network by subscribing to the pipes next to it.
        if (level.getGameTime() % 20 == 0) {
            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
                be.trySubscribe(be.coolantTank, level, pos.relative(dir), dir);
            }
        }
        be.ensureNetworkInitialized();
        be.serverTick(level, pos, state);
    }

    /** 1:1-Port von {@code updateEntity}. */
    private void serverTick(Level level, BlockPos pos, BlockState state) {

        watts = Math.max(1, Math.min(100, watts));
        long demand = getDemand();

        beam = 0;

        // As long as energy passes through the beam, cooling runs alongside it - and if not, the coils
        // melt down.
        if (joules > 0 || prev > 0) {
            if (coolantTank.getFill() >= COOLANT_PER_TICK_MB) {
                coolantTank.setFill(coolantTank.getFill() - COOLANT_PER_TICK_MB);
            } else {
                level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
                return;
            }
        }

        if (isOn) {
            // 50.000.000 HE ergeben 10.000 Spk - ein Spk kostet also 5.000 HE.
            if (getEnergyStored() >= demand) {
                setEnergyStored(getEnergyStored() - demand);
                joules += watts * 100L;
            }
            prev = joules;

            if (joules > 0) {
                long out = joules * 95L / 100L;
                Direction dir = state.getValue(MachineCoreEmitterBlock.FACING);

                fireBeam(level, pos, dir, out);
                joules = 0;

                harmAlongBeam(level, pos, dir);
            }
        } else {
            joules = 0;
            prev = 0;
        }

        // P6 sync gate: полный пакет только при реальном изменении видимого клиенту состояния
        // (бак, joules/prev/beam, watts, isOn, energy) — вместо безусловного спама каждый тик.
        long sig = tankFingerprint(coolantTank);
        sig = sig * 31L + joules;
        sig = sig * 31L + prev;
        sig = sig * 31L + beam;
        sig = sig * 31L + watts;
        sig = sig * 31L + (isOn ? 1L : 0L);
        syncIfStateChanged(sig, energy);
    }

    /** 64-битный фингерпринт танка (тип жидкости + заполнение) для sync-подписи. */
    private static long tankFingerprint(FluidTank tank) {
        net.minecraft.world.level.material.Fluid f = tank.getTankType();
        return (f == null ? 0L : f.hashCode()) * 31L + tank.getFill();
    }

    /** 1:1 port of the beam loop. */
    private void fireBeam(Level level, BlockPos origin, Direction dir, long out) {

        for (int i = 1; i <= RANGE; i++) {
            beam = i;

            BlockPos at = origin.relative(dir, i);
            if (!level.isLoaded(at)) break;

            BlockEntity te = level.getBlockEntity(at);

            // The core consumes the energy and returns a multiple - the beam continues
            // with it instead of terminating here.
            if (te instanceof com.hbm_m.blockentity.machines.dfc.DFCCoreBlockEntity core) {
                out = core.burn(out);
                continue;
            }

            if (te instanceof ILaserable laserable) {
                laserable.addLaserEnergy(level, at, out, dir);
                break;
            }

            BlockState hit = level.getBlockState(at);
            if (hit.isAir()) continue;

            // Evaporate fluids.
            if (!hit.getFluidState().isEmpty()) {
                level.playSound(null, at, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.removeBlock(at, false);
                break;
            }

            // Anything below 6000 blast resistance breaks away over time.
            if (hit.getBlock().getExplosionResistance() < BEAM_BLOCK_RESISTANCE
                    && level.getRandom().nextInt(20) == 0) {
                level.destroyBlock(at, false);
            }

            break;
        }
    }

    /** 1:1 port of the hit box: all living entities in the path take damage and burn. */
    private void harmAlongBeam(Level level, BlockPos pos, Direction dir) {

        double blx = Math.min(pos.getX(), pos.getX() + dir.getStepX() * beam) + 0.2D;
        double bux = Math.max(pos.getX(), pos.getX() + dir.getStepX() * beam) + 0.8D;
        double bly = Math.min(pos.getY(), pos.getY() + dir.getStepY() * beam) + 0.2D;
        double buy = Math.max(pos.getY(), pos.getY() + dir.getStepY() * beam) + 0.8D;
        double blz = Math.min(pos.getZ(), pos.getZ() + dir.getStepZ() * beam) + 0.2D;
        double buz = Math.max(pos.getZ(), pos.getZ() + dir.getStepZ() * beam) + 0.8D;

        List<Entity> list = level.getEntitiesOfClass(Entity.class, new AABB(blx, bly, blz, bux, buy, buz));

        for (Entity e : list) {
            //? if < 1.21.1 {
            e.hurt(com.hbm_m.damagesource.ModDamageSources.amsCore(level), 50F);
            e.setSecondsOnFire(10);
            //?} else {
            /*e.hurt(com.hbm_m.damagesource.ModDamageSources.amsCore(level), 50F);
            com.hbm_m.platform.MobHooks.setSecondsOnFire(e, 10);
            *///?}
        }
    }

    /**
     * 1:1 port of {@code addEnergy}: the emitter accepts incoming beams - but not from the front,
     * otherwise two emitters could face each other and loop energy indefinitely.
     */
    @Override
    public boolean addLaserEnergy(Level level, BlockPos pos, long energy, Direction beamDirection) {
        Direction facing = getBlockState().getValue(MachineCoreEmitterBlock.FACING);
        if (beamDirection.getOpposite() == facing) return false;

        joules += energy;
        setChanged();
        return true;
    }

    // ── Redstone-over-Radio ──

    /** 1:1 aus {@code TileEntityCoreEmitter}. */
    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_FUNCTION + "setpower" + NAME_SEPARATOR + "percent",
                PREFIX_FUNCTION + "toggle",
                PREFIX_FUNCTION + "switch" + NAME_SEPARATOR + "on/off"
        };
    }

    @Override
    public String runRORFunction(String name, String[] params) {

        if ((PREFIX_FUNCTION + "setpower").equals(name) && params.length > 0) {
            // Original explicitly allows 0 here, even though the tick clamps up to 1.
            this.watts = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], 0, 100);
            setChanged();
            return null;
        }

        if ((PREFIX_FUNCTION + "toggle").equals(name)) {
            isOn = !isOn;
            setChanged();
            return null;
        }

        if ((PREFIX_FUNCTION + "switch").equals(name) && params.length > 0) {
            if ("on".equals(params[0]))  { isOn = true;  setChanged(); }
            if ("off".equals(params[0])) { isOn = false; setChanged(); }
        }

        return null;
    }

    // The tank used to be reachable only through a forge-gated getCapability override, so on
    // NeoForge no pipe could ever fill it. The mod's own MK2 interface works on both.
    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getAllTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[] { coolantTank };
    }

    @Override
    public com.hbm_m.inventory.fluid.tank.FluidTank[] getReceivingTanks() {
        return new com.hbm_m.inventory.fluid.tank.FluidTank[] { coolantTank };
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        coolantTank.writeToNBT(tag, "coolant");
        tag.putInt("watts", watts);
        tag.putInt("beam", beam);
        tag.putLong("joules", joules);
        tag.putLong("prev", prev);
        tag.putBoolean("isOn", isOn);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        coolantTank.readFromNBT(tag, "coolant");
        watts = tag.contains("watts") ? tag.getInt("watts") : 1;
        beam = tag.getInt("beam");
        joules = tag.getLong("joules");
        prev = tag.getLong("prev");
        isOn = tag.getBoolean("isOn");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.hbm_m.core_emitter");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return com.hbm_m.inventory.menu.MachineCoreEmitterMenu.create(id, inv, this);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.core_emitter");
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }

    /** 1:1 TileEntityCoreEmitter.getRenderBoundingBox (render migration: Raptor's path culls by this box, whereas the old BER always rendered). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return com.hbm_m.platform.RenderBounds.INFINITE;
    }
}
