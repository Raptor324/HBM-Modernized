package com.hbm_m.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.decorations.BrdmWreckBlock;
import com.hbm_m.block.generic.RedBarrelBlock;
import com.hbm_m.block.machines.BarrelTankBlock;
import com.hbm_m.block.machines.RefuelerBlock;
import com.hbm_m.blockentity.crates.BaseCrateBlockEntity;
import com.hbm_m.blockentity.decorations.FileCabinetBlockEntity;
import com.hbm_m.blockentity.machines.BarrelIronBlockEntity;
import com.hbm_m.blockentity.network.PaintableDuctBlockEntity;
import com.hbm_m.compat.sbw.Brdm2Skin;
import com.hbm_m.compat.sbw.SbwCompat;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ItemKeyPin;
import com.hbm_m.item.ModItems;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.ModItemStackHandler;
import com.mojang.serialization.Codec;
//? if >= 1.21.1 {
/*import com.mojang.serialization.MapCodec;
*///?}

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/**
 * Structure processor for {@code hbm_m:recon_outpost_k14}:
 * <ul>
 *   <li>Forces the gray skin on the garage {@code hbm_m:secure_access_door}.</li>
 *   <li>Deterministically rolls the garage vehicle outcome per structure instance
 *       (SBW loaded: 30% parked BRDM-2, 50% BRDM-2 Wreck, 20% empty;
 *        SBW absent: 50% BRDM-2 Wreck, 50% empty).</li>
 *   <li>Assigns the garage chest loot table at {@code [12, 4, 11]} so the flare gun +
 *       a 70% chance of a green signal flare apply only to the non-BRDM outcomes.</li>
 *   <li>Defers entity/multiblock placement to the server tick once chunks are FULL.</li>
 * </ul>
 */
public class ReconOutpostProcessor extends StructureProcessor {

    //? if < 1.21.1 {
    public static final Codec<ReconOutpostProcessor> CODEC = Codec.unit(ReconOutpostProcessor::new);
    //?} else {
    /*public static final MapCodec<ReconOutpostProcessor> CODEC = MapCodec.unit(ReconOutpostProcessor::new);
    *///?}

    private static final BlockPos VEHICLE_ANCHOR_LOCAL = new BlockPos(9, 3, 11);
    private static final BlockPos GARAGE_CHEST_LOCAL = new BlockPos(12, 4, 11);

    // Wall-mounted refueling assembly on the east garage wall, offsets relative to VEHICLE_ANCHOR_LOCAL (9, 3, 11):
    //   (13, 4, 14) Refueler facing WEST (flush on wall x=14, back port at EAST -> (14, 4, 14))
    //   (14, 4, 14) Paintable Fluid Duct (DIESEL, disguised as brick_concrete wall)
    //   (14, 3, 14) Paintable Fluid Duct (DIESEL, disguised as reinforced_stone wall)
    //   (13, 3, 14) Iron Barrel (DIESEL, empty, mode=2 output, touching (14, 3, 14))
    //   ( 5, 3, 15) Red Explosive Barrel (10,000 mB diesel source, placed across the garage)
    private static final BlockPos REFUELER_OFFSET = new BlockPos(4, 1, 3);
    private static final BlockPos UPPER_DUCT_OFFSET = new BlockPos(5, 1, 3);
    private static final BlockPos LOWER_DUCT_OFFSET = new BlockPos(5, 0, 3);
    private static final BlockPos IRON_BARREL_OFFSET = new BlockPos(4, 0, 3);
    private static final BlockPos RED_BARREL_OFFSET = new BlockPos(-4, 0, 4);

    private static final BlockPos[] KEY_CONTAINER_CANDIDATES = new BlockPos[] {
            new BlockPos(17, 3, 16), new BlockPos(22, 3, 16),
            new BlockPos(18, 12, 17), new BlockPos(23, 12, 15), new BlockPos(23, 13, 15),
            new BlockPos(22, 17, 12)
    };

    private static final ResourceLocation LOOT_GARAGE_FLARE =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "chests/recon_outpost_garage_flare");
    private static final ResourceLocation LOOT_GARAGE_NO_FLARE =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "chests/recon_outpost_garage_no_flare");

    private static final Map<ResourceKey<Level>, Map<BlockPos, PendingSpawn>> PENDING = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Set<BlockPos>> SPAWNED = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, PendingKey>> PENDING_KEYS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Set<BlockPos>> KEY_PLACED = new ConcurrentHashMap<>();
    private static final int MAX_ATTEMPTS = 200;

    private enum Outcome {
        BRDM,
        WRECK,
        NONE
    }

    private record PendingSpawn(BlockPos pos, Rotation rotation, Outcome outcome, int wreckSkin, boolean spawnRefuelStation, int attempts) {}

    private record PendingKey(BlockPos pos, int pin, int attempts) {}

    public static void onLevelUnload(Level level) {
        PENDING.remove(level.dimension());
        SPAWNED.remove(level.dimension());
        PENDING_KEYS.remove(level.dimension());
        KEY_PLACED.remove(level.dimension());
    }

    public static void onServerStop() {
        PENDING.clear();
        SPAWNED.clear();
        PENDING_KEYS.clear();
        KEY_PLACED.clear();
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModWorldGen.RECON_OUTPOST_PROCESSOR.get();
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(
            LevelReader level,
            BlockPos pos1,
            BlockPos pos2,
            StructureTemplate.StructureBlockInfo info1,
            StructureTemplate.StructureBlockInfo info2,
            StructurePlaceSettings settings) {

        long worldSeed = level instanceof ServerLevelAccessor sla ? sla.getLevel().getSeed() : 0L;
        ResourceKey<Level> dim = level instanceof ServerLevelAccessor sla ? sla.getLevel().dimension() : Level.OVERWORLD;

        if (info2.state().is(ModBlocks.SECURE_ACCESS_DOOR.get()) && info2.nbt() != null) {
            CompoundTag copy = info2.nbt().copy();
            copy.putString("modelType", "modern");
            copy.putString("skin", "gray");
            if (isDoorLocked(worldSeed, pos1)) {
                copy.putInt("lock", doorPinFor(worldSeed, pos1));
                copy.putBoolean("isLocked", true);
                copy.putBoolean("cheesable", true);
                copy.putDouble("lockMod", 0.1D);
            }
            return new StructureTemplate.StructureBlockInfo(info2.pos(), info2.state(), copy);
        }

        BoundingBox box = settings.getBoundingBox();
        boolean inChunk = (box == null || box.isInside(info2.pos()));

        if (inChunk && isDoorLocked(worldSeed, pos1) && info1.pos().equals(keyContainerFor(worldSeed, pos1))) {
            BlockPos worldPos = info2.pos().immutable();
            Set<BlockPos> placedSet = KEY_PLACED.get(dim);
            if (placedSet == null || !placedSet.contains(worldPos)) {
                PENDING_KEYS.computeIfAbsent(dim, k -> new ConcurrentHashMap<>())
                        .putIfAbsent(worldPos, new PendingKey(worldPos, doorPinFor(worldSeed, pos1), 0));
            }
        }

        if (info1.pos().equals(GARAGE_CHEST_LOCAL) && info2.state().is(Blocks.CHEST) && info2.nbt() != null) {
            Outcome outcome = outcomeFor(worldSeed, pos1);
            ResourceLocation table = (outcome == Outcome.BRDM) ? LOOT_GARAGE_NO_FLARE : LOOT_GARAGE_FLARE;
            CompoundTag copy = info2.nbt().copy();
            copy.putString("LootTable", table.toString());
            copy.putLong("LootTableSeed", seedFor(info2.pos()));
            return new StructureTemplate.StructureBlockInfo(info2.pos(), info2.state(), copy);
        }

        if (inChunk && info1.pos().equals(VEHICLE_ANCHOR_LOCAL)) {
            Outcome outcome = outcomeFor(worldSeed, pos1);
            boolean spawnRefuelStation = (outcome == Outcome.BRDM) || shouldSpawnRefuelStation(worldSeed, pos1);
            if (outcome != Outcome.NONE || spawnRefuelStation) {
                BlockPos worldPos = info2.pos().immutable();
                Set<BlockPos> spawnedSet = SPAWNED.get(dim);
                if (spawnedSet == null || !spawnedSet.contains(worldPos)) {
                    PENDING.computeIfAbsent(dim, k -> new ConcurrentHashMap<>())
                            .putIfAbsent(worldPos, new PendingSpawn(
                                    worldPos,
                                    settings.getRotation(),
                                    outcome,
                                    wreckSkinFor(worldSeed, pos1),
                                    spawnRefuelStation,
                                    0));
                }
            }
        }

        return info2;
    }

    public static void tickIfReady(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            tick(level);
        }
    }

    private static void tick(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        Map<BlockPos, PendingSpawn> queue = PENDING.get(dim);
        if (queue != null && !queue.isEmpty()) {
            Set<BlockPos> spawnedSet = SPAWNED.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet());
            List<BlockPos> keys = new ArrayList<>(queue.keySet());
            for (BlockPos pos : keys) {
                PendingSpawn entry = queue.remove(pos);
                if (entry == null || spawnedSet.contains(pos)) {
                    continue;
                }
                if (!areGarageChunksLoaded(level, pos)) {
                    if (entry.attempts() < MAX_ATTEMPTS) {
                        queue.putIfAbsent(pos, new PendingSpawn(pos, entry.rotation(), entry.outcome(), entry.wreckSkin(), entry.spawnRefuelStation(), entry.attempts() + 1));
                    }
                    continue;
                }
                if (!spawnedSet.add(pos)) {
                    continue;
                }
                if (entry.spawnRefuelStation()) {
                    placeRefuelStation(level, pos, entry.rotation());
                }
                if (entry.outcome() == Outcome.WRECK) {
                    if (level.getBlockState(pos).isAir()) {
                        Direction facing = entry.rotation().rotate(Direction.NORTH);
                        BlockState state = ModBlocks.BRDM_WRECK.get().defaultBlockState()
                                .setValue(BrdmWreckBlock.FACING, facing)
                                .setValue(BrdmWreckBlock.SKIN, entry.wreckSkin());
                        level.setBlock(pos, state, 3);
                    }
                } else if (entry.outcome() == Outcome.BRDM && SbwCompat.isLoaded()) {
                    boolean alreadySpawned = !level.getEntitiesOfClass(
                            Entity.class, new AABB(pos).inflate(6.0), SbwCompat::isBrdmEntity).isEmpty();
                    if (!alreadySpawned) {
                        Brdm2Skin skin = SbwCompat.selectBrdmSkin(level, pos);
                        float yaw = entry.rotation().rotate(Direction.SOUTH).toYRot();
                        SbwCompat.spawnParkedBrdm(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, skin.ordinal());
                    }
                }
            }
        }

        Map<BlockPos, PendingKey> keyQueue = PENDING_KEYS.get(dim);
        if (keyQueue != null && !keyQueue.isEmpty()) {
            Set<BlockPos> placedSet = KEY_PLACED.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet());
            List<BlockPos> keys = new ArrayList<>(keyQueue.keySet());
            for (BlockPos pos : keys) {
                PendingKey keyEntry = keyQueue.remove(pos);
                if (keyEntry == null || placedSet.contains(pos)) {
                    continue;
                }
                if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
                    if (keyEntry.attempts() < MAX_ATTEMPTS) {
                        keyQueue.putIfAbsent(pos, new PendingKey(pos, keyEntry.pin(), keyEntry.attempts() + 1));
                    }
                    continue;
                }
                if (!placedSet.add(pos)) {
                    continue;
                }
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof BaseCrateBlockEntity crate) {
                    crate.unpackLootTable(null);
                    insertKeyIntoHandler(crate.getItemHandler(), keyEntry.pin(), level.random);
                    crate.setChanged();
                } else if (be instanceof FileCabinetBlockEntity cabinet) {
                    cabinet.unpackLootTable(null);
                    insertKeyIntoHandler(cabinet.items, keyEntry.pin(), level.random);
                    cabinet.setChanged();
                }
            }
        }
    }

    private static void insertKeyIntoHandler(ModItemStackHandler handler, int pin, RandomSource random) {
        int slots = handler.getSlots();
        if (slots <= 0) {
            return;
        }
        List<Integer> emptySlots = new ArrayList<>();
        for (int i = 0; i < slots; i++) {
            ItemStack existing = handler.getStackInSlot(i);
            if (existing.is(ModItems.KEY.get()) && ItemKeyPin.getPins(existing) == pin) {
                return;
            }
            if (existing.isEmpty()) {
                emptySlots.add(i);
            }
        }
        int targetSlot = emptySlots.isEmpty() ? 0 : emptySlots.get(random.nextInt(emptySlots.size()));
        ItemStack key = new ItemStack(ModItems.KEY.get());
        ItemKeyPin.setPins(key, pin);
        handler.setStackInSlot(targetSlot, key);
    }

    private static boolean isDoorLocked(long worldSeed, BlockPos structureOrigin) {
        long h = mix64(worldSeed ^ BlockPos.asLong(structureOrigin.getX(), structureOrigin.getY(), structureOrigin.getZ()) ^ 0x4C4F434B444F4F52L);
        double r = (h >>> 11) * 0x1.0p-53;
        return r < 0.70;
    }

    private static int doorPinFor(long worldSeed, BlockPos structureOrigin) {
        long h = mix64(worldSeed ^ BlockPos.asLong(structureOrigin.getX(), structureOrigin.getY(), structureOrigin.getZ()) ^ 0x50494E434F444521L);
        return 1000 + (int) Math.floorMod(h, 9000L);
    }

    private static BlockPos keyContainerFor(long worldSeed, BlockPos structureOrigin) {
        long h = mix64(worldSeed ^ BlockPos.asLong(structureOrigin.getX(), structureOrigin.getY(), structureOrigin.getZ()) ^ 0x4B4559434F4E5431L);
        return KEY_CONTAINER_CANDIDATES[(int) Math.floorMod(h, (long) KEY_CONTAINER_CANDIDATES.length)];
    }

    private static void placeRefuelStation(ServerLevel level, BlockPos anchor, Rotation rotation) {
        Direction wallFacing = rotation.rotate(Direction.WEST);
        BlockPos refuelerPos = anchor.offset(REFUELER_OFFSET.rotate(rotation));
        BlockPos upperDuctPos = anchor.offset(UPPER_DUCT_OFFSET.rotate(rotation));
        BlockPos lowerDuctPos = anchor.offset(LOWER_DUCT_OFFSET.rotate(rotation));
        BlockPos ironBarrelPos = anchor.offset(IRON_BARREL_OFFSET.rotate(rotation));
        BlockPos redBarrelPos = anchor.offset(RED_BARREL_OFFSET.rotate(rotation));

        BlockState upperCamo = level.getBlockState(upperDuctPos);
        BlockState lowerCamo = level.getBlockState(lowerDuctPos);

        level.removeBlockEntity(refuelerPos);
        level.setBlock(refuelerPos, ModBlocks.REFUELER.get().defaultBlockState()
                .setValue(RefuelerBlock.FACING, wallFacing), 3);

        placePaintedDieselDuct(level, upperDuctPos, upperCamo);
        placePaintedDieselDuct(level, lowerDuctPos, lowerCamo);

        level.removeBlockEntity(ironBarrelPos);
        BlockState ironBarrelState = ModBlocks.BARREL_IRON.get().defaultBlockState()
                .setValue(BarrelTankBlock.FACING, wallFacing);
        level.setBlock(ironBarrelPos, ironBarrelState, 3);
        if (level.getBlockEntity(ironBarrelPos) instanceof BarrelIronBlockEntity barrel) {
            barrel.getFluidTank().setTankType(ModFluids.DIESEL.getSource());
            barrel.setMode((short) 2);
            barrel.setChanged();
            level.sendBlockUpdated(ironBarrelPos, ironBarrelState, ironBarrelState, 3);
        }

        level.removeBlockEntity(redBarrelPos);
        level.setBlock(redBarrelPos, ModBlocks.BARREL_RED.get().defaultBlockState()
                .setValue(RedBarrelBlock.FACING, wallFacing), 3);
    }

    private static void placePaintedDieselDuct(ServerLevel level, BlockPos pos, BlockState camo) {
        BlockState fallbackCamo = ModBlocks.BRICK_CONCRETE.get().defaultBlockState();
        BlockState effectiveCamo = (!camo.isAir() && !camo.is(ModBlocks.FLUID_DUCT_PAINTABLE.get())) ? camo : fallbackCamo;
        level.removeBlockEntity(pos);
        level.setBlock(pos, ModBlocks.FLUID_DUCT_PAINTABLE.get().defaultBlockState(), 3);
        if (level.getBlockEntity(pos) instanceof PaintableDuctBlockEntity duct) {
            duct.setCamo(effectiveCamo);
            duct.setFluidType(ModFluids.DIESEL.getSource());
        }
    }

    private static boolean shouldSpawnRefuelStation(long worldSeed, BlockPos structureOrigin) {
        long h = mix64(worldSeed ^ BlockPos.asLong(structureOrigin.getX(), structureOrigin.getY(), structureOrigin.getZ()) ^ 0x52454655454C4552L);
        return (h & 1L) == 0L;
    }

    private static boolean areGarageChunksLoaded(ServerLevel level, BlockPos pos) {
        int minCx = (pos.getX() - 5) >> 4;
        int maxCx = (pos.getX() + 5) >> 4;
        int minCz = (pos.getZ() - 5) >> 4;
        int maxCz = (pos.getZ() + 5) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Outcome outcomeFor(long worldSeed, BlockPos structureOrigin) {
        long h = mix64(worldSeed ^ BlockPos.asLong(structureOrigin.getX(), structureOrigin.getY(), structureOrigin.getZ()) ^ 0x5245434F4E4B3134L);
        double r = (h >>> 11) * 0x1.0p-53;
        if (SbwCompat.isLoaded()) {
            if (r < 0.30) {
                return Outcome.BRDM;
            }
            if (r < 0.80) {
                return Outcome.WRECK;
            }
            return Outcome.NONE;
        }
        return r < 0.50 ? Outcome.WRECK : Outcome.NONE;
    }

    private static int wreckSkinFor(long worldSeed, BlockPos structureOrigin) {
        long h = mix64(worldSeed ^ BlockPos.asLong(structureOrigin.getX(), structureOrigin.getY(), structureOrigin.getZ()) ^ 0x575245434B534B4EL);
        return (int) (h & 1L);
    }

    private static long seedFor(BlockPos pos) {
        return mix64(BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ()) ^ 0x6D6F77206C6F6F74L);
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
