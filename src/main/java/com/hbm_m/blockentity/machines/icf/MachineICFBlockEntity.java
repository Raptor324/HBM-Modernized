package com.hbm_m.blockentity.machines.icf;

import com.hbm_m.api.fluids.IFluidStandardTransceiverMK2;
import com.hbm_m.api.network.NodeDirPos;
import com.hbm_m.api.redstoneoverradio.IRORValueProvider;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.trait.FT_Heatable;
import com.hbm_m.inventory.fluid.trait.FT_Heatable.HeatingStep;
import com.hbm_m.inventory.fluid.trait.FT_Heatable.HeatingType;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.menu.MachineICFMenu;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.item.machine.ItemICFPellet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityICF} (1.7.10): the inertial confinement fusion reactor.
 *
 * <p>It has no energy source of its own. What drives it is the beam from the ICF lasers aimed at
 * it; each reports its power via {@link #addLaser(long, long)}, and the sum is what is available
 * during this tick.</p>
 *
 * <p><b>Workflow.</b> A capsule is drawn from the five supply slots into the chamber. If the
 * incident laser power is at least equal to its ignition requirement, it ignites: the incident
 * power is recorded as depletion and returned as heat multiplied by the reaction factor.
 * Stellar flux is generated on the side, one ten-thousandth of the applied heat per tick. Once
 * the capsule is depleted, it moves to the five output slots as a spent capsule.</p>
 *
 * <p>If the laser is <b>not</b> strong enough to ignite, it is still not completely wasted: one
 * quarter enters the reactor as plain heating.</p>
 *
 * <p>Heat is dissipated as in a heat exchanger: the coolant tank carries the
 * {@link FT_Heatable} trait, whose first stage specifies how much heat turns how much coolant
 * into how much hot coolant. At most one quarter of the stored heat may be removed per tick, and
 * the heat itself additionally decays by one per mille per tick.</p>
 *
 * <p>While the pellet is burning, a hadron ring flashes above the reactor every few ticks, and
 * every twenty ticks the facility registers in the scan satellite's
 * {@link com.hbm_m.satellite.RayScanEvents event list} - making it visible from orbit as a
 * particle source.</p>
 */
public class MachineICFBlockEntity extends BaseMachineBlockEntity implements IFluidStandardTransceiverMK2, IRORValueProvider {

    /** 0-4 supply, 5 chamber, 6-10 output, 11 fluid identifier. */
    public static final int SLOT_INPUT_START = 0;
    public static final int SLOT_INPUT_END = 4;
    public static final int SLOT_CHAMBER = 5;
    public static final int SLOT_OUTPUT_START = 6;
    public static final int SLOT_OUTPUT_END = 10;
    public static final int SLOT_FLUID_ID = 11;
    public static final int INVENTORY_SIZE = 12;

    /** Original: {@code maxHeat = 1_000_000_000_000L}. */
    public static final long MAX_HEAT = 1_000_000_000_000L;

    private static final int COOLANT_CAPACITY = 512_000;
    private static final int FLUX_CAPACITY = 24_000;

    /** 0 = cold coolant, 1 = hot, 2 = stellar flux. */
    private final FluidTank[] tanks = new FluidTank[3];

    /** What the lasers irradiated during this tick - reset at the end of the tick. */
    private long laser;
    private long maxLaser;
    /** Snapshot of previous tick's laser power for ContainerData / NBT sync / ROR (before tick-end reset). */
    private long laserSync;
    private long maxLaserSync;
    private long heat;
    private long heatup;
    private int consumption;
    private int output;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                // Values exceed int range by far, so stored as per mille of the maximum.
                case 0 -> (int) (maxLaserSync > 0 ? laserSync * 1000L / maxLaserSync : 0L);
                case 1 -> (int) (heat * 1000L / MAX_HEAT);
                case 2 -> consumption;
                case 3 -> output;
                case 4 -> tanks[2].getFill();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) { }

        @Override
        public int getCount() {
            return 5;
        }
    };

    public MachineICFBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_ICF_BE.get(), pos, state, INVENTORY_SIZE, 0L, 0L, 0L);
        tanks[0] = new FluidTank(ModFluids.SODIUM.getSource(), COOLANT_CAPACITY);
        tanks[1] = new FluidTank(ModFluids.SODIUM_HOT.getSource(), COOLANT_CAPACITY);
        tanks[2] = new FluidTank(ModFluids.STELLAR_FLUX.getSource(), FLUX_CAPACITY);
    }

    /** Original: controllers add their power directly onto {@code laser}. */
    public void addLaser(long power, long maxPower) {
        this.laser += power;
        this.maxLaser += maxPower;
    }

    public long getLaser()    { return laserSync; }
    public long getMaxLaser() { return maxLaserSync; }
    public long getHeat()     { return heat; }
    public FluidTank[] getTanks() { return tanks; }
    public ContainerData getContainerData() { return data; }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineICFBlockEntity be) {
        if (level.isClientSide()) return;

        // 1:1 with TileEntityICF: slot 11 fluid identifier selects the cold coolant type.
        ItemStack fluidId = be.getInventory().getStackInSlot(SLOT_FLUID_ID);
        if (!fluidId.isEmpty()) {
            be.tanks[0].setType(0, new ItemStack[] { fluidId });
        }

        NodeDirPos[] ports = be.connectionPorts();
        for (NodeDirPos port : ports) {
            be.trySubscribe(be.tanks[0].getTankType(), level, port.getPos(), port.getDir());
        }

        be.cyclePellets();
        be.burn(level, pos);
        be.cool();

        for (NodeDirPos port : ports) {
            be.tryProvide(be.tanks[1], level, port.getPos(), port.getDir());
            be.tryProvide(be.tanks[2], level, port.getPos(), port.getDir());
        }

        // Original: heat decays by one per mille per tick and is capped.
        be.heat *= 0.999D;
        if (be.heat > MAX_HEAT) be.heat = MAX_HEAT;

        be.laserSync = be.laser;
        be.maxLaserSync = be.maxLaser;

        be.setChanged();
        be.sendUpdateToClient();

        // The beam only applies for this tick.
        be.laser = 0;
        be.maxLaser = 0;
    }

    /** Original: verbrauchte Kapsel raus, frische rein. */
    private void cyclePellets() {
        ItemStack chamber = getInventory().getStackInSlot(SLOT_CHAMBER);

        if (!chamber.isEmpty() && chamber.is(ModItems.ICF_PELLET_DEPLETED.get())) {
            for (int i = SLOT_OUTPUT_START; i <= SLOT_OUTPUT_END; i++) {
                if (getInventory().getStackInSlot(i).isEmpty()) {
                    getInventory().setStackInSlot(i, chamber.copy());
                    getInventory().setStackInSlot(SLOT_CHAMBER, ItemStack.EMPTY);
                    break;
                }
            }
        }

        if (getInventory().getStackInSlot(SLOT_CHAMBER).isEmpty()) {
            for (int i = SLOT_INPUT_START; i <= SLOT_INPUT_END; i++) {
                ItemStack stack = getInventory().getStackInSlot(i);
                if (!stack.isEmpty() && stack.getItem() instanceof ItemICFPellet) {
                    getInventory().setStackInSlot(SLOT_CHAMBER, stack.copy());
                    getInventory().setStackInSlot(i, ItemStack.EMPTY);
                    break;
                }
            }
        }
    }

    /** 1:1 port of the ignition logic from {@code updateEntity}. */
    private void burn(Level level, BlockPos pos) {
        heatup = 0;

        ItemStack chamber = getInventory().getStackInSlot(SLOT_CHAMBER);

        if (!chamber.isEmpty() && chamber.getItem() instanceof ItemICFPellet
                && ItemICFPellet.getFusingDifficulty(chamber) <= laser) {

            heatup = ItemICFPellet.react(chamber, laser);
            heat += heatup;

            if (ItemICFPellet.getDepletion(chamber) >= ItemICFPellet.getMaxDepletion(chamber)) {
                getInventory().setStackInSlot(SLOT_CHAMBER, new ItemStack(ModItems.ICF_PELLET_DEPLETED.get()));
            }

            if (level.getGameTime() % 20 == 15) {
                com.hbm_m.satellite.RayScanEvents.reportEvent(level, worldPosition, com.hbm_m.satellite.RayScanEvents.INFO_PARTICLE, 200);
            }

            // Original: a hadron ring three blocks above the reactor, visible up to 25 blocks away.
            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                net.minecraft.nbt.CompoundTag dPart = new net.minecraft.nbt.CompoundTag();
                dPart.putString("type", "hadron");
                com.hbm_m.particle.helper.IParticleCreator.sendPacket(serverLevel,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 3.5, worldPosition.getZ() + 0.5,
                        25, dPart);
            }

            // Stellar flux is produced on the side: one ten-thousandth of the heat per tick, rounded up.
            int flux = (int) Math.ceil(heat * 10D / MAX_HEAT);
            tanks[2].setFill(Math.min(tanks[2].getMaxFill(), tanks[2].getFill() + flux));
        }

        // Original: without ignition, one quarter of the beam still enters as heat.
        if (heatup == 0) {
            heat += (long) (laser * 0.25D);
        }
    }

    /** 1:1 port of the heat-exchanger logic: the first stage of the coolant, capped at one quarter. */
    private void cool() {
        consumption = 0;
        output = 0;

        FT_Heatable trait = FluidType.getTrait(tanks[0].getStoredFluid(), FT_Heatable.class);
        if (trait == null) return;

        HeatingStep step = trait.getFirstStep();
        if (step == null || step.amountReq <= 0 || step.heatReq <= 0) return;

        tanks[1].setTankType(step.typeProduced);

        int coolingCycles = tanks[0].getFill() / step.amountReq;
        int heatingCycles = (tanks[1].getMaxFill() - tanks[1].getFill()) / step.amountProduced;
        // Original: at most one quarter of the heat per tick, multiplied by the coolant's quality.
        int heatCycles = (int) Math.min(
                heat / 4D / step.heatReq * trait.getEfficiency(HeatingType.ICF),
                (double) heat / step.heatReq);

        int cycles = Math.min(coolingCycles, Math.min(heatingCycles, heatCycles));
        if (cycles <= 0) return;

        tanks[0].setFill(tanks[0].getFill() - step.amountReq * cycles);
        tanks[1].setFill(tanks[1].getFill() + step.amountProduced * cycles);
        heat -= (long) step.heatReq * cycles;

        consumption = step.amountReq * cycles;
        output = step.amountProduced * cycles;
    }

    /**
     * 1:1-Port von {@code TileEntityICF.getPorts}: the 6 fluid connection points (top, bottom,
     * and the 4 wing corners at y+3) with their exact outward directions.
     */
    private NodeDirPos[] connectionPorts() {
        Direction dir = getBlockState().hasProperty(HorizontalDirectionalBlock.FACING)
                ? getBlockState().getValue(HorizontalDirectionalBlock.FACING) : Direction.NORTH;
        Direction rot = dir.getClockWise();
        Direction opp = dir.getOpposite();

        return new NodeDirPos[] {
                new NodeDirPos(worldPosition.above(6), Direction.UP),
                new NodeDirPos(worldPosition.below(), Direction.DOWN),
                new NodeDirPos(worldPosition.relative(dir, 3).relative(rot, 6).above(3), dir),
                new NodeDirPos(worldPosition.relative(dir, 3).relative(rot, -6).above(3), dir),
                new NodeDirPos(worldPosition.relative(dir, -3).relative(rot, 6).above(3), opp),
                new NodeDirPos(worldPosition.relative(dir, -3).relative(rot, -6).above(3), opp)
        };
    }

    // ── IFluidStandardTransceiverMK2 ────────────────────────────────────────

    @Override public FluidTank[] getAllTanks()      { return tanks; }
    @Override public FluidTank[] getReceivingTanks(){ return new FluidTank[] { tanks[0] }; }
    @Override public FluidTank[] getSendingTanks()  { return new FluidTank[] { tanks[1], tanks[2] }; }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_FLUID_ID) return stack.getItem() instanceof FluidIdentifierItem;
        // Original: only the five supply slots accept capsules.
        return slot <= SLOT_INPUT_END && stack.getItem() instanceof ItemICFPellet;
    }

    // ── Redstone over Radio (1:1 with TileEntityICF) ────────────────────────

    private static final String[] ROR = new String[] {
            PREFIX_VALUE + "laser",
            PREFIX_VALUE + "heat",
            PREFIX_VALUE + "coldfluid",
            PREFIX_VALUE + "hotfluid",
            PREFIX_VALUE + "stellarflux"
    };

    @Override
    public String[] getFunctionInfo() {
        return ROR;
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "laser").equals(name))       return "" + this.laserSync;
        if ((PREFIX_VALUE + "heat").equals(name))        return "" + this.heat;
        if ((PREFIX_VALUE + "coldfluid").equals(name))   return "" + tanks[0].getFill();
        if ((PREFIX_VALUE + "hotfluid").equals(name))    return "" + tanks[1].getFill();
        if ((PREFIX_VALUE + "stellarflux").equals(name)) return "" + tanks[2].getFill();
        return null;
    }

    @Override
    public AABB getRenderBoundingBox() {
        // The structure extends eight blocks in each direction and five blocks upward.
        return new AABB(worldPosition).inflate(9D, 0D, 9D).expandTowards(0D, 6D, 0D);
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        for (int i = 0; i < 3; i++) tanks[i].writeToNBT(tag, "t" + i);
        tag.putLong("heat", heat);
        tag.putLong("laser", laserSync);
        tag.putLong("maxLaser", maxLaserSync);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        for (int i = 0; i < 3; i++) tanks[i].readFromNBT(tag, "t" + i);
        heat = tag.getLong("heat");
        laserSync = tag.getLong("laser");
        maxLaserSync = tag.getLong("maxLaser");
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.icf");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new MachineICFMenu(id, inv, this);
    }

    /** Original {@code ISidedInventory}: Slots {0-4, 6-10}; ICF-Pellets in 0-4, 6-10 heraus. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 0, 1, 2, 3, 4, 6, 7, 8, 9, 10 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot < 5 && isItemValidForSlot(slot, stack); }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return slot > 5; }
        };
    }
}
