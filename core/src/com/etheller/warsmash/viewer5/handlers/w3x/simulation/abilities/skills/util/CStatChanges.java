package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonusSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CDamageTakenPhase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackFinalDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** All that a buff or a passive ability changes on its unit, given and taken as one. A share is 0.25 for 25%. */
public final class CStatChanges implements CUnitBonusSource {
	private final List<NonStackingStatBuff> stats = new ArrayList<>();
	private final List<CUnitBonus> bonuses = new ArrayList<>();
	private final List<Float> bonusValues = new ArrayList<>();
	private final List<StateModBuff> states = new ArrayList<>();
	private float damageTakenShare;
	private DamageTaken damageTaken;
	private Undying undying;

	/** Adds up with what other effects give. */
	public CStatChanges stat(final NonStackingStatBuffType type, final float value) {
		return stat(type, NonStackingStatBuff.ALLOW_STACKING_KEY, value);
	}

	/** Of the effects with one key only the strongest counts. */
	public CStatChanges stat(final NonStackingStatBuffType type, final String key, final float value) {
		if (value != 0) {
			this.stats.add(new NonStackingStatBuff(type, key, value));
		}
		return this;
	}

	public CStatChanges attackDamage(final float value) {
		return stat(NonStackingStatBuffType.MELEEATK, value).stat(NonStackingStatBuffType.RNGDATK, value);
	}

	public CStatChanges attackDamageShare(final float share) {
		return stat(NonStackingStatBuffType.MELEEATKPCT, share).stat(NonStackingStatBuffType.RNGDATKPCT, share);
	}

	/** In the unit of the kind: a share or percent. */
	public CStatChanges bonus(final CUnitBonus kind, final float value) {
		if (value != 0) {
			this.bonuses.add(kind);
			this.bonusValues.add(value);
		}
		return this;
	}

	public CStatChanges state(final StateModBuffType type) {
		this.states.add(new StateModBuff(type, 1));
		return this;
	}

	/** Damage of any kind that is not taken; less than 0 for more damage. */
	public CStatChanges damageReduction(final float share) {
		this.damageTakenShare -= share;
		return this;
	}

	/** Damage of spells that is not taken; less than 0 for more damage. */
	public CStatChanges spellResistance(final float share) {
		return bonus(CUnitBonus.SPELL_DAMAGE_TAKEN_SHARE, share);
	}

	/** No damage takes the last hit point of the unit. */
	public CStatChanges undying() {
		this.undying = new Undying();
		return this;
	}

	@Override
	public float getBonus(final CUnitBonus kind) {
		float bonus = 0;
		for (int i = 0; i < this.bonuses.size(); i++) {
			if (this.bonuses.get(i) == kind) {
				bonus += this.bonusValues.get(i);
			}
		}
		return bonus;
	}

	public void give(final CSimulation game, final CUnit unit) {
		for (final NonStackingStatBuff stat : this.stats) {
			unit.addNonStackingStatBuff(game, stat);
		}
		if (!this.bonuses.isEmpty()) {
			unit.addBonusSource(this);
		}
		for (final StateModBuff state : this.states) {
			unit.addStateModBuff(state);
			unit.computeUnitState(game, state.getBuffType());
		}
		if (this.damageTakenShare != 0) {
			this.damageTaken = new DamageTaken(Math.max(0, 1f + this.damageTakenShare));
			unit.addDamageTakenModificationListener(this.damageTaken);
		}
		if (this.undying != null) {
			unit.addFinalDamageTakenModificationListener(this.undying);
		}
	}

	public void take(final CSimulation game, final CUnit unit) {
		for (final NonStackingStatBuff stat : this.stats) {
			unit.removeNonStackingStatBuff(game, stat);
		}
		if (!this.bonuses.isEmpty()) {
			unit.removeBonusSource(this);
		}
		for (final StateModBuff state : this.states) {
			unit.removeStateModBuff(state);
			unit.computeUnitState(game, state.getBuffType());
		}
		if (this.damageTaken != null) {
			unit.removeDamageTakenModificationListener(this.damageTaken);
			this.damageTaken = null;
		}
		if (this.undying != null) {
			unit.removeFinalDamageTakenModificationListener(this.undying);
		}
	}

	/** A class and not a lambda, so that a saved game keeps the listener the unit holds. */
	private static final class DamageTaken implements CUnitAttackDamageTakenModificationListener {
		private final float factor;

		private DamageTaken(final float factor) {
			this.factor = factor;
		}

		@Override
		public CUnitAttackDamageTakenModificationListenerDamageModResult onDamage(final CSimulation simulation,
				final CUnit attacker, final CUnit target, final CDamageFlags flags, final CAttackType attackType,
				final CDamageType damageType,
				final CUnitAttackDamageTakenModificationListenerDamageModResult result) {
			result.setTotalDamage(result.computeFinalDamage() * this.factor);
			return result;
		}

		@Override
		public int getPhase() {
			return CDamageTakenPhase.DEFEND;
		}
	}

	private static final class Undying implements CUnitAttackFinalDamageTakenModificationListener {
		@Override
		public float onDamage(final CSimulation simulation, final CUnit attacker, final CUnit target,
				final CDamageFlags flags, final CAttackType attackType, final CDamageType damageType,
				final float previousDamage) {
			return Math.min(previousDamage, Math.max(0, target.getLife() - 1f));
		}

		@Override
		public int getPhase() {
			return CDamageTakenPhase.LAST;
		}
	}
}
