package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/**
 * How far an autocast looks for its target: the acquisition range of the unit's type, whatever a trigger gave this
 * unit (for a computer player's unit not below a minimum), and no farther than the ability can be cast while the unit
 * cannot move.
 */
public class ABCallbackGetUnitAutoCastSearchRange extends ABFloatCallback {
	private static final float COMPUTER_MINIMUM_RANGE = 600;

	private ABUnitCallback unit;
	/** Looked at instead of the type's acquisition range when given. */
	private ABFloatCallback range;

	@Override
	public Float callback(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		final CUnit theUnit = this.unit.callback(game, caster, localStore, castId);
		float searchRange = this.range != null ? this.range.callback(game, caster, localStore, castId)
				: theUnit.getUnitType().getDefaultAcquisitionRange();
		if ((this.range == null) && (searchRange < COMPUTER_MINIMUM_RANGE)
				&& (game.getPlayer(theUnit.getPlayerIndex()).getController() == CMapControl.COMPUTER)) {
			searchRange = COMPUTER_MINIMUM_RANGE;
		}
		if (theUnit.isMovementDisabled()) {
			final AbilityBuilderAbility ability = (AbilityBuilderAbility) localStore.get(ABLocalStoreKeys.ABILITY);
			return Math.min(searchRange, ability.getCastRange());
		}
		return searchRange;
	}

}
