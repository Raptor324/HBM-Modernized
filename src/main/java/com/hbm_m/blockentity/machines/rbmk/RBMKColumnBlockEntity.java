package com.hbm_m.blockentity.machines.rbmk;

import com.hbm_m.blockentity.BaseHbmBlockEntity;
import com.hbm_m.handler.rbmk.NeutronNodeWorld;
import com.hbm_m.handler.rbmk.RBMKDials;
import com.hbm_m.handler.rbmk.RBMKNeutronHandler;
import com.hbm_m.handler.rbmk.RBMKNeutronHandler.RBMKType;
import com.hbm_m.item.ModItems;
import com.hbm_m.platform.PlatformHooks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.phys.AABB;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import com.hbm_m.platform.StackNbt;

public abstract class RBMKColumnBlockEntity extends BaseHbmBlockEntity {

    public double heat        = 20.0;
    public int reasimWater    = 0;
    public int reasimSteam    = 0;
    public static final int MAX_WATER = 16_000;
    public static final int MAX_STEAM = 16_000;
    public int craneIndicator = 0;
    /**
     * 0 = no lid, 1 = concrete lid, 2 = glass lid.
     *
     * <p>A freshly placed column has <b>no</b> lid: CE's {@code RBMKBase.getDirModified} forces
     * every column's placement metadata to {@code DIR_NO_LID}, and lids are a separate item you put
     * on top afterwards. The port defaulted this to 1, so every column arrived pre-lidded and the
     * two lid items had nothing to do - and now that the neutron handler irradiates through open
     * columns again, that default also silently suppressed the radiation leak an uncapped channel
     * is supposed to produce.
     *
     * <p>The NBT fallback below stays at 1 so columns saved by older versions of this port keep the
     * lid they were built with.
     */
    protected int lidState = 0;

    private static final Direction[] NEIGHBOR_DIRS = {
        Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    protected RBMKColumnBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /**
     * Matches the original's node-invalidation on tile removal/unload (see
     * {@code TileEntity.invalidate()}/{@code onChunkUnload()} in the source mod): whenever a
     * column block entity is removed - block broken, replaced with a different RBMK type, or
     * the block otherwise swapped out - its cached {@link RBMKNeutronHandler.RBMKNeutronNode}
     * must be evicted immediately. Without this, {@code RBMKNeutronNode.checkNode()}'s periodic
     * sweep only ever evicts nodes downstream of a dead fuel rod, leaving stale type/hasLid data
     * behind whenever a moderator/reflector/absorber/control column is swapped for another type.
     */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) {
            NeutronNodeWorld.removeNode(level, getBlockPos());
        }
    }

    // ─── Einfrieren bei nicht tickenden Teilen ──────────────────────────────────────────────
    //
    // Im 1.7.10-Original tickten alle geladenen Tile-Entities. Modernes MC hat geladene, aber nicht
    // tickende Chunks (Rand der Simulationsdistanz). Steht ein Teil des Reaktors dort, floss Waerme in
    // Kuehler/Kessel/Saeulen, die nicht kuehlten, und Steuerstaebe dort reagierten nicht. Darum friert
    // der ganze Reaktor ein, solange eine seiner Saeulen nicht tickt: keine Waerme, kein Fluss, kein
    // Verbrauch, keine Kernschmelze - wie ein ganz ungeladener Reaktor - und laeuft danach mit
    // denselben Werten weiter. Nur Saeulen an einer Chunkgrenze pruefen ihre Nachbarn (billig); wer
    // einen nicht tickenden Nachbarn findet, markiert den ganzen Reaktor einmal je Tick (Flutung nur
    // ueber bereits geladene Bloecke, nie mit Nachladen).

    /** Spielzeit, zu der dieser Reaktor zuletzt als eingefroren markiert wurde. */
    private long frozenStamp = Long.MIN_VALUE / 2;
    /** Tick, in dem der Reaktor dieser Saeule zuletzt geprueft wurde. */
    private long checkedStamp = Long.MIN_VALUE / 2;

    /** Nur fuer GameTests: Positionen, die als "Chunk tickt nicht" gelten. */
    public static final java.util.Set<BlockPos> TEST_NOT_TICKING = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * True, wenn diese Saeule in diesem Tick nicht laufen darf. Die erste Saeule eines Reaktors, die in einem Tick
     * laeuft, prueft den ganzen Reaktor auf einmal; so friert er unabhaengig von der Tick-Reihenfolge ganz ein.
     */
    public boolean isFrozen(Level level) {
        if (level.isClientSide || !participatesInHeatNetwork()) return false;
        long now = level.getGameTime();
        if (!TEST_NOT_TICKING.isEmpty() && TEST_NOT_TICKING.contains(getBlockPos())) return true;
        if (checkedStamp != now) checkReactor(level, now);
        return frozenStamp == now;
    }

    private boolean touchesNonTickingColumn(Level level) {
        BlockPos pos = getBlockPos();
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (Direction dir : NEIGHBOR_DIRS) {
            BlockPos np = pos.relative(dir);
            boolean forced = !TEST_NOT_TICKING.isEmpty() && TEST_NOT_TICKING.contains(np);
            if (!forced) {
                if ((np.getX() >> 4) == cx && (np.getZ() >> 4) == cz) continue; // gleicher Chunk tickt mit
                if (level.shouldTickBlocksAt(np)) continue;
            }
            // nicht tickend: nur einfrieren, wenn dort wirklich eine Reaktorsaeule steht (ohne Nachladen);
            // ein gar nicht geladener Nachbar-Chunk koennte eine sein
            if (!level.isLoaded(np)) return true;
            if (com.hbm_m.util.Compat.getTileStandard(level, np) instanceof RBMKColumnBlockEntity n
                    && n.participatesInHeatNetwork()) return true;
        }
        return false;
    }

    /** Geht alle verbundenen, geladenen Saeulen durch (ohne Nachladen) und friert alle ein, wenn eine am Rand haengt. */
    private void checkReactor(Level level, long now) {
        java.util.ArrayList<RBMKColumnBlockEntity> members = new java.util.ArrayList<>();
        checkedStamp = now;
        members.add(this);
        boolean frozen = false;
        for (int i = 0; i < members.size(); i++) {
            RBMKColumnBlockEntity col = members.get(i);
            if (!frozen && col.touchesNonTickingColumn(level)) frozen = true;
            BlockPos p = col.getBlockPos();
            for (Direction dir : NEIGHBOR_DIRS) {
                BlockPos np = p.relative(dir);
                if (!level.isLoaded(np)) continue;
                if (com.hbm_m.util.Compat.getTileStandard(level, np) instanceof RBMKColumnBlockEntity n
                        && n.participatesInHeatNetwork() && n.checkedStamp != now) {
                    n.checkedStamp = now;
                    members.add(n);
                }
            }
        }
        if (frozen) {
            for (RBMKColumnBlockEntity col : members) col.frozenStamp = now;
        }
    }

    protected static void baseTick(Level level, BlockPos pos, BlockState state, RBMKColumnBlockEntity be) {
        if (level.isClientSide) return;
        if (be.isFrozen(level)) return;
        if (be.craneIndicator > 0) be.craneIndicator--;
        if (be.participatesInHeatNetwork()) {
            be.moveHeat(level);
            if (RBMKDials.getReasimBoilers(level)) be.boilWater(level);
        }
        level.sendBlockUpdated(pos, state, state, 3);
    }

    /**
     * Whether this column takes part in the reactor's column-to-column heat equalization
     * network (see {@link #moveHeat}). True for every real reactor column (fuel/moderator/
     * cooler/etc); false for control-room devices like the RTTY panels or crane console that
     * happen to share this base class for placement/registration convenience but aren't
     * physically part of the fuel-channel grid, so they must never siphon or donate heat just
     * because a player placed one next to a reactor.
     */
    public boolean participatesInHeatNetwork() { return true; }

    // â"€â"€â"€ Heat â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€â"€

    /**
     * 1:1 with the CE {@code TileEntityRBMKBase.moveHeat}. Two things the earlier port got wrong:
     *
     * <ul>
     *   <li>the four cardinal neighbours are <b>cached</b> in {@link #neighbourCache} and only
     *       re-resolved when a slot is empty or its block entity went invalid, instead of doing
     *       four {@code getBlockEntity} lookups on every column on every tick;</li>
     *   <li>the ReaSim water/steam <b>remainder</b> (the rounding loss of the floor averages)
     *       goes to this column in full - CE's {@code moveHeat} sets every member (including
     *       self) to the averages and then does
     *       {@code this.reasimWater += rWater; this.reasimSteam += rSteam;}. An earlier port
     *       revision handed the units out to the neighbours first; both variants conserve the
     *       total, but only this one lands the extra up to {@code members-1} mB on the ticking
     *       column, matching the original.</li>
     * </ul>
     */
    protected final RBMKColumnBlockEntity[] neighbourCache = new RBMKColumnBlockEntity[4];

    private void moveHeat(Level level) {
        boolean reasim = RBMKDials.getReasimBoilers(level);

        double heatTot = heat;
        int waterTot = reasimWater, steamTot = reasimSteam;
        int members = 1; // includes self

        int index = 0;
        for (Direction dir : NEIGHBOR_DIRS) {
            if (neighbourCache[index] != null && neighbourCache[index].isRemoved())
                neighbourCache[index] = null;

            if (neighbourCache[index] == null) {
                BlockPos np = getBlockPos().offset(dir.getStepX(), 0, dir.getStepZ());
                if (level.isLoaded(np) && com.hbm_m.util.Compat.getTileStandard(level, np) instanceof RBMKColumnBlockEntity n && n.participatesInHeatNetwork())
                    neighbourCache[index] = n;
            }

            RBMKColumnBlockEntity neighbor = neighbourCache[index];
            if (neighbor != null) {
                members++;
                heatTot += neighbor.heat;
                if (reasim) { waterTot += neighbor.reasimWater; steamTot += neighbor.reasimSteam; }
            }
            index++;
        }

        double stepSize = RBMKDials.getColumnHeatFlow(level);

        if (members > 1) {
            double targetHeat = heatTot / (double) members;

            int tWater = 0, rWater = 0, tSteam = 0, rSteam = 0;
            if (reasim) {
                tWater = waterTot / members; rWater = waterTot % members;
                tSteam = steamTot / members; rSteam = steamTot % members;
            }

            for (RBMKColumnBlockEntity neighbor : neighbourCache) {
                if (neighbor == null) continue;
                neighbor.heat += (targetHeat - neighbor.heat) * stepSize;
                // set to the averages, rounded down (CE TileEntityRBMKBase.moveHeat)
                if (reasim) {
                    neighbor.reasimWater = tWater;
                    neighbor.reasimSteam = tSteam;
                }
                neighbor.setChanged();
            }

            heat += (targetHeat - heat) * stepSize;
            // add the modulo to make up for the losses coming from rounding (CE: to SELF only)
            if (reasim) {
                reasimWater = tWater + rWater;
                reasimSteam = tSteam + rSteam;
            }
            setChanged();
        }

        coolPassively(level, members - 1);
    }

    private void boilWater(Level level) {
        if (heat < 100.0) return;
        double hc = RBMKDials.getBoilerHeatConsumption(level);
        double available = Math.min(Math.min((heat - 100) / hc, reasimWater), MAX_STEAM - reasimSteam);
        int processed = (int) Math.floor(available * RBMKDials.getReaSimBoilerSpeed(level));
        if (processed <= 0) return;
        reasimWater -= processed;
        reasimSteam += processed;
        heat -= processed * hc;
    }

    protected void coolPassively(Level level, int neighbors) {
        double min = RBMKDials.getPassiveCoolingInner(level);
        double max = RBMKDials.getPassiveCooling(level);
        heat -= min + (max - min) * ((4 - Math.min(neighbors, 4)) / 4.0);
        if (heat < 20) heat = 20.0;
    }

    public double maxHeat() { return 1500.0; }

    /**
     * 1:1 port of the original's static {@code RBMKBase.digamma} flag: set when a Digamma-fuel
     * (rbmk_fuel_drx) rod melts down, checked/reset once per {@link #meltdownReactor} call to
     * decide whether corium-adjacent debris becomes {@code pribris_digamma} (severe) or the
     * ordinary {@code pribris_radiating}.
     */
    public static boolean digamma = false;

    /**
     * 1:1 port of the original's {@code TileEntityRBMKBase.meltdown()}: a meltdown is never
     * confined to the single overheated column. It flood-fills every RBMK column block entity
     * connected (via the 4 cardinal neighbors) to {@code origin}, forming the "reactor" as one
     * contiguous group, then melts every column in that group together. Severity scales with
     * distance from the group's bounding-box edge - columns near the edge get a small
     * {@code reduce} (less destruction), columns near the center get a larger one (more
     * destruction), matching the original's {@code minDist+1} computation.
     */
    /**
     * {@code TileEntityRBMKBase.pipes}: every steam network a melting boiler channel was feeding.
     * Collected during the onMelt pass and consumed once at the end of the meltdown, so a network
     * shared by several channels is only torn apart once.
     */
    public static final Set<com.hbm_m.api.fluids.FluidNet> overpressureNets = new HashSet<>();

    public static void meltdownReactor(Level level, RBMKColumnBlockEntity origin) {
        if (level.isClientSide) return;

        // The original brackets the whole meltdown with RBMKBase.dropLids = false/true. Without
        // it every column that still had a lid dropped it as an item *and* launched it as debris,
        // so a meltdown quietly duplicated the entire reactor's lids across the crater floor.
        com.hbm_m.block.machines.rbmk.RBMKColumnBlock.dropLids = false;
        // try/finally: without it an exception inside the meltdown left the global flag cleared for
        // the rest of the process, and RBMK lids stopped dropping when dismantled.
        try {
        overpressureNets.clear();

        BlockPos originPos = origin.getBlockPos();
        Set<BlockPos> visited = new HashSet<>();
        Deque<RBMKColumnBlockEntity> queue = new ArrayDeque<>();
        List<RBMKColumnBlockEntity> columns = new ArrayList<>();

        visited.add(originPos);
        queue.add(origin);

        int minX = originPos.getX(), maxX = originPos.getX();
        int minZ = originPos.getZ(), maxZ = originPos.getZ();

        // Port safety EXTRA: the original TileEntityRBMKBase.getFF has no cap and no unloaded-chunk
        // guard, so a world-edited mega-structure could freeze the server or force-load half the
        // world mid-melt. These two guards do not change which columns get captured - they only
        // bound how far the fill runs.
        int safetyLimit = 50_000;

        while (!queue.isEmpty() && safetyLimit > 0) {
            safetyLimit--;
            RBMKColumnBlockEntity col = queue.poll();
            columns.add(col);
            BlockPos p = col.getBlockPos();
            minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());

            for (Direction dir : NEIGHBOR_DIRS) {
                BlockPos np = p.relative(dir);
                if (visited.contains(np)) continue;
                visited.add(np);
                if (!level.isLoaded(np)) continue;
                // The original getFF accepts only TileEntityRBMKBase: control-room devices that
                // share this base class in the port (autoloader, RTTY panels, crane console) are
                // outside the reactor and a meltdown never pulls them in.
                if (level.getBlockEntity(np) instanceof RBMKColumnBlockEntity n && n.participatesInHeatNetwork()) {
                    queue.add(n);
                }
            }
        }

        for (RBMKColumnBlockEntity col : columns) {
            BlockPos p = col.getBlockPos();
            int minDist = Math.min(
                    Math.min(p.getX() - minX, maxX - p.getX()),
                    Math.min(p.getZ() - minZ, maxZ - p.getZ()));
            col.onMelt(level, minDist + 1);
        }

        // Corium infection pass: every column that fully melted down to corium "infects" its
        // 3x3x3 neighborhood with a 1-in-3 chance of turning ordinary/burning debris into the
        // more severe digamma or radiating variant, matching the original's post-meltdown sweep.
        for (RBMKColumnBlockEntity col : columns) {
            if (!(col instanceof RBMKRodBlockEntity)) continue;
            BlockPos p = col.getBlockPos();
            BlockState coreState = level.getBlockState(p);
            if (!coreState.is(com.hbm_m.block.ModBlocks.RBMK_CORIUM.get()) && !coreState.is(com.hbm_m.block.ModBlocks.CORIUM_BLOCK.get())) continue;

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos np = p.offset(dx, dy, dz);
                        BlockState bs = level.getBlockState(np);
                        if (level.random.nextInt(3) != 0) continue;
                        if (bs.is(com.hbm_m.block.ModBlocks.RBMK_DEBRIS.get())
                                || bs.is(com.hbm_m.block.ModBlocks.RBMK_DEBRIS_BURNING.get())) {
                            level.setBlock(np, digamma
                                    ? com.hbm_m.block.ModBlocks.RBMK_DEBRIS_DIGAMMA.get().defaultBlockState()
                                    : com.hbm_m.block.ModBlocks.RBMK_DEBRIS_RADIATING.get().defaultBlockState(), 3);
                        }
                    }
                }
            }
        }

        handleOverpressure(level);

        // The meltdown's own effect: one mushroom cloud scaled to the reactor's smaller footprint,
        // centred on the group rather than on whichever column happened to trigger it, plus the
        // explosion report. Both were missing - the RBMK_MUSH particle was registered but never
        // spawned by anything, so a meltdown was silent and left no cloud at all.
        // CE TileEntityRBMKBase.meltdown: the cloud is sized by the reactor's SMALLER horizontal
        // extent (a 1-wide strip melts with scale 0).
        int smallDim = Math.min(maxX - minX, maxZ - minZ);
        double avgX = minX + (maxX - minX) / 2 + 0.5;
        double avgZ = minZ + (maxZ - minZ) / 2 + 0.5;
        double cloudY = originPos.getY() + 1;

        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            // Count 0 makes the client take xd/yd/zd as literal values instead of a random
            // spread, which is how the provider receives the cloud's scale.
            server.sendParticles(com.hbm_m.particle.ModParticleTypes.RBMK_MUSH.get(),
                    avgX, cloudY, avgZ, 0, smallDim, 0, 0, 1);
        }
        level.playSound(null, avgX, cloudY, avgZ,
                com.hbm_m.sound.ModSounds.RBMK_EXPLOSION.get(),
                net.minecraft.sounds.SoundSource.BLOCKS, 50.0F, 1.0F);

        // The achievement scan is centred on the TRIGGERING column (CE:
        // AxisAlignedBB.getBoundingBox(xCoord+0.5, yCoord+0.5, zCoord+0.5, ...).expand(50)); the
        // mushroom cloud and the sound stay at the group centre.
        com.hbm_m.advancement.ModAdvancements.grantNearby(level,
                originPos.getX() + 0.5, originPos.getY() + 0.5, originPos.getZ() + 0.5, 50D,
                com.hbm_m.advancement.ModAdvancements.RBMK_BOOM);

        // A meltdown carrying digamma fuel calls down the lance, a hundred blocks above the
        // reactor's centre. Note the original reads the flag here, *after* onMelt has run - the
        // reset below is what stops it firing again on the next, ordinary meltdown.
        if (digamma) {
            com.hbm_m.entity.effect.SpearEntity spear =
                    com.hbm_m.entity.ModEntities.DIGAMMA_SPEAR.get().create(level);
            if (spear != null) {
                spear.setPos(avgX, originPos.getY() + 100, avgZ);
                level.addFreshEntity(spear);
            }
        }

        } finally {
            com.hbm_m.block.machines.rbmk.RBMKColumnBlock.dropLids = true;
            digamma = false;
        }
    }

    /**
     * 1:1 port of the original's overpressure event. A meltdown does not stop at the reactor: the
     * steam still in the pipework has to go somewhere, so the networks the melting channels were
     * feeding rupture too.
     *
     * <p>Pipes go first, but only a fraction of them - {@code min(count / 5, 100)} - so a long
     * run is left mangled rather than erased, and a huge network cannot stall the server. Every
     * receiver on those networks is then destroyed: machines that implement
     * {@link com.hbm_m.api.tile.IOverpressurable} decide for themselves what that looks like,
     * anything else is removed and replaced with a plain five-power explosion.</p>
     */
    private static void handleOverpressure(Level level) {
        if (!RBMKDials.getOverpressure(level) || overpressureNets.isEmpty()) {
            overpressureNets.clear();
            return;
        }

        // Unify first: two channels feeding one network must not process it twice.
        Set<com.hbm_m.api.network.GenNode<?>> pipeNodes = new java.util.LinkedHashSet<>();
        Set<com.hbm_m.api.fluids.IFluidReceiverMK2> receivers = new java.util.LinkedHashSet<>();
        for (com.hbm_m.api.fluids.FluidNet net : overpressureNets) {
            if (net == null) continue;
            pipeNodes.addAll(net.links);
            receivers.addAll(net.receiverEntries.keySet());
        }

        int max = Math.min(pipeNodes.size() / 5, 100);
        int count = 0;
        for (com.hbm_m.api.network.GenNode<?> node : pipeNodes) {
            if (count >= max) break;
            for (BlockPos pos : node.positions) {
                if (level.getBlockEntity(pos) != null) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
            count++;
        }

        for (com.hbm_m.api.fluids.IFluidReceiverMK2 receiver : receivers) {
            if (!(receiver instanceof BlockEntity be)) continue;
            BlockPos pos = be.getBlockPos();
            if (receiver instanceof com.hbm_m.api.tile.IOverpressurable overpressurable && overpressurable.handlesOverpressure()) {
                overpressurable.explode(level, pos);
            } else {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        5F, Level.ExplosionInteraction.NONE);
            }
        }

        overpressureNets.clear();
    }

    public void onMelt(Level level, int reduce) {
        standardMelt(level, reduce);
        if (lidState == 1) spawnDebris(level, "lid");
    }

    protected void standardMelt(Level level, int reduce) {
        BlockPos base = getBlockPos();
        int h = RBMKDials.getColumnHeight(level);
        reduce = Math.max(1, Math.min(reduce, h));
        if (level.random.nextInt(3) == 0) reduce++;
        int burningLayer = h + 1 - reduce;
        for (int i = h; i >= 0; i--) {
            if (i <= burningLayer) {
                // 1:1 with the original: the boundary layer becomes the glowing "burning" rubble
                // variant, everything below it plain rubble - both real pribris blocks, not a
                // vanilla gravel/fire stand-in.
                BlockState debris = (reduce > 1 && i == burningLayer)
                        ? com.hbm_m.block.ModBlocks.RBMK_DEBRIS_BURNING.get().defaultBlockState()
                        : com.hbm_m.block.ModBlocks.RBMK_DEBRIS.get().defaultBlockState();
                level.setBlock(base.above(i), debris, 3);
            } else {
                level.setBlock(base.above(i), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        // No per-column explosion. CE's standardMelt only rewrites the column's blocks; the single
        // reactor-wide blast (sound + mushroom particle) is fired once by meltdownReactor. The port
        // used to detonate a 5-power explosion for *every* melting column, so a 30-column reactor
        // spawned 30 overlapping explosions in one tick.
    }

    /**
     * Flings a piece of debris outward from the top of the column, 1:1 with the original's
     * {@code TileEntityRBMKBase.spawnDebris}: gaussian horizontal spread, strong upward kick, and
     * a lid that gets a softer sideways push but a harder one upward so it clears the building.
     *
     * <p>This used to drop a plain vanilla {@link ItemEntity} as a stand-in, which looked roughly
     * right but lost everything that makes the debris matter: the lid no longer punched through
     * the ceiling, fuel and graphite chunks stopped irradiating anyone near them, and the
     * per-type lifetimes and models were gone. It now spawns the real
     * {@link com.hbm_m.entity.rbmk.RBMKDebrisEntity}.</p>
     */
    protected void spawnDebris(Level level, String type) {
        if (level.isClientSide) return;

        com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType debrisType = debrisType(type);
        if (debrisType == null) return;

        BlockPos base = getBlockPos();
        com.hbm_m.entity.rbmk.RBMKDebrisEntity debris = com.hbm_m.entity.rbmk.RBMKDebrisEntity.create(
                level, base.getX() + 0.5, base.getY() + 4.0, base.getZ() + 0.5, debrisType);

        // CE TileEntityRBMKBase.spawnDebris: motionX/Z = gaussian * 0.25, motionY = 0.25 + rand * 1.25.
        double vx = level.random.nextGaussian() * 0.25;
        double vz = level.random.nextGaussian() * 0.25;
        double vy = 0.25 + level.random.nextDouble() * 1.25;
        if (debrisType == com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType.LID) {
            vx *= 0.5;
            vz *= 0.5;
            vy += 0.5;
        }
        debris.setDeltaMovement(vx, vy, vz);
        level.addFreshEntity(debris);
    }

    private static com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType debrisType(String type) {
        return switch (type) {
            case "fuel"     -> com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType.FUEL;
            case "graphite" -> com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType.GRAPHITE;
            case "element"  -> com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType.ELEMENT;
            case "rod"      -> com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType.ROD;
            case "lid"      -> com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType.LID;
            case "blank"    -> com.hbm_m.entity.rbmk.RBMKDebrisEntity.DebrisType.BLANK;
            default -> null;
        };
    }

    /**
     * 1:1 with {@code TileEntityRBMKBase.hasLid()}: a column whose lid cannot be removed is
     * <em>permanently sealed</em>, not permanently open. The original short-circuits on
     * {@code if(!isLidRemovable()) return true;} before ever looking at the lid metadata, which is
     * what makes control rods and panel devices count as capped.
     * <p>
     * This is not cosmetic. {@code RBMKNeutronHandler} leaks the stream's remaining flux into
     * {@code ChunkRadiationManager} for every node whose {@code hasLid} is false, so a control rod
     * reporting "no lid" irradiated its surroundings on every single neutron pass - a reactor with
     * lids on all of its fuel channels still cooked everything around it through its control rods.
     */
    public boolean hasLid()         { return !isLidRemovable() || lidState != 0; }
    public int    getLidState()     { return lidState; }
    public boolean isLidRemovable() { return true; }

    /**
     * 1:1 with {@code RBMKBase.hasOwnLid()}: these column types bring their own cap geometry and
     * have no {@code _cover_*}/{@code _glass_*} textures at all, so the renderer must not draw the
     * generic lid plate on them. Purely visual - {@link #hasLid()} is the logical state and stays
     * true for them.
     */
    public boolean hasOwnLid()      { return false; }

    public void setLidState(int state) {
        lidState = state;
        if (level != null) {
            RBMKNeutronHandler.RBMKNeutronNode node =
                NeutronNodeWorld.getOrAddWorld(level).getNode(getBlockPos());
            if (node != null) node.hasLid = (state != 0);
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            sendUpdateToClient();
        }
    }

    public RBMKType getRBMKType()  { return RBMKType.OTHER; }
    public boolean  isModerated()  { return false; }

    public enum ColumnType {
        BLANK, FUEL, FUEL_SIM, CONTROL, MODERATOR, ABSORBER, REFLECTOR, COOLER, BOILER, HEATER, OUTGASSER, STORAGE
    }
    public abstract ColumnType getConsoleType();

    /** Returns NBT data for the RBMK console panel display. Override in subclasses with relevant data. */
    public CompoundTag getNBTForConsole() { return new CompoundTag(); }
    /** Expands the render bounding box to cover the full column height so the BESR isn't culled early. */
    // Phase D: auf NeoForge ueber RenderBoundsProvider (HbmBerBounds), daher Methode auf beiden Loadern
    //? if forge {
    @Override
    @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
    //?}
    public AABB getRenderBoundingBox() {
        BlockPos p = getBlockPos();
        Level lvl = getLevel();
        // Column height is dynamic (the dialColumnHeight gamerule, clamped 2..16 minus 1). The
        // drawn column always matches the physical filler stack above the base, so the culling box
        // derives its height from those fillers; without any placed fillers it falls back to the
        // dial, and to the static default only when no level is around (inventory/dialgen).
        int height;
        if (lvl == null) {
            height = com.hbm_m.handler.rbmk.RBMKDials.COLUMN_HEIGHT + 1;
        } else {
            int fillers = 0;
            while (fillers < 16 && lvl.getBlockState(p.above(fillers + 1)).getBlock()
                    instanceof com.hbm_m.block.machines.rbmk.RBMKColumnFillerBlock) {
                fillers++;
            }
            height = fillers > 0 ? fillers + 1 : com.hbm_m.handler.rbmk.RBMKDials.getColumnHeight(lvl) + 1;
        }
        return new AABB(p.getX(), p.getY(), p.getZ(),
                        p.getX() + 1, p.getY() + height, p.getZ() + 1);
    }

    /**
     * Returns the texture-name prefix used by the BESR to look up
     * {@code block/rbmk/<prefix>_side} and {@code block/rbmk/<prefix>_top}.
     * Matches the texture names in the block-model JSON. Override where the
     * block entity type doesn't map 1:1 to the ColumnType name.
     */
    public String getRenderTexturePrefix() {
        return switch (getConsoleType()) {
            case FUEL, FUEL_SIM -> "rbmk_element";
            case BLANK     -> "rbmk_blank";
            case ABSORBER  -> "rbmk_absorber";
            case REFLECTOR -> "rbmk_reflector";
            case COOLER    -> "rbmk_cooler";
            case BOILER    -> "rbmk_boiler";
            case HEATER    -> "rbmk_heater";
            case MODERATOR -> "rbmk_moderator";
            case OUTGASSER -> "rbmk_outgasser";
            case STORAGE   -> "rbmk_storage";
            case CONTROL   -> "rbmk_control";
        };
    }

    // ─── NBT ─────────────────────────────────────────────────────────────────────

    /**
     * Версионно-независимое сохранение ItemStack в новый CompoundTag.
     * Делегирует в {@link PlatformHooks#safeItemSave} (наследники RBMK используют в своём NBT).
     */
    protected static CompoundTag safeItemSave(ItemStack stack) {
        return StackNbt.saveNew(stack, PlatformHooks.bestEffortProvider());
    }

    @Override
    protected void writeNbtData(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putDouble("heat", heat);
        tag.putInt("reasimWater", reasimWater);
        tag.putInt("reasimSteam", reasimSteam);
        if (!diag) tag.putInt("lidState", lidState);
    }

    /** Original {@code diag}: waehrend {@link #getDiagData} schreiben die Unterklassen ihre Diagnosewerte statt der Speicherdaten. */
    protected static boolean diag = false;

    /**
     * Порт оригинального TileEntityRBMKBase.getDiagData — источник данных для DODD-оверлея
     * («Dump of Ordered Data Diagnostic», см. {@link com.hbm_m.block.machines.rbmk.RBMKColumnBlock#printHook}).
     * Пишет только данные колонки: x/y/z/id ванилла сюда не добавляет (их пишет
     * saveWithFullMetadata, а не writeNbtData), а виртуальный вызов writeNbtData доходит
     * до переопределений конкретного типа колонки. bestEffortProvider() на 1.20.1 возвращает
     * null (как в load), на 1.21.1 — клиентский Provider, нужный для записи ItemStack'ов.
     */
    public void getDiagData(CompoundTag nbt) {
        diag = true;
        this.writeNbtData(nbt, PlatformHooks.bestEffortProvider());
        diag = false;
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        heat        = tag.getDouble("heat");
        reasimWater = tag.getInt("reasimWater");
        reasimSteam = tag.getInt("reasimSteam");
        lidState    = tag.contains("lidState") ? tag.getInt("lidState") : 1;
    }
}

