package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.root;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CBehaviorUproot implements CBehavior {
	private final CUnit unit;
	private final CAbilityRoot abilityRoot;
	private int finishTick;
	/** What it does at once when it is out: takes root by a gold mine. Null after an order that only uproots it. */
	private CBehaviorRoot thenRoot;
	private AbilityPointTarget rootPlace;
	private CUnit mine;
	private CAbilityEntangleGoldMine entangle;

	public CBehaviorUproot(final CUnit unit, final CAbilityRoot abilityRoot) {
		this.unit = unit;
		this.abilityRoot = abilityRoot;
	}

	public CBehavior reset() {
		return reset(null, null, null, null);
	}

	public CBehavior reset(final CBehaviorRoot thenRoot, final AbilityPointTarget rootPlace, final CUnit mine,
			final CAbilityEntangleGoldMine entangle) {
		this.finishTick = -1;
		this.thenRoot = thenRoot;
		this.rootPlace = rootPlace;
		this.mine = mine;
		this.entangle = entangle;
		return this;
	}

	@Override
	public CBehavior update(final CSimulation game) {
		final float duration = this.abilityRoot.getOffDuration();
		if (this.finishTick == -1) {
			this.finishTick = game.getGameTurnTick() + CTimer.wholeSteps(duration);
			this.unit.getUnitAnimationListener().playAnimationWithDuration(true, PrimaryTag.MORPH, SequenceUtils.EMPTY,
					duration, true);
			this.unit.setAcceptingOrders(false);
		}
		else if (game.getGameTurnTick() >= this.finishTick) {
			this.abilityRoot.setRooted(false, this.unit, game);
			this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f,
					true);
			if (this.unit.getUnitAnimationListener().removeSecondaryTag(SecondaryTag.ALTERNATE)) {
				this.unit.getUnitAnimationListener().forceResetCurrentAnimation();
			}
			this.unit.setAcceptingOrders(true);
			if (this.thenRoot != null) {
				return this.thenRoot.reset(game, this.rootPlace, this.mine, this.entangle);
			}
			return this.unit.pollNextOrderBehavior(game);
		}
		return this;
	}

	@Override
	public void begin(final CSimulation game) {

	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		// also when a stun came upon it and another order replaces the rest
		this.unit.setAcceptingOrders(true);
	}

	@Override
	public int getHighlightOrderId() {
		return this.thenRoot != null ? OrderIds.entangle : OrderIds.unroot;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}
}
