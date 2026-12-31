package com.hbm_m.blockentity.machines.albion;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 port of {@code TileEntityPASource.Particle} (1.7.10): the particle traveling through
 * the ring.
 *
 * <p>It tracks position and direction, its momentum, how strongly the beam is spread
 * ({@link #defocus}), and how far it has traveled since the last deflection. It carries the
 * two input items along - the detector evaluates them against recipes at the end.</p>
 */
public class Particle {

    /** Original: {@code maxDefocus = 1000} - above this the beam decays. */
    public static final int MAX_DEFOCUS = 1000;

    private final PAParticleHost source;

    public int x;
    public int y;
    public int z;
    public Direction dir;

    public int momentum;
    public int defocus;
    public int distanceTraveled;
    public boolean invalid = false;

    public final ItemStack input1;
    public final ItemStack input2;

    public Particle(PAParticleHost source, int x, int y, int z, Direction dir,
                    ItemStack input1, ItemStack input2) {
        this.source = source;
        this.x = x;
        this.y = y;
        this.z = z;
        this.dir = dir;
        this.input1 = input1;
        this.input2 = input2;
    }

    public BlockPos pos() {
        return new BlockPos(x, y, z);
    }

    /** Ends the run and reports the cause to the source. */
    public void crash(PAState state) {
        this.invalid = true;
        this.source.updateState(state);
    }

    public void move(BlockPos pos) {
        this.x = pos.getX();
        this.y = pos.getY();
        this.z = pos.getZ();
        this.source.setLastSpeed(this.momentum);
    }

    public void addDistance(int dist) {
        this.distanceTraveled += dist;
    }

    public void resetDistance() {
        this.distanceTraveled = 0;
    }

    /** Defocuses the beam; at {@link #MAX_DEFOCUS} it is lost. */
    public void defocus(int amount) {
        this.defocus += amount;
        if (this.defocus > MAX_DEFOCUS) crash(PAState.CRASH_DEFOCUS);
    }

    /** Refocuses the beam - performed by the quadrupole. */
    public void focus(int amount) {
        this.defocus -= amount;
        if (this.defocus < 0) this.defocus = 0;
    }
}
