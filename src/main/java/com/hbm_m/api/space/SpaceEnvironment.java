package com.hbm_m.api.space;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * Environment queries from HBM logic for space addons (NTM Space: {@code CelestialBody}, {@code CBT_Atmosphere},
 * {@code AstronomyUtil}, {@code WorldProviderCelestial}).
 *
 * <p>Every method has a default = <b>Earth</b>, so NTM Modernized behaves identically without an addon.
 * An addon sets exactly one implementation via {@link SpaceApi#setEnvironment(SpaceEnvironment)} and overrides
 * only what it needs. Only vanilla types in signatures - identical on 1.20.1-forge and 1.21.1-neoforge.
 *
 * <p>All methods must be callable on both server <b>and</b> client (jetpacks/wings run on both sides,
 * sky only on the client) and must not expect {@code level == null}.
 */
public interface SpaceEnvironment {

    /**
     * Standard gravity in NTM units (1:1 {@code AstronomyUtil.STANDARD_GRAVITY = 1.6F} = 0.08 blocks/tick^2).
     * Thresholds in the original (e.g., {@code WingsMurk}: {@code > 1.5F}, {@code < 0.2F}) refer to this unit.
     */
    float STANDARD_GRAVITY = 1.6F;
    /** 1:1 {@code AstronomyUtil.PLAYER_GRAVITY_MODIFIER}: converts m/s^2 -> NTM unit. */
    float PLAYER_GRAVITY_MODIFIER = STANDARD_GRAVITY / 9.81F;
    /** Earth atmospheric pressure in atm. */
    double STANDARD_PRESSURE = 1.0D;
    /** Raumtemperatur in Grad Celsius (= {@code FluidType.ROOM_TEMPERATURE}). */
    int STANDARD_TEMPERATURE = 20;

    /** Identifier of Earth (default celestial body without addon). */
    ResourceLocation EARTH = ResourceLocation.fromNamespaceAndPath("hbm_m", "earth");
    /** HBM water ({@code ModFluids.WATER}), default water table for pumps. */
    ResourceLocation HBM_WATER = ResourceLocation.fromNamespaceAndPath("hbm_m", "water");
    /** HBM air ({@code ModFluids.AIR}); on Earth, the sole atmospheric constituent at {@link #STANDARD_PRESSURE}. */
    ResourceLocation HBM_AIR = ResourceLocation.fromNamespaceAndPath("hbm_m", "air");

    // ───────────────────────────── Gravity / Orbit ─────────────────────────────

    /** Local gravity in NTM units ({@link #STANDARD_GRAVITY} = Earth), original {@code CelestialBody.getGravity}. */
    default float gravity(Level level, BlockPos pos) { return STANDARD_GRAVITY; }

    /**
     * Gravity for a living entity (original {@code CelestialBody.getGravity(EntityLivingBase)}: aquatic mobs always
     * standard, in orbit station gravity or 0). Default: {@link #gravity(Level, BlockPos)} at its position.
     */
    default float gravity(LivingEntity entity) { return gravity(entity.level(), entity.blockPosition()); }

    /** true = orbit dimension (no tipping of machines, no water table, no atmosphere). Original {@code CelestialBody.inOrbit}. */
    default boolean inOrbit(Level level) { return false; }

    // ───────────────────────────── Atmosphaere ─────────────────────────────

    /** Total atmospheric pressure at position in atm (cooling towers, condenser, fan, intake). */
    default double pressure(Level level, BlockPos pos) { return STANDARD_PRESSURE; }

    /**
     * Partial pressure of a gas (fluid registry ID) in atm, original {@code CBT_Atmosphere.getFluidPressure} or
     * {@code AtmosphereBlob}. Earth: {@link #HBM_AIR} = {@link #pressure(Level, BlockPos)}, everything else 0.
     */
    default double gasPressure(Level level, BlockPos pos, ResourceLocation fluid) {
        return HBM_AIR.equals(fluid) ? pressure(level, pos) : 0.0D;
    }

    /**
     * Original {@code TileEntityMachineBase.breatheAir(world, x, y, z, amount)}: true = enough oxygen at position
     * for combustion (air >= 0.19 atm or O2 >= 0.09 atm in atmosphere or sealed room); consumes
     * {@code amount} mB from a sealed room. {@code amount = 0} only checks. Earth: always true.
     */
    default boolean consumeOxygen(Level level, BlockPos pos, int amount) { return true; }

    /** Emit gas into the environment (original {@code CelestialBody.emitGas}: torches, fans, EntityChemical). Earth: no-op. */
    default void emitGas(Level level, BlockPos pos, ResourceLocation fluid, int mb) { }

    /**
     * Pressure of the <b>body</b> atmosphere in atm, excluding sealed rooms (original {@code TileEntityCondenser} /
     * {@code MachineCondenser}/{@code MachineTower*}: {@code CelestialBody.inOrbit(world) || CBT_Atmosphere == null}
     * -> 0, otherwise {@code atmosphere.getPressure()}). Condenser and cooling towers evaporate below 0.01 atm.
     * Earth: {@link #STANDARD_PRESSURE}.
     */
    default double bodyPressure(Level level) { return STANDARD_PRESSURE; }

    /**
     * Original {@code TileEntityMachineIntake.canCompress}: false if pressure at position <= 0.01 atm; {@code mb = 0}
     * only checks (tank full). Otherwise, outside sealed rooms, capture {@code mb} of the body atmosphere's main gas
     * ({@code FT_Gaseous.capture}) -> true; inside a room, consume {@code mb} from a non-pressurized room with
     * >= 0.1 atm -> true, else false. Earth: always true.
     */
    default boolean drawAtmosphere(Level level, BlockPos pos, int mb) { return true; }

    // ───────────────────────────── Lebewesen / Pflanzen ─────────────────────────────

    /**
     * Server tick per living entity at the original hook point ({@code EntityEffectHandler.onUpdate}, after time bomb,
     * 528 nether fire, and crater biome radiation): {@code getAtmosphereCached}, {@code handleOxy} (suffocation),
     * {@code handleCorrosion} (corrosive atmosphere). Earth: no-op.
     */
    default void onLivingTick(LivingEntity entity) { }

    /**
     * Space API (W-R4b-2): living entity is standing in a decontamination shower ({@code DeconBlockEntity}, every server tick,
     * after HBM's own cleansing). Original NTM Space {@code TileEntityDecon.deconNeutron}: body neutron activation
     * {@code * 0.899916} (with radiation {@code neut / 20}) and {@code HazardTypeNeutron.decay} on inventory items.
     */
    default void onDecontaminate(LivingEntity entity) { }

    /**
     * Ambient radiation in RAD/s at a living entity's position (original {@code EntityEffectHandler.handleRadiationFX}:
     * in body/orbit dimensions with sky light >= 14, {@code (sunPower - pressure * 4) * celestialRadMultiplier}).
     * HBM takes the greater of chunk/nether radiation and this value. Earth: 0.
     */
    default float ambientRadiation(Level level, BlockPos pos) { return 0.0F; }

    /**
     * Original {@code EntityChemical} (seed slurry): dirt turns into grass only if the body atmosphere contains air,
     * Duna air, CO2, or O2. Earth: true.
     */
    default boolean supportsPlantGrowth(Level level, BlockPos pos) { return true; }

    /**
     * After grass growth from seed slurry (original {@code ChunkAtmosphereManager.addGrowth(world, grass, x, y, z,
     * 4, 6)} and conversion of CO2/Duna air -> air by {@code GRASS_GROWTH_CONVERSION * 24} mB). Earth: no-op.
     */
    default void onPlantGrowth(Level level, BlockPos pos) { }

    /**
     * A chemical thrower jet ({@code EntityChemical}) hits a block (original: {@code FT_Terraformer} converts
     * {@code getTargetBlock()} to dirt and reports growth). Called after all HBM effects. Earth: no-op.
     */
    default void onChemicalImpact(Level level, BlockPos pos, net.minecraft.world.level.material.Fluid fluid) { }

    /** Umgebungstemperatur in Grad Celsius (Original {@code CBT_Temperature}). Erde: {@link #STANDARD_TEMPERATURE}. */
    default int temperature(Level level, BlockPos pos) { return STANDARD_TEMPERATURE; }

    // ───────────────────────────── Sun / Sky / Bodies ─────────────────────────────

    /**
     * Relative solar power (original {@code WorldProviderCelestial.getSunPower(provider, x, z)}: distance to sun,
     * eclipse, station-dependent in orbit). Earth: 1.0.
     */
    default float solarIntensity(Level level, BlockPos pos) { return 1.0F; }

    /** Identifier of the dimension's celestial body (bedrock ores, satellites, resources). Earth: {@link #EARTH}. */
    default ResourceLocation body(Level level) { return EARTH; }

    /**
     * Celestial body beneath a position (original {@code CelestialBody.getTarget}: in orbit, the body orbited by
     * the station at that position). Default: {@link #body(Level)}.
     */
    default ResourceLocation targetBody(Level level, BlockPos pos) { return body(level); }

    /**
     * true = the addon renders this dimension's sky itself; HBM skybox additions ({@code RenderNTMSkybox}) and
     * the impact sky (dust/fire mixins) stay disabled. Queried client-side only. Earth: false.
     */
    default boolean overridesSky(Level level) { return false; }

    /**
     * Water table fluid (fluid registry ID) for pumps and the infinite barrel (original {@code CBT_Water});
     * {@code null} = no water table (pump does not run). Earth: {@link #HBM_WATER}.
     */
    @Nullable
    default ResourceLocation waterTableFluid(Level level) { return HBM_WATER; }

    /**
     * W-R9A-5: Catch of the fish grenade on this body (original {@code ModEventHandler.updateFish} +
     * {@code WorldProviderCelestial.getFish}; as in the original, the grenade always rolls from the fish category).
     * {@code null} = vanilla loot table {@code gameplay/fishing/fish}. Earth: null. Server-side only.
     */
    @Nullable
    default net.minecraft.world.item.ItemStack fishingOverride(Level level, net.minecraft.util.RandomSource random) { return null; }
}
