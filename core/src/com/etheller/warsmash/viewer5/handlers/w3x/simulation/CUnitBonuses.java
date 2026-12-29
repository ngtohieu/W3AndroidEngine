package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.TextTagConfigType;

/**
 * What the bonuses of a unit ({@link CUnitBonus}) do to its spells, attacks, cooldowns, mana costs and buffs. A unit
 * without a source of them has everything as before and draws no random number.
 */
public final class CUnitBonuses {
	/** Not measured: a critical hit without more critical damage, in percent of the hit. */
	public static final float BASE_CRITICAL_DAMAGE = 200f;
	/** Not measured: the share cooldowns are shortened by at most. */
	public static final float MAX_COOLDOWN_SHARE = 0.8f;
	/** Not measured: the share bad buffs are shortened by at most. */
	public static final float MAX_BAD_BUFF_TIME_SHARE = 0.9f;
	/** Not measured: whether the cooldowns of carried items are shortened too. */
	private static final boolean SHORTENS_ITEM_COOLDOWNS = false;
	/** Not measured: whether an attack that a skill made critical already may become so once more. */
	private static final boolean CRITICAL_TWICE = false;

	private CUnitBonuses() {
	}

	/** The bonus of this kind from all sources of the unit. */
	public static float get(final CUnit unit, final CUnitBonus kind) {
		final List<CUnitBonusSource> sources = unit.bonusSources;
		if (sources == null) {
			return 0;
		}
		float bonus = 0;
		for (int i = 0, n = sources.size(); i < n; i++) {
			bonus += sources.get(i).getBonus(kind);
		}
		return bonus;
	}

	/** The cooldown a cast of the unit's ability starts. */
	public static float cooldown(final CUnit unit, final CAbility ability, final float cooldown) {
		if ((unit.bonusSources == null) || (!SHORTENS_ITEM_COOLDOWNS && (ability.getItem() != null))) {
			return cooldown;
		}
		final float share = get(unit, CUnitBonus.COOLDOWN_SHARE);
		return share == 0 ? cooldown : cooldown * (1 - Math.min(share, MAX_COOLDOWN_SHARE));
	}

	/** The mana a cast that costs this much takes from the unit. */
	public static int manaCost(final CUnit unit, final int manaCost) {
		if ((unit.bonusSources == null) || (manaCost <= 0)) {
			return manaCost;
		}
		final float cost = (manaCost * (1 - get(unit, CUnitBonus.MANA_COST_SHARE))) - get(unit, CUnitBonus.MANA_COST);
		return Math.max(0, Math.round(cost));
	}

	/** How long a buff that is to last this long stays on the unit. */
	public static float buffTime(final CUnit unit, final boolean positive, final float duration) {
		if ((unit.bonusSources == null) || positive) {
			return duration;
		}
		final float share = get(unit, CUnitBonus.BAD_BUFF_TIME_SHARE);
		return share == 0 ? duration : duration * (1 - Math.min(share, MAX_BAD_BUFF_TIME_SHARE));
	}

	static boolean isSpellDamage(final CDamageFlags flags, final CAttackType attackType) {
		return (flags != null) && flags.isSpell() && !flags.isAttack() && (attackType == CAttackType.SPELLS);
	}

	/** A hit of the caster's spell with what the caster adds to it, before anything of the unit hit. */
	static float spellDamage(final CSimulation simulation, final CUnit caster, final float damage) {
		float raised = (damage * (1 + get(caster, CUnitBonus.SPELL_DAMAGE_SHARE)))
				+ get(caster, CUnitBonus.SPELL_DAMAGE);
		if (roll(simulation, get(caster, CUnitBonus.SPELL_CRITICAL_CHANCE))) {
			raised *= criticalFactor(caster, CUnitBonus.SPELL_CRITICAL_DAMAGE);
			simulation.spawnTextTag(caster, caster.getPlayerIndex(), TextTagConfigType.CRITICAL_STRIKE,
					Math.round(raised));
		}
		return raised;
	}

	static float spellDamageTakenFactor(final CUnit unit) {
		return Math.max(0, 1 - get(unit, CUnitBonus.SPELL_DAMAGE_TAKEN_SHARE));
	}

	static void stealLifeBySpell(final CSimulation simulation, final CUnit caster, final float damage) {
		final float share = get(caster, CUnitBonus.SPELL_LIFE_STEAL_SHARE);
		if ((share > 0) && CIllusionRules.canRestoreLife(simulation, caster)) {
			caster.heal(simulation, damage * share);
		}
	}

	/** Lets an attack that hits be critical by the attacker's bonuses. */
	public static void rollCriticalAttack(final CSimulation simulation, final CUnit attacker,
			final CUnitAttackPreDamageListenerDamageModResult result) {
		if ((attacker.bonusSources == null) || result.isMiss()
				|| (!CRITICAL_TWICE && (result.getDamageMultiplier() > 1))) {
			return;
		}
		if (roll(simulation, get(attacker, CUnitBonus.ATTACK_CRITICAL_CHANCE))) {
			result.setDamageMultiplier(result.getDamageMultiplier()
					* criticalFactor(attacker, CUnitBonus.ATTACK_CRITICAL_DAMAGE));
		}
	}

	private static float criticalFactor(final CUnit unit, final CUnitBonus moreDamage) {
		return (BASE_CRITICAL_DAMAGE + get(unit, moreDamage)) / 100f;
	}

	/** Whether the unit evades an attack by its bonus. */
	static boolean evades(final CSimulation simulation, final CUnit unit) {
		return roll(simulation, get(unit, CUnitBonus.EVASION_SHARE) * 100);
	}

	/** The art of the bonus on its unit: that of its oldest source, once. */
	public static void showArt(final CSimulation simulation, final CUnit unit, final CUnitBonus kind) {
		final List<CUnitBonusSource> sources = unit.bonusSources;
		if (sources == null) {
			return;
		}
		for (int i = 0, n = sources.size(); i < n; i++) {
			final CUnitBonusSource source = sources.get(i);
			if ((source instanceof CAbility) && (source.getBonus(kind) > 0)) {
				simulation.createTemporarySpellEffectOnUnit(unit, ((CAbility) source).getAlias(), CEffectType.TARGET);
				return;
			}
		}
	}

	private static boolean roll(final CSimulation simulation, final float percent) {
		return (percent > 0) && ((simulation.getSeededRandom().nextFloat() * 100) < percent);
	}
}
