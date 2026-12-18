package com.hbm_m.blockentity.machines;

import com.hbm_m.api.network.NodeDirPos;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.LaunchPadLargeMenu;
import com.hbm_m.item.ModItems;
import com.hbm_m.particle.ModExplosionParticles;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * Topol-M-Werfer - der MZKT-79221 mit dem Startbehaelter der RT-2PM2.
 *
 * <p>Technisch eine Startrampe wie jede andere: dieselben Slots, dieselben Tanks, ausgeloest ueber
 * Designator, Redstone oder Radar. Zwei Dinge sind eigen.
 *
 * <p><b>Der Aufrichter.</b> Der Behaelter liegt laengs auf dem Fahrzeug und wird auf Startbefehl
 * in {@link #ERECT_TICKS} Ticks senkrecht gestellt. Gerechnet wird der Fortschritt auf Server und
 * Client mit demselben Schritt, uebertragen wird nur die Richtung.
 *
 * <p><b>Der Kaltstart.</b> Anders als bei jeder anderen Rampe der Mod zuendet die Rakete nicht im
 * Rohr. Sobald der Behaelter steht, laeuft der Auswurf ({@link #EJECT_TICKS}): Der Deckel wird abgesprengt, ein
 * Gasgenerator wirft die Rakete ohne Triebwerk aus dem Rohr, darueber loesen sich die Fuehrungsringe und die
 * Bodenplatte. Erst am Scheitel, rund 20 Bloecke ueber der Muendung, zuendet die erste Stufe - und erst dort
 * entsteht die Raketenentitaet. Bis dahin ist die Rakete gezeichnet. Genau so macht es das Vorbild, und deshalb
 * sieht man auf Aufnahmen eines Topol-Starts den Feuerball immer ueber dem Fahrzeug und nie daran.
 */
public class TopolLaunchPadBlockEntity extends LaunchPadBaseBlockEntity {

    /** Abstand des Aufrichtgelenks von der Blockmitte, in Blickrichtung. Aus dem Modell gemessen. */
    public static final double PIVOT_FORWARD = 11.875D;

    /** Seitlicher Versatz der Rohrachse gegenueber der Blockmitte. Das Modell ist symmetrisch. */
    public static final double PIVOT_LATERAL = 0.0D;

    /**
     * Hoehe der Rohrachse ueber dem Gelenk: Das Gelenk liegt 0,7 unter der Rohrunterkante, das Rohr hat
     * rund 1,38 Halbmesser. Aufgerichtet steht die Achse um diesen Betrag weiter vorn.
     */
    public static final double CANISTER_AXIS_HEIGHT = 2.08D;

    /** Hoehe des Aufrichtgelenks ueber dem Boden. */
    public static final double PIVOT_HEIGHT = 2.613D;

    /**
     * Versatz des Drehpunkts gegenueber dem hinteren Ende des Behaelters, in Blickrichtung.
     *
     * <p>Beim Aufrichten senkt sich das Rohrende um diesen Betrag (Unterkante dann y = 0,6). Zusammen mit dem
     * Gelenk 0,7 unter dem Rohr steht der Behaelter buendig hinter dem Heck (Fahrgestell endet bei 10,6)
     * und schwenkt dabei nicht durch das Fahrzeug.
     */
    public static final double HINGE_OFFSET = 2.0D;

    /** Laenge des Startbehaelters ohne Deckel. Aufgerichtet liegt die Muendung entsprechend hoch. */
    public static final double CANISTER_LENGTH = 22.3D;

    /** Dauer des Aufrichtens in Ticks - sieben Sekunden fuer ein Rohr von 24 Metern. */
    public static final int ERECT_TICKS = 140;

    /** Der Deckel ist ein paar Ticks frueher weg, als sich die Rakete bewegt. */
    public static final int CAP_LEAD_TICKS = 6;

    /** Zeit im Rohr, gleichmaessig beschleunigt. */
    public static final int TUBE_TICKS = 45;

    /** Freiflug ohne Triebwerk, endet kurz vor dem Scheitelpunkt mit der Zuendung. */
    public static final int COAST_TICKS = 36;

    /** Zeit zwischen "Behaelter steht" und der Zuendung - gut vier Sekunden. */
    public static final int EJECT_TICKS = CAP_LEAD_TICKS + TUBE_TICKS + COAST_TICKS;

    /** Raketenheck im geladenen Zustand, gemessen vom Rohrboden. Darunter sitzt die Bodenplatte. */
    private static final double TAIL_START = 0.5D;

    /** Raketenheck in dem Moment, in dem auch die Bodenplatte das Rohr verlassen hat. */
    private static final double TAIL_FREE = CANISTER_LENGTH + 0.5D;

    /** Austrittsgeschwindigkeit in Bloecken/Tick - rund 20 m/s, das reicht fuer 20 Bloecke Hoehe. */
    private static final double EXIT_SPEED = 2.0D * (TAIL_FREE - TAIL_START) / TUBE_TICKS;

    /**
     * Hoehe der Fuehrungsringe ueber dem Raketenheck, in der Reihenfolge, in der sie sich loesen. Gewaehlt sind
     * Stellen, an denen der Rumpf keine Anbauteile hat.
     */
    private static final double[] RING_HEIGHTS = {19.3D, 14.7D, 10.5D, 5.7D};

    private static final int PLATE_RELEASE_TICK = CAP_LEAD_TICKS + TUBE_TICKS + 2;

    /**
     * Dauer der Rauchentwicklung nach dem Kaltstart.
     *
     * <p>Beim Vorbild treibt ein Gasgenerator die Rakete aus dem Rohr, bevor die erste Stufe
     * zuendet. Das Treibgas und der aufgewirbelte Staub liegen danach sekundenlang ueber dem
     * ganzen Platz, nicht nur an der Muendung.
     */
    private static final int SMOKE_TICKS = 110;

    /** Wie weit sich der Rauch ausbreitet, in Bloecken - beim Vorbild rund 50 m. */
    private static final double SMOKE_RADIUS = 50.0D;

    /** 0 = liegend, 1 = senkrecht. */
    private float erectorProgress;
    private float lastErectorProgress;
    private boolean erecting;

    private boolean hasPendingLaunch;
    private int pendingTargetX;
    private int pendingTargetZ;

    /** Laeuft nach dem Aufrichten herunter; bei 0 zuendet die Rakete. */
    private int ejectCountdown = -1;

    /** Stand des vorigen Ticks, damit der Renderer den Auswurf zwischen zwei Ticks interpoliert. */
    private int lastEjectCountdown = -1;

    /** Deckel abgesprengt. Erst wieder zu, wenn der Behaelter liegt und neu geladen ist. */
    private boolean capOff;

    /** Bis zu welchem Auswurf-Tick die Effekte schon gelaufen sind, -1 = kein Auswurf. Nur auf dem Client. */
    private int clientEjectTick = -1;

    /** Abgefallene Teile. Nur auf dem Client. */
    private final List<TopolLaunchDebris> debris = new ArrayList<>();

    /** Laeuft nach dem Auswurf herunter und speist die Rauchwolke. Nur auf dem Server. */
    private int smokeTicks = -1;

    /** Fahrtank und Schaden des Fahrzeugs. Der Block braucht sie nicht, er reicht sie nur bis zur naechsten Fahrt weiter. */
    private CompoundTag vehicle = new CompoundTag();

    public TopolLaunchPadBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.TOPOL_LAUNCH_PAD_BE.get(), pos, state);
    }

    public TopolLaunchPadBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, TopolLaunchPadBlockEntity be) {
        be.advanceErector();
        if (level.isClientSide) {
            be.clientTick(level);
            return;
        }
        commonServerTick(level, pos, state, be);
        be.serverErectorTick();
        be.serverSmokeTick();
    }

    // -- Aufrichter und Auswurf -------------------------------------------------

    private void advanceErector() {
        this.lastErectorProgress = this.erectorProgress;
        float step = 1.0F / ERECT_TICKS;
        this.erectorProgress = this.erecting
                ? Math.min(1.0F, this.erectorProgress + step)
                : Math.max(0.0F, this.erectorProgress - step);

        // Der Auswurf zaehlt auf beiden Seiten herunter. Der Server startet ihn und schickt den
        // Startwert mit; der Client laeuft dann von selbst weiter, sonst waere die Bewegung an
        // den Zehn-Tick-Takt der Zustandspakete gebunden und wuerde ruckeln.
        this.lastEjectCountdown = this.ejectCountdown;
        if (this.ejectCountdown > 0) {
            this.ejectCountdown--;
        }
    }

    /** Vergangene Ticks seit Beginn des Auswurfs, zwischen zwei Ticks interpoliert; -1 = kein Auswurf im Gange. */
    public float getEjectTicks(float partialTicks) {
        if (this.ejectCountdown < 0) {
            return -1.0F;
        }
        float before = EJECT_TICKS - Math.max(0, this.lastEjectCountdown);
        return Mth.lerp(Mth.clamp(partialTicks, 0.0F, 1.0F), before, EJECT_TICKS - this.ejectCountdown);
    }

    /**
     * Abstand des Raketenhecks vom Rohrboden nach so vielen Ticks Auswurf: im Rohr gleichmaessig beschleunigt,
     * darueber ein senkrechter Wurf.
     */
    public static double ejectTailOffset(double ticks) {
        double inTube = Mth.clamp(ticks - CAP_LEAD_TICKS, 0.0D, TUBE_TICKS);
        double coast = Mth.clamp(ticks - CAP_LEAD_TICKS - TUBE_TICKS, 0.0D, COAST_TICKS);
        double tube = inTube / TUBE_TICKS;
        return TAIL_START + (TAIL_FREE - TAIL_START) * tube * tube
                + EXIT_SPEED * coast - 0.5D * TopolLaunchDebris.GRAVITY * coast * coast;
    }

    private static int ringReleaseTick(int ring) {
        return PLATE_RELEASE_TICK + 2 + 2 * ring;
    }

    public static int ringCount() {
        return RING_HEIGHTS.length;
    }

    public static double ringHeight(int ring) {
        return RING_HEIGHTS[ring];
    }

    /** Ob der Ring noch an der Rakete sitzt. Danach zeichnet ihn {@link #getDebris()}. */
    public boolean isRingAttached(int ring) {
        return EJECT_TICKS - this.ejectCountdown < ringReleaseTick(ring);
    }

    public boolean isBasePlateAttached() {
        return EJECT_TICKS - this.ejectCountdown < PLATE_RELEASE_TICK;
    }

    /** Behaelter liegt und nichts laeuft: Nur dann darf das Fahrzeug losfahren. */
    public boolean isStowed() {
        return !this.erecting && !this.hasPendingLaunch && this.ejectCountdown < 0 && this.erectorProgress <= 0.0F;
    }

    public boolean isCapOff() {
        return this.capOff;
    }

    public List<TopolLaunchDebris> getDebris() {
        return this.debris;
    }

    /** Ringe und Bodenplatte passen nur zur Topol-M, andere Raketen fliegen ohne. */
    public boolean hasSabot() {
        return getMissilePreviewStack().is(ModItems.MISSILE_TOPOL.get());
    }

    // -- Darstellung des Auswurfs (Client) ---------------------------------------

    private void clientTick(Level level) {
        if (this.ejectCountdown < 0) {
            // Der Server kann dem Client ein paar Ticks voraus sein. Dann fehlt hier noch die Zuendung.
            if (this.clientEjectTick >= EJECT_TICKS - 10 && this.clientEjectTick < EJECT_TICKS) {
                ejectEvent(level, EJECT_TICKS);
            }
            this.clientEjectTick = -1;
        } else {
            int now = EJECT_TICKS - this.ejectCountdown;
            // Wer erst mittendrin dazukommt, bekommt die verpassten Teile nicht nachgereicht.
            int from = this.clientEjectTick >= 0 ? this.clientEjectTick + 1 : now <= 5 ? 0 : now;
            for (int t = from; t <= now; t++) {
                ejectEvent(level, t);
            }
            this.clientEjectTick = Math.max(this.clientEjectTick, now);
        }
        this.debris.removeIf(piece -> !piece.tick(level, this.worldPosition));
    }

    private void ejectEvent(Level level, int tick) {
        Vec3 base = getCanisterMouth().subtract(0.0D, CANISTER_LENGTH, 0.0D);
        RandomSource random = level.getRandom();
        // Vom Fahrzeug weg: Der Behaelter steht hinter dem Heck, in Blickrichtung ist alles frei.
        Direction away = facing();
        Direction side = away.getClockWise();
        float yaw = 180.0F - away.toYRot();
        double tail = ejectTailOffset(tick - 1.0D);
        double speed = ejectTailOffset(tick) - tail;

        if (tick == 0) {
            double drift = (random.nextDouble() - 0.5D) * 0.2D;
            addDebris(TopolLaunchDebris.Kind.CAP, base.add(0.0D, CANISTER_LENGTH + 0.7D, 0.0D),
                    away, 0.26D, side, drift, 0.85D, yaw, 7.0F, random);
            for (int i = 0; i < 40; i++) {
                double a = random.nextDouble() * Math.PI * 2.0D;
                double v = 0.15D + random.nextDouble() * 0.25D;
                puff(level, ParticleTypes.CLOUD, base.x + Math.cos(a) * 1.3D, base.y + CANISTER_LENGTH,
                        base.z + Math.sin(a) * 1.3D, Math.cos(a) * v, 0.05D + random.nextDouble() * 0.2D, Math.sin(a) * v);
            }
        }

        if (hasSabot()) {
            if (tick == PLATE_RELEASE_TICK) {
                addDebris(TopolLaunchDebris.Kind.BASE_PLATE, base.add(0.0D, tail - 0.25D, 0.0D),
                        away, 0.30D, side, (random.nextDouble() - 0.5D) * 0.2D, speed * 0.6D, yaw, 9.0F, random);
            }
            for (int ring = 0; ring < RING_HEIGHTS.length; ring++) {
                if (tick != ringReleaseTick(ring)) {
                    continue;
                }
                Vec3 at = base.add(0.0D, tail + RING_HEIGHTS[ring], 0.0D);
                for (int half = -1; half <= 1; half += 2) {
                    // Die gezeichnete Haelfte liegt auf der +X-Seite des Fahrzeugs, die andere ist um 180 Grad gedreht.
                    addDebris(TopolLaunchDebris.Kind.RING_HALF, at,
                            away, 0.06D + random.nextDouble() * 0.10D,
                            side, half * (0.22D + random.nextDouble() * 0.08D), speed * 0.85D,
                            half > 0 ? yaw : yaw + 180.0F, (8.0F + random.nextFloat() * 8.0F) * half, random);
                }
            }
        }

        if (tick > CAP_LEAD_TICKS && tick < EJECT_TICKS) {
            boolean inTube = tick <= CAP_LEAD_TICKS + TUBE_TICKS;
            // Im Rohr quillt das Treibgas aus der Muendung, darueber zieht die Rakete einen Schleier nach.
            double py = base.y + (inTube ? CANISTER_LENGTH : tail - 0.5D);
            for (int i = 0; i < (inTube ? 7 : 5); i++) {
                double a = random.nextDouble() * Math.PI * 2.0D;
                puff(level, ParticleTypes.CLOUD, base.x + Math.cos(a) * 1.1D, py, base.z + Math.sin(a) * 1.1D,
                        Math.cos(a) * 0.08D, (inTube ? 0.12D : -0.10D) * random.nextDouble(), Math.sin(a) * 0.08D);
            }
        }

        if (tick == EJECT_TICKS) {
            double py = base.y + ejectTailOffset(EJECT_TICKS);
            puff(level, (ParticleOptions) ModExplosionParticles.EXPLOSION_FLASH.get(), base.x, py, base.z, 0.0D, 0.0D, 0.0D);
            for (int i = 0; i < 70; i++) {
                double a = random.nextDouble() * Math.PI * 2.0D;
                double v = random.nextDouble() * 0.16D;
                double down = -0.35D - random.nextDouble() * 0.6D;
                puff(level, ParticleTypes.FLAME, base.x, py, base.z, Math.cos(a) * v, down, Math.sin(a) * v);
                puff(level, i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.CLOUD, base.x, py - 1.0D, base.z,
                        Math.cos(a) * v * 2.0D, down * 0.7D, Math.sin(a) * v * 2.0D);
            }
        }
    }

    /** Ohne Reichweitengrenze: Die Muendung liegt schon fuer jemanden am Fahrzeug weiter als 32 Bloecke weg. */
    private static void puff(Level level, ParticleOptions type, double x, double y, double z,
                             double vx, double vy, double vz) {
        level.addAlwaysVisibleParticle(type, true, x, y, z, vx, vy, vz);
    }

    private void addDebris(TopolLaunchDebris.Kind kind, Vec3 at, Direction away, double awaySpeed,
                           Direction side, double sideSpeed, double up, float yaw, float spin, RandomSource random) {
        this.debris.add(new TopolLaunchDebris(kind,
                at.x - this.worldPosition.getX(), at.y - this.worldPosition.getY(), at.z - this.worldPosition.getZ(),
                away.getStepX() * awaySpeed + side.getStepX() * sideSpeed, up,
                away.getStepZ() * awaySpeed + side.getStepZ() * sideSpeed, yaw, spin, random));
    }

    // -- Ablauf (Server) ---------------------------------------------------------

    private void serverErectorTick() {
        if (this.capOff && this.ejectCountdown < 0 && this.erectorProgress <= 0.0F && isMissileValid()) {
            this.capOff = false;
            setChanged();
            sendUpdateToClient();
        }
        if (this.ejectCountdown == 0) {
            this.ejectCountdown = -1;
            this.hasPendingLaunch = false;
            super.launchToCoordinate(this.pendingTargetX, this.pendingTargetZ);
            setErecting(false);
            return;
        }
        if (this.ejectCountdown > 0) {
            return;
        }

        if (!this.erecting) {
            return;
        }
        if (!this.hasPendingLaunch || !canLaunch()) {
            this.hasPendingLaunch = false;
            setErecting(false);
            return;
        }
        if (this.erectorProgress >= 1.0F) {
            this.ejectCountdown = EJECT_TICKS;
            this.lastEjectCountdown = EJECT_TICKS;
            this.capOff = true;
            spawnEjectionEffect();
            setChanged();
            sendUpdateToClient();
        }
    }

    /** Deckel weg, Gasgenerator an: Knall und Fauchen an der Muendung. Gezeichnet wird das auf dem Client. */
    private void spawnEjectionEffect() {
        if (!(this.level instanceof ServerLevel server)) {
            return;
        }
        Vec3 mouth = getCanisterMouth();
        this.smokeTicks = SMOKE_TICKS;
        server.playSound(null, mouth.x, mouth.y, mouth.z,
                com.hbm_m.sound.ModSounds.EXPLOSION_SMALL_NEAR1.get(), SoundSource.BLOCKS, 8.0F, 1.2F);
        server.playSound(null, mouth.x, mouth.y, mouth.z,
                com.hbm_m.sound.ModSounds.MISSILE_TAKEOFF.get(), SoundSource.BLOCKS, 6.0F, 1.6F);
    }

    /** Zuendung in der Luft: zum Startgeraeusch der Rampe kommt ein tiefer Schlag. */
    @Override
    protected void finalizeLaunch(Entity missile) {
        super.finalizeLaunch(missile);
        if (this.level instanceof ServerLevel server) {
            server.playSound(null, missile.getX(), missile.getY(), missile.getZ(),
                    com.hbm_m.sound.ModSounds.EXPLOSION_SMALL_NEAR2.get(), SoundSource.BLOCKS, 12.0F, 0.6F);
        }
    }

    /**
     * Die Wolke nach dem Kaltstart: weisser Treibgas- und Staubschleier, der vom Fahrzeug aus
     * nach aussen laeuft und dabei eine Kuppel bildet - in der Mitte hoch, zum Rand hin flach.
     *
     * <p>Schwarzer Qualm passt nicht: was beim Kaltstart aufsteigt, ist Gasgeneratorgas und
     * aufgewirbelter Staub, und das ist hell.
     */
    private void serverSmokeTick() {
        if (this.smokeTicks <= 0) {
            if (this.smokeTicks == 0) {
                this.smokeTicks = -1;
            }
            return;
        }
        if (!(this.level instanceof ServerLevel server)) {
            return;
        }
        this.smokeTicks--;

        float progress = 1.0F - this.smokeTicks / (float) SMOKE_TICKS;
        // Anfangs schnell, dann auslaufend - so breitet sich eine Druckwelle aus.
        double front = SMOKE_RADIUS * (1.0D - Math.pow(1.0D - progress, 2.2D));
        // Gegen Ende weniger Nachschub, sonst steht die Wolke bis in die Nacht.
        int puffs = (int) Math.max(10, 34 * (1.0D - progress * 0.6D));
        double cx = this.worldPosition.getX() + 0.5D;
        double cz = this.worldPosition.getZ() + 0.5D;

        for (int i = 0; i < puffs; i++) {
            double angle = server.random.nextDouble() * Math.PI * 2.0D;
            // Wurzel, damit die Punkte gleichmaessig auf der Flaeche liegen und sich nicht
            // alle am Rand sammeln.
            double r = 2.0D + (front - 2.0D) * Math.sqrt(server.random.nextDouble());
            double px = cx + Math.cos(angle) * r;
            double pz = cz + Math.sin(angle) * r;
            double ground = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (int) Math.floor(px), (int) Math.floor(pz));
            // Kuppel: ueber dem Werfer reicht der Schleier hoch, weit draussen liegt er flach.
            double dome = 1.0D + 16.0D * Math.pow(Math.max(0.0D, 1.0D - r / SMOKE_RADIUS), 1.6D);
            double py = ground + 0.4D + dome * server.random.nextDouble();

            server.sendParticles(ParticleTypes.CLOUD, px, py, pz, 5,
                    1.8D, 0.9D, 1.8D, 0.012D);
            if (server.random.nextFloat() < 0.4F) {
                server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, px, ground + 0.3D, pz, 2,
                        1.0D, 0.3D, 1.0D, 0.008D);
            }
        }

        // Dichter Kern ueber der Startplatte, solange die Stufe noch brennt - in drei Lagen,
        // damit die Saeule Hoehe hat und nicht als Teppich am Boden klebt.
        if (progress < 0.55F) {
            for (int layer = 0; layer < 3; layer++) {
                double py = this.worldPosition.getY() + 1.0D + layer * 4.5D;
                server.sendParticles(ParticleTypes.CLOUD, cx, py, cz, 12,
                        3.5D - layer * 0.6D, 1.4D, 3.5D - layer * 0.6D, 0.035D);
            }
        }
    }

    private void setErecting(boolean value) {
        if (this.erecting == value) {
            return;
        }
        this.erecting = value;
        setChanged();
        sendUpdateToClient();
    }

    public float getErectorProgress(float partialTicks) {
        return Mth.lerp(Mth.clamp(partialTicks, 0.0F, 1.0F), this.lastErectorProgress, this.erectorProgress);
    }

    private Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING)
                : Direction.NORTH;
    }

    /**
     * Muendung des aufgerichteten Behaelters in Weltkoordinaten. Das Rohr sitzt aufgerichtet um
     * {@link #HINGE_OFFSET} tiefer und ebenso viel weiter vorn als das Gelenk - siehe dort.
     */
    private Vec3 getCanisterMouth() {
        Direction f = facing();
        Direction side = f.getClockWise();
        // Aufgerichtet liegt die Rohrachse um CANISTER_AXIS_HEIGHT vor dem Gelenk, nicht darauf.
        double forward = PIVOT_FORWARD - HINGE_OFFSET + CANISTER_AXIS_HEIGHT;
        return new Vec3(
                worldPosition.getX() + 0.5D + f.getStepX() * forward + side.getStepX() * PIVOT_LATERAL,
                worldPosition.getY() + PIVOT_HEIGHT - HINGE_OFFSET + CANISTER_LENGTH,
                worldPosition.getZ() + 0.5D + f.getStepZ() * forward + side.getStepZ() * PIVOT_LATERAL);
    }

    // -- Startvorgang -----------------------------------------------------------

    /**
     * Ein Startbefehl richtet erst auf. Gestartet wird in {@link #serverErectorTick()}, wenn der
     * Behaelter steht und der Auswurf durch ist.
     */
    @Override
    public boolean launchToCoordinate(int targetX, int targetZ) {
        if (level == null || level.isClientSide || !canLaunch()) {
            return false;
        }
        if (this.ejectCountdown > 0) {
            return false;   // Auswurf laeuft bereits
        }
        this.pendingTargetX = targetX;
        this.pendingTargetZ = targetZ;
        this.hasPendingLaunch = true;
        setErecting(true);
        setChanged();
        return true;
    }

    @Override
    public boolean launchToEntity(Entity entity) {
        return launchToCoordinate(Mth.floor(entity.getX()), Mth.floor(entity.getZ()));
    }

    /**
     * Die Rakete entsteht dort, wo der gezeichnete Auswurf aufhoert; so geht die Darstellung ohne Sprung in die
     * echte Entitaet ueber. Liegt ein Block im Weg, entsteht sie direkt darunter und schlaegt dort ein - sonst
     * kaeme sie durch ein Dach hindurch.
     */
    @Override
    protected Vec3 getLaunchOrigin() {
        Vec3 mouth = getCanisterMouth();
        double ignition = mouth.y - CANISTER_LENGTH + ejectTailOffset(EJECT_TICKS);
        if (this.level != null) {
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int y = Mth.floor(mouth.y); y <= Mth.floor(ignition); y++) {
                cursor.set(Mth.floor(mouth.x), y, Mth.floor(mouth.z));
                VoxelShape shape = this.level.getBlockState(cursor).getCollisionShape(this.level, cursor);
                if (!shape.isEmpty() && y + shape.min(Direction.Axis.Y) < ignition) {
                    return new Vec3(mouth.x, y + shape.min(Direction.Axis.Y) - 0.1D, mouth.z);
                }
            }
        }
        return new Vec3(mouth.x, ignition, mouth.z);
    }

    // -- Rahmenkram -------------------------------------------------------------

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.topolLaunchPad");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new LaunchPadLargeMenu(containerId, inv, this);
    }

    @Override
    protected boolean isReadyForLaunch() {
        return delay <= 0;
    }

    @Override
    public NodeDirPos[] getConPos() {
        return buildStandardConPos(worldPosition);
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putFloat("erector_progress", this.erectorProgress);
        tag.putBoolean("erector_raising", this.erecting);
        tag.putBoolean("erector_pending", this.hasPendingLaunch);
        tag.putInt("erector_target_x", this.pendingTargetX);
        tag.putInt("erector_target_z", this.pendingTargetZ);
        tag.putInt("erector_eject", this.ejectCountdown);
        tag.putBoolean("erector_cap_off", this.capOff);
        tag.put(com.hbm_m.entity.logic.EntityTopol.VEHICLE_TAG, this.vehicle.copy());
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        this.erectorProgress = tag.getFloat("erector_progress");
        this.lastErectorProgress = this.erectorProgress;
        this.erecting = tag.getBoolean("erector_raising");
        this.hasPendingLaunch = tag.getBoolean("erector_pending");
        this.pendingTargetX = tag.getInt("erector_target_x");
        this.pendingTargetZ = tag.getInt("erector_target_z");
        this.capOff = tag.getBoolean("erector_cap_off");
        this.vehicle = tag.getCompound(com.hbm_m.entity.logic.EntityTopol.VEHICLE_TAG);
        int eject = tag.contains("erector_eject") ? tag.getInt("erector_eject") : -1;
        // Der Client zaehlt selbst. Weicht das Paket nur um die Laufzeit ab, bleibt sein Stand, sonst ruckelt
        // die Rakete bei jedem Zustandspaket ein Stueck zurueck.
        boolean keep = this.level != null && this.level.isClientSide
                && eject > 0 && this.ejectCountdown >= 0 && Math.abs(eject - this.ejectCountdown) <= 5;
        if (!keep) {
            this.ejectCountdown = eject;
            this.lastEjectCountdown = eject;
        }
    }

    /**
     * Das Fahrzeug ist 24 Bloecke lang, die Raketenspitze steht bei der Zuendung 66 Bloecke hoch und die
     * abgeworfenen Teile fliegen rund 30 Bloecke weit - mit dem Ein-Block-Standard waere alles weg, sobald der
     * Controllerblock aus dem Bild laeuft.
     */
    //? if forge {
    @Override
    //?}
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(44.0D, 4.0D, 44.0D).expandTowards(0.0D, 75.0D, 0.0D);
    }
}
