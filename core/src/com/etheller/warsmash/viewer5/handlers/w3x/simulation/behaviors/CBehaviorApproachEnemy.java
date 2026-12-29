package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** An idle ghost without a weapon (a Shade) walks up to the enemy it found by itself and looks again now and then. */
public class CBehaviorApproachEnemy extends CAbstractRangedBehavior {
	private static final int LOOK_TICKS = CTimer.wholeSteps(1.0f);

	private int nextLookTick;
	/** The look found another enemy, or none. */
	private boolean turnedAway;

	public CBehaviorApproachEnemy(final CUnit unit) {
		super(unit);
	}

	public CBehavior reset(final CSimulation game, final CUnit enemy) {
		this.nextLookTick = game.getGameTurnTick() + LOOK_TICKS;
		return innerReset(game, enemy);
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		final boolean valid = checkTargetStillValid(simulation);
		if (!valid || (simulation.getGameTurnTick() >= this.nextLookTick)) {
			this.nextLookTick = simulation.getGameTurnTick() + LOOK_TICKS;
			final CUnit found = valid ? this.unit.findEnemyToApproach(simulation) : null;
			this.turnedAway = found != this.target;
			if (found == null) {
				this.unit.beginBehavior(simulation, this.unit.pollNextOrderBehavior(simulation), true);
			}
			else if (this.turnedAway) {
				this.unit.beginBehavior(simulation, reset(simulation, found), true);
			}
		}
		return this.turnedAway || this.unit.canReach(this.target, 0f);
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (this.turnedAway) {
			this.turnedAway = false;
			return this.unit.getCurrentBehavior();
		}
		this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, false);
		return this;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		if (this.turnedAway) {
			this.turnedAway = false;
			return this.unit.getCurrentBehavior();
		}
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		return this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE) && !((CUnit) this.target).isRemovedFromGame()
				&& ((CUnit) this.target).isVisible(simulation, this.unit.getPlayerIndex());
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public int getHighlightOrderId() {
		return OrderIds.stop;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}
}
