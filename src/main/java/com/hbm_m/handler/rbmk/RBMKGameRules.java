package com.hbm_m.handler.rbmk;

//? if <26.1 {
import net.minecraft.world.level.GameRules;
//?} else {
/*import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRules;
*///?}

/**
 * The RBMK "dials" as real game rules, matching the original's {@code RBMKDials.RBMKKeys} keys
 * one for one (see {@code com.hbm.tileentity.machine.rbmk.RBMKDials}).
 *
 * <p>In the original every dial is a world game rule, so a pack or a player can retune the whole
 * reactor simulation per world with {@code /gamerule}. This port previously hard-coded them as
 * static fields with no way to change them at all, which meant e.g. the ReaSim boiler dial could
 * never be switched on and the steam inlet/outlet blocks were dead weight.</p>
 *
 * <p>Vanilla game rules only carry booleans and integers, so the boolean/int dials keep the
 * original key names verbatim here. The remaining dials are floating-point in the original and
 * live in {@link RBMKDials} as configurable statics instead.</p>
 */
public class RBMKGameRules {

    //? if <26.1 {
    public static GameRules.Key<GameRules.BooleanValue> SAVE_DIALS;
    public static GameRules.Key<GameRules.BooleanValue> REASIM_BOILERS;
    public static GameRules.Key<GameRules.BooleanValue> PERMANENT_SCRAP;
    public static GameRules.Key<GameRules.BooleanValue> DISABLE_MELTDOWNS;
    public static GameRules.Key<GameRules.BooleanValue> MELTDOWN_OVERPRESSURE;
    public static GameRules.Key<GameRules.BooleanValue> DISABLE_DEPLETION;
    public static GameRules.Key<GameRules.BooleanValue> DISABLE_XENON;

    public static GameRules.Key<GameRules.IntegerValue> COLUMN_HEIGHT;
    public static GameRules.Key<GameRules.IntegerValue> FLUX_RANGE;
    public static GameRules.Key<GameRules.IntegerValue> REASIM_RANGE;

    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;

        SAVE_DIALS = GameRules.register("dialSaveDials",
                GameRules.Category.MISC, GameRules.BooleanValue.create(true));
        REASIM_BOILERS = GameRules.register("dialReasimBoilers",
                GameRules.Category.MISC, GameRules.BooleanValue.create(false));
        PERMANENT_SCRAP = GameRules.register("dialEnablePermaScrap",
                GameRules.Category.MISC, GameRules.BooleanValue.create(true));
        DISABLE_MELTDOWNS = GameRules.register("dialDisableMeltdowns",
                GameRules.Category.MISC, GameRules.BooleanValue.create(false));
        MELTDOWN_OVERPRESSURE = GameRules.register("dialEnableMeltdownOverpressure",
                GameRules.Category.MISC, GameRules.BooleanValue.create(false));
        DISABLE_DEPLETION = GameRules.register("dialDisableDepletion",
                GameRules.Category.MISC, GameRules.BooleanValue.create(false));
        DISABLE_XENON = GameRules.register("dialDisableXenon",
                GameRules.Category.MISC, GameRules.BooleanValue.create(false));

        // The original's dialColumnHeight counts the whole column and subtracts one internally
        // (RBMKDials:96); RBMKDials#getColumnHeight below does that same conversion.
        COLUMN_HEIGHT = GameRules.register("dialColumnHeight",
                GameRules.Category.MISC, GameRules.IntegerValue.create(4));
        FLUX_RANGE = GameRules.register("dialFluxRange",
                GameRules.Category.MISC, GameRules.IntegerValue.create(5));
        REASIM_RANGE = GameRules.register("dialReasimRange",
                GameRules.Category.MISC, GameRules.IntegerValue.create(10));
    }

    /** Nur 26.x relevant (siehe dort); vor 26.1 registriert {@link #register()} direkt. */
    public static void onRegisterEvent(Object registryKey) {}

    /**
     * CE {@code RBMKDials.createDials(world, forceRecreate)} runs at server start: when the
     * {@code dialSaveDials} gamerule is false (default true), every dial gamerule is force-reset
     * to its default so an experiment on one world cannot leak into the next. This is the port's
     * counterpart for the world-start reset.
     *
     * <p>Limitation: the port's floating-point dials live in the global mod config rather than in
     * per-world game rules, so they cannot be reset per world here - only the nine gamerule dials
     * (six booleans, three integers) are reset. The vanilla rules themselves persist natively when
     * {@code dialSaveDials} is left at its default {@code true}.</p>
     */
    public static void resetDialsOnWorldStart(net.minecraft.server.MinecraftServer server) {
        if (server == null) return;
        net.minecraft.world.level.Level overworld = server.overworld();
        if (overworld == null) return;
        GameRules rules = overworld.getGameRules();
        // dialSaveDials true (the default) leaves every dial exactly as the world stored it.
        if (rules.getBoolean(SAVE_DIALS)) return;

        rules.getRule(REASIM_BOILERS).set(false, server);
        rules.getRule(PERMANENT_SCRAP).set(true, server);
        rules.getRule(DISABLE_MELTDOWNS).set(false, server);
        rules.getRule(MELTDOWN_OVERPRESSURE).set(false, server);
        rules.getRule(DISABLE_DEPLETION).set(false, server);
        rules.getRule(DISABLE_XENON).set(false, server);
        rules.getRule(COLUMN_HEIGHT).set(4, server);
        rules.getRule(FLUX_RANGE).set(5, server);
        rules.getRule(REASIM_RANGE).set(10, server);
    }
    //?} else {
    /*// [26.x] GameRule<T> statt Key<Value>; registerBoolean/registerInteger tragen direkt in BuiltInRegistries.GAME_RULE ein.
    public static GameRule<Boolean> SAVE_DIALS;
    public static GameRule<Boolean> REASIM_BOILERS;
    public static GameRule<Boolean> PERMANENT_SCRAP;
    public static GameRule<Boolean> DISABLE_MELTDOWNS;
    public static GameRule<Boolean> MELTDOWN_OVERPRESSURE;
    public static GameRule<Boolean> DISABLE_DEPLETION;
    public static GameRule<Boolean> DISABLE_XENON;

    public static GameRule<Integer> COLUMN_HEIGHT;
    public static GameRule<Integer> FLUX_RANGE;
    public static GameRule<Integer> REASIM_RANGE;

    private static boolean registered = false;

    // [26.x] BuiltInRegistries.GAME_RULE ist beim Mod-Konstruktor (MainRegistry.init) schon eingefroren
    // ("Registry is already frozen"). Registriert wird daher im RegisterEvent fuer GAME_RULE
    // (NeoForgeMainEvents#onRegister -> onRegisterEvent), waehrend NeoForge die Registries offen hat.
    public static void register() {}

    public static void onRegisterEvent(Object registryKey) {
        if (!net.minecraft.core.registries.Registries.GAME_RULE.equals(registryKey) || registered) return;
        registered = true;

        SAVE_DIALS = GameRules.registerBoolean("dial_save_dials", GameRuleCategory.MISC, true);
        REASIM_BOILERS = GameRules.registerBoolean("dial_reasim_boilers", GameRuleCategory.MISC, false);
        PERMANENT_SCRAP = GameRules.registerBoolean("dial_enable_perma_scrap", GameRuleCategory.MISC, true);
        DISABLE_MELTDOWNS = GameRules.registerBoolean("dial_disable_meltdowns", GameRuleCategory.MISC, false);
        MELTDOWN_OVERPRESSURE = GameRules.registerBoolean("dial_enable_meltdown_overpressure", GameRuleCategory.MISC, false);
        DISABLE_DEPLETION = GameRules.registerBoolean("dial_disable_depletion", GameRuleCategory.MISC, false);
        DISABLE_XENON = GameRules.registerBoolean("dial_disable_xenon", GameRuleCategory.MISC, false);

        COLUMN_HEIGHT = GameRules.registerInteger("dial_column_height", GameRuleCategory.MISC, 4, 1);
        FLUX_RANGE = GameRules.registerInteger("dial_flux_range", GameRuleCategory.MISC, 5, 1);
        REASIM_RANGE = GameRules.registerInteger("dial_reasim_range", GameRuleCategory.MISC, 10, 1);
    }

    // [26.x] Gegenstueck zu resetDialsOnWorldStart oben.
    public static void resetDialsOnWorldStart(net.minecraft.server.MinecraftServer server) {
        if (server == null || server.overworld() == null) return;
        GameRules rules = server.overworld().getGameRules();
        if (rules.get(SAVE_DIALS)) return;
        rules.set(REASIM_BOILERS, false, server);
        rules.set(PERMANENT_SCRAP, true, server);
        rules.set(DISABLE_MELTDOWNS, false, server);
        rules.set(MELTDOWN_OVERPRESSURE, false, server);
        rules.set(DISABLE_DEPLETION, false, server);
        rules.set(DISABLE_XENON, false, server);
        rules.set(COLUMN_HEIGHT, 4, server);
        rules.set(FLUX_RANGE, 5, server);
        rules.set(REASIM_RANGE, 10, server);
    }
    *///?}
}
