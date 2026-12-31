package com.hbm_m.blockentity;

import java.util.Map;

import com.hbm_m.handler.pollution.PollutionHandler;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.trait.FT_Polluting;
import com.hbm_m.inventory.fluid.trait.FluidTrait.FluidReleaseType;
import com.hbm_m.inventory.fluid.trait.PollutionType;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

import org.jetbrains.annotations.Nullable;

/**
 * The three smoke tanks from {@code TileEntityMachinePolluting} (1.7.10) as a standalone component.
 *
 * <p>The core of the original lies here: exhaust goes into a tank first, and <b>only its
 * overflow</b> enters the pollution grid. Routing smoke via pipe to a chimney therefore
 * pollutes significantly less than running the machine without exhaust routing.</p>
 *
 * <p>One millibucket of smoke equals 1/100 pollution - hence {@code amount * 100} on
 * insertion and {@code overflow / 100F} on overflow, as in the original.</p>
 *
 * <p>As a separate class rather than just a base class, because not every smoking machine in the
 * port fits under {@link MachinePollutingBlockEntity}: the rotary kiln extends
 * {@code BaseHbmBlockEntity} and provides its own inventory and menu.</p>
 */
public class SmokeTankSet {

    /** Original: {@code Fluids.SMOKE} - gewoehnlicher Russ. */
    public final FluidTank smoke;
    /** Original: {@code Fluids.SMOKE_LEADED} - bleihaltiges Abgas. */
    public final FluidTank smokeLeaded;
    /** Original: {@code Fluids.SMOKE_POISON} - giftiges Abgas. */
    public final FluidTank smokePoison;

    /** Called on overflow; by default the machine hisses. */
    private Runnable onOverflow;

    public SmokeTankSet(int bufferMb) {
        this.smoke = new FluidTank(ModFluids.SMOKE.getSource(), bufferMb);
        this.smokeLeaded = new FluidTank(ModFluids.SMOKE_LEADED.getSource(), bufferMb);
        this.smokePoison = new FluidTank(ModFluids.SMOKE_POISON.getSource(), bufferMb);
    }

    /**
     * Replaces the hissing with something else. Pyrokiln and rotary kiln set their {@code isVenting}
     * flag for the venting animation at this exact spot in the original.
     */
    public SmokeTankSet onOverflow(Runnable action) {
        this.onOverflow = action;
        return this;
    }

    public FluidTank[] tanks() {
        return new FluidTank[] { smoke, smokeLeaded, smokePoison };
    }

    /** Original {@code Fluids.isSmoke(FluidType)}: true for smoke, leaded smoke, and poison smoke. */
    public static boolean isSmoke(@Nullable Fluid fluid) {
        return fluid != null && (
                fluid == ModFluids.SMOKE.getSource()
                || fluid == ModFluids.SMOKE_LEADED.getSource()
                || fluid == ModFluids.SMOKE_POISON.getSource());
    }

    /** Original: SOOT goes into smoke, HEAVYMETAL into smoke_leaded, POISON into smoke_poison. */
    private @Nullable FluidTank tankFor(PollutionType type) {
        return switch (type) {
            case SOOT -> smoke;
            case HEAVYMETAL -> smokeLeaded;
            case POISON -> smokePoison;
            // Fallout has no smoke tank in the original.
            case FALLOUT -> null;
        };
    }

    /** Original: {@code pollute(PollutionType, float)}. */
    public void pollute(Level level, BlockPos pos, PollutionType type, float amount) {
        if (level == null || level.isClientSide()) return;

        FluidTank tank = tankFor(type);
        if (tank == null) return;

        // The port tank clamps setFill to its size; therefore compute the overflow beforehand,
        // otherwise getFill() is never greater than getMaxFill() and nothing reaches the grid.
        int total = tank.getFill() + (int) Math.ceil(amount * 100);

        if (total <= tank.getMaxFill()) {
            tank.setFill(total);
            return;
        }

        int overflow = total - tank.getMaxFill();
        tank.setFill(tank.getMaxFill());
        PollutionHandler.incrementPollution(level, pos, type, overflow / 100F);

        if (onOverflow != null) {
            onOverflow.run();
        } else if (level.random.nextInt(3) == 0) {
            // Original: NTMSounds.VANILLA_HISS ("random.fizz") with 1/3 probability.
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.1F, 1.5F);
        }
    }

    /** Original: {@code pollute(FluidType, FluidReleaseType, float)}. */
    public void pollute(Level level, BlockPos pos, Fluid fluid, FluidReleaseType release, float amount) {
        if (release == FluidReleaseType.VOID) return;

        FT_Polluting trait = FluidType.getTrait(fluid, FT_Polluting.class);
        if (trait == null) return;

        Map<PollutionType, Float> map = release == FluidReleaseType.BURN ? trait.burnMap : trait.releaseMap;

        for (Map.Entry<PollutionType, Float> entry : map.entrySet()) {
            pollute(level, pos, entry.getKey(), entry.getValue() * amount);
        }
    }

    // Key names as in the original.
    public void writeToNBT(CompoundTag tag) {
        smoke.writeToNBT(tag, "smoke0");
        smokeLeaded.writeToNBT(tag, "smoke1");
        smokePoison.writeToNBT(tag, "smoke2");
    }

    public void readFromNBT(CompoundTag tag) {
        smoke.readFromNBT(tag, "smoke0");
        smokeLeaded.readFromNBT(tag, "smoke1");
        smokePoison.readFromNBT(tag, "smoke2");
    }
}
