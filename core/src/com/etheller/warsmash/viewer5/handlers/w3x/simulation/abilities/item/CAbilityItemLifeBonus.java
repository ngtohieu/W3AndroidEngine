package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractCAbilityPassiveNoOrders;

public class CAbilityItemLifeBonus extends AbstractCAbilityPassiveNoOrders {
	private int lifeBonus;

	public CAbilityItemLifeBonus(final int handleId, final War3ID code, final War3ID alias, final int lifeBonus) {
		super(handleId, code, alias);
		this.lifeBonus = lifeBonus;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addMaxLifeRelative(game, this.lifeBonus);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.addMaxLifeRelative(game, -this.lifeBonus);
	}

	public void setLifeBonus(final CSimulation game, final CUnit unit, final int lifeBonus) {
		final boolean gives = !unit.isSwitchedOff(this);
		if (gives) {
			onRemove(game, unit);
		}
		this.lifeBonus = lifeBonus;
		if (gives) {
			onAdd(game, unit);
		}
	}

}
