package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;

/**
 * Which of a unit's abilities is its opening spell, with the abilities it was found among. Comparing those costs a
 * fraction of asking each ability again what it is, which most creeps would do at every look without having the spell.
 */
public final class ArrivalSpell {
	private CAbility[] abilities = new CAbility[0];
	private CAbility spell;
	private boolean active;

	boolean isFor(final List<CAbility> current) {
		final CAbility[] known = this.abilities;
		if (known.length != current.size()) {
			return false;
		}
		for (int i = 0; i < known.length; i++) {
			if (known[i] != current.get(i)) {
				return false;
			}
		}
		return true;
	}

	void set(final List<CAbility> current, final CAbility spell) {
		this.abilities = current.toArray(new CAbility[0]);
		this.active = false;
		for (final CAbility ability : this.abilities) {
			this.active |= ability instanceof GenericSingleIconActiveAbility;
		}
		this.spell = spell;
	}

	CAbility getSpell() {
		return this.spell;
	}

	boolean isActive() {
		return this.active;
	}
}
