package com.hbm_m.blockentity.machines.albion;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.PASourceMenu;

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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityPASource} (1.7.10): the particle source and head of the entire
 * accelerator.
 *
 * <p>It creates a {@link Particle} from two input items and steps it through the ring. The faster
 * it is, the more steps it takes per tick - up to ten at 9,000 momentum and above. On each step,
 * it looks up the component at the particle position, checks whether the beam may enter there,
 * applies its effect, and retrieves the next position.</p>
 *
 * <p>If the beam leaves the track, hits a component from the wrong side, or lacks coolant,
 * power, or a coil, the run ends with the matching {@link PAState} - which the source displays
 * until the next start.</p>
 */
public class PASourceBlockEntity extends CooledMachineBlockEntity implements PAParticleHost, com.hbm_m.api.tile.IControlReceiver, com.hbm_m.interfaces.IConditionalInvAccess,
        com.hbm_m.api.redstoneoverradio.IRORValueProvider, com.hbm_m.api.redstoneoverradio.IRORInteractive {

    public static final int SLOT_BATTERY = 0;
    public static final int SLOT_INPUT_A = 1;
    public static final int SLOT_INPUT_B = 2;
    /** Original: return slots for containers (e.g. empty cells) of the two input items, extract-only. */
    public static final int SLOT_CONTAINER_A = 3;
    public static final int SLOT_CONTAINER_B = 4;
    public static final int INVENTORY_SIZE = 5;

    /** Original: {@code usage = 100_000} per start. */
    private static final long USAGE = 100_000L;
    /** Original {@code getMaxPower() = 10_000_000}. */
    private static final long MAX_POWER = 10_000_000L;
    /**
     * Multiblock: the particle starts 5 blocks ahead of the core (Original: {@code offset * 5}).
     */
    private static final int SPAWN_OFFSET = 5;
    /** Original: {@code 1 + clamp(momentum / 1000, 0, 9)}. */
    private static final int MOMENTUM_PER_STEP = 1_000;
    private static final int MAX_STEPS = 10;

    @Nullable
    private Particle particle;
    private PAState state = PAState.IDLE;
    /** Original: {@code lastSpeed} - last measured momentum, display only. */
    private int lastSpeed;
    private int syncedDefocus;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> state.ordinal();
                case 1 -> lastSpeed;
                case 2 -> particle != null ? particle.defocus : 0;
                case 3 -> (int) getTemperature();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) { }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public PASourceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PA_SOURCE_BE.get(), pos, state, INVENTORY_SIZE, MAX_POWER, MAX_POWER);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PASourceBlockEntity be) {
        if (level.isClientSide()) return;

        be.ensureNetworkInitialized();
        be.chargeFromBatterySlot(SLOT_BATTERY);
        be.tickCooling(level, pos);

        // Original: faster particles take more steps per tick.
        int steps = 1;
        if (be.particle != null) {
            steps = 1 + Math.max(0, Math.min(be.particle.momentum / MOMENTUM_PER_STEP, MAX_STEPS - 1));
        }

        for (int i = 0; i < steps; i++) {
            if (be.particle != null) {
                be.state = PAState.RUNNING;
                be.step(level);
                if (be.particle != null && be.particle.invalid) be.particle = null;
            } else if (be.getEnergyStored() >= USAGE
                    && !be.getInventory().getStackInSlot(SLOT_INPUT_A).isEmpty()
                    && !be.getInventory().getStackInSlot(SLOT_INPUT_B).isEmpty()) {
                be.tryRun(level, pos);
                break;
            }
        }

        be.syncIfChanged(be.state.ordinal() * 31 + be.lastSpeed * 17 + be.getDefocus());
    }

    /**
     * 1:1 port of {@code steppy()}: one step of the particle along the track.
     */
    private void step(Level level) {
        if (particle == null) return;

        BlockPos at = particle.pos();

        // Original: pause in unloaded chunks instead of crashing.
        if (!level.isLoaded(at)) {
            state = PAState.PAUSE_UNLOADED;
            return;
        }

        IParticleUser user = resolveUser(level, at);

        if (user == null) {
            particle.crash(PAState.CRASH_DERAIL);
            return;
        }

        if (!user.canParticleEnter(particle, particle.dir, particle.x, particle.y, particle.z)) {
            particle.crash(PAState.CRASH_CANNOT_ENTER);
            return;
        }

        user.onEnter(particle, particle.dir);
        if (particle.invalid) return;

        BlockPos exit = user.getExitPos(particle);
        if (exit != null) particle.move(exit);
    }

    /**
     * 1:1 port of the {@code findCore} line from {@code steppy()}.
     *
     * <p>The particle never stands on a component's core, but always on one of its
     * <b>dummy cells</b> - one block ahead for a beamline, four for an RF cavity. From this cell,
     * the core that holds the logic is looked up here.</p>
     *
     * @return the component, or {@code null} if none is there - in which case the particle derails
     */
    @Nullable
    private static IParticleUser resolveUser(Level level, BlockPos at) {
        BlockEntity be = level.getBlockEntity(at);

        // The core itself - happens when two components abut directly.
        if (be instanceof IParticleUser user) return user;

        // A dummy cell: it points to its core.
        if (be instanceof com.hbm_m.interfaces.IMultiblockPart part) {
            BlockPos core = part.getControllerPos();
            if (core == null) return null;

            BlockEntity coreBe = level.getBlockEntity(core);
            if (coreBe instanceof IParticleUser user) return user;
        }

        return null;
    }

    /** 1:1 port of {@code tryRun()}: the source fires a new particle. */
    private void tryRun(Level level, BlockPos pos) {
        if (!isCool()) return;

        // Original: input item containers move into slots 3/4 - nothing starts if occupied
        ItemStack inA = getInventory().getStackInSlot(SLOT_INPUT_A);
        ItemStack inB = getInventory().getStackInSlot(SLOT_INPUT_B);
        if (inA.hasCraftingRemainingItem() && !getInventory().getStackInSlot(SLOT_CONTAINER_A).isEmpty()) return;
        if (inB.hasCraftingRemainingItem() && !getInventory().getStackInSlot(SLOT_CONTAINER_B).isEmpty()) return;

        if (inA.hasCraftingRemainingItem()) getInventory().setStackInSlot(SLOT_CONTAINER_A, inA.getCraftingRemainingItem().copy());
        if (inB.hasCraftingRemainingItem()) getInventory().setStackInSlot(SLOT_CONTAINER_B, inB.getCraftingRemainingItem().copy());
        setEnergyStored(getEnergyStored() - USAGE);

        Direction axis = PAOrientation.beamAxis(getBlockState());
        BlockPos spawn = pos.relative(axis, SPAWN_OFFSET);

        ItemStack a = getInventory().getStackInSlot(SLOT_INPUT_A).copy();
        ItemStack b = getInventory().getStackInSlot(SLOT_INPUT_B).copy();
        a.setCount(1);
        b.setCount(1);

        particle = new Particle(this, spawn.getX(), spawn.getY(), spawn.getZ(), axis, a, b);

        getInventory().getStackInSlot(SLOT_INPUT_A).shrink(1);
        getInventory().getStackInSlot(SLOT_INPUT_B).shrink(1);
        setChanged();
    }

    /** Cancels the running beam - the {@code cancel} function call in the original. */
    public void cancel() {
        particle = null;
        state = PAState.IDLE;
        setChanged();
    }

    /** Original {@code receiveControl}: "cancel" from the GUI aborts the run. */
    @Override
    public void receiveControl(net.minecraft.nbt.CompoundTag data) {
        if (data.contains("cancel")) cancel();
    }

    @Override
    public boolean hasPermission(net.minecraft.world.entity.player.Player player) {
        return player.distanceToSqr(worldPosition.getX() + 0.5D, worldPosition.getY() + 0.5D, worldPosition.getZ() + 0.5D) <= 256.0D;
    }

    /** Original {@code usage} - for the readiness indicator in the GUI. */
    public static long getUsage() { return USAGE; }
    // ── PAParticleHost ──────────────────────────────────────────────────────

    @Override
    public void updateState(PAState state) {
        this.state = state;
    }

    @Override
    public void setLastSpeed(int momentum) {
        this.lastSpeed = momentum;
    }

    // ── Anzeige ─────────────────────────────────────────────────────────────

    public PAState getState()   { return state; }
    public int getLastSpeed()   { return lastSpeed; }
    public int getDefocus()     { return particle != null ? particle.defocus : syncedDefocus; }
    public boolean isRunning()  { return particle != null; }

    public ContainerData getContainerData() {
        return data;
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_BATTERY) return isEnergyProviderItem(stack);
        return slot == SLOT_INPUT_A || slot == SLOT_INPUT_B;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("state", state.ordinal());
        tag.putInt("lastSpeed", lastSpeed);
        tag.putInt("defocus", particle != null ? particle.defocus : 0);
        if (particle != null) {
            CompoundTag pt = new CompoundTag();
            pt.putInt("x", particle.x);
            pt.putInt("y", particle.y);
            pt.putInt("z", particle.z);
            pt.putInt("dir", particle.dir.get3DDataValue());
            pt.putInt("momentum", particle.momentum);
            pt.putInt("defocus", particle.defocus);
            pt.putInt("dist", particle.distanceTraveled);
            pt.put("input1", com.hbm_m.platform.StackNbt.saveNew(particle.input1, registries));
            pt.put("input2", com.hbm_m.platform.StackNbt.saveNew(particle.input2, registries));
            tag.put("particle", pt);
        }
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        setEnergyCapacity(MAX_POWER); // old worlds: previous stored value
        PAState[] values = PAState.values();
        int ordinal = tag.getInt("state");
        state = ordinal >= 0 && ordinal < values.length ? values[ordinal] : PAState.IDLE;
        lastSpeed = tag.getInt("lastSpeed");
        syncedDefocus = tag.getInt("defocus");
        if (tag.contains("particle")) {
            CompoundTag pt = tag.getCompound("particle");
            ItemStack in1 = com.hbm_m.platform.StackNbt.parse(pt.getCompound("input1"), registries);
            ItemStack in2 = com.hbm_m.platform.StackNbt.parse(pt.getCompound("input2"), registries);
            Particle loaded = new Particle(this, pt.getInt("x"), pt.getInt("y"), pt.getInt("z"),
                    Direction.from3DDataValue(pt.getInt("dir")), in1, in2);
            loaded.momentum = pt.getInt("momentum");
            loaded.defocus = pt.getInt("defocus");
            loaded.distanceTraveled = pt.getInt("dist");
            particle = loaded;
        } else {
            particle = null;
        }
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.pa_source");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new PASourceMenu(id, inv, this);
    }

    // ─── Original ISidedInventory / IConditionalInvAccess: farbige Anschlusszellen ──────────────────────

    private static final int[] SLOTS_DEFAULT = new int[] {3, 4};
    private static final int[] SLOTS_RED = new int[] {1, 3, 4};
    private static final int[] SLOTS_YELLOW = new int[] {2, 3, 4};

    /** Original: yellow cells expose slot 2, red slot 1, all others only container slots 3/4. */
    @Override
    public net.minecraftforge.items.IItemHandler getConditionalItemHandler(BlockPos part, @Nullable Direction side) {
        BlockState state = getBlockState();
        Direction dir = state.hasProperty(com.hbm_m.block.machines.albion.PAMultiblockBlock.FACING)
                ? state.getValue(com.hbm_m.block.machines.albion.PAMultiblockBlock.FACING) : Direction.NORTH;
        Direction rot = dir.getClockWise(); // ForgeDirection.getRotation(UP)
        BlockPos c = worldPosition;

        if (part.equals(c.relative(dir).relative(rot, -2)) || part.equals(c.relative(dir, -1).relative(rot, 2))) {
            return itemAccess(SLOTS_YELLOW);
        }
        if (part.equals(c.relative(dir, -1).relative(rot, -2)) || part.equals(c.relative(dir).relative(rot, 2))) {
            return itemAccess(SLOTS_RED);
        }
        return itemAccess(SLOTS_DEFAULT);
    }

    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(Direction side) { return SLOTS_DEFAULT; }
            @Override public boolean canInsert(int slot, ItemStack stack, Direction side) { return slot == SLOT_INPUT_A || slot == SLOT_INPUT_B; }
            @Override public boolean canExtract(int slot, ItemStack stack, Direction side) { return slot == SLOT_CONTAINER_A || slot == SLOT_CONTAINER_B; }
        };
    }

    private net.minecraftforge.items.IItemHandler itemAccess(int[] slots) {
        return com.hbm_m.blockentity.SidedItemAccess.fixed(() -> inventory, slots, (slot, stack) -> slot == SLOT_INPUT_A || slot == SLOT_INPUT_B, (slot, stack) -> slot == SLOT_CONTAINER_A || slot == SLOT_CONTAINER_B);
    }

    // ── Redstone-over-Radio (1:1 TileEntityPASource) ──

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
            PREFIX_VALUE + "status",
            PREFIX_VALUE + "momentum",
            PREFIX_VALUE + "defocus",
            PREFIX_VALUE + "temperature",
            PREFIX_VALUE + "pfmcold",
            PREFIX_VALUE + "pfm",
            PREFIX_FUNCTION + "cancel"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "status").equals(name))   return "" + this.state;
        if ((PREFIX_VALUE + "momentum").equals(name)) return "" + this.lastSpeed;
        if ((PREFIX_VALUE + "defocus").equals(name)) {
            return this.particle != null ? "" + this.particle.defocus : "0";
        }
        if ((PREFIX_VALUE + "temperature").equals(name)) return "" + (int) this.temperature;
        if ((PREFIX_VALUE + "pfmcold").equals(name))     return "" + coolantTanks[0].getFill();
        if ((PREFIX_VALUE + "pfm").equals(name))         return "" + coolantTanks[1].getFill();
        return null;
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        if ((PREFIX_FUNCTION + "cancel").equals(name)) {
            particle = null;
            state = PAState.IDLE;
            return null;
        }
        return null;
    }
}
