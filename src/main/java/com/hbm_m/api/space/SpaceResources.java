package com.hbm_m.api.space;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

/**
 * Extension point for body-specific resources (NTM Space: {@code CelestialBedrockOre}, {@code BlockOreFluid},
 * pump {@code validBlocks}). Pure registration - without an addon everything is empty, and HBM behaves as before.
 *
 * <p>Status R0: queries are in place; HBM call sites (bedrock ore, oil derrick, pumpjack, fracking,
 * mining laser, ore density scanner) will be wired in R8. Already active: {@link #isExtraPumpGround(Block)} in
 * {@code PumpGroundCheck}.
 *
 * <p>Registrations belong in the addon's common setup phase (blocks via {@link Supplier}, so the registry
 * is only resolved when needed).
 */
public final class SpaceResources {

    private SpaceResources() {}

    // ───────────────────────────── Bedrock ores per body ─────────────────────────────

    /**
     * A bedrock ore type on a body (original {@code CelestialBedrockOre.registerOre(body, type, weight)}).
     *
     * @param oreType ore type identifier (addon-defined, e.g., {@code space_m:duna_iron})
     * @param weight  weight in random selection
     */
    public record BedrockOre(ResourceLocation body, ResourceLocation oreType, int weight) { }

    private static final Map<ResourceLocation, List<BedrockOre>> BEDROCK_ORES = new ConcurrentHashMap<>();

    public static void registerBedrockOre(ResourceLocation body, ResourceLocation oreType, int weight) {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(oreType, "oreType");
        BEDROCK_ORES.computeIfAbsent(body, k -> Collections.synchronizedList(new ArrayList<>()))
                .add(new BedrockOre(body, oreType, weight));
    }

    /** Registered bedrock ores of a body (immutable, empty = HBM default behavior). */
    public static List<BedrockOre> bedrockOres(ResourceLocation body) {
        List<BedrockOre> l = BEDROCK_ORES.get(body);
        if (l == null) return List.of();
        synchronized (l) {
            return List.copyOf(l);
        }
    }

    // ───────────────────────────── Fluid-Lagerstaetten (BlockOreFluid) ─────────────────────────────

    /** Original {@code BlockOreFluid.ReserveType}. */
    public enum ReserveType { OIL, GAS, BRINE }

    /**
     * Deposit block (full) and its depleted state (original {@code BlockOreFluid(mat, empty, type)}).
     * {@code empty} may return {@code null} or be null itself (bedrock oil: fracking only, never depletes).
     */
    public record FluidDeposit(ReserveType type, Supplier<Block> full, @Nullable Supplier<Block> empty) {
        @Nullable
        public Block emptyBlock() {
            return empty == null ? null : empty.get();
        }
    }

    /**
     * Original {@code com.hbm.blocks.generic.BlockOreFluid} (W-R8B-2): an addon deposit block implements this
     * interface; pumpjack, oil derrick, fracking tower, and oil detector query it via {@code instanceof}
     * ({@link #fluidDepositBlock(Block)}). HBM's own blocks ({@code ore_oil}, {@code ore_bedrock_oil}) do not
     * implement it and retain HBM behavior.
     */
    public interface FluidDepositBlock {
        ReserveType getReserveType();

        /** Original {@code getPrimaryFluid(meta)} als Fluid-Registry-ID, null = {@code Fluids.NONE}. */
        @Nullable ResourceLocation getPrimaryFluid();

        /** Original {@code getSecondaryFluid(meta)}, null = {@code Fluids.NONE}. */
        @Nullable ResourceLocation getSecondaryFluid();

        /** Original {@code getPrimaryFluidAmount(meta)} (mB per extraction, before machine multiplier). */
        int getPrimaryFluidAmount();

        /** Original {@code getSecondaryFluidAmount(meta)} (may be random). */
        int getSecondaryFluidAmount();

        /** Original {@code drain(world, x, y, z, meta, chanceMultiplier)}: depletes the block with probability. */
        void drain(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, double chanceMultiplier);

        /** Original {@code requiresFracking(meta)} (= no empty block, bedrock oil). */
        boolean requiresFracking();

        /** Original {@code getUnlocalizedReserveType()}: suffix of the oil detector message ("", "_gas", "_brine"). */
        default String getUnlocalizedReserveType() {
            return switch (getReserveType()) {
                case GAS -> "_gas";
                case BRINE -> "_brine";
                default -> "";
            };
        }
    }

    /** Deposit of a block (addon {@link FluidDepositBlock}), otherwise null (HBM blocks, everything else). */
    @Nullable
    public static FluidDepositBlock fluidDepositBlock(Block block) {
        return block instanceof FluidDepositBlock d ? d : null;
    }

    /** Original {@code BlockOreFluid.getFullBlock(b) != null}: erschoepfter Addon-Lagerstaettenblock. */
    public static boolean isEmptyFluidDeposit(Block block) {
        return !DEPOSITS.isEmpty() && fullBlockOf(block) != null;
    }

    private static final List<FluidDeposit> DEPOSITS = Collections.synchronizedList(new ArrayList<>());
    /** Body -> type -> {primary, secondary} (original {@code getPrimaryFluid/getSecondaryFluid(meta)}). */
    private static final Map<ResourceLocation, Map<ReserveType, ResourceLocation[]>> DEPOSIT_FLUIDS = new ConcurrentHashMap<>();

    /** {@code empty} may be null (W-R8B-2 b: bedrock oil, fracking only). */
    public static void registerFluidDeposit(ReserveType type, Supplier<Block> full, @Nullable Supplier<Block> empty) {
        DEPOSITS.add(new FluidDeposit(Objects.requireNonNull(type), Objects.requireNonNull(full), empty));
    }

    /** Deposit for a full block, otherwise null. */
    @Nullable
    public static FluidDeposit depositOf(Block full) {
        synchronized (DEPOSITS) {
            for (FluidDeposit d : DEPOSITS) if (d.full().get() == full) return d;
        }
        return null;
    }

    /** Original {@code BlockOreFluid.getFullBlock(empty)}: full block for a depleted one, otherwise null. */
    @Nullable
    public static Block fullBlockOf(Block empty) {
        synchronized (DEPOSITS) {
            for (FluidDeposit d : DEPOSITS) if (d.emptyBlock() != null && d.emptyBlock() == empty) return d.full().get();
        }
        return null;
    }

    public static List<FluidDeposit> fluidDeposits() {
        synchronized (DEPOSITS) {
            return List.copyOf(DEPOSITS);
        }
    }

    /** Extraction fluids of a deposit on a body (fluid registry IDs, {@code secondary} may be null). */
    public static void registerDepositFluids(ResourceLocation body, ReserveType type, ResourceLocation primary, @Nullable ResourceLocation secondary) {
        DEPOSIT_FLUIDS.computeIfAbsent(body, k -> Collections.synchronizedMap(new LinkedHashMap<>()))
                .put(type, new ResourceLocation[] { Objects.requireNonNull(primary), secondary });
    }

    /** Primary fluid of the deposit on the body; null = HBM default (Earth). */
    @Nullable
    public static ResourceLocation depositPrimaryFluid(ResourceLocation body, ReserveType type) {
        Map<ReserveType, ResourceLocation[]> m = DEPOSIT_FLUIDS.get(body);
        ResourceLocation[] f = m == null ? null : m.get(type);
        return f == null ? null : f[0];
    }

    /** Secondary fluid of the deposit on the body; null = none or HBM default. */
    @Nullable
    public static ResourceLocation depositSecondaryFluid(ResourceLocation body, ReserveType type) {
        Map<ReserveType, ResourceLocation[]> m = DEPOSIT_FLUIDS.get(body);
        ResourceLocation[] f = m == null ? null : m.get(type);
        return f == null ? null : f[1];
    }

    // ───────────────────────────── Pumpen-Untergrund ─────────────────────────────

    private static final List<Supplier<Block>> PUMP_GROUND = Collections.synchronizedList(new ArrayList<>());
    private static volatile Set<Block> pumpGroundResolved = null;

    /**
     * Additional water-bearing ground for pumps (original {@code TileEntityMachinePumpBase.validBlocks}:
     * eve_silt, duna_sands, moon_turf ...). Takes effect in {@code PumpGroundCheck}.
     */
    public static void registerPumpGround(Supplier<Block> block) {
        PUMP_GROUND.add(Objects.requireNonNull(block));
        pumpGroundResolved = null;
    }

    public static boolean isExtraPumpGround(Block block) {
        if (PUMP_GROUND.isEmpty()) return false;
        Set<Block> s = pumpGroundResolved;
        if (s == null) {
            Map<Block, Boolean> m = new HashMap<>();
            synchronized (PUMP_GROUND) {
                for (Supplier<Block> b : PUMP_GROUND) m.put(b.get(), Boolean.TRUE);
            }
            s = Set.copyOf(m.keySet());
            pumpGroundResolved = s;
        }
        return s.contains(block);
    }

    // ───────────────────────────── Brick furnace speed ─────────────────────────────

    private static final Map<Supplier<? extends ItemLike>, Integer> BRICK_FURNACE_SPEED = new ConcurrentHashMap<>();
    private static volatile Map<Item, Integer> brickFurnaceResolved = null;

    /**
     * Additional entry in {@code TileEntityFurnaceBrick.burnSpeed} (original NTM Space: duna_cobble, dres_rock,
     * ike_regolith, eve_rock, moho_regolith, moon_rock, minmus_regolith, duna_sands, laythe_silt, eve_silt, moon_turf
     * at 2 each). Takes effect in {@code MachineFurnaceBrickBlockEntity.getBurnSpeed} after HBM's own entries.
     */
    public static void registerBrickFurnaceSpeed(Supplier<? extends ItemLike> item, int speed) {
        BRICK_FURNACE_SPEED.put(Objects.requireNonNull(item), speed);
        brickFurnaceResolved = null;
    }

    /** Registered brick furnace speed, 0 = none (HBM default 1). */
    public static int brickFurnaceSpeed(Item item) {
        if (BRICK_FURNACE_SPEED.isEmpty()) return 0;
        Map<Item, Integer> m = brickFurnaceResolved;
        if (m == null) {
            Map<Item, Integer> r = new HashMap<>();
            BRICK_FURNACE_SPEED.forEach((k, v) -> r.put(k.get().asItem(), v));
            m = Map.copyOf(r);
            brickFurnaceResolved = m;
        }
        return m.getOrDefault(item, 0);
    }
}
