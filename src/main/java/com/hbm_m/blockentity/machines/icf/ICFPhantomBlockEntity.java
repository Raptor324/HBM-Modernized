package com.hbm_m.blockentity.machines.icf;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.icf.ICFLaserPart;
import com.hbm_m.blockentity.LoadedMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code BlockICF.TileEntityBlockICF} (1.7.10): the placeholder that each laser
 * component turns into upon assembly.
 *
 * <p>It remembers which component it replaced and where the controller is located. Breaking it
 * restores the original component <b>and</b> marks the entire laser as disassembled. Conversely,
 * it dissolves on its own as soon as the controller loses assembly - this way the structure
 * dismantles completely regardless of where it is opened.</p>
 *
 * <p>A placeholder with the {@link ICFLaserPart#PORT} role also acts as the energy input: it
 * forwards power, capacity, and transfer rate unchanged to the controller.</p>
 */
public class ICFPhantomBlockEntity extends LoadedMachineBlockEntity implements com.hbm_m.interfaces.IRelocatable {

    @Nullable
    private ICFLaserPart part;
    @Nullable
    private BlockPos corePos;

    @Nullable
    private ICFControllerBlockEntity cachedCore;

    public ICFPhantomBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ICF_PHANTOM_BE.get(), pos, state);
    }

    public void setup(ICFLaserPart part, BlockPos corePos) {
        this.part = part;
        this.corePos = corePos.immutable();
        setChanged();
    }

    @Nullable public ICFLaserPart getPart() { return part; }


    @Override
    public void relocate(java.util.function.UnaryOperator<BlockPos> transform) {
        if (corePos != null) corePos = transform.apply(corePos).immutable();
        cachedCore = null;
    }
    @Nullable public BlockPos getCorePos()  { return corePos; }

    public boolean isPort() {
        return part == ICFLaserPart.PORT;
    }

    /**
     * Original: check every twenty ticks whether the controller is still present and still
     * assembled - otherwise this placeholder reverts to its component.
     */
    public static void tick(Level level, BlockPos pos, BlockState state, ICFPhantomBlockEntity be) {
        if (level.isClientSide() || be.part == null || be.corePos == null) return;
        if (level.getGameTime() % 20 != 0) return;

        ICFControllerBlockEntity controller = be.getCore(level);

        if (controller != null) {
            if (!controller.isAssembled()) be.revert(level, pos);
        } else if (level.isLoaded(be.corePos)) {
            be.revert(level, pos);
        }
    }

    /** Original: {@code breakBlock} - restore the remembered component and disassemble the laser. */
    public void revert(Level level, BlockPos pos) {
        if (part == null) return;

        ICFLaserPart restored = part;
        BlockPos core = corePos;
        part = null;

        level.setBlock(pos, ModBlocks.icfLaserPart(restored).defaultBlockState(), 3);

        if (core != null && level.getBlockEntity(core) instanceof ICFControllerBlockEntity controller) {
            controller.setAssembled(false);
        }
    }

    @Nullable
    public ICFControllerBlockEntity getCore(Level level) {
        if (cachedCore != null && !cachedCore.isRemoved()) return cachedCore;
        if (corePos == null || !level.isLoaded(corePos)) return null;

        BlockEntity be = level.getBlockEntity(corePos);
        if (be instanceof ICFControllerBlockEntity controller) {
            cachedCore = controller;
            return controller;
        }
        return null;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putByte("part", (byte) (part == null ? -1 : part.ordinal()));
        if (corePos != null) {
            tag.putInt("cX", corePos.getX());
            tag.putInt("cY", corePos.getY());
            tag.putInt("cZ", corePos.getZ());
        }
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        int ordinal = tag.getByte("part");
        ICFLaserPart[] values = ICFLaserPart.values();
        part = ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
        corePos = tag.contains("cY") ? new BlockPos(tag.getInt("cX"), tag.getInt("cY"), tag.getInt("cZ")) : null;
        cachedCore = null;
    }
}
