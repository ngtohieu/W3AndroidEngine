package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;

/**
 * Measured on 1.29: the shot of a tower that is in the air when its target goes out of sight with Wind Walk does not
 * hit it. The missiles that follow the unit fly on to where it is now.
 */
public class ABActionEscapeAttackMissiles implements ABAction {
	private ABUnitCallback unit;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CUnit escaping = this.unit.callback(game, caster, localStore, castId);
		sendPast(game.getProjectiles(), escaping);
		sendPast(game.getPendingProjectiles(), escaping);
	}

	private static void sendPast(final List<CEffect> effects, final CUnit escaping) {
		for (final CEffect effect : effects) {
			if (effect instanceof CAttackProjectile) {
				final CAttackProjectile missile = (CAttackProjectile) effect;
				if ((missile.getTarget() == escaping) && missile.isHomingEnabled()) {
					missile.setTarget(new AbilityPointTarget(escaping.getX(), escaping.getY()));
				}
			}
		}
	}
}
