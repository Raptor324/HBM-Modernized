package com.hbm_m.blockentity.machines;

import com.hbm_m.platform.RenderBounds;

import com.hbm_m.api.energy.Nodespace;
import com.hbm_m.api.network.NodeDirPos;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 {@code TileEntityMachineFENSU} (LEGACY): battery with {@code Long.MAX_VALUE} HE and a transfer limit
 * of 1e16 HE per tick. Unlike the normal battery, it is always a network node that connects only downward (below
 * the core); the operating mode only decides whether it outputs and/or accepts there. On the client, the disc
 * rotates depending on charge.
 *
 * <p>GUI, redstone modes, priority, and keeping charge when broken ({@code IPersistentNBT}) are inherited from
 * {@link MachineBatteryBlockEntity} - as in the original from {@code TileEntityMachineBattery}.
 * Port modes: 0 buffer, 1 input, 2 output, 3 off.</p>
 */
public class MachineFENSUBlockEntity extends MachineBatteryBlockEntity {

    public float prevRotation = 0F;
    public float rotation = 0F;

    public static final long maxTransfer = 10_000_000_000_000_000L;

    public long[] log = new long[20];
    public long delta = 0;

    private byte lastRedstone = 0;
    private long lastNetTick = Long.MIN_VALUE;

    public MachineFENSUBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_FENSU_BE.get(), pos, state, Long.MAX_VALUE, maxTransfer);
    }

    public static void tickFensu(Level level, BlockPos pos, BlockState state, MachineFENSUBlockEntity be) {

        if (!level.isClientSide) {

            long prevPower = be.getEnergyStored();

            // Library.chargeItemsFromTE(slots, 1, ...)
            be.chargeItemInSlot(1);

            // Node, tryProvide downward, addReceiver/removeReceiver depending on mode
            be.ensureNetworkInitialized();

            byte comp = be.getComparatorPower();
            if (comp != be.lastRedstone) {
                be.setChanged();
                level.updateNeighbourForOutputSignal(pos, state.getBlock());
            }
            be.lastRedstone = comp;

            // Library.chargeTEFromItems(slots, 0, ...)
            be.chargeFromBatterySlot(0);

            long power = be.getEnergyStored();
            long avg = (power / 2 + prevPower / 2);
            be.delta = avg - be.log[0];

            for (int i = 1; i < be.log.length; i++) {
                be.log[i - 1] = be.log[i];
            }

            be.log[19] = avg;

            // networkPackNT(20): charge for the disc
            if (power != prevPower || level.getGameTime() % 20 == 0) {
                be.setChanged();
                be.sendUpdateToClient();
            }
        } else {
            be.prevRotation = be.rotation;
            be.rotation += be.getSpeed();

            if (be.rotation >= 360) {
                be.rotation -= 360;
                be.prevRotation -= 360;
            }
        }
    }

    /**
     * Original {@code updateEntity}, power section: its own node always exists (not only in buffer mode); output
     * goes downward via {@code tryProvide}, input via its own network registration.
     */
    @Override
    public void ensureNetworkInitialized() {
        if (!(level instanceof ServerLevel world) || isRemoved()) return;

        long now = world.getGameTime();
        if (now == lastNetTick) return; // Own tick and central driver both call; only once per tick
        lastNetTick = now;

        Nodespace.PowerNode node = Nodespace.getNode(world, worldPosition);
        if (node == null || node.expired) {
            node = this.createNode(worldPosition);
            Nodespace.createNode(world, node);
        }

        int mode = getCurrentMode();
        boolean output = mode == 0 || mode == 2;
        boolean input = mode == 0 || mode == 1;

        if (output) {
            this.tryProvide(world, worldPosition.getX(), worldPosition.getY() - 1, worldPosition.getZ(), Direction.DOWN);
        } else {
            if (node.hasValidNet()) node.net.removeProvider(this);
        }

        if (input) {
            if (node.hasValidNet()) node.net.addReceiver(this);
        } else {
            if (node.hasValidNet()) node.net.removeReceiver(this);
        }
    }

    /** {@code createNode}: a node at the core with exactly one connection downward. */
    @Override
    public Nodespace.PowerNode createNode(BlockPos pos) {
        return new Nodespace.PowerNode(Nodespace.THE_POWER_PROVIDER, pos)
                .setConnections(new NodeDirPos(pos.getX(), pos.getY() - 1, pos.getZ(), Direction.DOWN));
    }

    public float getSpeed() {
        return (float) Math.pow(Math.log(getEnergyStored() * 0.75 + 1) * 0.05F, 5);
    }

    /** Original {@code delta} applies to 20 ticks; the port GUI calculates per tick. */
    @Override
    public long getEnergyDelta() {
        return this.delta / 20L;
    }

    @Override
    public long transferPower(long power) {

        long overshoot = 0;

        // if power exceeds our transfer limit, truncate
        if (power > maxTransfer) {
            overshoot += power - maxTransfer;
            power = maxTransfer;
        }

        // this check is in essence the same as the default implementation, but re-arranged to never overflow the int64 range
        // if the remaining power exceeds the power cap, truncate again
        long freespace = this.getMaxEnergyStored() - this.getEnergyStored();

        if (freespace < power) {
            overshoot += power - freespace;
            power = freespace;
        }

        // what remains is sure to not exceed the transfer limit and the power cap (and therefore the int64 range)
        this.setEnergyStored(this.getEnergyStored() + power);

        return overshoot;
    }

    /** Original {@code getComparatorPower}: 0 when empty, otherwise clamped {@code frac * 15 + 1}. */
    public byte getComparatorPower() {
        long power = getEnergyStored();
        if (power == 0) return 0;
        double frac = (double) power / (double) getMaxEnergyStored() * 15D;
        return (byte) Mth.clamp((int) frac + 1, 0, 15);
    }

    /** Avoid {@code long} overflow in {@code MachineBatteryBlockEntity.provideRORValue("fillpercent")} at {@code Long.MAX_VALUE}. */
    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "fillpercent").equals(name)) {
            return "" + (long) (100D * ((double) getEnergyStored() / (double) getMaxEnergyStored()));
        }
        return super.provideRORValue(name);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return RenderBounds.INFINITE;
    }
}
