package com.hbm_m.blockentity.machines;

import java.util.List;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 port of {@code TileEntityCharger} (1.7.10): a charging pad that recharges the equipment
 * of players standing on it.
 *
 * <p>The original flow is preserved: the pad first extends over {@link #DELAY} ticks before
 * delivering energy, and retracts similarly when nobody has anything left to charge. It charges
 * the main hand and the four armor pieces - in the original these are equipment slots 0 to 4.</p>
 *
 * <p><b>Deviation:</b> The original accesses items via {@code IBatteryItem}; this port uses
 * energy capabilities throughout, so charging goes through {@link BaseMachineBlockEntity#chargeStack}.
 * Effect and order remain identical.</p>
 */
public class ChargerBlockEntity extends BaseMachineBlockEntity {

    private static final long MAX_POWER = 100_000L;
    /** Original: {@code delay = 20} - time required for the pad to extend. */
    private static final int DELAY = 20;
    /** Original: {@code Math.max(power / 5, 1)} per item and tick. */
    private static final int SPLIT = 5;

    private int usingTicks = 0;
    private int lastUsingTicks = 0;
    /** Original: {@code lastOp} - keeps particles/sounds running for a few extra ticks. */
    private int lastOp = 0;
    /** Original {@code charge > 0} / {@code particles}: synchronized; the client animates the pad extension itself (RenderCharger). */
    private boolean charging = false;
    private boolean particlesSync = false;

    public ChargerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHARGER_BE.get(), pos, state, 0, MAX_POWER, MAX_POWER, 0L);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ChargerBlockEntity be) {
        if (level.isClientSide()) {
            be.clientTick(level, pos);
            return;
        }

        be.ensureNetworkInitialized();

        // Дорогой player-query — раз в 10 тиков, плюс немедленный ре-скан на фронтах
        // выдвижения/задвижения плиты (внизу), чтобы state machine не тупил между пробами.
        int prevUsingTicks = be.usingTicks;
        List<Player> players = be.probeDue(10)
                ? level.getEntitiesOfClass(Player.class, chargeArea(pos))
                : java.util.Collections.emptyList();

        // Original: first count how much is needed at all - extension depends on this.
        boolean anythingToCharge = false;
        for (Player player : players) {
            for (ItemStack stack : chargeables(player)) {
                if (!stack.isEmpty()) { anythingToCharge = true; break; }
            }
            if (anythingToCharge) break;
        }

        boolean particles = be.lastOp > 0;
        be.charging = anythingToCharge;
        be.particlesSync = particles;
        if (particles) {
            be.lastOp--;
            if (level.getGameTime() % 20 == 0) {
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.2F, 0.5F);
            }
        }

        be.lastUsingTicks = be.usingTicks;

        // Original: extend as long as something needs charging; otherwise retract.
        if ((anythingToCharge || particles) && be.usingTicks < DELAY) {
            be.usingTicks++;
            if (be.usingTicks == 2) {
                level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.5F, 0.5F);
            }
        }
        if (!anythingToCharge && !particles && be.usingTicks > 0) {
            be.usingTicks--;
            if (be.usingTicks == 4) {
                level.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.5F, 0.5F);
            }
        }

        // Original: power flows only once the pad is fully extended.
        if (be.usingTicks != prevUsingTicks) {
            // Фронт плиты: немедленный ре-скан, чтобы зарядка началась в тик полного
            // выдвижения, а не в ближайший probe-тик.
            players = level.getEntitiesOfClass(Player.class, chargeArea(pos));
        }
        if (be.usingTicks >= DELAY && be.getEnergyStored() > 0) {
            be.doCharge(players);
        }

        // Анти-спам синка: полный пакет только при изменении энергии или отрисовываемого
        // состояния плиты (usingTicks — анимация, lastOp — частицы/звук).
        be.syncIfStateChanged(be.getEnergyStored(), (be.charging ? 1L : 0L) | (be.particlesSync ? 2L : 0L) | ((long) be.usingTicks << 2));
    }

    /** Original updateEntity on the client: extend/retract pad and spawn magicCrit particles ({@code -dir}). */
    private void clientTick(Level level, BlockPos pos) {
        lastUsingTicks = usingTicks;

        if ((charging || particlesSync) && usingTicks < DELAY) usingTicks++;
        if (!charging && !particlesSync && usingTicks > 0) usingTicks--;

        if (particlesSync) {
            BlockState state = getBlockState();
            // Original: ForgeDirection.getOrientation(meta).getOpposite()
            net.minecraft.core.Direction dir = state.hasProperty(com.hbm_m.block.machines.ChargerBlock.FACING)
                    ? state.getValue(com.hbm_m.block.machines.ChargerBlock.FACING).getOpposite() : net.minecraft.core.Direction.SOUTH;
            net.minecraft.util.RandomSource rand = level.random;
            level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT,
                    pos.getX() + 0.5 + rand.nextDouble() * 0.0625 + dir.getStepX() * 0.75,
                    pos.getY() + 0.1,
                    pos.getZ() + 0.5 + rand.nextDouble() * 0.0625 + dir.getStepZ() * 0.75,
                    -dir.getStepX() + rand.nextGaussian() * 0.1,
                    0,
                    -dir.getStepZ() + rand.nextGaussian() * 0.1);
        }
    }

    /** Original: {@code transferPower} - each item receives at most one fifth. */
    private void doCharge(List<Player> players) {
        for (Player player : players) {
            for (ItemStack stack : chargeables(player)) {
                if (stack.isEmpty()) continue;
                if (getEnergyStored() <= 0) return;

                long portion = Math.max(getEnergyStored() / SPLIT, 1L);
                if (chargeStack(stack, portion) > 0) {
                    lastOp = 4;
                }
            }
        }
    }

    /** Original: equipment slots 0 to 4 - main hand and the four armor pieces. */
    private static Iterable<ItemStack> chargeables(Player player) {
        List<ItemStack> stacks = new java.util.ArrayList<>();
        stacks.add(player.getMainHandItem());
        player.getArmorSlots().forEach(stacks::add);
        return stacks;
    }

    /* chargeStack(ItemStack, long) comes from BaseMachineBlockEntity (protected): charges the
       item and deducts the transferred energy from its own buffer - doCharge's
       "if (getEnergyStored() <= 0) return;" relies on this deduction. The earlier
       private local copy shadowed the base method and did NOT deduct energy. */

    /** Original: a flat box on the pad, expanded horizontally by half a block. */
    private static AABB chargeArea(BlockPos pos) {
        return new AABB(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D,
                        pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D)
                .inflate(0.5D, 0.0D, 0.5D);
    }

    public int getUsingTicks()     { return usingTicks; }
    public int getLastUsingTicks() { return lastUsingTicks; }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false; // Original: no inventory.
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putInt("usingTicks", usingTicks);
        tag.putBoolean("charging", charging);
        tag.putBoolean("particles", particlesSync);
    }

    /** Original only synchronizes charge/particles; the client advances usingTicks on its own. */
    @Override
    protected void applyClientUpdate(CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider registries) {
        int keep = usingTicks;
        super.applyClientUpdate(tag, registries);
        usingTicks = keep;
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        lastUsingTicks = usingTicks;
        usingTicks = tag.getInt("usingTicks");
        charging = tag.getBoolean("charging");
        particlesSync = tag.getBoolean("particles");
    }

    /** 0..1 - how far the arms have moved out (1.7.10: {@code usingTicks / delay}). */
    public float getArmProgress(float partialTick) {
        return (lastUsingTicks + (usingTicks - lastUsingTicks) * partialTick) / (float) DELAY;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.charger");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(
            int id, net.minecraft.world.entity.player.Inventory inv, Player player) {
        return null; // Original: no GUI.
    }
}
