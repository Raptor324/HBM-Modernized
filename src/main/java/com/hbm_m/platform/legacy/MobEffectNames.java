package com.hbm_m.platform.legacy;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

/**
 * [26.x] Alte {@code MobEffects}-Namen (1.21.1) auf die neuen Konstanten.
 *
 * <p>Stonecutter schreibt {@code MobEffects.DAMAGE_BOOST} zu {@code MobEffectNames.DAMAGE_BOOST} um
 * (Regel {@code mc26_mobeffects}). Die Feldnamen müssen den alten Namen entsprechen, sonst greift die
 * Rückwärts-Regel nicht.
 */
public final class MobEffectNames {

	public static final Holder<MobEffect> MOVEMENT_SPEED = MobEffects.SPEED;
	public static final Holder<MobEffect> MOVEMENT_SLOWDOWN = MobEffects.SLOWNESS;
	public static final Holder<MobEffect> DIG_SPEED = MobEffects.HASTE;
	public static final Holder<MobEffect> DIG_SLOWDOWN = MobEffects.MINING_FATIGUE;
	public static final Holder<MobEffect> DAMAGE_BOOST = MobEffects.STRENGTH;
	public static final Holder<MobEffect> HEAL = MobEffects.INSTANT_HEALTH;
	public static final Holder<MobEffect> HARM = MobEffects.INSTANT_DAMAGE;
	public static final Holder<MobEffect> JUMP = MobEffects.JUMP_BOOST;
	public static final Holder<MobEffect> CONFUSION = MobEffects.NAUSEA;
	public static final Holder<MobEffect> DAMAGE_RESISTANCE = MobEffects.RESISTANCE;

	private MobEffectNames() {}
}
