package com.hbm_m.blockentity.network.pneumatic;

import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.api.network.GenNode;
import com.hbm_m.api.network.NodeDirPos;
import com.hbm_m.api.network.UniNodespace;
import com.hbm_m.api.pneumatic.PneumaticNet;
import com.hbm_m.api.pneumatic.PneumaticNetProvider;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.filter.ModulePatternMatcher;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.PneumoTubeMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityPneumoTube} (1.7.10): the pneumatic tube.
 *
 * <p>A tube can have three roles, and all three simultaneously:</p>
 * <ul>
 *   <li><b>Conduit</b> - simple connection. Adjacent tubes form a shared
 *       network, regardless of path length.</li>
 *   <li><b>Compressor</b>, once an {@link #insertionDir insertion direction} is set: the tube
 *       draws compressed air from the pipe network and uses it every five ticks to dispatch a batch
 *       of items from the inventory on the insertion side. A batch costs 50 mB, and only
 *       when something was actually moved.</li>
 *   <li><b>Ejector</b>, once an {@link #ejectionDir ejection direction} is set: the tube
 *       registers the inventory on that side as a destination with the network every ten ticks.</li>
 * </ul>
 *
 * <p>Both roles share the same filter of fifteen template slots. On send, the
 * compressor's filter applies; on arrival, the ejector tube's filter also applies - allowing
 * sorting without building a separate network for every destination.</p>
 *
 * <p>The configured <b>pressure level</b> alone determines range, see
 * {@link #getRangeFromPressure(int)}: from ten blocks at level one to a thousand at level
 * five.</p>
 *
 * <p>On send it plays {@code weapon.reload.tube_fwoomp} - the same sound as in the original,
 * with slightly randomized pitch.</p>
 */
public class PneumoTubeBlockEntity extends BaseMachineBlockEntity
        implements IFluidStandardReceiverMK2, com.hbm_m.blockentity.IMuffleable {

    /** Original: fuenfzehn Filterplaetze. */
    public static final int FILTER_SLOTS = 15;
    /** Original: {@code new FluidTank(Fluids.AIR, 4_000).withPressure(1)}. */
    private static final int TANK_CAPACITY = 4_000;
    /** Original: ein Sendevorgang kostet 50 mB. */
    private static final int AIR_PER_SEND = 50;

    private final ModulePatternMatcher matcher = new ModulePatternMatcher(FILTER_SLOTS);
    private final FluidTank compair;

    /** {@code null} = no role. Original: {@code ForgeDirection.UNKNOWN}. */
    @Nullable private Direction insertionDir = null;
    @Nullable private Direction ejectionDir = null;

    private boolean whitelist = false;
    /** Original: inverts the redstone condition. */
    private boolean redstone = false;
    private byte sendOrder = 0;
    private byte receiveOrder = 0;
    private int soundDelay = 0;
    /** Original: {@code muffled} from {@code TileEntityMachineBase} - the silencer/muffler. */
    private boolean muffled = false;
    private int sendCounter = 0;

    @Nullable
    private GenNode<PneumaticNet> node;

    public PneumoTubeBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.PNEUMO_TUBE_BE.get(), pos, state);
    }

    /** For the paintable variant, which needs the same logic with its own block entity type. */
    protected PneumoTubeBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type,
                                    BlockPos pos, BlockState state) {
        super(type, pos, state, FILTER_SLOTS, 0L, 0L, 0L);
        this.compair = new FluidTank(ModFluids.AIR.getSource(), TANK_CAPACITY).withPressure(1);
    }

    // ── Rollen ──────────────────────────────────────────────────────────────

    public boolean isCompressor() { return insertionDir != null; }
    public boolean isEndpoint()   { return ejectionDir != null; }

    @Nullable public Direction getInsertionDir() { return insertionDir; }
    @Nullable public Direction getEjectionDir()  { return ejectionDir; }

    public void setInsertionDir(@Nullable Direction dir) { insertionDir = dir; setChanged(); sendUpdateToClient(); }
    public void setEjectionDir(@Nullable Direction dir)  { ejectionDir = dir; setChanged(); sendUpdateToClient(); }

    /**
     * Original: {@code getRangeFromPressure}. Pressure level only buys range, not
     * throughput - a tube at level one moves just as much per operation as one at level five.
     */
    public static int getRangeFromPressure(int pressure) {
        return switch (pressure) {
            case 1 -> 10;
            case 2 -> 25;
            case 3 -> 100;
            case 4 -> 250;
            case 5 -> 1_000;
            default -> 0;
        };
    }

    // ── Filter ──────────────────────────────────────────────────────────────

    /** Original: {@code matchesFilter} - does the item match any of the templates? */
    public boolean matchesFilter(ItemStack stack) {
        for (int i = 0; i < FILTER_SLOTS; i++) {
            ItemStack filter = getInventory().getStackInSlot(i);
            if (!filter.isEmpty() && matcher.isValidForFilter(filter, i, stack)) return true;
        }
        return false;
    }

    /**
     * Original: the condition {@code (match && !whitelist) || (!match && whitelist)} means
     * "allow through". Factored out here once because it is needed in three places.
     */
    public boolean passesFilter(ItemStack stack) {
        return matchesFilter(stack) == whitelist;
    }

    public ModulePatternMatcher getMatcher() { return matcher; }
    public boolean isWhitelist()  { return whitelist; }
    public boolean isRedstone()   { return redstone; }
    public byte getSendOrder()    { return sendOrder; }
    public byte getReceiveOrder() { return receiveOrder; }
    public FluidTank getTank()    { return compair; }

    public boolean isMuffled()    { return muffled; }
    public void setMuffled(boolean muffled) { this.muffled = muffled; setChanged(); }

    public void toggleWhitelist() { whitelist = !whitelist; setChanged(); }
    public void toggleRedstone()  { redstone = !redstone; setChanged(); }

    /** Original: the pressure level cycles from 1 to 5. */
    public void nextPressure() {
        int pressure = compair.getPressure() + 1;
        if (pressure > 5) pressure = 1;
        compair.withPressure(pressure);
        setChanged();
    }

    public void nextSendOrder()    { sendOrder = (byte) ((sendOrder + 1) % 3); setChanged(); }
    public void nextReceiveOrder() { receiveOrder = (byte) ((receiveOrder + 1) % 2); setChanged(); }
    public void nextFilterMode(int index) {
        if (index >= 0 && index < FILTER_SLOTS) {
            matcher.nextMode(index, getInventory().getStackInSlot(index));
            setChanged();
        }
    }

    // ── Tick ────────────────────────────────────────────────────────────────

    public static void tick(Level level, BlockPos pos, BlockState state, PneumoTubeBlockEntity be) {
        if (level.isClientSide()) return;

        if (be.soundDelay > 0) be.soundDelay--;

        be.ensureNode(level, pos);

        if (be.isCompressor() && (!level.hasNeighborSignal(pos) ^ be.redstone)) {
            be.tickCompressor(level, pos);
        }

        if (be.isEndpoint() && be.node != null && be.node.net != null && level.getGameTime() % 10 == 0) {
            // Original: the ejector tube periodically registers its target so the entry
            // does not expire from the network.
            BlockPos target = pos.relative(be.ejectionDir);
            if (level.getBlockEntity(target) != null) {
                be.node.net.addPneumaticReceiver(target, be.ejectionDir, be);
            }
        }

        be.setChanged();
        be.sendUpdateToClient();
    }

    private void tickCompressor(Level level, BlockPos pos) {
        // Draw compressed air from all sides except the two active working sides.
        if (level.getGameTime() % 10 == 0) {
            for (Direction dir : Direction.values()) {
                if (dir == insertionDir || dir == ejectionDir) continue;
                trySubscribe(compair.getTankType(), level, pos.relative(dir), dir);
            }
        }

        // Original: tubes in a network send staggered so they do not all compete for the same
        // targets on the same tick - hence mixing the position hash into the tick schedule.
        int randTime = Math.abs((int) (level.getGameTime() + PneumaticNet.identifier(pos)));
        if (randTime % 5 != 0) return;

        if (node == null || node.expired || node.net == null) return;
        if (compair.getFill() < AIR_PER_SEND) return;

        BlockPos sourcePos = pos.relative(insertionDir);
        if (level.getBlockEntity(sourcePos) == null) return;

        boolean sent = node.net.send(level, sourcePos, this, insertionDir.getOpposite(),
                sendOrder, receiveOrder, getRangeFromPressure(compair.getPressure()), sendCounter);

        if (sent) {
            compair.setFill(compair.getFill() - AIR_PER_SEND);

            // Original: playSoundEffect(..., "hbm:weapon.reload.tubeFwoomp", 0.25F, 0.9F + rand * 0.2F)
            if (soundDelay <= 0 && !isMuffled()) {
                level.playSound(null, pos, com.hbm_m.sound.ModSounds.TUBE_FWOOMP.get(), SoundSource.BLOCKS,
                        0.25F, 0.9F + level.random.nextFloat() * 0.2F);
                soundDelay = 20;
            }
        }

        sendCounter++;
    }

    /** Original: the node is created on the first tick and connects all six sides. */
    private void ensureNode(Level level, BlockPos pos) {
        if (node != null && !node.expired) return;
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        node = UniNodespace.getNode(serverLevel, pos, PneumaticNetProvider.THE_PROVIDER);

        if (node == null || node.expired) {
            GenNode<PneumaticNet> fresh = new GenNode<>(PneumaticNetProvider.THE_PROVIDER, pos);
            NodeDirPos[] conns = new NodeDirPos[6];
            int i = 0;
            for (Direction dir : Direction.values()) {
                conns[i++] = new NodeDirPos(pos.relative(dir), dir);
            }
            fresh.setConnections(conns);
            UniNodespace.createNode(serverLevel, fresh);
            node = fresh;
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel && node != null) {
            UniNodespace.destroyNode(serverLevel, worldPosition, PneumaticNetProvider.THE_PROVIDER);
        }
        super.setRemoved();
    }

    // ── IFluidStandardReceiverMK2 ───────────────────────────────────────────

    @Override public FluidTank[] getAllTanks()       { return new FluidTank[] { compair }; }
    @Override public FluidTank[] getReceivingTanks() { return new FluidTank[] { compair }; }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    /** Original: only a compressor accepts air, and not through its active working sides. */
    @Override
    public boolean canConnect(Fluid type, Direction dir) {
        return dir != insertionDir && dir != ejectionDir
                && type == (com.hbm_m.api.space.SpaceApi.forkActive() ? compair.getTankType() : ModFluids.AIR.getSource()) && isCompressor();
    }

    @Override
    public long getReceiverSpeed(Fluid type, int pressure) {
        return Math.max(1, Math.min(100, (compair.getMaxFill() - compair.getFill()) / 25));
    }

    // ── Inventory and saving ────────────────────────────────────────────────

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        // The fifteen slots only hold templates - they are never actually consumed.
        return slot >= 0 && slot < FILTER_SLOTS;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putByte("insertionDir", (byte) (insertionDir == null ? -1 : insertionDir.ordinal()));
        tag.putByte("ejectionDir", (byte) (ejectionDir == null ? -1 : ejectionDir.ordinal()));
        compair.writeToNBT(tag, "tank");
        matcher.writeToNBT(tag);

        tag.putByte("sendOrder", sendOrder);
        tag.putByte("receiveOrder", receiveOrder);
        tag.putInt("sendCounter", sendCounter);
        tag.putBoolean("whitelist", whitelist);
        tag.putBoolean("redstone", redstone);
        tag.putBoolean("muffled", muffled);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        insertionDir = dirOf(tag.getByte("insertionDir"));
        ejectionDir = dirOf(tag.getByte("ejectionDir"));
        compair.readFromNBT(tag, "tank");
        matcher.readFromNBT(tag);

        sendOrder = tag.getByte("sendOrder");
        receiveOrder = tag.getByte("receiveOrder");
        sendCounter = tag.getInt("sendCounter");
        whitelist = tag.getBoolean("whitelist");
        redstone = tag.getBoolean("redstone");
        muffled = tag.getBoolean("muffled");
    }

    @Nullable
    private static Direction dirOf(byte ordinal) {
        return ordinal < 0 || ordinal >= Direction.values().length ? null : Direction.values()[ordinal];
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.pneumatic_tube");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new PneumoTubeMenu(id, inv, this);
    }
}
