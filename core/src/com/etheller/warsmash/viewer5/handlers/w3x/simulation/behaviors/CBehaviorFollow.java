package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;

public class CBehaviorFollow extends CAbstractRangedBehavior {

	// Measured on 1.29: an ally already within FollowRange when the order comes does not stand still: the unit walks
	// until the distance between the two centres is half what it was plus this much (every unit type alike), then
	// stands; a smart order and a move order onto the ally alike.
	private static final float APPROACH_REMAINING_PLUS = 30f;

	private int higlightOrderId;
	/** Centre distance at which a unit that began inside FollowRange stands; 0 once it has stood or when it began outside. */
	private float approachStop;
	/** The owner saw the target since the order, and where it stood last while the unit stood by it. */
	private boolean targetSeen;
	private float targetSeenX;
	private float targetSeenY;

	public CBehaviorFollow(final CUnit unit) {
		super(unit);
	}

	public CBehavior reset(CSimulation game, final int higlightOrderId, final CWidget target) {
		this.higlightOrderId = higlightOrderId;
		this.approachStop = 0f;
		this.targetSeen = false;
		if (isAllyTarget(game, target) && this.unit.canReach(target, game.getGameplayConstants().getFollowRange())) {
			this.approachStop = (float) (0.5 * StrictMath.hypot(target.getX() - this.unit.getX(),
					target.getY() - this.unit.getY())) + APPROACH_REMAINING_PLUS;
		}
		return innerReset(game, target);
	}

	private boolean isAllyTarget(final CSimulation simulation, final AbilityTarget target) {
		return (target instanceof CUnit)
				&& ((CUnit) target).isUnitAlly(simulation.getPlayer(this.unit.getPlayerIndex()));
	}

	@Override
	public int getHighlightOrderId() {
		return this.higlightOrderId;
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		// Measured on 1.29: a unit following another never looks for targets on the way.
		// Measured on 1.29: a unit following one of its own or an ally stops FollowRange away; any other unit is
		// followed up to touching it.
		final boolean ally = (this.target instanceof CUnit)
				&& ((CUnit) this.target).isUnitAlly(simulation.getPlayer(this.unit.getPlayerIndex()));
		if (this.approachStop > 0f) {
			if (StrictMath.hypot(this.target.getX() - this.unit.getX(),
					this.target.getY() - this.unit.getY()) > this.approachStop) {
				return false;
			}
			this.approachStop = 0f;
		}
		return this.unit.canReach(this.target, ally ? simulation.getGameplayConstants().getFollowRange() : 0f);
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		// Measured on 1.29: a unit that has come up to an ally it follows looks for targets as an idle unit does and
		// fights what it finds, its order still the follow; it goes back to following once the fight is over. An ally
		// that walks on is followed without a look around.
		if (isAllyTarget(simulation, this.target) && !((CUnit) this.target).isMoving()
				&& this.unit.autoAcquireIdleTargets(simulation, false)) {
			return this.unit.getCurrentBehavior();
		}

		this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, false);
		return this;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		if (this.targetSeen && this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE)
				&& (this.unit.getMoveBehavior() != null)) {
			this.targetSeen = false;
			return this.unit.getMoveBehavior().resetToLastSighting((CUnit) this.target, this.targetSeenX,
					this.targetSeenY, this);
		}
		this.unit.setDefaultBehavior(this.unit.getStopBehavior());
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		if (!this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE)) {
			return false;
		}
		if ((this.target instanceof CUnit) && (((CUnit) this.target).getPlayerIndex() != this.unit.getPlayerIndex())) {
			if (!((CUnit) this.target).isVisible(simulation, this.unit.getPlayerIndex())) {
				return !this.targetSeen;
			}
			this.targetSeen = true;
			this.targetSeenX = this.target.getX();
			this.targetSeenY = this.target.getY();
		}
		return true;
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		if (this.targetSeen && (this.unit.getMoveBehavior() != null)) {
			this.unit.getMoveBehavior().setFollowSeenAt(this.targetSeenX, this.targetSeenY);
		}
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
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}

}
