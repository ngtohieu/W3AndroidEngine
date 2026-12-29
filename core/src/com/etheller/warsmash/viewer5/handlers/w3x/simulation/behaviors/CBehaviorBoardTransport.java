package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityRanged;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldBurrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMoveIntoRangeFor.PairAbilityLocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold.CBehaviorBoard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CBehaviorBoardTransport extends CBehaviorMoveIntoRangeFor implements PairAbilityLocator {
	/** A unit that is there but not taken in yet asks again only this often. */
	private static final int RETRY_TICKS = CTimer.wholeSteps(0.5f);

	private final CBehaviorBoard boardMovingTransport;
	private int nextTryTick;

	public CBehaviorBoardTransport(final CUnit unit) {
		super(unit);
		this.boardMovingTransport = new CBehaviorBoard(unit);
	}

	public CBehavior reset(final CSimulation game, final int higlightOrderId, final CWidget target) {
		this.nextTryTick = 0;
		final CUnit transport = target.visit(AbilityTargetVisitor.UNIT);
		if (transport != null) {
			final CAbilityLoad transportLoad = CAbilityLoad.getTransportLoad(game, this.unit, transport, true, false);
			if ((transportLoad != null) && transportLoad.isMovingTransport()) {
				return this.boardMovingTransport.reset(game, OrderIds.board, transport, transportLoad);
			}
		}
		return super.reset(game, higlightOrderId, target, this);
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		this.nextTryTick = 0;
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		return isWaiting(simulation) || super.isWithinRange(simulation) || isAtBurrow();
	}

	/** A burrow that has filled up or is upgraded meanwhile is not walked on against: the unit waits beside it. */
	private boolean isAtBurrow() {
		final CUnit transport = this.target.visit(AbilityTargetVisitor.UNIT);
		final CAbilityCargoHoldBurrow burrow = transport == null ? null
				: transport.getFirstAbilityOfType(CAbilityCargoHoldBurrow.class);
		return (burrow != null) && this.unit.canReach(transport, burrow.getCastRange());
	}

	private boolean isWaiting(final CSimulation simulation) {
		return (this.unit.getCurrentBehavior() == this) && (simulation.getGameTurnTick() < this.nextTryTick);
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (isWaiting(simulation)) {
			return this;
		}
		final CUnit transport = this.target.visit(AbilityTargetVisitor.UNIT);
		if ((transport != null) && (transport.getFirstAbilityOfType(CAbilityWayGate.class) == null)) {
			this.nextTryTick = simulation.getGameTurnTick() + RETRY_TICKS;
		}
		return super.update(simulation, withinFacingWindow);
	}

	@Override
	public CAbilityRanged getPartnerAbility(final CSimulation game, final CUnit caster, final CUnit transport,
			final boolean ignoreRange, final boolean ignoreDisabled) {
		final CAbilityLoad transportLoad = CAbilityLoad.getTransportLoad(game, caster, transport, ignoreRange,
				ignoreDisabled);
		if (transportLoad == null) {
			final CAbilityCargoHoldBurrow burrow = CAbilityCargoHoldBurrow.getBurrowLoad(game, caster, transport,
					ignoreRange);
			if (burrow != null) {
				return burrow;
			}
			return CAbilityWayGate.getWayGateAbility(game, caster, transport,
					ignoreRange, ignoreDisabled);
		}
		return transportLoad;
	}
}
