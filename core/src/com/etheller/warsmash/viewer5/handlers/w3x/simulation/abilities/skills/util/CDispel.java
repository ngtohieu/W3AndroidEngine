package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;

public final class CDispel {
	private CDispel() {
	}

	/** Takes the good or the bad magic off the unit and tells how many buffs that were. */
	public static int removeBuffs(final CSimulation simulation, final CUnit unit, final boolean positiveBuffs) {
		final List<CBuff> buffs = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getAbilityCategory() == CAbilityCategory.BUFF) {
				final CBuff buff = (CBuff) ability;
				if (buff.isDispellable() && (buff.isPositive() == positiveBuffs)) {
					buffs.add(buff);
				}
			}
		}
		for (final CBuff buff : buffs) {
			unit.remove(simulation, buff);
		}
		return buffs.size();
	}
}
