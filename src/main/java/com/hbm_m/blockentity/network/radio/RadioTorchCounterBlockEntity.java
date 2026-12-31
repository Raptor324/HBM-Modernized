package com.hbm_m.blockentity.network.radio;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.item.ItemHandlerAccess;
import com.hbm_m.block.machines.radio.RadioTorchBaseBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.filter.ModulePatternMatcher;
import com.hbm_m.inventory.menu.radio.RadioTorchCounterMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Port of {@code TileEntityRadioTorchCounter} (1.7.10 Original) - 3 independent filter-pattern
 * slots, each with its own channel: counts matching items in the backing block's inventory and
 * broadcasts the count whenever it changes (or every tick if polling).
 */
public class RadioTorchCounterBlockEntity extends BaseMachineBlockEntity implements IRadioTorchConfigurable {

    public static final int SLOT_COUNT = 3;

    public final String[] channel = new String[SLOT_COUNT];
    public final int[] lastCount = new int[SLOT_COUNT];
    public boolean polling = false;
    private final ModulePatternMatcher matcher = new ModulePatternMatcher(SLOT_COUNT);

    public RadioTorchCounterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RADIO_TORCH_COUNTER_BE.get(), pos, state, SLOT_COUNT, 0L, 0L, 0L);
        java.util.Arrays.fill(channel, "");
    }

    @Override
    public void dropInventoryContents() {
        // Ghost filter slots must never drop real items
    }

    @Override
    public @org.jetbrains.annotations.Nullable Object getItemHandler(@org.jetbrains.annotations.Nullable Direction side) {
        return null;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RadioTorchCounterBlockEntity be) {
        if (level.isClientSide) return;
        RTTYNetwork.tickIfNeeded(level.getGameTime());

        Direction facing = state.hasProperty(RadioTorchBaseBlock.FACING) ? state.getValue(RadioTorchBaseBlock.FACING) : Direction.UP;
        // FACING points into the support block (original: getOrientation(meta).getOpposite())
        BlockPos sourcePos = pos.relative(facing);
        BlockEntity sourceBe = level.getBlockEntity(sourcePos);
        if (sourceBe == null) return;

        var handler = ItemHandlerAccess.getItemHandler(level, sourcePos, facing.getOpposite());
        if (handler == null) return;

        for (int i = 0; i < SLOT_COUNT; i++) {
            if (be.channel[i] == null || be.channel[i].isEmpty()) continue;
            ItemStack pattern = be.inventory.getStackInSlot(i);
            if (pattern.isEmpty()) continue;

            int count = 0;
            for (int j = 0; j < handler.getSlots(); j++) {
                ItemStack stack = handler.getStackInSlot(j);
                if (!stack.isEmpty() && be.matcher.isValidForFilter(pattern, i, stack)) count += stack.getCount();
            }

            if (be.polling || be.lastCount[i] != count) {
                RTTYNetwork.broadcast(level, be.channel[i], String.valueOf(count));
            }
            // Original networkPackNT: the count is sent to the client (look-at overlay "Signal n")
            if (be.lastCount[i] != count) level.sendBlockUpdated(pos, state, state, 2);
            be.lastCount[i] = count;
        }
    }

    public ModulePatternMatcher getMatcher() { return matcher; }

    public void setFilterSlot(int index, ItemStack stack) {
        inventory.setStackInSlot(index, stack);
        matcher.initPattern(index, stack);
        setChanged();
    }

    public void nextFilterMode(int index) {
        matcher.nextMode(index, inventory.getStackInSlot(index));
        setChanged();
    }

    @Override
    public void receiveControl(CompoundTag data) {
        if (data.contains("polling")) polling = data.getBoolean("polling");
        for (int i = 0; i < SLOT_COUNT; i++) if (data.contains("channel" + i)) channel[i] = data.getString("channel" + i);
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void writeNbtData(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putBoolean("polling", polling);
        for (int i = 0; i < SLOT_COUNT; i++) {
            tag.putString("channel" + i, channel[i]);
            tag.putInt("lastCount" + i, lastCount[i]);
        }
        matcher.writeToNBT(tag);
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        polling = tag.getBoolean("polling");
        for (int i = 0; i < SLOT_COUNT; i++) {
            channel[i] = tag.contains("channel" + i) ? tag.getString("channel" + i) : "";
            lastCount[i] = tag.getInt("lastCount" + i);
        }
        matcher.readFromNBT(tag);
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.radio_torch_counter");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return RadioTorchCounterMenu.create(id, inventory, this);
    }
}
