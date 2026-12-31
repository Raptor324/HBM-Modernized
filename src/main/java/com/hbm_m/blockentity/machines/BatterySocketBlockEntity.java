package com.hbm_m.blockentity.machines;

import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.multiblock.PartRole;
import com.hbm_m.block.machines.MachineBatterySocketBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IEnergyModeHolder;
import com.hbm_m.interfaces.IEnergyProvider;
import com.hbm_m.interfaces.IEnergyReceiver;
import com.hbm_m.api.energy.ItemEnergyAccess;
import com.hbm_m.inventory.menu.BatterySocketMenu;
import com.hbm_m.item.fekal_electric.ItemCreativeBattery;
import com.hbm_m.item.fekal_electric.ModBatteryItem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import com.hbm_m.platform.ModItemStackHandler;

import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/**
 * Battery socket: one portable battery slot, modes like machine battery, energy from item capabilities.
 */
@SuppressWarnings("UnstableApiUsage")
public class BatterySocketBlockEntity extends BaseMachineBlockEntity implements IEnergyModeHolder, com.hbm_m.api.energy.PowerBuffer,
        com.hbm_m.interfaces.ICopiable,
        com.hbm_m.api.redstoneoverradio.IRORValueProvider, com.hbm_m.api.redstoneoverradio.IRORInteractive {

    // Phase C: model data on NeoForge as well (same API), otherwise the socket always renders all parts there
    public static final ModelProperty<Boolean> HAS_INSERT = new ModelProperty<>();
    /** Original RenderBatterySocket: a battery_pack shows the "Battery" or "Capacitor" part with its own texture depending on type. */
    public static final ModelProperty<com.hbm_m.item.fekal_electric.ItemBatteryPack.EnumBatteryPack> PACK = new ModelProperty<>();
    /** 1:1 RenderBatterySocket: {@code battery_sc} shows the battery part with {@code battery_sc_tex}. */
    public static final ModelProperty<Boolean> SC = new ModelProperty<>();

    private static final int SLOT_BATTERY = 0;

    // Port numbering: 0 = BOTH (buffer), 1 = INPUT, 2 = OUTPUT, 3 = LOCKED
    // Original defaults (TileEntityBatteryBase): redLow = mode_input (1), redHigh = mode_output (2), priority = LOW
    public int modeOnNoSignal = 1;
    public int modeOnSignal = 2;
    private IEnergyReceiver.Priority priority = IEnergyReceiver.Priority.LOW;

    public long energyDelta = 0;
    private long lastEnergySample = 0;
    private int lastComparator = -1;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> modeOnNoSignal;
                case 1 -> modeOnSignal;
                case 2 -> priority.ordinal();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> modeOnNoSignal = value;
                case 1 -> modeOnSignal = value;
                case 2 -> priority = IEnergyReceiver.Priority.values()[Math.max(0, Math.min(value, IEnergyReceiver.Priority.values().length - 1))];
            }
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public BatterySocketBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BATTERY_SOCKET_BE.get(), pos, state, 1, 0L, 0L, 0L);
    }

    public static boolean isAllowedPortableEnergyStack(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof ItemCreativeBattery) return true;
        if (stack.getItem() instanceof com.hbm_m.api.item.IBatteryItem) return true;
        return isEnergyProviderItem(stack) || isEnergyReceiverItem(stack);
    }

    @Override
    protected Component getDefaultName() { return Component.translatable("container.hbm_m.battery_socket"); }

    // Энергопорты мультиблока: сама батарея (ядро, подписывается базовым классом)
    // плюс все ENERGY_CONNECTOR-фантомы структуры.
    @Override
    protected net.minecraft.core.BlockPos[] getExtraEnergyPorts() {
        if (level == null || level.isClientSide) return new BlockPos[0];
        if (!(getBlockState().getBlock() instanceof MachineBatterySocketBlock controller)) {
            return new BlockPos[0];
        }
        Direction facing = getBlockState().getValue(MachineBatterySocketBlock.FACING);
        var helper = controller.getStructureHelper();
        java.util.List<BlockPos> ports = new java.util.ArrayList<>();
        for (BlockPos local : helper.getStructureMap().keySet()) {
            if (helper.resolvePartRole(local, controller) == PartRole.ENERGY_CONNECTOR) {
                ports.add(helper.getRotatedPos(worldPosition, local, facing));
            }
        }
        return ports.toArray(new BlockPos[0]);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, BatterySocketBlockEntity be) {
        if (level.isClientSide) return;

        be.ensureNetworkInitialized();

        // 1:1 TileEntityBatterySocket: inserted RTG battery fluctuates in output and discharges every 1-3 minutes
        if (be.hasSCLoaded()) {
            if (be.damageTarget == 0) be.pickNewSCTarget();
            be.damageTimer++;
            if (be.damageTimer >= be.damageTarget) be.discharge();
            be.fluctuate();
        }

        long gameTime = level.getGameTime();
        if (gameTime % 10 == 0) {
            long cur = be.getEnergyStoredFromStack();
            be.energyDelta = (cur - be.lastEnergySample) / 10;
            be.lastEnergySample = cur;
            // Заряд меняется сетью в обход onContentsChanged — без периодического
            // sync'а HUD и getUpdatePacket показывают устаревший заряд.
            if (be.energyDelta != 0) {
                be.sendUpdateToClient();
            }
        }

        // Компаратор читает заряд стека, который сам block update не триггерит.
        int comparator = be.getComparatorOutput();
        if (comparator != be.lastComparator) {
            be.lastComparator = comparator;
            for (BlockPos port : be.getPortPos()) {
                level.updateNeighbourForOutputSignal(port, level.getBlockState(port).getBlock());
            }
        }
    }

    public int damageTimer;
    public int damageTarget;
    public double scPowerMult = 1D;

    protected boolean hasSCLoaded() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
        return stack.getItem() instanceof com.hbm_m.item.fekal_electric.ItemBatterySC sc
                && sc.type != com.hbm_m.item.fekal_electric.ItemBatterySC.EnumBatterySC.EMPTY;
    }

    protected void pickNewSCTarget() {
        this.damageTimer = 0;
        this.damageTarget = 1200 + level.random.nextInt(2400); // 1-3 minutes;
        this.setChanged();
    }

    protected void fluctuate() {
        double steppy = 1D / 100D;
        this.scPowerMult += (steppy * (level.random.nextDouble() * 2 - 1));
        this.scPowerMult = net.minecraft.util.Mth.clamp(scPowerMult, 0.1D, 1D);
    }

    /** 1:1 {@code discharge}: SEDNA-Strahl (EntityBulletBeamBase), Renderer RENDER_LIGHTNING_SUB in GunFactoryClient. */
    public static com.hbm_m.item.weapon.sedna.BulletConfig discharge;
    public static java.util.function.BiConsumer<com.hbm_m.entity.projectile.EntityBulletBeamBase, com.hbm_m.util.MovingObjectPosition> BEAM_DISCHARGE_HIT = (beam, mop) -> {

        if (mop.typeOfHit == com.hbm_m.util.MovingObjectPosition.MovingObjectType.BLOCK) {
            beam.level().destroyBlock(mop.getBlockPos(), false); // func_147480_a(x, y, z, false)
            explodeDischarge(beam.level(), mop.hitVec.xCoord, mop.hitVec.yCoord, mop.hitVec.zCoord);
        }

        if (mop.typeOfHit == com.hbm_m.util.MovingObjectPosition.MovingObjectType.ENTITY) {
            explodeDischarge(beam.level(), mop.hitVec.xCoord, mop.hitVec.yCoord, mop.hitVec.zCoord);
        }
    };

    private static boolean configsDone = false;

    /** Original: static block; in the port from GunFactory.init so the config ID matches on both sides. */
    public static void initConfigs() {
        if (configsDone) return;
        configsDone = true;
        discharge = new com.hbm_m.item.weapon.sedna.BulletConfig().setupDamageClass(com.hbm_m.powerarmor.resist.DamageResistanceHandler.DamageClass.ELECTRIC).setBeam().setSpread(0.0F).setLife(3).setThresholdNegation(20F).setArmorPiercing(0.5F).setRenderRotations(false).setDoesPenetrate(true)
                .setOnBeamImpact(BEAM_DISCHARGE_HIT);
    }

    /** 1:1 {@code discharge()}: fires a {@link #discharge} beam dealing 50 damage to every living entity within 15 blocks. */
    protected void discharge() {
        pickNewSCTarget();

        Direction dir = getBlockState().getValue(MachineBatterySocketBlock.FACING);
        Direction rot = dir.getClockWise();

        double x = worldPosition.getX() + 0.5 - dir.getStepX() * 0.5 + rot.getStepX() * 0.5;
        double y = worldPosition.getY() + 1;
        double z = worldPosition.getZ() + 0.5 - dir.getStepZ() * 0.5 + rot.getStepX() * 0.5;

        double range = 15;
        java.util.List<net.minecraft.world.entity.LivingEntity> potentialTargets = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new AABB(x, y, z, x, y, z).inflate(range, range, range));
        java.util.Collections.shuffle(potentialTargets);

        for (net.minecraft.world.entity.LivingEntity target : potentialTargets) {

            com.hbm_m.util.Vec3NT initialDelta = new com.hbm_m.util.Vec3NT(target.getX() - x, target.getY() + target.getBbHeight() / 2 - y, target.getZ() - z);
            if (initialDelta.lengthVector() > range) continue;
            com.hbm_m.entity.projectile.EntityBulletBeamBase sub = new com.hbm_m.entity.projectile.EntityBulletBeamBase(level, discharge, 50F);
            initialDelta.normalizeSelf();
            double dominantAxis = com.hbm_m.util.BobMathUtil.max(Math.abs(initialDelta.xCoord), Math.abs(initialDelta.yCoord), Math.abs(initialDelta.zCoord));
            initialDelta.multiply(1.125D / dominantAxis); // move 1.125 blocks outwards
            sub.setPos(worldPosition.getX() + initialDelta.xCoord, worldPosition.getY() + initialDelta.yCoord, worldPosition.getZ() + initialDelta.zCoord);
            com.hbm_m.util.Vec3NT actualDelta = new com.hbm_m.util.Vec3NT(target.getX() - sub.getX(), target.getY() + target.getBbHeight() / 2 - sub.getY(), target.getZ() - sub.getZ());

            sub.setRotationsFromVector(actualDelta);
            sub.performHitscanExternal(actualDelta.lengthVector());
            level.addFreshEntity(sub);
        }

        explodeDischarge(level, x + level.random.nextGaussian() * 0.5, y + level.random.nextGaussian() * 0.5, z + level.random.nextGaussian() * 0.5);
    }

    public static void explodeDischarge(Level world, double x, double y, double z) {
        com.hbm_m.explosion.vanillant.ExplosionVNT vnt = new com.hbm_m.explosion.vanillant.ExplosionVNT(world, x, y, z, 5F);
        vnt.setEntityProcessor(new com.hbm_m.explosion.vanillant.standard.EntityProcessorCrossSmooth(1, 20).setDamageClass(com.hbm_m.powerarmor.resist.DamageResistanceHandler.DamageClass.ELECTRIC));
        vnt.setPlayerProcessor(new com.hbm_m.explosion.vanillant.standard.PlayerProcessorStandard());
        vnt.setSFX(new com.hbm_m.explosion.vanillant.standard.ExplosionEffectStandard());
        vnt.explode();
        world.playSound(null, x, y, z, com.hbm_m.sound.HbmSoundsNT.get("hbm:entity.ufoBlast"), net.minecraft.sounds.SoundSource.BLOCKS, 5.0F, 0.9F + world.random.nextFloat() * 0.2F);
    }

    /** Backwards-compatible accessor for renderers/menus. */
    public com.hbm_m.platform.ModItemStackHandler getItemHandler() {
        return this.inventory;
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == SLOT_BATTERY && isAllowedPortableEnergyStack(stack);
    }

    @Override
    protected boolean isCriticalSlot(int slot) {
        return slot == SLOT_BATTERY;
    }

    @Override
    public ModelData getModelData() {
        ItemStack inserted = inventory.getStackInSlot(0);
        return ModelData.builder()
                .with(HAS_INSERT, !inserted.isEmpty())
                .with(PACK, inserted.getItem() instanceof com.hbm_m.item.fekal_electric.ItemBatteryPack bp ? bp.pack : null)
                .with(SC, inserted.getItem() instanceof com.hbm_m.item.fekal_electric.ItemBatterySC)
                .build();
    }


    public long getEnergyDelta() {
        return energyDelta;
    }

    /** Вставленная батарея — для HUD прицела (ориг. socket.syncStack). */
    public net.minecraft.world.item.ItemStack getBatteryStack() {
        return inventory.getStackInSlot(SLOT_BATTERY);
    }

    /** All 4 base positions of the 2x2x2 socket (controller + 3 ENERGY_CONNECTOR phantoms). */
    public BlockPos[] getPortPos() {
        BlockPos[] extra = getCachedExtraPorts();
        if (extra.length == 0) {
            return new BlockPos[] { worldPosition };
        }
        BlockPos[] all = new BlockPos[extra.length + 1];
        all[0] = worldPosition;
        System.arraycopy(extra, 0, all, 1, extra.length);
        return all;
    }

    /** 1:1 {@code TileEntityBatterySocket.createNode}: 4 base ports and 8 exterior horizontal connections. */
    @Override
    public com.hbm_m.api.energy.Nodespace.PowerNode createNode(BlockPos pos) {
        BlockPos[] ports = getPortPos();
        java.util.Set<BlockPos> portSet = new java.util.HashSet<>(java.util.Arrays.asList(ports));
        java.util.List<com.hbm_m.api.network.NodeDirPos> conns = new java.util.ArrayList<>(8);
        Direction[] horiz = { Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST };
        for (BlockPos port : ports) {
            for (Direction dir : horiz) {
                BlockPos neighbor = port.relative(dir);
                if (!portSet.contains(neighbor)) {
                    conns.add(new com.hbm_m.api.network.NodeDirPos(neighbor.getX(), neighbor.getY(), neighbor.getZ(), dir));
                }
            }
        }
        return new com.hbm_m.api.energy.Nodespace.PowerNode(com.hbm_m.api.energy.Nodespace.THE_POWER_PROVIDER, ports)
                .setConnections(conns.toArray(new com.hbm_m.api.network.NodeDirPos[0]));
    }

    @Override
    public int getCurrentMode() {
        if (level == null) return modeOnNoSignal;
        for (BlockPos port : getPortPos()) {
            if (com.hbm_m.util.SafeRedstone.hasNeighborSignal(level, port)) {
                return modeOnSignal;
            }
        }
        return modeOnNoSignal;
    }

    private int getMode() {
        return getCurrentMode();
    }

    private Optional<IEnergyProvider> stackProvider() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
        if (stack.isEmpty()) return Optional.empty();
        return com.hbm_m.api.energy.ItemEnergyAccess.getHbmProvider(stack);
    }

    private Optional<IEnergyReceiver> stackReceiver() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
        if (stack.isEmpty()) return Optional.empty();
        return com.hbm_m.api.energy.ItemEnergyAccess.getHbmReceiver(stack);
    }

    /**
     * Чужой FE-предмет (нет HBM-капабилити, но есть loader-FE): слот валидации его
     * пропускает (isEnergyProviderItem/isEnergyReceiverItem), поэтому делегаты
     * обязаны уметь работать и с ним — через конверсионные хелперы ItemEnergyAccess.
     */
    private boolean useForgeFallback() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
        if (stack.isEmpty()) return false;
        return stackProvider().isEmpty() && stackReceiver().isEmpty() && ItemEnergyAccess.hasLoaderEnergy(stack);
    }

    private long getEnergyStoredFromStack() {
        Optional<IEnergyReceiver> r = stackReceiver();
        long result = 0L;
        if (r.isPresent()) result = r.get().getEnergyStored();
        else {
            Optional<IEnergyProvider> p = stackProvider();
            if (p.isPresent()) result = p.get().getEnergyStored();
            else if (useForgeFallback()) result = ItemEnergyAccess.feStoredAsHe(inventory.getStackInSlot(SLOT_BATTERY));
        }
        if (level != null && hasSCLoaded()) result = (long) (result * this.scPowerMult);
        return result;
    }

    private long getMaxEnergyStoredFromStack() {
        Optional<IEnergyReceiver> r = stackReceiver();
        if (r.isPresent()) return Math.max(1L, r.get().getMaxEnergyStored());
        Optional<IEnergyProvider> p = stackProvider();
        if (p.isPresent()) return Math.max(1L, p.get().getMaxEnergyStored());
        if (useForgeFallback()) return ItemEnergyAccess.feMaxAsHe(inventory.getStackInSlot(SLOT_BATTERY));
        return 1L;
    }

    @Override
    public long getEnergyStored() {
        return getEnergyStoredFromStack();
    }
    @Override
    public long getMaxEnergyStored() {
        return getMaxEnergyStoredFromStack();
    }

    @Override
    public void setEnergyStored(long energy) {
        Optional<IEnergyReceiver> rec = stackReceiver();
        if (rec.isPresent()) {
            rec.get().setEnergyStored(energy);
        } else if (stackProvider().isPresent()) {
            stackProvider().get().setEnergyStored(energy);
        } else if (useForgeFallback()) {
            // У FE-предмета нет абсолютного set: долить/снять разницу.
            long cur = getEnergyStoredFromStack();
            if (energy > cur) receiveEnergy(energy - cur, false);
            else if (energy < cur) extractEnergy(cur - energy, false);
        }
        // Энергия пишется прямо в NBT стека в обход инвентаря — без этого заряд
        // теряется при автосейве/краше (onContentsChanged не вызывается).
        setChanged();
    }

    // Скорости, как и приём/отдача, обязаны гейтиться режимом: сеть буферизации
    // заходит через setEnergyStored/extractEnergy в обход canReceive/canExtract.
    @Override
    public long getReceiveSpeed() {
        int mode = getMode();
        if (!(mode == 0 || mode == 1)) return 0L;
        Optional<IEnergyReceiver> r = stackReceiver();
        if (r.isPresent()) return r.get().getReceiveSpeed();
        // FE не раскрывает лимит скорости — полная производительность.
        if (useForgeFallback()) return canReceive() ? getMaxEnergyStored() : 0L;
        return 0L;
    }

    @Override
    public IEnergyReceiver.Priority getPriority() {
        return priority;
    }

    @Override
    public long receiveEnergy(long maxReceive, boolean simulate) {
        if (!canReceive()) return 0;
        Optional<IEnergyReceiver> r = stackReceiver();
        if (r.isPresent()) return r.get().receiveEnergy(maxReceive, simulate);
        if (useForgeFallback()) {
            long moved = ItemEnergyAccess.receiveHeIntoFe(inventory.getStackInSlot(SLOT_BATTERY), maxReceive, simulate);
            if (moved > 0 && !simulate) setChanged();
            return moved;
        }
        return 0L;
    }

    @Override
    public boolean canReceive() {
        int mode = getMode();
        if (!(mode == 0 || mode == 1)) return false;
        Optional<IEnergyReceiver> r = stackReceiver();
        if (r.isPresent()) return r.get().canReceive();
        if (useForgeFallback()) return ItemEnergyAccess.canForgeReceive(inventory.getStackInSlot(SLOT_BATTERY));
        return false;
    }

    @Override
    public long getProvideSpeed() {
        int mode = getMode();
        if (!(mode == 0 || mode == 2)) return 0L;
        Optional<IEnergyProvider> p = stackProvider();
        if (p.isPresent()) return p.get().getProvideSpeed();
        if (useForgeFallback()) return canExtract() ? getMaxEnergyStored() : 0L;
        return 0L;
    }

    @Override
    public long extractEnergy(long maxExtract, boolean simulate) {
        if (!canExtract()) return 0;
        Optional<IEnergyProvider> p = stackProvider();
        if (p.isPresent()) return p.get().extractEnergy(maxExtract, simulate);
        if (useForgeFallback()) {
            long moved = ItemEnergyAccess.extractHeFromFe(inventory.getStackInSlot(SLOT_BATTERY), maxExtract, simulate);
            if (moved > 0 && !simulate) setChanged();
            return moved;
        }
        return 0L;
    }

    @Override
    public boolean canExtract() {
        int mode = getMode();
        if (!(mode == 0 || mode == 2)) return false;
        Optional<IEnergyProvider> p = stackProvider();
        if (p.isPresent()) return p.get().canExtract();
        if (useForgeFallback()) return ItemEnergyAccess.canForgeExtract(inventory.getStackInSlot(SLOT_BATTERY));
        return false;
    }

    @Override
    public boolean canConnectEnergy(Direction side) {
        return true;
    }

    /** 1:1 visual/logical cycle order from 1.7.10: INPUT (1) -> BOTH/BUFFER (0) -> OUTPUT (2) -> LOCKED (3) -> INPUT (1). */
    public static int nextMode(int mode) {
        return switch (mode) {
            case 1 -> 0;
            case 0 -> 2;
            case 2 -> 3;
            default -> 1;
        };
    }

    public void handleButtonPress(int buttonId) {
        switch (buttonId) {
            case 0 -> this.data.set(0, nextMode(this.modeOnNoSignal));
            case 1 -> this.data.set(1, nextMode(this.modeOnSignal));
            case 2 -> {
                // Паритет с оригиналом: батареи ограничены приоритетами LOW..HIGH (без LOWEST/HIGHEST)
                IEnergyReceiver.Priority[] priorities = IEnergyReceiver.Priority.values();
                int current = Math.max(1, Math.min(this.priority.ordinal(), priorities.length - 2));
                int next = (current >= priorities.length - 2) ? 1 : current + 1;
                this.data.set(2, next);
            }
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getSettings(Level level, BlockPos pos) {
        CompoundTag nbt = new CompoundTag();
        nbt.putInt("modeOnNoSignal", modeOnNoSignal);
        nbt.putInt("modeOnSignal", modeOnSignal);
        nbt.putInt("priority", priority.ordinal());
        return nbt;
    }

    @Override
    public void pasteSettings(CompoundTag nbt, int index, Level level, Player player, BlockPos pos) {
        if (nbt.contains("modeOnNoSignal")) this.data.set(0, nbt.getInt("modeOnNoSignal"));
        if (nbt.contains("modeOnSignal"))   this.data.set(1, nbt.getInt("modeOnSignal"));
        if (nbt.contains("priority")) {
            IEnergyReceiver.Priority[] vals = IEnergyReceiver.Priority.values();
            int ord = Math.max(1, Math.min(nbt.getInt("priority"), vals.length - 2));
            this.data.set(2, ord);
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public int getComparatorOutput() {
        long max = getMaxEnergyStoredFromStack();
        if (max <= 0) return 0;
        double frac = (double) getEnergyStoredFromStack() / (double) max * 15.0;
        return Math.min(15, Math.max(0, (int) Math.round(frac)));
    }

    
    // (кастомный лёгкий getUpdateTag ниже сохранён как есть)
    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("modeOnNoSignal", modeOnNoSignal);
        tag.putInt("modeOnSignal", modeOnSignal);
        tag.putInt("priorityV2", priority.ordinal());
        tag.putLong("energyDelta", energyDelta);
        tag.putLong("lastEnergySample", lastEnergySample);
        tag.putInt("damageTimer", damageTimer);
        tag.putInt("damageTarget", damageTarget);
        tag.putDouble("scPowerMult", scPowerMult);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        if (tag.contains("modeOnNoSignal")) modeOnNoSignal = tag.getInt("modeOnNoSignal");
        damageTimer = tag.getInt("damageTimer");
        damageTarget = tag.getInt("damageTarget");
        if (tag.contains("scPowerMult")) scPowerMult = tag.getDouble("scPowerMult");
        if (tag.contains("modeOnSignal")) modeOnSignal = tag.getInt("modeOnSignal");
        // priorityV2 — ординал нового 5-уровневого enum'а; старый "priority" (3 уровня) сдвигаем на +1
        if (tag.contains("priorityV2")) {
            int p = tag.getInt("priorityV2");
            IEnergyReceiver.Priority[] vals = IEnergyReceiver.Priority.values();
            priority = vals[Math.max(0, Math.min(p, vals.length - 1))];
        } else if (tag.contains("priority")) {
            int p = tag.getInt("priority") + 1;
            IEnergyReceiver.Priority[] vals = IEnergyReceiver.Priority.values();
            priority = vals[Math.max(0, Math.min(p, vals.length - 1))];
        }
        energyDelta = tag.getLong("energyDelta");
        lastEnergySample = tag.getLong("lastEnergySample");

        // Тело батареи рисует BER прямо из инвентаря — пересборка чанка не нужна.
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(
            worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1,
            worldPosition.getX() + 3, worldPosition.getY() + 3, worldPosition.getZ() + 3
        );
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new BatterySocketMenu(containerId, inv, this, data);
    }

    /** Original {@code ISidedInventory}: slot {0}; batteries in; extract full in INPUT mode, empty in OUTPUT mode. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return new int[] { 0 }; }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return isItemValidForSlot(slot, stack); }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) {
                int mode = getCurrentMode();
                if (mode == 2 && com.hbm_m.blockentity.SidedItemAccess.isEmptyBattery(stack)) return true;
                if (mode == 1 && com.hbm_m.blockentity.SidedItemAccess.isFullBattery(stack)) return true;
                return false;
            }
        };
    }

    // ── Redstone-over-Radio (1:1 TileEntityBatterySocket) ──

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                PREFIX_VALUE + "fill",
                PREFIX_VALUE + "maxfill",
                PREFIX_VALUE + "fillpercent",
                PREFIX_VALUE + "delta",
                PREFIX_FUNCTION + "setmode" + NAME_SEPARATOR + "mode (0-3)",
                PREFIX_FUNCTION + "setmode" + NAME_SEPARATOR + "mode" + PARAM_SEPARATOR + "fallback (0-3)",
                PREFIX_FUNCTION + "setredmode" + NAME_SEPARATOR + "mode (0-3)",
                PREFIX_FUNCTION + "setredmode" + NAME_SEPARATOR + "mode" + PARAM_SEPARATOR + "fallback (0-3)",
                PREFIX_FUNCTION + "setpriority" + NAME_SEPARATOR + "priority (0-2)",
        };
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "fill").equals(name))        return "" + this.getEnergyStored();
        if ((PREFIX_VALUE + "maxfill").equals(name))     return "" + this.getMaxEnergyStored();
        if ((PREFIX_VALUE + "fillpercent").equals(name)) return "" + this.getEnergyStored() * 100 / (Math.max(this.getMaxEnergyStored(), 1));
        if ((PREFIX_VALUE + "delta").equals(name))       return "" + energyDelta;
        return null;
    }

    /**
     * Original mode numbering (0 = input, 1 = buffer, 2 = output, 3 = off) - the port uses
     * 0 = buffer, 1 = input; radio commands keep the original numbering.
     */
    private static int swapModeROR(int mode) {
        return mode == 0 ? 1 : mode == 1 ? 0 : mode;
    }

    @Override
    public String runRORFunction(String name, String[] params) {
        // redLow = mode without redstone, redHigh = mode with redstone
        if ((PREFIX_FUNCTION + "setmode").equals(name) && params.length > 0) {
            int mode = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], 0, 3);
            if (mode != swapModeROR(this.modeOnNoSignal)) {
                this.modeOnNoSignal = swapModeROR(mode);
                this.markChangedROR();
                return null;
            } else if (params.length > 1) {
                int altmode = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[1], 0, 3);
                this.modeOnNoSignal = swapModeROR(altmode);
                this.markChangedROR();
                return null;
            }
            return null;
        }
        if ((PREFIX_FUNCTION + "setredmode").equals(name) && params.length > 0) {
            int mode = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], 0, 3);
            if (mode != swapModeROR(this.modeOnSignal)) {
                this.modeOnSignal = swapModeROR(mode);
                this.markChangedROR();
                return null;
            } else if (params.length > 1) {
                int altmode = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[1], 0, 3);
                this.modeOnSignal = swapModeROR(altmode);
                this.markChangedROR();
                return null;
            }
            return null;
        }
        if ((PREFIX_FUNCTION + "setpriority").equals(name) && params.length > 0) {
            // Original: parseInt(0..2) + 1 -> LOW, NORMAL, HIGH
            int priority = com.hbm_m.api.redstoneoverradio.IRORInteractive.parseInt(params[0], 0, 2) + 1;
            this.priority = IEnergyReceiver.Priority.values()[priority];
            this.markChangedROR();
            return null;
        }
        return null;
    }

    /** Original {@code markChanged()}. */
    private void markChangedROR() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }
}
