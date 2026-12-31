package com.hbm_m.blockentity.machines.pile;


import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.pile.PileBlock;
import com.hbm_m.block.machines.pile.PileBlockType;
import com.hbm_m.blockentity.LoadedMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.item.machine.ItemPileRodMK2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code TileEntityPileLoader} (1.7.10): the loading mechanism at the entrance of a
 * fuel channel.
 *
 * <p>It holds exactly one fuel rod. Right-clicking with a rod inserts it; another right-click -
 * or a redstone rising edge on its front - pushes it into the channel. The stroke takes seven ticks
 * forward, five ticks pause, seven ticks back; loading occurs at the turnaround point. The new rod
 * pushes the entire row forward by one slot so the oldest rod falls out the back.</p>
 *
 * <p>It also reads the rearmost rod in the channel along with its depletion and the channel
 * temperature. The same values can be queried via Redstone-over-Radio: {@code depletion},
 * {@code deppercent}, {@code lifetime}, and {@code temp} - allowing the pile to be monitored
 * externally and rod replacement to be triggered automatically.</p>
 */
public class PileLoaderBlockEntity extends LoadedMachineBlockEntity
        implements com.hbm_m.api.redstoneoverradio.IRORValueProvider {

    /** Original: {@code SPEED = 1D / 7D}, ein Hub dauert sieben Ticks. */
    public static final double SPEED = 1D / 7D;

    private double level_ = 0D;
    /** Original client-side: smoothed position for the renderer ({@code level/lastLevel/syncLevel/turnProgress}). */
    public double renderLevel;
    public double lastRenderLevel;
    private int turnProgress;
    private boolean loading = false;
    private int delay = 0;
    private boolean wasRedstone;
    private int chanNum;

    /** The inserted rod, at most one. */
    private ItemStack stack = ItemStack.EMPTY;

    /** Display only: the rearmost rod in the channel along with depletion and channel heat. */
    private ItemStack channelStack = ItemStack.EMPTY;
    private double channelDepletion;
    private double channelTemp;

    public PileLoaderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PILE_LOADER_BE.get(), pos, state);
    }

    public Direction getOrientation() {
        BlockState state = getBlockState();
        return state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING) : Direction.NORTH;
    }

    public double getExtension()          { return level_; }
    public boolean isLoading()        { return loading; }
    public ItemStack getStack()       { return stack; }
    public ItemStack getChannelStack(){ return channelStack; }
    public double getChannelDepletion(){ return channelDepletion; }
    public double getChannelTemp()    { return channelTemp; }
    public int getChannelNum()        { return chanNum; }

    /** Original: {@code isItemLoadable} - only pile rods fit inside. */
    public static boolean isItemLoadable(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemPileRodMK2;
    }

    /** Original: right-clicking the loader, see {@code onBlockActivated}. */
    public boolean tryInsert(ItemStack held) {
        if (level_ > 0D || loading) return false;

        if (!held.isEmpty() && stack.isEmpty() && isItemLoadable(held)) {
            stack = held.copy();
            stack.setCount(1);
            held.shrink(1);
            if (level != null) {
                level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1F, 1F);
            }
            setChanged();
            return true;
        }

        loading = true;
        setChanged();
        return true;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PileLoaderBlockEntity be) {
        if (level.isClientSide()) {
            // Original isRemote branch: lastLevel = level; approach the synced value in turnProgress steps.
            be.lastRenderLevel = be.renderLevel;
            if (be.turnProgress > 0) {
                be.renderLevel = be.renderLevel + ((be.level_ - be.renderLevel) / (double) be.turnProgress);
                --be.turnProgress;
            } else {
                be.renderLevel = be.level_;
            }
            return;
        }

        Direction dir = be.getOrientation();
        PileChannel fuelChan = null;

        be.channelStack = ItemStack.EMPTY;
        be.channelDepletion = 0D;
        be.channelTemp = 0D;

        BlockPos channelPos = pos.relative(dir.getOpposite());
        BlockState channelState = level.getBlockState(channelPos);

        if (channelState.is(ModBlocks.PILE_BLOCK.get())
                && channelState.hasProperty(PileBlock.TYPE)
                && channelState.getValue(PileBlock.TYPE) == PileBlockType.FUEL_IN) {

            BlockEntity tile = level.getBlockEntity(channelPos);
            if (tile instanceof PileBaseBlockEntity pile) {
                PileCoreBlockEntity core = pile.getCore(level);

                if (core != null) {
                    fuelChan = core.getFuelChannel(channelPos);
                    if (fuelChan != null && fuelChan.rods.length > 0) {
                        be.chanNum = core.getFuelChannelNum(fuelChan);
                        be.channelStack = fuelChan.rods[fuelChan.rods.length - 1];
                        be.channelDepletion = ItemPileRodMK2.getDepletionPercent(be.channelStack);
                        be.channelTemp = fuelChan.heat;
                    }
                }
            }
        }

        boolean redstone = level.hasSignal(pos.relative(dir), dir);
        if (redstone && !be.wasRedstone && be.delay <= 0 && be.level_ <= 0D) be.loading = true;
        be.wasRedstone = redstone;

        if (be.delay > 0) {
            be.delay--;
        } else if (be.loading) {

            if (be.level_ == 0D) {
                level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, be.getVolume(1F), 1F);
            }

            be.level_ += SPEED;
            if (be.level_ >= 1D) {
                be.level_ = 1D;
                be.loading = false;
                be.delay = 5;
            }
        } else {

            if (be.level_ == 1D) {
                level.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, be.getVolume(1F), 0.75F);
                if (fuelChan != null && !be.stack.isEmpty()) {
                    fuelChan.loadItem(level, be.stack);
                    be.stack = ItemStack.EMPTY;
                }
            }

            if (be.level_ > 0D) {
                be.level_ -= SPEED;
                if (be.level_ < 0D) be.level_ = 0D;
            }
        }

        be.setChanged();
        be.sendUpdateToClient();
    }

    // ── Redstone-over-Radio ──

    /**
     * 1:1 from {@code TileEntityPileLoader.getFunctionInfo}. {@code meta} was the rod's metadata value -
     * in the port, the ordinal of {@link ItemPileRodMK2.EnumPileRod} (same order as the metas).
     */
    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_VALUE + "meta",
                PREFIX_VALUE + "depletion",
                PREFIX_VALUE + "deppercent",
                PREFIX_VALUE + "lifetime",
                PREFIX_VALUE + "temp"
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "meta").equals(name)) {
            ItemPileRodMK2.EnumPileRod rod = ItemPileRodMK2.rodOf(channelStack);
            return channelStack.isEmpty() ? "-1" : (rod == null ? "0" : rod.ordinal() + "");
        }
        if ((PREFIX_VALUE + "deppercent").equals(name)) {
            return "" + (int) Math.round(channelDepletion);
        }
        if ((PREFIX_VALUE + "depletion").equals(name)) {
            if (channelStack.isEmpty()) return "0";
            return "" + (int) Math.round(ItemPileRodMK2.getDepletionPercent(channelStack));
        }
        if ((PREFIX_VALUE + "lifetime").equals(name)) {
            ItemPileRodMK2.EnumPileRod rod = ItemPileRodMK2.rodOf(channelStack);
            return rod == null ? "0" : "" + (int) Math.round(rod.life);
        }
        if ((PREFIX_VALUE + "temp").equals(name)) {
            return "" + (int) Math.round(channelTemp);
        }
        return null;
    }

    /** Set by onChunkUnloaded: unloading is not breaking, drop nothing (otherwise dupe). */
    private boolean unloaded = false;

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        this.unloaded = true;
    }

    /** Original: when broken, the inserted rod drops out. */
    @Override
    public void setRemoved() {
        if (!unloaded && level != null && !level.isClientSide() && !stack.isEmpty()) {
            net.minecraft.world.Containers.dropItemStack(level,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, stack);
            stack = ItemStack.EMPTY;
        }
        super.setRemoved();
    }

    /** Original deserialize: if the synced value changes, interpolate over two ticks. */
    @Override
    protected void applyClientUpdate(CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider registries) {
        double lastSync = this.level_;
        super.applyClientUpdate(tag, registries);
        if (this.level_ != lastSync) this.turnProgress = 2;
    }
    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putBoolean("loading", loading);
        tag.putDouble("level", level_);
        tag.putInt("delay", delay);
        tag.putBoolean("wasRedstone", wasRedstone);
        tag.putInt("chanNum", chanNum);

        if (!stack.isEmpty()) {
            tag.put("stack", com.hbm_m.platform.StackNbt.save(stack, new CompoundTag(), registries));
        }
        if (!channelStack.isEmpty()) {
            tag.put("chanStack", com.hbm_m.platform.StackNbt.save(channelStack, new CompoundTag(), registries));
        }
        tag.putDouble("chanDepletion", channelDepletion);
        tag.putDouble("chanTemp", channelTemp);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        loading = tag.getBoolean("loading");
        level_ = tag.getDouble("level");
        delay = tag.getInt("delay");
        wasRedstone = tag.getBoolean("wasRedstone");
        chanNum = tag.getInt("chanNum");

        stack = tag.contains("stack") ? com.hbm_m.platform.StackNbt.parse(tag.getCompound("stack"), registries) : ItemStack.EMPTY;
        channelStack = tag.contains("chanStack") ? com.hbm_m.platform.StackNbt.parse(tag.getCompound("chanStack"), registries) : ItemStack.EMPTY;
        channelDepletion = tag.getDouble("chanDepletion");
        channelTemp = tag.getDouble("chanTemp");
    }

    //? if forge {
    /** Original {@code ISidedInventory}: slot {0}, only loadable pile rods in (one), nothing out. */
    private final net.minecraftforge.common.util.LazyOptional<net.minecraftforge.items.IItemHandler> automation =
            net.minecraftforge.common.util.LazyOptional.of(() -> new net.minecraftforge.items.IItemHandler() {
                @Override public int getSlots() { return 1; }
                @Override public @org.jetbrains.annotations.NotNull ItemStack getStackInSlot(int slot) { return stack; }
                @Override public @org.jetbrains.annotations.NotNull ItemStack insertItem(int slot, @org.jetbrains.annotations.NotNull ItemStack in, boolean simulate) {
                    if (slot != 0 || !stack.isEmpty() || !isItemLoadable(in)) return in;
                    if (!simulate) { stack = in.copyWithCount(1); setChanged(); }
                    ItemStack rest = in.copy();
                    rest.shrink(1);
                    return rest;
                }
                @Override public @org.jetbrains.annotations.NotNull ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
                @Override public int getSlotLimit(int slot) { return 1; }
                @Override public boolean isItemValid(int slot, @org.jetbrains.annotations.NotNull ItemStack in) { return isItemLoadable(in); }
            });

    @Override
    public @org.jetbrains.annotations.NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(@org.jetbrains.annotations.NotNull net.minecraftforge.common.capabilities.Capability<T> cap, @org.jetbrains.annotations.Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) return automation.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        automation.invalidate();
    }
    //?}

    //? if neoforge {
    /*private final net.minecraftforge.items.IItemHandler neoAutomation = new net.minecraftforge.items.IItemHandler() {
        @Override public int getSlots() { return 1; }
        @Override public @org.jetbrains.annotations.NotNull ItemStack getStackInSlot(int slot) { return stack; }
        @Override public @org.jetbrains.annotations.NotNull ItemStack insertItem(int slot, @org.jetbrains.annotations.NotNull ItemStack in, boolean simulate) {
            if (slot != 0 || !stack.isEmpty() || !isItemLoadable(in)) return in;
            if (!simulate) { stack = in.copyWithCount(1); setChanged(); }
            ItemStack rest = in.copy();
            rest.shrink(1);
            return rest;
        }
        @Override public @org.jetbrains.annotations.NotNull ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, @org.jetbrains.annotations.NotNull ItemStack in) { return isItemLoadable(in); }
    };

    @Override
    public @org.jetbrains.annotations.Nullable Object getItemHandler(@org.jetbrains.annotations.Nullable Direction side) {
        if (side == null) return null;
        return neoAutomation;
    }
    *///?}
}
