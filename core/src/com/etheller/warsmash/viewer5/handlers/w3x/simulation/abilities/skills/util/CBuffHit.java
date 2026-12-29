package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;

/** Shows for a moment that a wave or a breath hit the unit, and does nothing. */
public class CBuffHit extends CBuffTimed {
	/** A guess: measured is only that it is there for a short time. */
	private static final float SECONDS = 1.0f;

	private CBuffHit(final int handleId, final War3ID alias) {
		super(handleId, alias, alias, SECONDS);
	}

	/** On a unit that lives and has no other buff of that id; without an id in the data there is none. */
	public static void addTo(final CSimulation game, final CUnit unit, final War3ID alias) {
		if ((alias == null) || War3ID.NONE.equals(alias) || unit.isDead() || unit.isRemovedFromGame()) {
			return;
		}
		final CAbility present = unit.getAbilityByRawcode(alias);
		if (present instanceof CBuffHit) {
			unit.remove(game, present);
		}
		else if (present != null) {
			return;
		}
		unit.add(game, new CBuffHit(game.getHandleIdAllocator().createId(), alias));
	}

	public static void removeFrom(final CSimulation game, final CUnit unit, final War3ID alias) {
		final CAbility present = alias == null ? null : unit.getAbilityByRawcode(alias);
		if (present instanceof CBuffHit) {
			unit.remove(game, present);
		}
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}

	@Override
	public boolean isPositive() {
		return false;
	}
}
