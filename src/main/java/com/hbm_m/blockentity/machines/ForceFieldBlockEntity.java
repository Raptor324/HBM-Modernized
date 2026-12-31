package com.hbm_m.blockentity.machines;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.ForceFieldMenu;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityForceField} (1.7.10): a sphere that keeps everything out that was
 * not already inside - and keeps everything in that was already inside.
 *
 * <p>Each tick, the field records which entities are inside and which are outside the radius.
 * If one crosses the boundary, it is pushed back and the field takes damage based on the impact
 * momentum ({@code mass * velocity * 50}, where mass comes from the entity's height and width).
 * If shield strength drops to zero, the field enters cooldown for {@code 100 + radius} ticks.</p>
 *
 * <p>As in the original, players pass through the field unhindered - it only stops mobs and
 * projectiles.</p>
 *
 * <p>It is toggled via the switch on the right side of the GUI, not via redstone - the state
 * persists across saves.</p>
 *
 * <p>On a hit that costs at least 1/250 of the shield strength, the field flashes red for five
 * ticks - {@link #getColor()} provides the color used by the block's renderer and particles.</p>
 */
public class ForceFieldBlockEntity extends BaseMachineBlockEntity implements com.hbm_m.blockentity.IMuffleable {

    public static final int SLOT_BATTERY = 0;
    public static final int SLOT_UPGRADE_RADIUS = 1;
    public static final int SLOT_UPGRADE_HEALTH = 2;
    public static final int INVENTORY_SIZE = 3;

    /** Original: {@code maxPower = 1000000}. */
    private static final long MAX_POWER = 1_000_000L;
    /** Original: {@code baseCon = 1000}. */
    private static final int BASE_CONSUMPTION = 1_000;
    /** Original: {@code radCon = 500} per radius upgrade. */
    private static final int RADIUS_CONSUMPTION = 500;
    /** Original: {@code shCon = 250} per shield upgrade. */
    private static final int SHIELD_CONSUMPTION = 250;
    /** Original: {@code baseRadius = 16}. */
    private static final int BASE_RADIUS = 16;
    /** Original: {@code radUpgrade = 16} blocks per upgrade. */
    private static final int RADIUS_PER_UPGRADE = 16;
    /** Original: {@code shUpgrade = 50} shield per upgrade. */
    private static final int HEALTH_PER_UPGRADE = 50;
    /** Original: Grundschild 100. */
    private static final int BASE_HEALTH = 100;

    private int health = BASE_HEALTH;
    private int maxHealth = BASE_HEALTH;
    private int powerCons = BASE_CONSUMPTION;
    private int cooldown = 0;
    /** Original: {@code blink} - if the hit is severe, the field briefly flashes red. */
    private int blink = 0;
    /** Original: {@code color} - 0x00FF00 during normal operation, 0xFF0000 while blinking. */
    private int color = 0x00FF00;
    /** Original: {@code muffled} from {@code TileEntityMachineBase} - suppresses the impact sound. */
    private boolean muffled = false;
    private float radius = BASE_RADIUS;
    /** Original: {@code isOn = false} - the switch starts off. */
    private boolean isOn = false;

    /** Who was outside or inside on the last tick. */
    private final List<Entity> outside = new ArrayList<>();
    private final List<Entity> inside = new ArrayList<>();

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> health;
                case 1 -> maxHealth;
                case 2 -> (int) radius;
                case 3 -> cooldown;
                case 4 -> powerCons;
                case 5 -> isOn ? 1 : 0;
                case 6 -> color;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) { }

        @Override
        public int getCount() {
            return 7;
        }
    };

    public ForceFieldBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORCE_FIELD_BE.get(), pos, state, INVENTORY_SIZE, MAX_POWER, MAX_POWER, 0L);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ForceFieldBlockEntity be) {
        if (level.isClientSide()) return;

        be.ensureNetworkInitialized();
        be.chargeFromBatterySlot(SLOT_BATTERY);
        be.applyUpgrades();

        // Original: blinking expires and switches the color back.
        if (be.blink > 0) {
            be.blink--;
            be.color = 0xFF0000;
        } else {
            be.color = 0x00FF00;
        }

        if (be.cooldown > 0) {
            be.cooldown--;
        } else if (be.health < be.maxHealth) {
            // Original: regeneration by one hundredth of the maximum per tick (integer).
            be.health = Math.min(be.maxHealth, be.health + be.maxHealth / 100);
        }

        if (be.isOn && be.cooldown == 0 && be.health > 0 && be.getEnergyStored() >= be.powerCons) {
            // PR-note: the radius+25 entity query runs at 4 Hz (probeDue(5)) instead of 20 Hz -
            // the knockback/damage scan is the most expensive part of the tick. Between scans
            // outside/inside are retained, so the field reacts with up to 4 ticks delay.
            if (be.probeDue(5)) {
                be.doField(level, pos, be.radius);
            }
            be.setEnergyStored(be.getEnergyStored() - be.powerCons);
        } else {
            be.outside.clear();
            be.inside.clear();
        }

        // Original: if energy is insufficient for one tick, all remaining energy decays.
        if (be.getEnergyStored() < be.powerCons) be.setEnergyStored(0L);

        // Anti-sync-spam (P6): full packet sync only when signature changes. Signature covers
        // ALL fields sent in writeNbtData (energy, inventory fingerprints, radius
        // float, health/maxHealth/cooldown/isOn/muffled/blink/color).
        long lo = com.hbm_m.recipe.index.CachedRecipeResolver.sign(1L,
                be.getEnergyStored(),
                Float.floatToIntBits(be.radius),
                com.hbm_m.platform.StackNbt.fingerprint(be.getInventory().getStackInSlot(SLOT_BATTERY)),
                com.hbm_m.platform.StackNbt.fingerprint(be.getInventory().getStackInSlot(SLOT_UPGRADE_RADIUS)),
                com.hbm_m.platform.StackNbt.fingerprint(be.getInventory().getStackInSlot(SLOT_UPGRADE_HEALTH)));
        long hi = com.hbm_m.recipe.index.CachedRecipeResolver.sign(2L,
                be.health, be.maxHealth, be.cooldown,
                be.isOn ? 1L : 0L, be.muffled ? 1L : 0L, be.blink, be.color);
        be.syncIfStateChanged(lo, hi);
    }

    /** Original: upgrades are counted by stack size. */
    private void applyUpgrades() {
        ItemStack radiusStack = getInventory().getStackInSlot(SLOT_UPGRADE_RADIUS);
        ItemStack healthStack = getInventory().getStackInSlot(SLOT_UPGRADE_HEALTH);

        int radiusCount = radiusStack.is(ModItems.UPGRADE_RADIUS.get()) ? radiusStack.getCount() : 0;
        int healthCount = healthStack.is(ModItems.UPGRADE_HEALTH.get()) ? healthStack.getCount() : 0;

        radius = BASE_RADIUS + radiusCount * RADIUS_PER_UPGRADE;
        maxHealth = BASE_HEALTH + healthCount * HEALTH_PER_UPGRADE;
        if (health > maxHealth) health = maxHealth;

        powerCons = BASE_CONSUMPTION + radiusCount * RADIUS_CONSUMPTION + healthCount * SHIELD_CONSUMPTION;
    }

    /**
     * 1:1 port of {@code doField}: anyone crossing the spherical shell is reset and the
     * field takes damage.
     */
    private void doField(Level level, BlockPos pos, float rad) {
        List<Entity> wasOutside = new ArrayList<>(outside);
        List<Entity> wasInside = new ArrayList<>(inside);

        outside.clear();
        inside.clear();

        // Entities live in world space even when this block sits on a Sable ship (plot grid).
        Vec3 centre = com.hbm_m.compat.sable.SableCompat.blockCenterInWorld(level, pos);
        double cx = centre.x;
        double cy = centre.y;
        double cz = centre.z;

        // Original: the search range extends 25 blocks beyond the radius.
        AABB box = new AABB(cx - (rad + 25), cy - (rad + 25), cz - (rad + 25),
                            cx + (rad + 25), cy + (rad + 25), cz + (rad + 25));

        for (Entity entity : level.getEntitiesOfClass(Entity.class, box)) {
            // Original: players pass through unhindered.
            if (entity instanceof Player) continue;

            double dist = Math.sqrt(Math.pow(cx - entity.getX(), 2)
                    + Math.pow(cy - entity.getY(), 2)
                    + Math.pow(cz - entity.getZ(), 2));
            boolean out = dist > rad;

            boolean knownOutside = wasOutside.contains(entity);
            boolean knownInside = wasInside.contains(entity);

            if (knownOutside && !out) {
                // Entered from outside - push back out.
                bounce(level, entity, cx, cy, cz, rad + 1, false);
                outside.add(entity);
                damage(impact(entity));
            } else if (knownInside && out) {
                // Exited from inside - pull back in.
                bounce(level, entity, cx, cy, cz, rad - 1, true);
                inside.add(entity);
                damage(impact(entity));
            } else if (out) {
                outside.add(entity);
            } else {
                inside.add(entity);
            }
        }
    }

    /** Resets the entity onto the shell and reverses its momentum. */
    private void bounce(Level level, Entity entity, double cx, double cy, double cz,
                        double targetDist, boolean inward) {
        Vec3 toCenter = new Vec3(cx - entity.getX(), cy - entity.getY(), cz - entity.getZ()).normalize();

        double speed = entity.getDeltaMovement().length();
        double sign = inward ? 1D : -1D;
        Vec3 newMotion = toCenter.scale(sign * speed);

        // Original: first snap onto the shell, then subtract momentum again - otherwise
        // the next movement immediately pushes the entity back through.
        entity.teleportTo(cx - toCenter.x * targetDist - newMotion.x,
                          cy - toCenter.y * targetDist - newMotion.y,
                          cz - toCenter.z * targetDist - newMotion.z);

        entity.setDeltaMovement(newMotion);
        entity.hurtMarked = true;

        // Original: playSoundAtEntity(entity, "hbm:weapon.sparkShoot", 2.5F, 1.0F) - on
        // incoming impact only when the field is not muffled.
        if (!inward || !isMuffled()) {
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    com.hbm_m.sound.ModSounds.SPARK_SHOOT.get(), SoundSource.BLOCKS, 2.5F, 1.0F);
        }
    }

    /** Original: {@code impact} - mass times velocity times 50. */
    private static int impact(Entity e) {
        double mass = e.getBbHeight() * e.getBbWidth() * e.getBbWidth();
        double speed = e.getDeltaMovement().length();
        return (int) (mass * speed * 50);
    }

    /** Original: {@code damage} - at zero shield the field enters cooldown. */
    private void damage(int amount) {
        health -= amount;

        // Original: {@code if(ouch >= maxHealth / 250) blink = 5;}
        if (amount >= maxHealth / 250) blink = 5;

        if (health <= 0) {
            health = 0;
            cooldown = (int) (100 + radius);
        }
    }

    // ── Anzeige ─────────────────────────────────────────────────────────────

    /** The field sphere extends far beyond the block - otherwise it vanishes at the screen edge. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).inflate(radius + 2D);
    }

    public int getHealth()      { return health; }
    public int getMaxHealth()   { return maxHealth; }
    public float getRadius()    { return radius; }
    public int getCooldown()    { return cooldown; }
    public int getPowerCons()   { return powerCons; }
    public int getColor()       { return color; }
    public boolean isMuffled()  { return muffled; }
    public void setMuffled(boolean muffled) { this.muffled = muffled; setChanged(); }
    public boolean isOn()       { return isOn; }
    public boolean isFieldOn()  { return isOn && cooldown == 0 && health > 0; }

    /** Original: {@code AuxButtonPacket} with key 0 - the switch in the GUI. */
    public void toggle() {
        isOn = !isOn;
        setChanged();
    }

    public ContainerData getContainerData() {
        return data;
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_BATTERY) return isEnergyReceiverItem(stack);
        if (slot == SLOT_UPGRADE_RADIUS) return stack.is(ModItems.UPGRADE_RADIUS.get());
        if (slot == SLOT_UPGRADE_HEALTH) return stack.is(ModItems.UPGRADE_HEALTH.get());
        return false;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("health", health);
        tag.putInt("cooldown", cooldown);
        tag.putBoolean("isOn", isOn);
        tag.putInt("blink", blink);
        tag.putBoolean("muffled", muffled);
        tag.putInt("color", color);
        // The renderer also needs the range on the client side - it draws the sphere.
        tag.putFloat("radius", radius);
        tag.putInt("maxHealth", maxHealth);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        // Without tag it stays at the base value - otherwise a freshly placed field would be at zero.
        if (tag.contains("health")) health = tag.getInt("health");
        cooldown = tag.getInt("cooldown");
        isOn = tag.getBoolean("isOn");
        blink = tag.getInt("blink");
        muffled = tag.getBoolean("muffled");
        color = tag.contains("color") ? tag.getInt("color") : 0x00FF00;
        if (tag.contains("radius")) radius = tag.getFloat("radius");
        if (tag.contains("maxHealth")) maxHealth = tag.getInt("maxHealth");
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.machine_forcefield");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new ForceFieldMenu(id, inv, this);
    }
}
