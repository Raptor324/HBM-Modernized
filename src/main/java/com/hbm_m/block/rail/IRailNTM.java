package com.hbm_m.block.rail;

import com.hbm_m.util.Vec3NT;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** 1:1 {@code IRailNTM} - "in retrospect, not the best name i could have chosen". */
public interface IRailNTM {

    /** Returns the nearest snap point starting from the initial position. */
    Vec3NT getSnappingPos(Level world, int x, int y, int z, double trainX, double trainY, double trainZ);

    /**
     * Position on the rail based on the train's X/Y/Z movement direction and desired speed along the rail.
     * If the train leaves the rail on this tick, the result is the last valid position on this rail.
     * The movement comes from the train's rotation (reversed by 180 degrees), only the direction matters.
     * {@link RailContext} provides overspill and final yaw angle.
     */
    Vec3NT getTravelLocation(Level world, int x, int y, int z, double trainX, double trainY, double trainZ, double motionX, double motionY, double motionZ, double speed, RailContext info, MoveContext context);

    /** Track gauge of the rail. If it does not match, the train derails. */
    TrackGauge getGauge(Level world, int x, int y, int z);

    enum TrackGauge {
        STANDARD,   // about 1.5 m
        NARROW      // about 0.75 m
    }

    /** Everything needed when leaving a rail. */
    class RailContext {
        /** Yaw angle at which the train leaves this rail */
        public float yaw;
        /** Remaining distance after the end of this rail */
        public double overshoot;
        /** Exit position of this rail */
        public BlockPos pos;
        public RailContext yaw(float y) { this.yaw = y; return this; }
        public RailContext dist(double d) { this.overshoot = d; return this; }
        public RailContext pos(BlockPos d) { this.pos = d; return this; }
    }

    /** Additional info such as buffer stop and check type. */
    class MoveContext {
        public RailCheckType type;
        public double collisionBogieDistance;
        /** ob ein Prellbock o.ae. greift */
        public boolean collision = false;
        /** how much of the path was cut off */
        public double overshoot;

        public MoveContext(RailCheckType type, double collisionBogieDistance) {
            this.type = type;
            this.collisionBogieDistance = collisionBogieDistance;
        }
    }

    enum RailCheckType {
        CORE,
        FRONT,
        BACK,
        OTHER
    }

    /** Original {@code fauxpointtwelve.BlockPos(double, double, double)}: floored coordinates. */
    static BlockPos pos(double x, double y, double z) {
        return new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }
}
