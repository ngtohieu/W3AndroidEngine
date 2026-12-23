package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.buff;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.buffcallbacks.ABBuffCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;

public class ABActionAddBuff implements ABSingleAction {

	private ABUnitCallback target;
	private ABBuffCallback buff;
	/** Run when the unit did not take the buff itself: it only renewed an equal one, or the unit is gone. */
	private List<ABAction> onNotAdded;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CBuff ability = this.buff.callback(game, caster, localStore, castId);
		final CUnit targetUnit = this.target.callback(game, caster, localStore, castId);
		if ((ability != null) && (targetUnit != null)) {
			targetUnit.add(game, ability);
			localStore.put(ABLocalStoreKeys.LASTADDEDBUFF, ability);
			if ((this.onNotAdded != null) && !hasItself(targetUnit, ability)) {
				for (final ABAction action : this.onNotAdded) {
					action.runAction(game, caster, localStore, castId);
				}
			}
		}
	}

	private static boolean hasItself(final CUnit unit, final CBuff buff) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability == buff) {
				return true;
			}
		}
		return false;
	}

	@Override
	public String generateJassEquivalent(final JassTextGenerator jassTextGenerator) {
		return "AddUnitBuffAU(" + this.target.generateJassEquivalent(jassTextGenerator) + ", "
				+ jassTextGenerator.getTriggerLocalStore() + ", " + this.buff.generateJassEquivalent(jassTextGenerator)
				+ ")";
	}
}
