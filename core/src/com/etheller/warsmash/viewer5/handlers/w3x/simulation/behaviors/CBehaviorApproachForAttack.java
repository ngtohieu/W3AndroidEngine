package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;

/**
 * The rest of the way to an ordered attack for a unit that turned invisible: measured on 1.29, it stops at its attack
 * range without a swing and its order ends.
 */
public class CBehaviorApproachForAttack extends CAbstractRangedBehavior {
	private final CBehaviorAttack attack;

	public CBehaviorApproachForAttack(final CUnit unit, final CBehaviorAttack attack) {
		super(unit);
		this.attack = attack;
	}

	public CBehavior reset(final CSimulation game) {
		return innerReset(game, this.attack.getTarget());
	}

	@Override
	public int getHighlightOrderId() {
		return this.attack.getHighlightOrderId();
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		return this.attack.isWithinRange(simulation);
	}

	@Override
	public boolean isTargetTaken(final CSimulation simulation) {
		return !checkTargetStillValid(simulation);
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		return this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE);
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
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}
}
