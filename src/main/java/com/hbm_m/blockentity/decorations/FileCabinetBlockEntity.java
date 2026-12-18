package com.hbm_m.blockentity.decorations;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.tile.ILockableTile;
import com.hbm_m.api.tile.LockState;
import com.hbm_m.blockentity.BaseHbmBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.FileCabinetMenu;
import com.hbm_m.platform.ModItemStackHandler;
import com.hbm_m.sound.HbmSoundsNT;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import com.hbm_m.platform.BlockHooks;

/**
 * 1:1 {@code TileEntityFileCabinet}: 8 Faecher, abschliessbar ({@link LockState}), keine Automatisierung. Wer die
 * Schublade offen hat, zaehlt als Benutzer; die untere Schublade faehrt sofort, die obere nach 10 Ticks heraus
 * (Klang wie im Original), Zustand geht jeden Tick an Spieler im Umkreis 25.
 */
public class FileCabinetBlockEntity extends BaseHbmBlockEntity implements MenuProvider, ILockableTile {

    public final ModItemStackHandler items = new ModItemStackHandler(8) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    public final LockState lockState = new LockState();

    private int timer = 0;
    private int playersUsing = 0;
    public float lowerExtent = 0;
    public float prevLowerExtent = 0;
    public float upperExtent = 0;
    public float prevUpperExtent = 0;

    @Nullable
    private net.minecraft.resources.ResourceLocation lootTable;
    private long lootTableSeed;

    public FileCabinetBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FILE_CABINET.get(), pos, state);
    }

    public void startOpen() { if (level != null && !level.isClientSide) playersUsing++; }
    public void stopOpen() { if (level != null && !level.isClientSide) playersUsing--; }

    public static void tick(Level world, BlockPos pos, BlockState state, FileCabinetBlockEntity te) {
        if (!world.isClientSide) {
            if (te.playersUsing > 0) {
                if (te.timer < 10) te.timer++;

                // E11 (Fork, nur mit Space-Addon): eine Soyuz-Rakete im geoeffneten Aktenschrank sprengt ihn
                if (com.hbm_m.api.space.SpaceApi.forkActive()) {
                    for (int i = 0; i < te.items.getSlots(); i++) {
                        if (te.items.getStackInSlot(i).is(com.hbm_m.item.ModItems.MISSILE_SOYUZ.get())) {
                            double ex = pos.getX() + 0.5, ey = pos.getY() + 0.5, ez = pos.getZ() + 0.5;
                            com.hbm_m.explosion.vanillant.ExplosionVNT xnt = new com.hbm_m.explosion.vanillant.ExplosionVNT(world, ex, ey, ez, 15);
                            xnt.setBlockAllocator(new com.hbm_m.explosion.vanillant.standard.BlockAllocatorStandard(48));
                            xnt.setBlockProcessor(new com.hbm_m.explosion.vanillant.standard.BlockProcessorStandard().setNoDrop()
                                    .withBlockEffect(new com.hbm_m.explosion.vanillant.standard.BlockMutatorDebris(com.hbm_m.block.ModBlocks.BLOCK_SLAG.get())));
                            xnt.setEntityProcessor(new com.hbm_m.explosion.vanillant.standard.EntityProcessorCross(7.5D).withRangeMod(3));
                            xnt.setPlayerProcessor(new com.hbm_m.explosion.vanillant.standard.PlayerProcessorStandard());
                            xnt.explode();

                            com.hbm_m.particle.helper.ExplosionCreator.composeEffect((ServerLevel) world, ex, ey, ez, 15, 5F, 1F, 45F, 10, 16, 50, 1F, 3F, -2F, 200);
                        }
                    }
                }
            } else {
                te.timer = 0;
            }
            te.networkPackNT((ServerLevel) world, 25);
        } else {
            te.prevLowerExtent = te.lowerExtent;
            te.prevUpperExtent = te.upperExtent;
        }

        float openSpeed = te.playersUsing > 0 ? 1F / 16F : 1F / 25F;
        float maxExtent = 0.8F;

        if (te.playersUsing > 0) {
            if (te.lowerExtent == 0F && te.upperExtent == 0F) {
                te.sound(world, "block.crateOpen", 0.8F, 1.0F);
            } else {
                if (te.upperExtent + openSpeed >= maxExtent && te.lowerExtent < maxExtent)
                    te.sound(world, "block.crateOpen", 0.5F, world.random.nextFloat() * 0.1F + 0.7F);
                if (te.lowerExtent + openSpeed >= maxExtent && te.lowerExtent < maxExtent)
                    te.sound(world, "block.crateOpen", 0.5F, world.random.nextFloat() * 0.1F + 0.7F);
            }
            te.lowerExtent += openSpeed;
            if (te.timer >= 10) te.upperExtent += openSpeed;
        } else if (te.lowerExtent > 0) {
            if (te.upperExtent - openSpeed < maxExtent / 2 && te.upperExtent >= maxExtent / 2 && te.upperExtent != te.lowerExtent)
                te.sound(world, "block.crateClose", 0.8F, 1.0F);
            if (te.lowerExtent - openSpeed < maxExtent / 2 && te.lowerExtent >= maxExtent / 2)
                te.sound(world, "block.crateClose", 0.8F, 1.0F);
            te.upperExtent -= openSpeed;
            te.lowerExtent -= openSpeed;
        }

        te.lowerExtent = Mth.clamp(te.lowerExtent, 0F, maxExtent);
        te.upperExtent = Mth.clamp(te.upperExtent, 0F, maxExtent);
    }

    /** {@code worldObj.playSoundEffect}: nur der Server spielt ab. */
    private void sound(Level world, String key, float volume, float pitch) {
        if (!world.isClientSide) {
            world.playSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, HbmSoundsNT.get(key), SoundSource.BLOCKS, volume, pitch);
        }
    }

    private void networkPackNT(ServerLevel server, int range) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("timer", timer);
        tag.putInt("playersUsing", playersUsing);
        lockState.writePublic(tag);
        ClientboundBlockEntityDataPacket packet = com.hbm_m.platform.BlockHooks.dataPacket(this, tag);
        for (var player : server.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false)) {
            if (player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= (double) range * range)
                player.connection.send(packet);
        }
    }

    @Override
    protected void applyClientUpdate(@NotNull CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider registries) {
        if (tag.contains("timer")) {
            timer = tag.getInt("timer");
            playersUsing = tag.getInt("playersUsing");
            lockState.read(tag);
        } else {
            readNbtData(tag, null);
        }
    }

    @Override
    protected void writeClientSyncTag(@NotNull CompoundTag nbt, @Nullable HolderLookup.Provider registries) {
        lockState.writePublic(nbt);
    }

    @Override
    protected void writeNbtData(@NotNull CompoundTag nbt, @Nullable HolderLookup.Provider registries) {
        if (this.lootTable != null) {
            nbt.putString("LootTable", this.lootTable.toString());
            if (this.lootTableSeed != 0L) {
                nbt.putLong("LootTableSeed", this.lootTableSeed);
            }
        }
        nbt.put("items", items.serialize( com.hbm_m.platform.BlockHooks.registriesOr(registries, this)));
        lockState.write(nbt);
    }

    @Override
    protected void readNbtData(@NotNull CompoundTag nbt, @Nullable HolderLookup.Provider registries) {
        if (nbt.contains("LootTable", 8)) {
            this.lootTable = net.minecraft.resources.ResourceLocation.parse(nbt.getString("LootTable"));
            this.lootTableSeed = nbt.getLong("LootTableSeed");
        }
        if (nbt.contains("items")) items.deserialize(nbt.getCompound("items"), com.hbm_m.platform.BlockHooks.registriesOr(registries, this));
        lockState.read(nbt);
    }

    public void unpackLootTable(@Nullable Player player) {
        if (this.lootTable == null) {
            return;
        }
        if (this.level == null || this.level.isClientSide() || !(this.level instanceof ServerLevel serverLevel)) {
            return;
        }
        //? if < 1.21.1 {
        net.minecraft.world.level.storage.loot.LootTable table = serverLevel.getServer().getLootData().getLootTable(this.lootTable);
        //?} else {
        /*net.minecraft.world.level.storage.loot.LootTable table = serverLevel.getServer().reloadableRegistries().getLootTable(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, this.lootTable));
        *///?}
        if (table == net.minecraft.world.level.storage.loot.LootTable.EMPTY) {
            this.lootTable = null;
            return;
        }
        net.minecraft.world.level.storage.loot.LootParams params = new net.minecraft.world.level.storage.loot.LootParams.Builder(serverLevel)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        net.minecraft.world.phys.Vec3.atCenterOf(this.worldPosition))
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, player)
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        net.minecraft.world.SimpleContainer temp = new net.minecraft.world.SimpleContainer(this.items.getSlots());
        table.fill(temp, params, this.lootTableSeed);
        for (int i = 0; i < temp.getContainerSize() && i < items.getSlots(); i++) {
            net.minecraft.world.item.ItemStack stack = temp.getItem(i);
            if (!stack.isEmpty()) {
                items.setStackInSlot(i, stack.copy());
            }
        }
        this.lootTable = null;
        this.setChanged();
    }

    public boolean canAccess(Player player) {
        return lockState.canAccess(level, player);
    }

    // ---- ILockableTile ----
    @Override public com.hbm_m.api.tile.LockState getLockState() { return lockState; }
    @Override public boolean isLocked() { return lockState.isLocked; }
    @Override public void lock() { lockState.lock(this); setChanged(); }
    @Override public void unlock() { lockState.isLocked = false; setChanged(); }
    @Override public void setPins(int pins) { lockState.lock = pins; setChanged(); }
    @Override public int getPins() { return lockState.lock; }
    @Override public void setMod(double mod) { lockState.lockMod = mod; setChanged(); }
    @Override public double getMod() { return lockState.lockMod; }
    @Override public boolean isCheesable() { return lockState.cheesable; }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.hbm_m.file_cabinet");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new FileCabinetMenu(containerId, inv, this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1,
                worldPosition.getX() + 1, worldPosition.getY() + 1, worldPosition.getZ() + 1);
    }
}
