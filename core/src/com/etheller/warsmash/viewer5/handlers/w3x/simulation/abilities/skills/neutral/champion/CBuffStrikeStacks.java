package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;

/** How many strikes of one attacker the unit has taken; its art shows the number. */
public class CBuffStrikeStacks extends CBuffStatChanges {
	private final CUnit attacker;
	private final int strikes;

	public CBuffStrikeStacks(final int handleId, final War3ID code, final War3ID alias, final float duration,
			final CUnit attacker, final int strikes) {
		super(handleId, code, alias, duration, false, new CStatChanges());
		this.attacker = attacker;
		this.strikes = strikes;
	}

	boolean isOf(final CUnit unit, final War3ID abilityId) {
		return (this.attacker == unit) && abilityId.equals(getCode());
	}

	int getStrikes() {
		return this.strikes;
	}

	/** The first art of the list is that of the full count, the others are the marks. */
	@Override
	protected int getArtIndex() {
		return this.strikes;
	}
}
