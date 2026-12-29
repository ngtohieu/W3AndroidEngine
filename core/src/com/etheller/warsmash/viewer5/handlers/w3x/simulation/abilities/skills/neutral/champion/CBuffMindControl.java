package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** The unit obeys the player of the master until the buff ends. */
public class CBuffMindControl extends CBuffStatChanges {
	private final CAbilityMindControl ability;
	private final CUnit master;
	private final float duration;
	private int formerPlayerIndex;
	private int endTick;

	public CBuffMindControl(final int handleId, final War3ID alias, final float duration,
			final CAbilityMindControl ability, final CUnit master) {
		super(handleId, alias, duration, false, new CStatChanges());
		this.duration = duration;
		this.ability = ability;
		this.master = master;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		this.formerPlayerIndex = unit.getPlayerIndex();
		this.endTick = game.getGameTurnTick() + CTimer.wholeSteps(CUnitBonuses.buffTime(unit, false, this.duration));
		unit.changeOwner(game, this.master.getPlayerIndex(), true);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		if (unit.isDead() || unit.isRemovedFromGame()) {
			return;
		}
		final boolean timeUp = game.getGameTurnTick() >= this.endTick;
		if (!(timeUp && this.ability.onTimeUp(game, this.master, unit))) {
			unit.changeOwner(game, this.formerPlayerIndex, true);
		}
	}
}
