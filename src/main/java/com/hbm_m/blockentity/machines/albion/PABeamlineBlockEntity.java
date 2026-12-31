package com.hbm_m.blockentity.machines.albion;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code TileEntityPABeamline} (1.7.10): the plain beamline.
 *
 * <p>It does nothing except pass the particle three blocks forward - it requires neither power
 * nor coolant. The window ({@link #window}) is purely visual and is set on placement in the
 * original.</p>
 *
 * <p>The beam axis is perpendicular to the block's facing direction.</p>
 * <p><b>It is a multiblock.</b> As in the original, the particle never lands on the core, but
 * on one of its dummy cells; the core is looked up from there. This results in jumps of two
 * to five blocks - and thus the actual size of a ring.</p>
 */
public class PABeamlineBlockEntity extends BaseMachineBlockEntity implements IParticleUser {

    /** Original: {@code addDistance(3)}. */
    private static final int DISTANCE = 3;
    /** Original: the entry cell is one block ahead of the core. */
    private static final int ENTRY_OFFSET = -1;
    /** Original: {@code offset(beamlineDir, 2)} - one block past the rear dummy cell. */
    private static final int EXIT_OFFSET = 2;

    /** Original: {@code window} - whether this segment has a viewing window. */
    private boolean window = false;
    /** Original: {@code didPass} - for the brief flash when a particle passes through. */
    private boolean didPass = false;
    /** Retains {@code didPass} for the next client packet (the packet is built at the end of the tick). */
    private int passSyncTicks = 0;
    /** Original {@code light/prevLight} - client-only, glass glow (RenderPABeamline). */
    public float light;
    public float prevLight;

    public PABeamlineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PA_BEAMLINE_BE.get(), pos, state, 0, 0L, 0L, 0L);
    }

    private Direction beamAxis() {
        return PAOrientation.beamAxis(getBlockState());
    }

    @Override
    public boolean canParticleEnter(Particle particle, Direction dir, int x, int y, int z) {
        // 1:1 port: the entry cell is one block ahead of the core, and the direction must match.
        BlockPos input = worldPosition.relative(beamAxis(), ENTRY_OFFSET);
        return input.getX() == x && input.getY() == y && input.getZ() == z && beamAxis() == dir;
    }

    @Override
    public void onEnter(Particle particle, Direction dir) {
        particle.addDistance(DISTANCE);
        this.didPass = true;
        setChanged();
    }

    @Override
    public BlockPos getExitPos(Particle particle) {
        return worldPosition.relative(beamAxis(), EXIT_OFFSET);
    }

    /** Original updateEntity: client fades the light out, server reports a particle pass. */
    public static void tick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, PABeamlineBlockEntity be) {
        if (level.isClientSide()) {
            be.prevLight = be.light;
            if (be.light > 0) {
                be.light = Math.max(0F, be.light - 0.25F);
                be.markRenderDirty();
            }
            if (be.light > be.prevLight) be.prevLight = be.light;
            return;
        }
        if (be.didPass) {
            be.didPass = false;
            be.passSyncTicks = 2;
            be.sendUpdateToClient();
        } else if (be.passSyncTicks > 0) {
            be.passSyncTicks--;
        }
    }

    /** Original deserialize: {@code if(didPass) light = 2F}. */
    @Override
    protected void applyClientUpdate(CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider registries) {
        super.applyClientUpdate(tag, registries);
        if (tag.getBoolean("didPass")) {
            this.light = 2F;
            markRenderDirty();
        }
    }

    public boolean hasWindow() {
        return window;
    }

    public void setWindow(boolean window) {
        this.window = window;
        setChanged();
        sendUpdateToClient();
    }

    /** Queried and reset by the renderer - just like {@code didPass} in the original. */
    public boolean consumeDidPass() {
        boolean passed = didPass;
        didPass = false;
        return passed;
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putBoolean("window", window);
        if (passSyncTicks > 0) tag.putBoolean("didPass", true);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        window = tag.getBoolean("window");
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.beamline");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return null; // Original: no GUI.
    }

    /** 1:1 TileEntityPABeamline.getRenderBoundingBox (render migration: Raptor's path culls against this box, the old BER always rendered). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1, worldPosition.getX() + 2, worldPosition.getY() + 1, worldPosition.getZ() + 2);
    }
}
