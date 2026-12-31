package com.hbm_m.blockentity.machines.dfc;

import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.api.fluids.IFluidStandardReceiverMK2;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.DFCCoreMenu;
import com.hbm_m.item.ModItems;
import com.hbm_m.entity.effect.EntityCloudFleija;
import com.hbm_m.entity.logic.EntityNukeExplosionMK3;
import com.hbm_m.item.machine.ItemAMSCatalyst;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;
import com.hbm_m.platform.MobHooks;

/**
 * 1:1 port of {@code TileEntityCore} (1.7.10): the core of the Dark Fusion Reactor.
 *
 * <p>The core produces nothing by itself. It is the point where emitters feed their energy in
 * ({@link #burn(long)}), and it returns a multiple of it - which the emitters then pass on to
 * receivers. Its requirements are strict:</p>
 *
 * <ul>
 *   <li>An <b>AMS core</b> in the center slot. It alone determines the base factor: Singularity
 *       500, Wormhole 650, Eye of Harmony 800, The Thing 2500.</li>
 *   <li><b>Two catalysts</b> on the outside. They give the reaction its color - and without color,
 *       nothing runs at all.</li>
 *   <li><b>Two fuels</b> in the tanks, both with an efficiency above zero. Deuterium and Tritium
 *       are the usual choice; Balefire and Astatine-Schrabidium are the best.</li>
 * </ul>
 *
 * <p><b>The field.</b> Any tick in which heat is present and the field does <b>not</b> exceed it
 * detonates the core - with a radius that grows with fill level and heat. The field comes
 * solely from {@link DFCStabilizerBlockEntity stabilizers} and decays by one every tick; they
 * must therefore supply it continuously. Heat is reset to zero at the end of the tick, so a
 * core is only ever at risk for a single tick.</p>
 *
 * <p>While heat is present, the core is lethal: anything within ten blocks with line of sight
 * takes heavy damage and catches fire; anything within three blocks dies immediately.</p>
 *
 * <p><b>The lock.</b> Two cores going off simultaneously would tear the server apart - therefore
 * the reactor records every nuclear explosion and blocks a second one within 300 blocks. A core
 * affected by this does not explode, but <b>melts down</b>: it irradiates its surroundings,
 * deals damage over the larger range, and tries again on the next tick.</p>
 *
 * <p>While heat is present, the core registers itself every hundred ticks in the
 * {@link com.hbm_m.satellite.RayScanEvents event list} - it is visible from orbit as a
 * particle source.</p>
 */
public class DFCCoreBlockEntity extends BaseMachineBlockEntity implements IFluidStandardReceiverMK2 {

    /** 0 and 2 are catalysts, 1 is the AMS core. */
    public static final int SLOT_CATALYST_A = 0;
    public static final int SLOT_AMS_CORE = 1;
    public static final int SLOT_CATALYST_B = 2;
    public static final int INVENTORY_SIZE = 3;

    /** Original: both tanks hold 128,000 mB. */
    private static final int TANK_CAPACITY = 128_000;

    private final FluidTank[] tanks = new FluidTank[2];

    /** The field strength maintained by the stabilizers. Drops by one every tick. */
    private int field;
    /** Heat for this tick - reset at the end of every tick. */
    private int heat;
    /** Blended color of both catalysts; 0 means "operation not possible". */
    private int color;
    private boolean meltdownTick = false;
    /** Original serialize sends heat and meltdownTick before resetting - for rendering only (RenderCore). */
    private int syncHeat;
    private boolean syncMeltdown;

    /**
     * 1:1 port of {@code EntityNukeExplosionMK3.at}: every nuclear explosion registers here and
     * temporarily blocks any further ones within {@value #EXPLOSION_LOCK_RANGE} blocks.
     */
    private static final java.util.Map<ExplosionMark, Long> RECENT_EXPLOSIONS = new java.util.HashMap<>();
    /** Original: {@code vec.lengthVector() < 300}. */
    private static final double EXPLOSION_LOCK_RANGE = 300D;
    /** How long an entry remains valid - in the original, {@code EntityNukeExplosionMK3} sets the expiration. */
    private static final long EXPLOSION_LOCK_TICKS = 200L;

    /** Location and dimension of a nuclear explosion, like {@code EntityNukeExplosionMK3.ATEntry}. */
    private record ExplosionMark(net.minecraft.resources.ResourceKey<Level> dim, double x, double y, double z) {}
    private int consumption;
    private int prevConsumption;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> field;
                case 1 -> heat;
                case 2 -> color;
                case 3 -> prevConsumption;
                case 4 -> tanks[0].getFill();
                case 5 -> tanks[1].getFill();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) { }

        @Override
        public int getCount() {
            return 6;
        }
    };

    public DFCCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DFC_CORE_BE.get(), pos, state, INVENTORY_SIZE, 0L, 0L, 0L);
        tanks[0] = new FluidTank(ModFluids.DEUTERIUM.getSource(), TANK_CAPACITY);
        tanks[1] = new FluidTank(ModFluids.TRITIUM.getSource(), TANK_CAPACITY);
    }

    public int getField()  { return field; }
    public int getHeat()   { return heat; }
    public int getColor()  { return color; }
    public FluidTank[] getTanks() { return tanks; }
    public ContainerData getContainerData() { return data; }

    /** Original: stabilizers raise the field to their value, but never lower it. */
    public void raiseField(int watts) {
        this.field = Math.max(this.field, watts);
    }

    // ── Tick ────────────────────────────────────────────────────────────────

    public static void tick(Level level, BlockPos pos, BlockState state, DFCCoreBlockEntity be) {
        if (level.isClientSide()) return;

        be.prevConsumption = be.consumption;
        be.consumption = 0;
        be.meltdownTick = false;

        // Original: heat without sufficient field detonates the core.
        if (be.heat > 0 && be.heat >= be.field) {
            be.explode(level, pos);
        }

        // The color is derived from both catalysts; if either is missing, it is zero.
        ItemStack catA = be.getInventory().getStackInSlot(SLOT_CATALYST_A);
        ItemStack catB = be.getInventory().getStackInSlot(SLOT_CATALYST_B);

        if (catA.getItem() instanceof ItemAMSCatalyst && catB.getItem() instanceof ItemAMSCatalyst) {
            be.color = averageColor(ItemAMSCatalyst.colorOf(catA), ItemAMSCatalyst.colorOf(catB));
        } else {
            be.color = 0;
        }

        if (be.heat > 0) {
            be.harmNearby(level, pos);
            // Original: radiation() runs as long as heat is present.
            com.hbm_m.radiation.ChunkRadiationManager.incrementRad(
                    level, pos.getX(), pos.getY(), pos.getZ(), be.meltdownTick ? 100F : 1F);

            if (level.getGameTime() % 100 == 0) {
                com.hbm_m.satellite.RayScanEvents.reportEvent(level, pos, com.hbm_m.satellite.RayScanEvents.INFO_PARTICLE, 200);
            }
        }

        be.syncHeat = be.heat;
        be.syncMeltdown = be.meltdownTick;
        be.heat = 0;
        if (be.field > 0) be.field--;

        be.setChanged();
        be.sendUpdateToClient();
    }

    /**
     * 1:1 port of the explosion logic: the radius grows with fill level and heat and always lies
     * between 50 and 1000. If a nuclear explosion is already active nearby, it turns into a
     * meltdown instead.
     */
    private void explode(Level level, BlockPos pos) {
        int fill = tanks[0].getFill() + tanks[1].getFill();
        int max = tanks[0].getMaxFill() + tanks[1].getMaxFill();
        int mod = heat * 10;

        int size = Math.max(Math.min(fill * mod / max, 1000), 50);

        if (!canExplode(level, pos)) {
            // Original: meltdownTick = true; incrementRad(..., 100)
            meltdownTick = true;
            com.hbm_m.radiation.ChunkRadiationManager.incrementRad(
                    level, pos.getX(), pos.getY(), pos.getZ(), 100F);
            return;
        }

        markExplosion(level, pos);

        EntityNukeExplosionMK3 ex = EntityNukeExplosionMK3.statFacFleija(
                level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, size);
        level.addFreshEntity(ex);

        com.hbm_m.platform.LevelHooks.playSound(level, pos, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE,
                net.minecraft.sounds.SoundSource.BLOCKS, 100000.0F, 1.0F);

        // Original: EntityCloudFleijaRainbow with the radius as size.
        EntityCloudFleija cloud = new EntityCloudFleija(
                com.hbm_m.entity.ModEntities.CLOUD_FLEIJA.get(), level, size);
        cloud.setPos(pos.getX(), pos.getY(), pos.getZ());
        level.addFreshEntity(cloud);
    }

    /** 1:1 port of the loop over {@code EntityNukeExplosionMK3.at}. */
    private static boolean canExplode(Level level, BlockPos pos) {
        long now = level.getGameTime();
        RECENT_EXPLOSIONS.entrySet().removeIf(e -> e.getValue() < now);

        for (ExplosionMark mark : RECENT_EXPLOSIONS.keySet()) {
            if (mark.dim() != level.dimension()) continue;

            double dx = pos.getX() + 0.5 - mark.x();
            double dy = pos.getY() + 0.5 - mark.y();
            double dz = pos.getZ() + 0.5 - mark.z();

            if (Math.sqrt(dx * dx + dy * dy + dz * dz) < EXPLOSION_LOCK_RANGE) return false;
        }
        return true;
    }

    private static void markExplosion(Level level, BlockPos pos) {
        RECENT_EXPLOSIONS.put(
                new ExplosionMark(level.dimension(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5),
                level.getGameTime() + EXPLOSION_LOCK_TICKS);
    }

    /** 1:1 port of {@code radiation}: two rings, scorching on the outside, lethal on the inside. */
    private void harmNearby(Level level, BlockPos pos) {
        double range = meltdownTick ? 50D : 10D;
        double scale = meltdownTick ? 5D : 3D;

        // Entities are in world space; on a Sable ship the block itself is not.
        net.minecraft.world.phys.Vec3 centre = com.hbm_m.compat.sable.SableCompat.blockCenterInWorld(level, pos);
        AABB outer = new AABB(pos).inflate(range);
        for (Entity e : level.getEntitiesOfClass(Entity.class, outer)) {
            // Original: hazmat suits shield players, and the burn needs a clear line from 6 above the core.
            if (e instanceof Player player && com.hbm_m.util.ArmorUtil.checkForHazmat(player)) continue;
            if (isObstructed(level, centre.x, centre.y + 6D, centre.z, e.getX(), e.getEyeY(), e.getZ())) continue;
            e.hurt(com.hbm_m.damagesource.ModDamageSources.ams(level), 1000F);
            com.hbm_m.platform.MobHooks.setSecondsOnFire(e, 3);
        }

        AABB inner = new AABB(pos).inflate(scale);
        for (Entity e : level.getEntitiesOfClass(Entity.class, inner)) {
            if (e instanceof Player player && com.hbm_m.util.ArmorUtil.checkForHaz2(player)) continue;
            e.hurt(com.hbm_m.damagesource.ModDamageSources.amsCore(level), 10000F);
        }
    }

    /** Original: {@code Library.isObstructed}. */
    private static boolean isObstructed(Level level, double x, double y, double z, double tx, double ty, double tz) {
        return level.clip(com.hbm_m.platform.LevelHooks.clipContext(
                new net.minecraft.world.phys.Vec3(x, y, z), new net.minecraft.world.phys.Vec3(tx, ty, tz),
                net.minecraft.world.level.ClipContext.Fluid.NONE)).getType() != net.minecraft.world.phys.HitResult.Type.MISS;
    }

    // ── Combustion ──────────────────────────────────────────────────────────

    /**
     * 1:1 port of {@code isReady}: everything must be valid, otherwise nothing happens.
     */
    public boolean isReady() {
        if (getCoreStrength() == 0) return false;
        if (color == 0) return false;
        if (getFuelEfficiency(tanks[0].getTankType()) <= 0F) return false;
        if (getFuelEfficiency(tanks[1].getTankType()) <= 0F) return false;
        return true;
    }

    /**
     * 1:1 port of {@code burn}: emitters feed their energy in and receive the multiple back.
     *
     * <p>Original rule of thumb from the source: <i>100 emitter watts = 10,000 joules = 1 heat =
     * 10 mB burned</i>. If the core cannot operate, the energy is returned unchanged - the
     * emitter then fired it for nothing.</p>
     */
    public long burn(long joules) {
        if (!isReady()) return joules;

        int demand = (int) Math.ceil(joules / 1000D);
        if (tanks[0].getFill() < demand || tanks[1].getFill() < demand) return joules;

        consumption += demand;
        heat += (int) Math.ceil(joules / 10000D);

        tanks[0].setFill(tanks[0].getFill() - demand);
        tanks[1].setFill(tanks[1].getFill() - demand);

        return (long) (joules * getCoreStrength()
                * getFuelEfficiency(tanks[0].getTankType())
                * getFuelEfficiency(tanks[1].getTankType()));
    }

    /** 1:1 port of {@code getFuelEfficiency}. Anything not listed here is not valid as fuel. */
    public static float getFuelEfficiency(Fluid type) {
        if (type == ModFluids.HYDROGEN.getSource())  return 1.0F;
        if (type == ModFluids.DEUTERIUM.getSource()) return 1.5F;
        if (type == ModFluids.TRITIUM.getSource())   return 1.7F;
        if (type == ModFluids.OXYGEN.getSource())    return 1.2F;
        if (type == ModFluids.PEROXIDE.getSource())  return 1.4F;
        if (type == ModFluids.XENON.getSource())     return 1.5F;
        if (type == ModFluids.SAS3.getSource())      return 2.0F;
        if (type == ModFluids.BALEFIRE.getSource())  return 2.5F;
        if (type == ModFluids.AMAT.getSource())      return 2.2F;
        if (type == ModFluids.ASCHRAB.getSource())   return 2.7F;
        return 0F;
    }

    /** 1:1 port of {@code getCore}: the inserted AMS core provides the base factor. */
    public int getCoreStrength() {
        ItemStack stack = getInventory().getStackInSlot(SLOT_AMS_CORE);
        if (stack.isEmpty()) return 0;

        if (stack.is(ModItems.AMS_CORE_SING.get()))         return 500;
        if (stack.is(ModItems.AMS_CORE_WORMHOLE.get()))     return 650;
        if (stack.is(ModItems.AMS_CORE_EYEOFHARMONY.get())) return 800;
        if (stack.is(ModItems.AMS_CORE_THINGY.get()))       return 2500;
        return 0;
    }

    /** 1:1 port of {@code calcAvgHex}: the average per color channel. */
    private static int averageColor(int a, int b) {
        int r = (((a & 0xFF0000) >> 16) + ((b & 0xFF0000) >> 16)) / 2;
        int g = (((a & 0x00FF00) >> 8) + ((b & 0x00FF00) >> 8)) / 2;
        int bl = ((a & 0xFF) + (b & 0xFF)) / 2;
        return r << 16 | g << 8 | bl;
    }

    // ── Schnittstellen ──────────────────────────────────────────────────────

    @Override public FluidTank[] getAllTanks()       { return tanks; }
    @Override public FluidTank[] getReceivingTanks() { return tanks; }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_AMS_CORE) {
            return stack.is(ModItems.AMS_CORE_SING.get()) || stack.is(ModItems.AMS_CORE_WORMHOLE.get())
                    || stack.is(ModItems.AMS_CORE_EYEOFHARMONY.get()) || stack.is(ModItems.AMS_CORE_THINGY.get());
        }
        return stack.getItem() instanceof ItemAMSCatalyst;
    }

    @Override
    public AABB getRenderBoundingBox() {
        // Original: the core renders four blocks in every direction.
        return new AABB(worldPosition).inflate(5D);
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tanks[0].writeToNBT(tag, "fuel1");
        tanks[1].writeToNBT(tag, "fuel2");
        tag.putInt("field", field);
        tag.putInt("color", color);
        tag.putInt("heat", heat);
        tag.putBoolean("meltdown", meltdownTick);
        tag.putInt("renderHeat", syncHeat);
        tag.putBoolean("renderMeltdown", syncMeltdown);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        tanks[0].readFromNBT(tag, "fuel1");
        tanks[1].readFromNBT(tag, "fuel2");
        field = tag.getInt("field");
        color = tag.getInt("color");
        heat = tag.getInt("heat");
        meltdownTick = tag.getBoolean("meltdown");
        syncHeat = tag.contains("renderHeat") ? tag.getInt("renderHeat") : heat;
        syncMeltdown = tag.contains("renderMeltdown") ? tag.getBoolean("renderMeltdown") : meltdownTick;
    }

    public boolean isMeltdownTick() { return meltdownTick; }
    /** For RenderCore: heat of the last tick (0 = idle). */
    public int getRenderHeat() { return syncHeat; }
    /** For RenderCore: meltdown during the last tick (flare instead of sphere). */
    public boolean isRenderMeltdown() { return syncMeltdown; }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.dfc_core");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new DFCCoreMenu(id, inv, this);
    }
}
