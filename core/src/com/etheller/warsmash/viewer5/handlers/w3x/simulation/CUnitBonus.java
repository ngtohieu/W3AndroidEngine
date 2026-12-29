package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

/**
 * A number that items and hero skills raise on their unit. Shares are fractions (0.04 for 4 %), chances and critical
 * damage are in percent. All sources of one kind add up.
 */
public enum CUnitBonus {
	/** Added to each hit of the unit's spells. */
	SPELL_DAMAGE,
	SPELL_DAMAGE_SHARE,
	/** The share by which the cooldowns of the unit's own spells are shorter. */
	COOLDOWN_SHARE,
	/** The share by which bad buffs on the unit are shorter. */
	BAD_BUFF_TIME_SHARE,
	/** The mana each cast costs less. */
	MANA_COST,
	MANA_COST_SHARE,
	SPELL_CRITICAL_CHANCE,
	SPELL_CRITICAL_DAMAGE,
	ATTACK_CRITICAL_CHANCE,
	ATTACK_CRITICAL_DAMAGE,
	/** The share of spell damage the unit does not take. */
	SPELL_DAMAGE_TAKEN_SHARE,
	SPELL_LIFE_STEAL_SHARE,
	ATTACK_LIFE_STEAL_SHARE,
	EVASION_SHARE,
	/** What the unit is healed more by, as a share: 0.3 for the factor 1.3. */
	HEALING_RECEIVED_SHARE
}
