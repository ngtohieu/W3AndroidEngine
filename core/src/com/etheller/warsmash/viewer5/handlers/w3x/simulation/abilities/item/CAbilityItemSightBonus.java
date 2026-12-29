package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;

/**
 * Sight bonus: Data A is added to the unit's sight radius by day and by night, without an upper limit.
 */
public class CAbilityItemSightBonus extends CAbilityPassiveSpellBase {
	private float sightBonus;
	/** The unit that has the bonus, null while none does. */
	private CUnit holder;

	public CAbilityItemSightBonus(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
		setIconShowing(false);
	}

	/** Also called while a unit has the ability, for another level or a value set by a script. */
	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		final float before = this.sightBonus;
		this.sightBonus = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		if (this.holder != null) {
			this.holder.addSightBonus(this.sightBonus - before);
		}
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.holder = unit;
		unit.addSightBonus(game, this.sightBonus);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		this.holder = null;
		unit.addSightBonus(game, -this.sightBonus);
	}
}
