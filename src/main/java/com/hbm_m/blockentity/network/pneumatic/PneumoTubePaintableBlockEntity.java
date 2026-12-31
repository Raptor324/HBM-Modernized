package com.hbm_m.blockentity.network.pneumatic;

import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code PneumoTubePaintableBlock.TileEntityPneumoTubePaintable} (1.7.10).
 *
 * <p>An ordinary tube that can be disguised behind any block. This is
 * no mere gimmick: a storage facility consists of dozens of meters of pipe, which can thus
 * disappear cleanly into walls and floors instead of running through the room as a silver mesh.</p>
 *
 * <p>Applied by right-clicking; the disguise is removed again with the hand drill.</p>
 */
public class PneumoTubePaintableBlockEntity extends PneumoTubeBlockEntity {

    /** Original: {@code Block block} together with {@code meta} - here the full block state. */
    @Nullable
    private BlockState camo;

    public PneumoTubePaintableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PNEUMO_TUBE_PAINTABLE_BE.get(), pos, state);
    }

    @Nullable
    public BlockState getCamo() {
        return camo;
    }

    /** Original: metadata - 1 hides the side indicator overlay. */
    private boolean markingsHidden = false;

    public boolean areMarkingsHidden() { return markingsHidden; }

    public void setMarkingsHidden(boolean hidden) {
        this.markingsHidden = hidden;
        setChanged();
        if (level != null && !level.isClientSide() && !isRemoved()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
        }
    }

    public void setCamo(@Nullable BlockState camo) {
        this.camo = camo;
        setChanged();
        if (level != null && !level.isClientSide() && !isRemoved()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void writeNbtData(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        if (camo != null) tag.put("camo", NbtUtils.writeBlockState(camo));
        tag.putBoolean("markingsHidden", markingsHidden);
    }

    @Override
    protected void readNbtData(CompoundTag tag, HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);

        markingsHidden = tag.getBoolean("markingsHidden");

        camo = null;
        if (!tag.contains("camo")) return;

        HolderLookup.Provider access = registries;
        if (access == null && level != null) access = level.registryAccess();
        if (access != null) {
            camo = NbtUtils.readBlockState(access.lookupOrThrow(Registries.BLOCK), tag.getCompound("camo"));
        }
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.pneumatic_tube_paintable");
    }
}
