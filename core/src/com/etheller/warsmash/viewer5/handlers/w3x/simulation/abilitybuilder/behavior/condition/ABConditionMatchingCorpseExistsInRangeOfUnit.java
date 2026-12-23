package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition;

import java.util.List;
import java.util.Map;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs.FootprintReach;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs.UnitAndRange;

public class ABConditionMatchingCorpseExistsInRangeOfUnit extends ABCondition {
	private static final Rectangle recycleRect = new Rectangle();

	private ABUnitCallback originUnit;
	private ABFloatCallback range;
	private List<ABCondition> conditions;
	/** Whether the range counts between the pathing footprints instead of the collision sizes. */
	private ABBooleanCallback fromFootprint;

	@Override
	public Boolean callback(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		CUnit originUnitTarget = originUnit.callback(game, caster, localStore, castId);
		Float rangeVal = range.callback(game, caster, localStore, castId);
		
		final UnitAndRange ur = new UnitAndRange();
		
		final boolean footprints = (this.fromFootprint != null)
				&& this.fromFootprint.callback(game, caster, localStore, castId);
		final float halfWidth = footprints ? FootprintReach.searchHalfWidth(originUnitTarget, rangeVal) : rangeVal;
		recycleRect.set(originUnitTarget.getX() - halfWidth, originUnitTarget.getY() - halfWidth, halfWidth * 2,
				halfWidth * 2);
		game.getWorldCollision().enumCorpsesInRect(recycleRect, new CUnitEnumFunction() {
			@Override
			public boolean call(final CUnit enumUnit) {
				if (footprints ? FootprintReach.canReach(originUnitTarget, enumUnit, rangeVal)
						: originUnitTarget.canReach(enumUnit, rangeVal)) {
					if (ur.getUnit() == null) {
						if (conditions != null) {
							boolean result = true;
							localStore.put(ABLocalStoreKeys.matchingUnit(castId), enumUnit);
							for (ABCondition condition : conditions) {
								result = result && condition.callback(game, caster, localStore, castId);
							}
							localStore.remove(ABLocalStoreKeys.matchingUnit(castId));
							if (result) {
								ur.setUnit(enumUnit);
							}
						} else {
							ur.setUnit(enumUnit);
						}
					}
				}
				return ur.getUnit() != null;
			}
		});
		return ur.getUnit() != null;
	}

}
