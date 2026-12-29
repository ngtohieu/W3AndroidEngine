package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorNextBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorApproachForAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;

public class ABActionChangeAttackActionToMovement implements ABAction {

	private ABUnitCallback unit;
	private ABBooleanCallback staysInPlace;

	@Override
	public void runAction(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		CUnit targetUnit = caster;
		if (unit != null) {
			targetUnit = this.unit.callback(game, caster, localStore, castId);
		}
		if (targetUnit.isDead()) {
			// Killed while the spell took effect: it fights no more and does nothing that could be changed.
			return;
		}
		// Measured on 1.29: an invisible unit drops a fight it took up by itself and walks back to its spot; an
		// attack it was ordered to make and has not begun is carried on as a walk to the target.
		if (targetUnit.isFightingByItself() && ((targetUnit.getCurrentBehavior().getBehaviorCategory() == CBehaviorCategory.ATTACK)
				|| (targetUnit.getCurrentBehavior().getBehaviorCategory() == CBehaviorCategory.MOVEMENT
						&& (targetUnit.getCurrentBehavior().visit(BehaviorNextBehaviorVisitor.INSTANCE) != null)
						&& (targetUnit.getCurrentBehavior().visit(BehaviorNextBehaviorVisitor.INSTANCE)
								.getBehaviorCategory() == CBehaviorCategory.ATTACK)))) {
			// Measured on 1.29: the Invisibility spell leaves the unit where it stands.
			if (staysInPlace(game, caster, localStore, castId)) {
				targetUnit.endFightWithoutReturn();
			}
			targetUnit.performDefaultBehavior(game);
		}
		else if (targetUnit.getMoveBehavior() == null) {
			// Measured on 1.29: a tower that turns invisible keeps its order to attack, and its blows show it.
			return;
		}
		else if ((targetUnit.getCurrentBehavior() == targetUnit.getAttackBehavior())
				&& targetUnit.getAttackBehavior().isAttackBegun()) {
			// An ordered attack that has begun ends with its order.
			targetUnit.beginBehavior(game, targetUnit.pollNextOrderBehavior(game), true);
		}
		else if (targetUnit.getCurrentBehavior().getBehaviorCategory() == CBehaviorCategory.ATTACK) {
			targetUnit.beginBehavior(game,
					targetUnit.getMoveBehavior().reset(targetUnit.getMoveBehavior().getHighlightOrderId(),
							targetUnit.getCurrentBehavior().visit(BehaviorTargetVisitor.INSTANCE)), true);
		} else
			if (targetUnit.getCurrentBehavior().getBehaviorCategory() == CBehaviorCategory.MOVEMENT) {
				CRangedBehavior next = targetUnit.getCurrentBehavior().visit(BehaviorNextBehaviorVisitor.INSTANCE);
				if ((next instanceof CBehaviorAttack) && (targetUnit.getCurrentOrder() instanceof COrderTargetWidget)
						&& staysInPlace(game, caster, localStore, castId)) {
					// Measured on 1.29: after the Invisibility spell the way to an ordered attack ends at its range.
					targetUnit.beginBehavior(game,
							new CBehaviorApproachForAttack(targetUnit, (CBehaviorAttack) next).reset(game), true);
				}
				else if (next != null && next.getBehaviorCategory() == CBehaviorCategory.ATTACK) {
					targetUnit.beginBehavior(game,
							targetUnit.getMoveBehavior().reset(targetUnit.getMoveBehavior().getHighlightOrderId(),
									next.visit(BehaviorTargetVisitor.INSTANCE)), true);
				}
			}
	}

	/** Whether it is the Invisibility spell, not Wind Walk. */
	private boolean staysInPlace(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		return (this.staysInPlace != null) && this.staysInPlace.callback(game, caster, localStore, castId);
	}

}
