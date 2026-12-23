package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

public interface CUnitAttackFinalDamageTakenModificationListener {
	public float onDamage(final CSimulation simulation, CUnit attacker, CUnit target, final CDamageFlags flags, CAttackType attackType, CDamageType damageType, float previousDamage);

	/** One of {@link CDamageTakenPhase}. */
	default int getPhase() {
		return CDamageTakenPhase.SHIELD;
	}

	/** Changes the damage of the hit so far; an effect that ends its phase says so in the result. */
	default void apply(final CSimulation simulation, final CUnit attacker, final CUnit target,
			final CDamageFlags flags, final CAttackType attackType, final CDamageType damageType,
			final CUnitAttackDamageTakenModificationListenerDamageModResult result) {
		result.setTotalDamage(onDamage(simulation, attacker, target, flags, attackType, damageType,
				result.computeFinalDamage()));
	}
}
