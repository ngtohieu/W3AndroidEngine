package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;

/** Gives its owner's inventory Data A more places, in which items do nothing for it. */
public class CAbilityBackpack extends CAbilityPassiveSpellBase {
	private int places;

	public CAbilityBackpack(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	/** The places the unit has in backpacks: those of the biggest, also of one that is switched off just now. */
	public static int placesOf(final CUnit unit) {
		final CAbilityBackpack biggest = biggestOf(unit);
		return biggest == null ? 0 : Math.max(0, biggest.places);
	}

	/** The backpack with the most places the unit has, or null. */
	public static CAbilityBackpack biggestOf(final CUnit unit) {
		CAbilityBackpack biggest = null;
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CAbilityBackpack)
					&& ((biggest == null) || (((CAbilityBackpack) ability).places > biggest.places))) {
				biggest = (CAbilityBackpack) ability;
			}
		}
		return biggest;
	}

	private static boolean isIn(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CAbilityBackpack) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.places = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
	}

	/** Not when it is only switched off. */
	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		final CAbilityInventory inventory = unit.getInventoryData();
		if ((inventory != null) && !isIn(unit)) {
			inventory.closeBackpack(game, unit);
		}
	}
}
