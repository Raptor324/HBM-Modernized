package com.hbm_m.blockentity.machines.icf;

import com.hbm_m.platform.PlatformHooks;
import java.util.ArrayList;
import java.util.List;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import com.hbm_m.platform.MobHooks;

/**
 * 1:1 port of {@code TileEntityICFController} (1.7.10): the ICF laser controller.
 *
 * <p>The laser is not a fixed structure, but a <b>free-form cluster</b>: starting from its back,
 * the controller gathers everything made of laser components and stops at the outer shell
 * ({@link com.hbm_m.block.machines.icf.ICFLaserPart#CASING casing} and
 * {@link com.hbm_m.block.machines.icf.ICFLaserPart#PORT port}). It then counts the components,
 * but only those that are actually <b>connected</b>:</p>
 *
 * <ul>
 *   <li><b>Cells</b> only count in a straight line behind the controller, without gaps.</li>
 *   <li><b>Emitters</b> only count if they are adjacent to such a cell.</li>
 *   <li><b>Capacitors</b> only next to a counted emitter - they provide storage capacity.</li>
 *   <li><b>Turbochargers</b> only next to a counted capacitor - they boost it further.</li>
 * </ul>
 *
 * <p>The storage capacity is {@code sqrt(capacitors) * 2,500,000 + sqrt(min(turbochargers,
 * capacitors)) * 5,000,000} - both using a square root to discourage mass-building, with
 * turbochargers capped at the number of capacitors.</p>
 *
 * <p>Every tick, the controller fires its entire stored energy forward as a beam: up to fifty
 * blocks far; anything in the way with blast resistance under 6000 is destroyed, and all
 * creatures in the beam take fifty damage and catch fire. If it hits the reactor, the power is
 * delivered there as {@code laser}.</p>
 *
 * <p><b>Deviation:</b> energy connection runs through the port blocks that this port reports as
 * additional network connectors of the machine - in the original, each port block handles this
 * independently.</p>
 */
public class ICFControllerBlockEntity extends BaseMachineBlockEntity implements com.hbm_m.interfaces.IRelocatable {

    /** Original: {@code capacitorPower = 2_500_000}. */
    public static final int CAPACITOR_POWER = 2_500_000;
    /** Original: {@code turboPower = 5_000_000}. */
    public static final int TURBO_POWER = 5_000_000;
    /** Original: the beam reaches up to fifty blocks. */
    public static final int MAX_LASER_LENGTH = 50;
    /** Original: anything harder than this withstands the beam. */
    private static final float BLAST_RESISTANCE_LIMIT = 6000F;

    private int laserLength;
    /** Snapshot of fired energy before tick-end reset, for client HUD (printHook). */
    private long energySync;

    private int cellCount;
    private int emitterCount;
    private int capacitorCount;
    private int turbochargerCount;

    private final List<BlockPos> ports = new ArrayList<>();
    private boolean assembled;

    public ICFControllerBlockEntity(BlockPos pos, BlockState state) {
        // Storage capacity is derived from the structure, see getMaxEnergyStored().
        super(ModBlockEntities.ICF_CONTROLLER_BE.get(), pos, state, 0, 0L, Long.MAX_VALUE, 0L);
    }

    // ── Aufbau ──────────────────────────────────────────────────────────────

    public boolean isAssembled() { return assembled; }

    public void setAssembled(boolean assembled) {
        if (!assembled && this.assembled && level != null && !level.isClientSide()) {
            BlockPos[] oldPorts = ports.toArray(new BlockPos[0]);
            com.hbm_m.api.energy.EnergySubscriptions.unsubscribeAll(this, oldPorts);
            ports.clear();
            invalidateEnergyPortCache();
        }
        this.assembled = assembled;
        setChanged();
    }

    @Override
    public void relocate(java.util.function.UnaryOperator<BlockPos> transform) {
        ports.replaceAll(port -> transform.apply(port).immutable());
        setChanged();
    }
    public int getCellCount()         { return cellCount; }
    public int getEmitterCount()      { return emitterCount; }
    public int getCapacitorCount()    { return capacitorCount; }
    public int getTurbochargerCount() { return turbochargerCount; }
    public int getLaserLength()       { return laserLength; }
    public long getSyncedEnergy()     { return Math.min(energySync, getMaxEnergyStored()); }

    /**
     * 1:1 port of {@code setup}: extract the actually connected components from the discovered
     * cluster. The order is essential - each stage builds on the previous one.
     */
    public void setup(List<BlockPos> foundPorts, java.util.Set<BlockPos> cells,
                      java.util.Set<BlockPos> emitters, java.util.Set<BlockPos> capacitors,
                      java.util.Set<BlockPos> turbochargers) {

        cellCount = 0;
        emitterCount = 0;
        capacitorCount = 0;
        turbochargerCount = 0;

        Direction dir = getFacing().getOpposite();

        java.util.Set<BlockPos> validCells = new java.util.HashSet<>();
        java.util.Set<BlockPos> validEmitters = new java.util.HashSet<>();
        java.util.Set<BlockPos> validCapacitors = new java.util.HashSet<>();

        // Cells: only the uninterrupted row behind the controller.
        for (int i = 1; i <= cells.size(); i++) {
            BlockPos at = worldPosition.relative(dir, i);
            if (!cells.contains(at)) break;
            cellCount++;
            validCells.add(at);
        }

        // Emitters adjacent to a valid cell
        for (BlockPos emitter : emitters) {
            for (Direction offset : Direction.values()) {
                if (validCells.contains(emitter.relative(offset))) {
                    emitterCount++;
                    validEmitters.add(emitter);
                    break;
                }
            }
        }

        // Capacitors adjacent to a valid emitter
        for (BlockPos capacitor : capacitors) {
            for (Direction offset : Direction.values()) {
                if (validEmitters.contains(capacitor.relative(offset))) {
                    capacitorCount++;
                    validCapacitors.add(capacitor);
                    break;
                }
            }
        }

        // Turbochargers adjacent to a valid capacitor
        for (BlockPos turbo : turbochargers) {
            for (Direction offset : Direction.values()) {
                if (validCapacitors.contains(turbo.relative(offset))) {
                    turbochargerCount++;
                    break;
                }
            }
        }

        ports.clear();
        ports.addAll(foundPorts);
        invalidateEnergyPortCache();
        setChanged();
    }

    private Direction getFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING) : Direction.NORTH;
    }

    /** Original: {@code getMaxPower} - both terms with square root, turbochargers capped at capacitors. */
    @Override
    public long getMaxEnergyStored() {
        return (long) (Math.sqrt(capacitorCount) * CAPACITOR_POWER
                + Math.sqrt(Math.min(turbochargerCount, capacitorCount)) * TURBO_POWER);
    }

    /** The port blocks are the network connectors of this machine. */
    @Override
    protected BlockPos[] getExtraEnergyPorts() {
        return ports.toArray(new BlockPos[0]);
    }

    // ── Tick ────────────────────────────────────────────────────────────────

    public static void tick(Level level, BlockPos pos, BlockState state, ICFControllerBlockEntity be) {
        if (level.isClientSide()) {
            // 1:1 with TileEntityICFController: reddust sparks at the laser nozzle while firing.
            if (be.laserLength > 0 && level.random.nextInt(5) == 0) {
                Direction dir = be.getFacing();
                Direction rot = dir.getClockWise();
                double offXZ = level.random.nextDouble() * 0.25 - 0.125;
                double offY = level.random.nextDouble() * 0.25 - 0.125;
                double dist = 0.55;
                level.addParticle(DustParticleOptions.REDSTONE,
                        pos.getX() + 0.5 + dir.getStepX() * dist + rot.getStepX() * offXZ,
                        pos.getY() + 0.5 + offY,
                        pos.getZ() + 0.5 + dir.getStepZ() * dist + rot.getStepZ() * offXZ,
                        0, 0, 0);
            }
            return;
        }

        be.ensureNetworkInitialized();

        if (!be.assembled || be.getEnergyStored() <= 0) {
            be.laserLength = 0;
            be.energySync = 0;
            be.sendUpdateToClient();
            return;
        }

        Direction dir = be.getFacing();
        long power = Math.min(be.getEnergyStored(), be.getMaxEnergyStored());
        be.energySync = power;

        for (int i = 1; i < MAX_LASER_LENGTH; i++) {
            be.laserLength = i;
            BlockPos at = pos.relative(dir, i);
            BlockState hit = level.getBlockState(at);

            // The reactor itself: its core lies eight blocks farther and three blocks lower.
            if (hit.is(ModBlocks.ICF.get())) {
                BlockEntity target = level.getBlockEntity(pos.relative(dir, i + 8).below(3));
                if (target instanceof MachineICFBlockEntity icf) {
                    icf.addLaser(power, be.getMaxEnergyStored());
                    break;
                }
            }

            if (!hit.isAir()) {
                // Original: everything below 6000 blast resistance is vaporized.
                if (hit.getBlock().getExplosionResistance() < BLAST_RESISTANCE_LIMIT) {
                    level.destroyBlock(at, false);
                }
                break;
            }
        }

        // Everything in the beam takes damage and catches fire.
        BlockPos end = pos.relative(dir, be.laserLength);
        AABB beam = new AABB(
                Math.min(pos.getX(), end.getX()) + 0.2, Math.min(pos.getY(), end.getY()) + 0.2,
                Math.min(pos.getZ(), end.getZ()) + 0.2,
                Math.max(pos.getX(), end.getX()) + 0.8, Math.max(pos.getY(), end.getY()) + 0.8,
                Math.max(pos.getZ(), end.getZ()) + 0.8);

        for (Entity e : level.getEntitiesOfClass(Entity.class, beam)) {
            // Original: {@code DamageSource.inFire}, 50 damage and five seconds of fire.
            e.hurt(level.damageSources().inFire(), 50F);
            MobHooks.setSecondsOnFire(e, 5);
        }

        be.setEnergyStored(0L);
        be.setChanged();
        be.sendUpdateToClient();
    }

    // ── Speichern ───────────────────────────────────────────────────────────

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putBoolean("assembled", assembled);
        tag.putInt("cellCount", cellCount);
        tag.putInt("emitterCount", emitterCount);
        tag.putInt("capacitorCount", capacitorCount);
        tag.putInt("turbochargerCount", turbochargerCount);
        tag.putInt("laserLength", laserLength);
        tag.putLong("energySync", energySync);

        tag.putInt("portCount", ports.size());
        for (int i = 0; i < ports.size(); i++) {
            BlockPos port = ports.get(i);
            tag.putIntArray("p" + i, new int[] { port.getX(), port.getY(), port.getZ() });
        }
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        assembled = tag.getBoolean("assembled");
        cellCount = tag.getInt("cellCount");
        emitterCount = tag.getInt("emitterCount");
        capacitorCount = tag.getInt("capacitorCount");
        turbochargerCount = tag.getInt("turbochargerCount");
        laserLength = tag.getInt("laserLength");
        energySync = tag.getLong("energySync");

        ports.clear();
        int portCount = tag.getInt("portCount");
        for (int i = 0; i < portCount; i++) {
            int[] port = tag.getIntArray("p" + i);
            if (port.length == 3) ports.add(new BlockPos(port[0], port[1], port[2]));
        }
    }

    @Override
    protected boolean isItemValidForSlot(int slot, net.minecraft.world.item.ItemStack stack) {
        return false;
    }

    /** The controller has no UI - clicking only starts assembly. */
    @Override
    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(
            int id, net.minecraft.world.entity.player.Inventory inv,
            net.minecraft.world.entity.player.Player player) {
        return null;
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(
                worldPosition.getX() + 0.5 - MAX_LASER_LENGTH, worldPosition.getY(),
                worldPosition.getZ() + 0.5 - MAX_LASER_LENGTH,
                worldPosition.getX() + 0.5 + MAX_LASER_LENGTH, worldPosition.getY() + 1.0,
                worldPosition.getZ() + 0.5 + MAX_LASER_LENGTH);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.icf_controller");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }
}
