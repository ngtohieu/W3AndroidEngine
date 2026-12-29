package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;

/**
 * The buff of a spell on a unit it has just hurt. Measured on 1.29: right after a hit of Lightning Shield the unit hit
 * has its buff (level 1). It does nothing and shows no art.
 */
public class CBuffHitMark extends CBuffTimed {
	private CBuffHitMark(final int handleId, final War3ID alias, final float duration) {
		super(handleId, alias, alias, duration);
	}

	/** Leaves the buff on the unit, for its whole time again if an earlier hit left it; a spell without one leaves none. */
	public static void leave(final CSimulation game, final CUnit unit, final War3ID buffId, final float duration) {
		if ((buffId == null) || War3ID.NONE.equals(buffId) || unit.isDead() || unit.isRemovedFromGame()) {
			return;
		}
		final CAbility previous = unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(buffId));
		if (previous instanceof CBuffHitMark) {
			unit.remove(game, (CBuffHitMark) previous);
		}
		else if (previous != null) {
			return;
		}
		unit.add(game, new CBuffHitMark(game.getHandleIdAllocator().createId(), buffId, duration));
	}

	@Override
	protected boolean showsArt() {
		return false;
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

	@Override
	public boolean isDispellable() {
		return true;
	}

	@Override
	public boolean isMagic() {
		return true;
	}
}
