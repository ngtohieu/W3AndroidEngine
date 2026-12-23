package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractCAbilityPassiveNoOrders;

public class CAbilityItemDefenseBonus extends AbstractCAbilityPassiveNoOrders {
	private int defenseBonus;

	public CAbilityItemDefenseBonus(final int handleId, final War3ID code, final War3ID alias, final int defenseBonus) {
		super(handleId, code, alias);
		this.defenseBonus = defenseBonus;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		if (givesArmor(game, unit)) {
			unit.setTemporaryDefenseBonus(unit.getTemporaryDefenseBonus() + this.defenseBonus);
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		if (givesArmor(game, unit)) {
			unit.setTemporaryDefenseBonus(unit.getTemporaryDefenseBonus() - this.defenseBonus);
		}
	}

	/** Measured: an illusion's copy of the item gives it no armor while the map's constants say so. */
	private static boolean givesArmor(final CSimulation game, final CUnit unit) {
		return !unit.isIllusion() || game.getGameplayConstants().isIllusionsGetDefenseBonus();
	}

	public void setDefenseBonus(final CSimulation game, final CUnit unit, final int defenseBonus) {
		final boolean gives = !unit.isSwitchedOff(this);
		if (gives) {
			onRemove(game, unit);
		}
		this.defenseBonus = defenseBonus;
		if (gives) {
			onAdd(game, unit);
		}
	}

}
