package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** Has the unit attack the taunter; an order to do something else holds only until the next look. */
public class CBuffTaunted extends CBuffStatChanges {
	private static final float LOOK_INTERVAL = 0.5f;

	private final CUnit taunter;
	private int nextLookTick;

	public CBuffTaunted(final int handleId, final War3ID code, final War3ID alias, final float duration,
			final CUnit taunter, final CStatChanges changes) {
		super(handleId, code, alias, duration, false, changes);
		this.taunter = taunter;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.taunter.isDead() || this.taunter.isRemovedFromGame()) {
			unit.remove(game, this);
			return;
		}
		if (game.getGameTurnTick() >= this.nextLookTick) {
			this.nextLookTick = game.getGameTurnTick() + CTimer.ceilSteps(LOOK_INTERVAL);
			if (!isAttackingTaunter(unit)) {
				unit.order(game, OrderIds.attack, this.taunter);
			}
		}
		super.onTick(game, unit);
	}

	private boolean isAttackingTaunter(final CUnit unit) {
		CBehavior behavior = unit.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		return (behavior instanceof CBehaviorAttack) && (((CBehaviorAttack) behavior).getTarget() == this.taunter);
	}
}
