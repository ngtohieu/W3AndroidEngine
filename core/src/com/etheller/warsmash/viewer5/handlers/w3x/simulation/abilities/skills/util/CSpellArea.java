package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The living units around a point that a spell reaches there, picked before any of them is changed. */
public final class CSpellArea {
	private CSpellArea() {
	}

	public static List<CUnit> unitsIn(final CSimulation simulation, final CUnit caster, final float x, final float y,
			final float area, final EnumSet<CTargetType> targetsAllowed) {
		final List<CUnit> units = new ArrayList<>();
		simulation.getWorldCollision().enumUnitsInRange(x, y, area, (enumUnit) -> {
			if (!enumUnit.isDead() && !enumUnit.isHidden()
					&& (!enumUnit.isBuilding() || targetsAllowed.contains(CTargetType.STRUCTURE))
					&& enumUnit.canBeAreaTargetedBy(simulation, caster, CAreaTargetVisibility.ANY, targetsAllowed)) {
				units.add(enumUnit);
			}
			return false;
		});
		return units;
	}

	/** The enemies of the caster among them, also where the data lets the spell reach neutral units. */
	public static List<CUnit> enemiesIn(final CSimulation simulation, final CUnit caster, final float x, final float y,
			final float area, final EnumSet<CTargetType> targetsAllowed) {
		final List<CUnit> units = unitsIn(simulation, caster, x, y, area, targetsAllowed);
		units.removeIf(unit -> isFriend(simulation, caster, unit));
		return units;
	}

	public static boolean isFriend(final CSimulation simulation, final CUnit caster, final CUnit unit) {
		return (unit == caster) || unit.isUnitAlly(simulation.getPlayer(caster.getPlayerIndex()));
	}
}
