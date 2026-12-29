package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListenerDamageModResult;

public class CBuffSacredAura extends CBuffAuraBase {
	private final float healingFactor;
	private final Resistance resistance;
	/** Null in a game saved before the aura had these. */
	private final CStatChanges changes;

	public CBuffSacredAura(final int handleId, final War3ID alias, final float magicResistance,
			final float healingFactor, final CStatChanges changes) {
		super(handleId, alias, alias);
		this.healingFactor = healingFactor;
		this.resistance = new Resistance(magicResistance);
		this.changes = changes;
	}

	/** A class and not a lambda, so that a saved game keeps the listener the unit holds. */
	private static final class Resistance implements CUnitAttackDamageTakenModificationListener {
		private final float magicResistance;

		private Resistance(final float magicResistance) {
			this.magicResistance = magicResistance;
		}

		@Override
		public CUnitAttackDamageTakenModificationListenerDamageModResult onDamage(final CSimulation simulation,
				final CUnit attacker, final CUnit target, final CDamageFlags flags, final CAttackType attackType,
				final CDamageType damageType, final CUnitAttackDamageTakenModificationListenerDamageModResult result) {
			if (attackType == CAttackType.SPELLS) {
				result.setDamageMultiplier(result.getDamageMultiplier() * (1f - this.magicResistance));
			}
			return result;
		}
	}

	@Override
	public void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addHealingReceivedFactor(this.healingFactor);
		unit.addDamageTakenModificationListener(this.resistance);
		if (this.changes != null) {
			this.changes.give(game, unit);
		}
	}

	@Override
	public void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeHealingReceivedFactor(this.healingFactor);
		unit.removeDamageTakenModificationListener(this.resistance);
		if (this.changes != null) {
			this.changes.take(game, unit);
		}
	}
}
