package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonusSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;

/** A passive that does nothing but raise one number of its unit, or a chance and the strength that goes with it. */
public class CAbilityUnitBonus extends CAbilityPassiveSpellBase implements CUnitBonusSource {
	/** What the first two data fields of the ability mean. */
	public enum Data {
		/** The bonus. */
		VALUE,
		/** Points of the first kind when the second field is 1, else a share of the second kind. */
		POINTS_OR_SHARE,
		/** The bonus of the first kind, then that of the second. */
		TWO_VALUES,
		/** A factor, of which the bonus is what it is over 1. */
		FACTOR
	}

	private final Data data;
	private final CUnitBonus first;
	private final CUnitBonus second;
	private float firstValue;
	private float secondValue;

	public CAbilityUnitBonus(final int handleId, final War3ID alias, final Data data, final CUnitBonus first,
			final CUnitBonus second) {
		super(handleId, alias, alias);
		this.data = data;
		this.first = first;
		this.second = second;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		final float dataA = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		final float dataB = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		switch (this.data) {
		case POINTS_OR_SHARE:
			this.firstValue = dataB == 1 ? dataA : 0;
			this.secondValue = dataB == 1 ? 0 : dataA;
			break;
		case TWO_VALUES:
			this.firstValue = dataA;
			this.secondValue = dataB;
			break;
		case FACTOR:
			this.firstValue = dataA - 1;
			break;
		default:
			this.firstValue = dataA;
			break;
		}
	}

	@Override
	public float getBonus(final CUnitBonus kind) {
		return kind == this.first ? this.firstValue : kind == this.second ? this.secondValue : 0;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addBonusSource(this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removeBonusSource(this);
	}
}
