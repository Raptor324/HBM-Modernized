package com.hbm_m.blockentity.machines;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.minecraft.core.Direction;

/**
 * Ein Teil, das beim Kaltstart der Topol-M abfaellt: Deckel, Haelfte eines Fuehrungsrings, Bodenplatte.
 *
 * <p>Reine Darstellung und nur auf dem Client. Es gibt keine Entitaet dazu, nichts trifft jemanden und nichts
 * wird gespeichert. Lage relativ zur Nordwest-Unterecke des Werferblocks, Achsen wie die Welt.
 */
public final class TopolLaunchDebris {

    public enum Kind {
        CAP(1.38D, 0.72D),
        RING_HALF(1.25D, 0.55D),
        BASE_PLATE(1.27D, 0.25D);

        private final double radius;
        private final double halfHeight;

        Kind(double radius, double halfHeight) {
            this.radius = radius;
            this.halfHeight = halfHeight;
        }
    }

    /** Fallbeschleunigung in Bloecken/Tick^2: 10 m/s^2 bei 20 Ticks/s. */
    public static final double GRAVITY = 0.025D;

    /** So lange bleibt ein Teil nach der Landung liegen, im letzten Stueck sinkt es in den Boden. */
    private static final int REST_TICKS = 400;
    private static final int SINK_TICKS = 30;

    /** Nach dieser Zeit verschwindet das Teil in jedem Fall, auch wenn es ins Leere faellt. */
    private static final int MAX_AGE = 900;

    public final Kind kind;
    /** Ausrichtung beim Abwurf, Grad um die Hochachse. */
    public final float yaw;
    /** Waagerechte Drehachse des Taumelns. */
    public final float axisX;
    public final float axisZ;

    private double x;
    private double y;
    private double z;
    private double xo;
    private double yo;
    private double zo;
    private double vx;
    private double vy;
    private double vz;
    private float angle;
    private float angleO;
    private float spin;
    private int age;
    private int restTicks = -1;

    TopolLaunchDebris(Kind kind, double x, double y, double z, double vx, double vy, double vz,
                      float yaw, float spin, RandomSource random) {
        this.kind = kind;
        this.x = this.xo = x;
        this.y = this.yo = y;
        this.z = this.zo = z;
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.yaw = yaw;
        this.spin = spin;
        float a = random.nextFloat() * Mth.TWO_PI;
        this.axisX = Mth.cos(a);
        this.axisZ = Mth.sin(a);
    }

    /** Ein Client-Tick. Liefert false, sobald das Teil verschwinden soll. */
    boolean tick(Level level, BlockPos origin) {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        this.angleO = this.angle;
        if (++this.age > MAX_AGE) {
            return false;
        }

        if (this.restTicks >= 0) {
            this.restTicks++;
            if (this.restTicks > REST_TICKS - SINK_TICKS) {
                this.y -= 2.0D * this.kind.radius / SINK_TICKS;
            }
            return this.restTicks < REST_TICKS;
        }

        double oldFeet = this.y - support(this.angle);
        this.vy -= GRAVITY;
        this.x += this.vx;
        this.y += this.vy;
        this.z += this.vz;
        this.angle += this.spin;

        double ground = groundBetween(level, origin, oldFeet, this.y - support(this.angle));
        if (Double.isNaN(ground)) {
            return true;
        }
        if (this.vy < -0.35D) {
            // Ein Aufprall federt einmal nach, danach liegt das Teil.
            this.y = ground + support(this.angle);
            this.vy *= -0.22D;
            this.vx *= 0.45D;
            this.vz *= 0.45D;
            this.spin *= 0.5F;
        } else {
            // Flach hinlegen: naechste halbe Umdrehung, Unter- oder Oberseite am Boden.
            this.angle = Math.round(this.angle / 180.0F) * 180.0F;
            this.y = ground + this.kind.halfHeight;
            this.vx = 0.0D;
            this.vy = 0.0D;
            this.vz = 0.0D;
            this.spin = 0.0F;
            this.restTicks = 0;
        }
        return true;
    }

    /** Abstand von der Mitte zum tiefsten Punkt bei dieser Neigung. */
    private double support(float degrees) {
        double rad = Math.toRadians(degrees);
        return Math.abs(Math.cos(rad)) * this.kind.halfHeight + Math.abs(Math.sin(rad)) * this.kind.radius;
    }

    /** Oberkante des ersten festen Blocks zwischen zwei Hoehen unter dem Teil, sonst NaN. */
    private double groundBetween(Level level, BlockPos origin, double fromFeet, double toFeet) {
        int bx = origin.getX() + Mth.floor(this.x);
        int bz = origin.getZ() + Mth.floor(this.z);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int top = Mth.floor(Math.max(fromFeet, toFeet));
        int bottom = Mth.floor(toFeet);
        for (int by = top; by >= bottom; by--) {
            cursor.set(bx, origin.getY() + by, bz);
            VoxelShape shape = level.getBlockState(cursor).getCollisionShape(level, cursor);
            if (shape.isEmpty()) {
                continue;
            }
            double surface = by + shape.max(Direction.Axis.Y);
            if (toFeet < surface) {
                // Seitlich in einen Hang geflogen: auf der alten Hoehe liegen bleiben statt hinaufzuspringen.
                return surface - fromFeet <= 1.0D ? surface : fromFeet;
            }
        }
        return Double.NaN;
    }

    public double x(float partialTicks) {
        return Mth.lerp(partialTicks, this.xo, this.x);
    }

    public double y(float partialTicks) {
        return Mth.lerp(partialTicks, this.yo, this.y);
    }

    public double z(float partialTicks) {
        return Mth.lerp(partialTicks, this.zo, this.z);
    }

    public float angle(float partialTicks) {
        return Mth.lerp(partialTicks, this.angleO, this.angle);
    }
}
