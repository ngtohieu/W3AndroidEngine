package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;

/** An ability whose effect is done by its order itself or by its presence, and that a unit can cast without either. */
public interface COrderlessEffect {
	/** The effect alone, with no spell events, mana or cooldown. The target is null when there is none. */
	void doOrderlessEffect(CSimulation game, CUnit caster, AbilityTarget target);
}
