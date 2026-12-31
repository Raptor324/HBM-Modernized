package com.hbm_m.blockentity.machines.pile;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.pile.PileBlock;
import com.hbm_m.block.machines.pile.PileBlockType;
import com.hbm_m.block.machines.MachinePWRControllerBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.LoadedMachineBlockEntity;
import com.hbm_m.item.machine.ItemPileRodMK2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityPileCore} (1.7.10): the core of the Chicago Pile reactor.
 *
 * <p>The pile is a solid graphite cube into which the player drills channels with a hand drill.
 * Which channel type is created depends solely on direction: vertical yields a control channel,
 * along the build axis a fuel channel, and perpendicular to it a vent channel. The core tracks all
 * three lists and computes the chain reaction from them every tick.</p>
 *
 * <p><b>Three-step calculation.</b> First each fuel channel reacts independently: every rod
 * receives the channel's incoming flux divided by its length, responds via the rod's damped square-root
 * curve, and heats the channel. Next, neutrons distribute freely within a vertical slice. Finally,
 * they travel from slice to slice left and right, with each intervening control slice attenuating the
 * flux by its fraction of extended rods - at most by half.</p>
 *
 * <p>Cooling occurs via the vent channels: air in a channel lowers the heat of all fuel channels
 * at most one block above or below it. Without air, heat drops by only one per-mille per tick and
 * never below 20 degrees. If a channel exceeds {@link #MAX_HEAT}, the entire pile explodes.</p>
 *
 * <p>When it blows, it is not just one blast: fifteen burning graphite chunks
 * ({@link com.hbm_m.entity.projectile.PileDebrisEntity}) launch from the center and blast another
 * crater wherever they land. Anyone who lets a pile run away loses not only the reactor, but half
 * the terrain.</p>
 */
public class PileCoreBlockEntity extends LoadedMachineBlockEntity {

    /** Original: {@code MAX_HEAT = 800}. */
    public static final int MAX_HEAT = 800;

    /** Set during the explosion so shattering blocks do not cascade. */
    public static boolean meltingDown = false;

    // ── FFA: SEDNA BulletConfig for the original graphite chunks ─────────────────────
    // (FFA resolved the explosion via EntityBulletBaseMK4; the machine-side port
    // uses PileDebrisEntity, while the config remains for GunFactory/GunFactoryClient.)

    /** 1:1 {@code pile_debris}: brennender Graphitbrocken (SEDNA-BulletConfig, Renderer RENDER_GRAPHITE in GunFactoryClient). */
    public static com.hbm_m.item.weapon.sedna.BulletConfig pile_debris;

    public static java.util.function.BiConsumer<com.hbm_m.entity.projectile.EntityBulletBaseMK4, com.hbm_m.util.MovingObjectPosition> LAMBDA_STANDARD_EXPLODE = (bullet, mop) -> {
        // Original: worldObj.newExplosion(bullet, x, y, z, 5F, true, false) - fire yes, blocks remain.
        bullet.level().explode(bullet, bullet.getX(), bullet.getY(), bullet.getZ(), 5F, true, Level.ExplosionInteraction.NONE);
        bullet.setDead();
    };

    public static java.util.function.Consumer<net.minecraft.world.entity.Entity> LAMBDA_FIRE = (bullet) -> {
        if (bullet.level().isClientSide) {
            net.minecraft.world.entity.player.Player me = null;
            for (net.minecraft.world.entity.player.Player p : bullet.level().players()) if (p.isLocalPlayer()) { me = p; break; }
            if (me != null && me.distanceTo(bullet) < 100)
                com.hbm_m.particle.helper.FlameCreator.composeEffectClient(bullet.getX(), bullet.getY() - 0.125, bullet.getZ(), com.hbm_m.particle.helper.FlameCreator.META_FIRE);
        }
    };

    private static boolean configsDone = false;

    /** Original: static block; called from GunFactory.init in the port so the config ID matches on both sides. */
    public static void initConfigs() {
        if (configsDone) return;
        configsDone = true;
        pile_debris = new com.hbm_m.item.weapon.sedna.BulletConfig().setLife(200).setVel(1F).setGrav(0.1D).setOnUpdate(LAMBDA_FIRE).setOnImpact(LAMBDA_STANDARD_EXPLODE);
    }

    private PileOrientation orientation = PileOrientation.NEITHER;

    private int height;
    private int width;
    private int depth;
    private int left;
    private int right;
    private int up;

    public final List<PileChannel> fuelChannels = new ArrayList<>();
    public final List<PileChannel> ventilationChannels = new ArrayList<>();
    public final List<PileChannel> controlChannels = new ArrayList<>();

    /** Slices from left to right, see {@link PileSegment}. */
    private PileSegment[] segments = new PileSegment[0];

    private double highestHeat;

    public PileCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PILE_CORE_BE.get(), pos, state);
    }

    // ── Geometrie ───────────────────────────────────────────────────────────

    /** Original: {@code setupSize}. Called once during assembly. */
    public PileCoreBlockEntity setupSize(int up, int down, int left, int right, int depth) {
        this.height = up + 1 + down;
        this.width = left + 1 + right;
        this.depth = depth;
        this.left = left;
        this.right = right;
        this.up = up;
        this.segments = new PileSegment[width];
        return this;
    }

    public void setOrientation(PileOrientation orientation) {
        this.orientation = orientation;
    }

    public PileOrientation getOrientation() { return orientation; }
    public int getHeight() { return height; }
    public int getWidth()  { return width; }
    public int getDepth()  { return depth; }
    public int getUp()     { return up; }
    public double getHighestHeat() { return highestHeat; }

    /** Original: channel length is derived from the axis - height, depth, or width. */
    public int lengthForType(PileChannelType type) {
        return switch (type) {
            case CONTROL -> height;
            case FUEL -> depth;
            case VENTILATION -> width;
        };
    }

    public List<PileChannel> getChannelList(PileChannelType type) {
        return switch (type) {
            case FUEL -> fuelChannels;
            case VENTILATION -> ventilationChannels;
            case CONTROL -> controlChannels;
        };
    }

    @Nullable public PileChannel getFuelChannel(BlockPos pos)        { return getChannel(pos, fuelChannels); }
    @Nullable public PileChannel getVentilationChannel(BlockPos pos) { return getChannel(pos, ventilationChannels); }
    @Nullable public PileChannel getControlChannel(BlockPos pos)     { return getChannel(pos, controlChannels); }

    @Nullable
    private static PileChannel getChannel(BlockPos pos, List<PileChannel> list) {
        for (PileChannel chan : list) if (chan.isAt(pos)) return chan;
        return null;
    }

    public int getFuelChannelNum(PileChannel chan)        { return fuelChannels.indexOf(chan); }
    public int getVentilationChannelNum(PileChannel chan) { return ventilationChannels.indexOf(chan); }
    public int getControlChannelNum(PileChannel chan)     { return controlChannels.indexOf(chan); }

    // ── Bohren ──────────────────────────────────────────────────────────────

    /**
     * 1:1 port of {@code drillChannel}: the hand drill places a channel - or removes it again
     * when applied to its entrance.
     */
    public boolean drillChannel(Level level, BlockPos start, Direction dir, @Nullable Player player) {
        PileBlockType startType = typeAt(level, start);
        PileChannelType type = PileChannelType.of(dir, orientation);
        int size = lengthForType(type);
        List<PileChannel> list = getChannelList(type);

        // Applied to a channel entrance: fill the channel back in.
        if (startType == PileBlockType.FUEL_IN || startType == PileBlockType.AIR_IN
                || startType == PileBlockType.CONTROL) {

            for (int i = 0; i < list.size(); i++) {
                PileChannel chan = list.get(i);
                if (!chan.isAt(start) || chan.dir != dir) continue;

                if (chan.type == PileChannelType.FUEL) chan.ejectAll(level);
                list.remove(i);

                for (int j = 0; j < size; j++) {
                    setType(level, start.relative(dir, j), PileBlockType.DUMMY);
                }

                level.playSound(null, start, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 1F, 0.75F);
                recalculateSegments();
                setChanged();
                return true;
            }
        }

        boolean error = false;
        for (int i = 0; i < size; i++) {
            BlockPos at = start.relative(dir, i);

            if (!level.getBlockState(at).is(ModBlocks.PILE_BLOCK.get())) {
                MachinePWRControllerBlock.sendError(level, at, "Foreign block in reactor", player);
                error = true;
                continue;
            }

            PileBlockType meta = typeAt(level, at);
            if (meta == PileBlockType.EDGE) {
                MachinePWRControllerBlock.sendError(level, at, "Cannot drill along edge", player);
                error = true;
            } else if (meta == PileBlockType.CORE) {
                MachinePWRControllerBlock.sendError(level, at, "Cannot intersect core", player);
                error = true;
            } else if (meta == PileBlockType.CHANNEL) {
                MachinePWRControllerBlock.sendError(level, at, "Cannot intersect channel", player);
                error = true;
            } else if (meta != PileBlockType.DUMMY) {
                MachinePWRControllerBlock.sendError(level, at, "Cannot intersect channel IO", player);
                error = true;
            }
        }

        if (error) return false;

        for (int i = 0; i < size; i++) {
            BlockPos at = start.relative(dir, i);

            if (i == 0) {
                setType(level, at, switch (type) {
                    case FUEL -> PileBlockType.FUEL_IN;
                    case VENTILATION -> PileBlockType.AIR_IN;
                    case CONTROL -> PileBlockType.CONTROL;
                });
            } else if (i == size - 1) {
                setType(level, at, switch (type) {
                    case FUEL -> PileBlockType.FUEL_OUT;
                    case VENTILATION -> PileBlockType.AIR_OUT;
                    case CONTROL -> PileBlockType.CONTROL;
                });
            } else {
                setType(level, at, PileBlockType.CHANNEL);
            }
        }

        list.add(new PileChannel(start, dir, size, type));

        level.playSound(null, start, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 1F, 1.25F);
        recalculateSegments();
        setChanged();
        return true;
    }

    private static PileBlockType typeAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.hasProperty(PileBlock.TYPE) ? state.getValue(PileBlock.TYPE) : PileBlockType.DUMMY;
    }

    private static void setType(Level level, BlockPos pos, PileBlockType type) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(PileBlock.TYPE)) {
            level.setBlock(pos, state.setValue(PileBlock.TYPE, type), 3);
        }
    }

    // ── Tick ────────────────────────────────────────────────────────────────

    public static void tick(Level level, BlockPos pos, BlockState state, PileCoreBlockEntity be) {
        if (level.isClientSide()) return;

        be.runSimulation();
        be.handleVentilation(level, pos);
        be.handleMeltdown(level, pos);

        be.setChanged();
        be.sendUpdateToClient();
    }

    /** 1:1-Port von {@code runSimulation}: Reaktion, Scheibe, Nachbarscheiben. */
    protected void runSimulation() {

        // Reaction per channel
        for (PileChannel chan : fuelChannels) {
            if (chan.length <= 0) continue;

            double producedNeutrons = 0D;
            for (int i = 0; i < chan.rods.length; i++) {
                ItemStack stack = chan.rods[i];
                if (stack == null || stack.isEmpty()) continue;
                if (!(stack.getItem() instanceof ItemPileRodMK2)) continue;

                double neut = ItemPileRodMK2.getReactivity(stack, chan.incomingNeutrons / chan.length);
                producedNeutrons += neut;
                chan.heat += neut * ItemPileRodMK2.getHeatPerNeutron(stack);
                chan.rods[i] = ItemPileRodMK2.react(stack, neut);
            }

            chan.outgoingNeutrons = producedNeutrons;
            chan.incomingNeutrons = 0D;
        }

        // Within a slice: everything flows into everything
        for (PileSegment seg : segments) {
            if (seg == null || seg.segType != PileChannelType.FUEL) continue;

            double outgoing = 0D;
            for (PileChannel chan : seg.channels) outgoing += chan.outgoingNeutrons;
            for (PileChannel chan : seg.channels) chan.incomingNeutrons += outgoing;
        }

        // From slice to slice. The edges are excluded; no channel can lie there.
        for (int i = 1; i < segments.length - 1; i++) {
            PileSegment seg = segments[i];
            if (seg == null || seg.segType != PileChannelType.FUEL) continue;

            double outgoing = 0D;
            for (PileChannel chan : seg.channels) outgoing += chan.outgoingNeutrons;

            double mult = 1D;
            for (int j = i - 1; j >= 1; j--) { // to the left
                PileSegment neighbor = segments[j];
                if (neighbor == null) continue;
                mult *= neighbor.getNeutronMult(this);
                if (neighbor.segType == PileChannelType.FUEL) {
                    for (PileChannel chan : neighbor.channels) chan.incomingNeutrons += outgoing * mult;
                }
            }

            mult = 1D;
            for (int j = i + 1; j < segments.length - 1; j++) { // to the right
                PileSegment neighbor = segments[j];
                if (neighbor == null) continue;
                mult *= neighbor.getNeutronMult(this);
                if (neighbor.segType == PileChannelType.FUEL) {
                    for (PileChannel chan : neighbor.channels) chan.incomingNeutrons += outgoing * mult;
                }
            }
        }
    }

    /** 1:1-Port von {@code handleVentilation}. */
    protected void handleVentilation(Level level, BlockPos pos) {

        for (PileChannel chan : ventilationChannels) {
            if (chan.air <= 0) continue;

            double airCap = (double) chan.air / (double) PileChannel.MAX_AIR;

            // A full channel cools everything at the same height by five percent per tick.
            for (PileChannel fuel : fuelChannels) {
                if (Math.abs(fuel.entry.getY() - chan.entry.getY()) <= 1) {
                    fuel.heat *= (1D - airCap * 0.05D);
                }
            }

            int toUse = (int) Math.ceil(airCap * 5D);
            chan.air -= toUse;
            if (chan.air < 0) chan.air = 0;

            if (level.getGameTime() % 3 != 0) continue;

            // The steam plume from the outlet - the fuller the channel, the wider it is.
            double x = chan.entry.getX() + 0.5D + chan.dir.getStepX() * (width - 0.375D);
            double y = chan.entry.getY() + 0.5D;
            double z = chan.entry.getZ() + 0.5D + chan.dir.getStepZ() * (width - 0.375D);

            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                net.minecraft.nbt.CompoundTag data = new net.minecraft.nbt.CompoundTag();
                data.putString("type", "tower");
                data.putFloat("lift", 1F);
                data.putFloat("base", (0.125F + level.getRandom().nextFloat() * 0.125F) * (float) airCap);
                data.putFloat("max", 1F * (float) airCap);
                data.putFloat("strafe", 0.0025F);
                data.putBoolean("noWind", true);
                data.putInt("life", 20 + level.getRandom().nextInt(30));
                data.putInt("color", 0xa0a0a0);

                com.hbm_m.particle.helper.IParticleCreator.sendPacket(serverLevel, x, y, z, 150, data);
            }
        }

        // Without air, heat drops slowly and never below room temperature.
        for (PileChannel chan : fuelChannels) {
            chan.heat *= 0.999D;
            if (chan.heat < 20D) chan.heat = 20D;
        }
    }

    /** 1:1-Port von {@code handleMeltdown}. */
    protected void handleMeltdown(Level level, BlockPos pos) {

        highestHeat = 0D;
        for (PileChannel chan : fuelChannels) {
            if (chan.heat > highestHeat) highestHeat = chan.heat;
        }

        if (highestHeat <= MAX_HEAT || fuelChannels.isEmpty()) return;

        destroy(level, pos);

        // The blast is centered on all fuel channels, not on the core.
        double avgX = 0D;
        double avgZ = 0D;
        for (PileChannel chan : fuelChannels) {
            avgX += chan.entry.getX() + 0.5D + chan.dir.getStepX() * (chan.length - 1) / 2D;
            avgZ += chan.entry.getZ() + 0.5D + chan.dir.getStepZ() * (chan.length - 1) / 2D;
        }
        avgX /= fuelChannels.size();
        avgZ /= fuelChannels.size();

        meltingDown = true;
        level.explode(null, avgX, pos.getY() + up, avgZ, 15F, true, Level.ExplosionInteraction.BLOCK);
        meltingDown = false;

        // Original: fifteen burning graphite chunks rise vertically and come back down
        // somewhere - each with its own small explosion.
        for (int i = 0; i < 15; i++) {
            double mY = level.getRandom().nextDouble() * 0.5D + 1D;
            level.addFreshEntity(com.hbm_m.entity.projectile.PileDebrisEntity.create(
                    level, avgX, pos.getY() + up + 1, avgZ, 0D, mY, 0D));
        }
    }

    /** Original: {@code destroy} - the core reverts to an ordinary graphite block. */
    public void destroy(Level level, BlockPos pos) {
        level.setBlock(pos, ModBlocks.PILE_BRICK.get().defaultBlockState(), 3);
    }

    // ── Scheiben ────────────────────────────────────────────────────────────

    /** 1:1-Port von {@code recalculateSegments}. */
    protected void recalculateSegments() {
        segments = new PileSegment[Math.max(0, width)];

        assignSegments(fuelChannels, PileChannelType.FUEL);
        assignSegments(controlChannels, PileChannelType.CONTROL);
    }

    private void assignSegments(List<PileChannel> list, PileChannelType type) {
        for (PileChannel chan : list) {
            int index = getChannelVerticalIndex(chan);
            if (index < 0 || index >= segments.length) continue;

            if (segments[index] == null) {
                segments[index] = new PileSegment(type).addChan(chan);
            } else if (segments[index].segType == type) {
                segments[index].addChan(chan);
            }
        }
    }

    /**
     * 1:1 port of {@code getChannelVerticalIndex}: which slice - standing in front of the pile
     * from left to right - a channel falls into.
     */
    protected int getChannelVerticalIndex(PileChannel chan) {
        Direction right = chan.dir.getClockWise();
        int deltaX = (chan.entry.getX() - worldPosition.getX()) * right.getStepX();
        int deltaZ = (chan.entry.getZ() - worldPosition.getZ()) * right.getStepZ();
        int abs = deltaX == 0 ? deltaZ : deltaX;
        return abs + left;
    }

    // ── Speichern ───────────────────────────────────────────────────────────

    /** Set by onChunkUnloaded: unloading is not breaking, drop nothing (otherwise dupe). */
    private boolean unloaded = false;

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        this.unloaded = true;
    }

    @Override
    public void setRemoved() {
        // Original: {@code invalidate} ejects all fuel rods.
        if (!unloaded && level != null && !level.isClientSide()) {
            for (PileChannel chan : fuelChannels) chan.ejectAll(level);
        }
        super.setRemoved();
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("height", height);
        tag.putInt("width", width);
        tag.putInt("depth", depth);
        tag.putInt("left", left);
        tag.putInt("right", right);
        tag.putInt("up", up);
        tag.putInt("orientation", orientation.ordinal());
        tag.putDouble("highestHeat", highestHeat);

        tag.putByte("fc", (byte) fuelChannels.size());
        tag.putByte("vc", (byte) ventilationChannels.size());
        tag.putByte("cc", (byte) controlChannels.size());

        for (int i = 0; i < fuelChannels.size(); i++)         fuelChannels.get(i).save(tag, "f" + i, registries);
        for (int i = 0; i < ventilationChannels.size(); i++)  ventilationChannels.get(i).save(tag, "v" + i, registries);
        for (int i = 0; i < controlChannels.size(); i++)      controlChannels.get(i).save(tag, "c" + i, registries);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        height = tag.getInt("height");
        width = tag.getInt("width");
        depth = tag.getInt("depth");
        left = tag.getInt("left");
        right = tag.getInt("right");
        up = tag.getInt("up");
        highestHeat = tag.getDouble("highestHeat");

        PileOrientation[] values = PileOrientation.values();
        int ordinal = tag.getInt("orientation");
        orientation = ordinal >= 0 && ordinal < values.length ? values[ordinal] : PileOrientation.NEITHER;

        segments = new PileSegment[Math.max(0, width)];

        fuelChannels.clear();
        ventilationChannels.clear();
        controlChannels.clear();

        int fuelCount = tag.getByte("fc") & 0xFF;
        int ventCount = tag.getByte("vc") & 0xFF;
        int contCount = tag.getByte("cc") & 0xFF;

        for (int i = 0; i < fuelCount; i++) fuelChannels.add(PileChannel.load(tag, "f" + i, this, registries));
        for (int i = 0; i < ventCount; i++) ventilationChannels.add(PileChannel.load(tag, "v" + i, this, registries));
        for (int i = 0; i < contCount; i++) controlChannels.add(PileChannel.load(tag, "c" + i, this, registries));

        recalculateSegments();
    }
}
