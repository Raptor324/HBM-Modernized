package com.hbm_m.blockentity.machines.pile;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.pile.PileBlock;
import com.hbm_m.block.machines.pile.PileBlockType;
import com.hbm_m.blockentity.LoadedMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code TileEntityPileControl} (1.7.10): the control rod drive sitting on top of
 * a control channel.
 *
 * <p>It moves the rod between fully inserted (0) and fully withdrawn (1), taking three seconds -
 * one sixtieth of travel per tick. A redstone signal at its back withdraws the rod; removing the
 * signal inserts it again. Each tick it passes the reached position to the control channel, from
 * which the core computes its damping.</p>
 *
 * <p>It can also be controlled remotely via Redstone-over-Radio: {@code setrods} sets the
 * target position to a percentage value, {@code extendrods} shifts it by a given (possibly
 * negative) amount.</p>
 */
public class PileControlBlockEntity extends LoadedMachineBlockEntity
        implements com.hbm_m.api.redstoneoverradio.IRORInteractive {

    /** Original: {@code SPEED = 1D / 60D}, one full stroke takes three seconds. */
    public static final double SPEED = 1D / 60D;

    private double level_ = 0D;
    /** Original client side: smoothed position for the renderer ({@code level/lastLevel/syncLevel/turnProgress}). */
    public double renderLevel;
    public double lastRenderLevel;
    private int turnProgress;
    private double targetLevel = 0D;
    private boolean wasRedstone;
    private int chanNum;

    public PileControlBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PILE_CONTROL_BE.get(), pos, state);
    }

    /** Original: {@code getOrientation} - the side the device is attached to. */
    public Direction getOrientation() {
        BlockState state = getBlockState();
        return state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING) : Direction.NORTH;
    }

    public double getExtension()    { return level_; }
    public int getChannelNum()  { return chanNum; }

    public void setTarget(double target) {
        this.targetLevel = Math.max(0D, Math.min(1D, target));
        setChanged();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PileControlBlockEntity be) {
        if (level.isClientSide()) {
            // Original isRemote branch: lastLevel = level; approach the sync value over turnProgress steps.
            be.lastRenderLevel = be.renderLevel;
            if (be.turnProgress > 0) {
                be.renderLevel = be.renderLevel + ((be.level_ - be.renderLevel) / (double) be.turnProgress);
                --be.turnProgress;
            } else {
                be.renderLevel = be.level_;
            }
            return;
        }

        boolean canMove = false;
        BlockPos below = pos.below();
        BlockState belowState = level.getBlockState(below);

        if (belowState.is(ModBlocks.PILE_BLOCK.get())
                && belowState.hasProperty(PileBlock.TYPE)
                && belowState.getValue(PileBlock.TYPE) == PileBlockType.CONTROL) {

            BlockEntity tile = level.getBlockEntity(below);
            if (tile instanceof PileBaseBlockEntity pile) {
                PileCoreBlockEntity core = pile.getCore(level);

                if (core != null) {
                    PileChannel controlChan = core.getControlChannel(below);
                    if (controlChan != null) {
                        canMove = true;
                        be.chanNum = core.getControlChannelNum(controlChan);
                        controlChan.control = be.level_;
                    }
                }
            }
        }

        if (canMove && be.level_ != be.targetLevel) {
            if (Math.abs(be.level_ - be.targetLevel) <= SPEED) {
                be.level_ = be.targetLevel;
            } else if (be.level_ < be.targetLevel) {
                be.level_ += SPEED;
            } else {
                be.level_ -= SPEED;
            }
        }

        // Original: the signal is read from the back of the device.
        Direction dir = be.getOrientation();
        boolean redstone = level.hasSignal(pos.relative(dir), dir);

        if (redstone && !be.wasRedstone) be.setTarget(1D);
        if (!redstone && be.wasRedstone) be.setTarget(0D);
        be.wasRedstone = redstone;

        be.setChanged();
        be.sendUpdateToClient();
    }

    // ── Redstone-over-Radio ──

    /** 1:1 aus {@code TileEntityPileControl.getFunctionInfo}. */
    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_FUNCTION + "setrods" + NAME_SEPARATOR + "percent",
                PREFIX_FUNCTION + "extendrods" + NAME_SEPARATOR + "percent"
        };
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        if ((PREFIX_FUNCTION + "setrods").equals(name) && params.length > 0) {
            int percent = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], 0, 100);
            setTarget(percent / 100D);
            return null;
        }

        if ((PREFIX_FUNCTION + "extendrods").equals(name) && params.length > 0) {
            int percent = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], -100, 100);
            setTarget(Math.max(0D, Math.min(1D, targetLevel + percent / 100D)));
            return null;
        }

        return null;
    }

    /** Original deserialize: if the sync value changes, it catches up over two ticks. */
    @Override
    protected void applyClientUpdate(CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider registries) {
        double lastSync = this.level_;
        super.applyClientUpdate(tag, registries);
        if (this.level_ != lastSync) this.turnProgress = 2;
    }
    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putDouble("level", level_);
        tag.putDouble("targetLevel", targetLevel);
        tag.putBoolean("wasRedstone", wasRedstone);
        tag.putInt("chanNum", chanNum);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        level_ = tag.getDouble("level");
        targetLevel = tag.getDouble("targetLevel");
        wasRedstone = tag.getBoolean("wasRedstone");
        chanNum = tag.getInt("chanNum");
    }
}
