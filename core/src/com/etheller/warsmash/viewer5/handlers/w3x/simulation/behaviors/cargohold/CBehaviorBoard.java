package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * A unit going aboard a transport that moves (ship, zeppelin). Measured on 1.29 with a transport ship and a
 * footman: while the transport is on its way, the footman walks only until the point it can reach nearest to
 * where the transport is heading is within 500 of its edge and waits there; once the transport stands still, the
 * footman walks up to it and goes aboard within the cargo hold range (edge to edge). A footman already that near does not move until the
 * transport stops. Ordering either of them elsewhere ends the other's order too. A unit that waits while the
 * transport sails to it looks whether it is within range only every half second.
 * <p>
 * Of several units boarding one ship the ship fetches the nearest, chosen again every half second, and then the next.
 */
public class CBehaviorBoard implements CRangedBehavior {
	/** From the unit's edge to the point it walks to. */
	static final float WAIT_DISTANCE = 500f;
	// The unit heads off again when the transport it waits for has moved this far.
	private static final float FOLLOW_AGAIN_DISTANCE = 128f;
	private static final int SHIP_CHOICE_TICKS = CTimer.wholeSteps(0.5f);

	private final CUnit unit;
	private CUnit transport;
	private CAbilityLoad loadAbility;
	private int highlightOrderId;
	private AbilityPointTarget walkPoint;
	private float plannedForX;
	private float plannedForY;
	private boolean plannedWhileTransportMoving;
	private int startTick;
	private boolean shipFetching;

	public CBehaviorBoard(final CUnit unit) {
		this.unit = unit;
	}

	public CBehavior reset(final CSimulation game, final int highlightOrderId, final CUnit transport,
			final CAbilityLoad loadAbility) {
		final CUnit previousTransport = this.transport;
		final boolean wasBoarding = isBoarding(this.unit, previousTransport);
		this.highlightOrderId = highlightOrderId;
		this.transport = transport;
		this.loadAbility = loadAbility;
		this.walkPoint = null;
		this.shipFetching = false;
		this.startTick = game.getGameTurnTick();
		if (wasBoarding && (previousTransport != transport)) {
			// This one behavior runs for both orders, so the end of the old order would only see the new transport.
			dismiss(game, previousTransport, this.unit);
		}
		pair(game, this.unit, transport, loadAbility);
		if (isWithinCargoRange()) {
			return this;
		}
		return plan(game);
	}

	// A transport that has been told to sail to the unit counts as under way before it has moved.
	private boolean isTransportMoving() {
		if (this.transport.isMoving()) {
			return true;
		}
		if (!(this.transport.getCurrentBehavior() instanceof CBehaviorMove)) {
			return false;
		}
		final AbilityPointTarget meetingPoint = transportMeetingPoint();
		return (meetingPoint != null)
				&& (StrictMath.hypot(meetingPoint.x - this.transport.getX(), meetingPoint.y - this.transport.getY()) > 1);
	}

	private CBehavior plan(final CSimulation game) {
		final boolean transportMoving = isTransportMoving();
		float headingX = this.transport.getX();
		float headingY = this.transport.getY();
		if (transportMoving) {
			final AbilityPointTarget meetingPoint = transportMeetingPoint();
			if (meetingPoint != null) {
				headingX = meetingPoint.x;
				headingY = meetingPoint.y;
			}
		}
		this.plannedForX = headingX;
		this.plannedForY = headingY;
		this.plannedWhileTransportMoving = transportMoving;
		if (this.unit.isMovementDisabled()) {
			this.walkPoint = null;
			return this;
		}
		final float[] nearest = CargoReach.nearestReachable(game, this.unit, headingX, headingY);
		this.walkPoint = new AbilityPointTarget(nearest[0], nearest[1]);
		if (isAtWalkEnd()) {
			return this;
		}
		return this.unit.getMoveBehavior().reset(this.walkPoint, this, false);
	}

	private AbilityPointTarget transportMeetingPoint() {
		final CBehavior behavior = this.transport.getCurrentBehavior();
		CBehavior loading = behavior;
		if (behavior instanceof CBehaviorMove) {
			loading = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (loading instanceof CBehaviorLoad) {
			return ((CBehaviorLoad) loading).getMeetingPoint();
		}
		return null;
	}

	private boolean isAtWalkEnd() {
		if (this.walkPoint == null) {
			return true;
		}
		return this.unit.distance(this.walkPoint.x, this.walkPoint.y) <= (this.plannedWhileTransportMoving
				? WAIT_DISTANCE
				: 0f);
	}

	private boolean isWaiting() {
		return this.unit.getCurrentBehavior() == this;
	}

	private boolean isRangeCheckTick(final CSimulation game) {
		final int ticks = game.getGameTurnTick() - this.startTick;
		return (ticks > 0) && ((ticks % 10) == 0);
	}

	private boolean isWithinCargoRange() {
		final CAbilityCargoHold cargoData = this.transport.getCargoData();
		return (cargoData != null) && this.transport.canReach(this.unit, cargoData.getCastRange());
	}

	/** Whether the ship should come for this unit now: it fetches one farther away, or has just taken one aboard. */
	private boolean isNextForShip(final CSimulation game) {
		if (this.transport.getMovementType() != MovementType.FLOAT) {
			return false;
		}
		final COrder order = this.transport.getCurrentOrder();
		if (order != null) {
			// A ship sent elsewhere is not called back when it gets there.
			this.shipFetching = order.getOrderId() == OrderIds.load;
		}
		final CUnit fetched = this.loadAbility.getLastFetched();
		// A Load that was switched off and on again has not gone for anyone yet.
		if (!this.shipFetching || (fetched == null) || ((game.getGameTurnTick() % SHIP_CHOICE_TICKS) != 0) || (fetched == this.unit)
				|| !this.transport.getOrderQueue().isEmpty()
				|| !this.transport.getCargoData().hasCapacity(this.unit.getUnitType().getCargoSize())) {
			return false;
		}
		if (order == null) {
			// Not when it was stopped on its way: then the one it went for is not aboard.
			return fetched.getLoadedIn() == this.transport;
		}
		return isBoarding(fetched, this.transport)
				&& (distanceToTransport(this.unit) < distanceToTransport(fetched));
	}

	private double distanceToTransport(final CUnit passenger) {
		return StrictMath.hypot(passenger.getX() - this.transport.getX(), passenger.getY() - this.transport.getY());
	}

	private boolean needsNewPlan() {
		if (this.plannedWhileTransportMoving != isTransportMoving()) {
			return true;
		}
		if (this.plannedWhileTransportMoving) {
			final AbilityPointTarget meetingPoint = transportMeetingPoint();
			return (meetingPoint != null) && (StrictMath.hypot(meetingPoint.x - this.plannedForX,
					meetingPoint.y - this.plannedForY) > FOLLOW_AGAIN_DISTANCE);
		}
		return StrictMath.hypot(this.transport.getX() - this.plannedForX,
				this.transport.getY() - this.plannedForY) > FOLLOW_AGAIN_DISTANCE;
	}

	private boolean checkTargetStillValid(final CSimulation simulation) {
		return !this.transport.isHidden() && this.transport.visit(AbilityTargetStillAliveVisitor.INSTANCE)
				&& CAbilityCargoHold.canCarry(this.transport);
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		return !checkTargetStillValid(simulation) || isWithinCargoRange() || isAtWalkEnd() || needsNewPlan()
				|| isNextForShip(simulation);
	}

	@Override
	public CBehavior update(final CSimulation simulation) {
		if (!checkTargetStillValid(simulation)) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (isWithinCargoRange()) {
			// A unit that waits for a transport sailing to it looks whether it has come within range only every half
			// second, as the transport does.
			if (isWaiting() && isTransportMoving() && !isRangeCheckTick(simulation)) {
				return this;
			}
			if (CAbilityLoad.loadUnit(simulation, this.transport, this.unit, true)) {
				return this.unit.pollNextOrderBehavior(simulation);
			}
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (isNextForShip(simulation)) {
			pair(simulation, this.unit, this.transport, this.loadAbility);
		}
		if (needsNewPlan() || !isAtWalkEnd()) {
			final CBehavior next = plan(simulation);
			if (next != this) {
				return next;
			}
		}
		this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, false);
		return this;
	}

	@Override
	public AbilityTarget getTarget() {
		return this.transport;
	}

	public CUnit getTransport() {
		return this.transport;
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		onInterrupted(game, interrupted);
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
		onInterrupted(game, interrupted);
	}

	private void onInterrupted(final CSimulation game, final boolean interrupted) {
		if (!interrupted || (this.transport == null) || this.unit.isHidden()) {
			return;
		}
		final COrder order = this.unit.getCurrentOrder();
		if ((order != null) && (order.getTarget(game) == this.transport)
				&& ((order.getOrderId() == OrderIds.board) || (order.getOrderId() == OrderIds.smart))) {
			return;
		}
		dismiss(game, this.transport, this.unit);
	}

	/** The unit no longer comes aboard: the transport stops waiting for it or heading for it. */
	private static void dismiss(final CSimulation game, final CUnit transport, final CUnit passenger) {
		final COrder transportOrder = transport.getCurrentOrder();
		if ((transportOrder != null) && (transportOrder.getOrderId() == OrderIds.load)
				&& (transportOrder.getTarget(game) == passenger)) {
			transport.order(game, OrderIds.stop, null);
		}
	}

	@Override
	public int getHighlightOrderId() {
		return this.highlightOrderId;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}

	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) {
		return visitor.accept(this);
	}

	/**
	 * Gives the unit the board order on the transport and the transport the load order on the unit, unless they have
	 * them already.
	 */
	public static void pair(final CSimulation game, final CUnit passenger, final CUnit transport,
			final CAbilityLoad loadAbility) {
		final COrder transportOrder = transport.getCurrentOrder();
		if ((transportOrder == null) || (transportOrder.getOrderId() != OrderIds.load)
				|| (transportOrder.getTarget(game) != passenger)) {
			transport.order(game, new COrderTargetWidget(transport.getPlayerIndex(), loadAbility.getHandleId(),
					OrderIds.load, passenger.getHandleId(), false), false);
		}
		final COrder passengerOrder = passenger.getCurrentOrder();
		if ((passengerOrder == null) || (passengerOrder.getTarget(game) != transport)
				|| ((passengerOrder.getOrderId() != OrderIds.board)
						&& (passengerOrder.getOrderId() != OrderIds.smart))) {
			final CAbilityMove move = passenger.getFirstAbilityOfType(CAbilityMove.class);
			if (move != null) {
				passenger.order(game, new COrderTargetWidget(passenger.getPlayerIndex(), move.getHandleId(),
						boardOrderId(game, passenger, move, transport), transport.getHandleId(), false), false);
			}
		}
	}

	private static int boardOrderId(final CSimulation game, final CUnit passenger, final CAbility move,
			final CUnit transport) {
		final BooleanAbilityTargetCheckReceiver<com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget> receiver = BooleanAbilityTargetCheckReceiver
				.<com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget>getInstance().reset();
		move.checkCanTarget(game, passenger, passenger.getPlayerIndex(), OrderIds.board, false, transport, receiver);
		return receiver.isTargetable() ? OrderIds.board : OrderIds.smart;
	}

	/** The transport no longer takes the unit aboard: the unit stops boarding it. */
	public static void unpair(final CSimulation game, final CUnit passenger, final CUnit transport) {
		if (passenger.isHidden()) {
			return;
		}
		final COrder order = passenger.getCurrentOrder();
		if ((order != null) && (order.getTarget(game) == transport)
				&& ((order.getOrderId() == OrderIds.board) || (order.getOrderId() == OrderIds.smart))
				&& isBoarding(passenger, transport)) {
			passenger.order(game, OrderIds.stop, null);
		}
	}

	/** Whether the passenger has come as near to the standing transport as it can. */
	static boolean standsAtWalkEnd(final CUnit passenger, final CUnit transport) {
		final CBehavior behavior = passenger.getCurrentBehavior();
		if (!(behavior instanceof CBehaviorBoard)) {
			return false;
		}
		final CBehaviorBoard board = (CBehaviorBoard) behavior;
		return (board.transport == transport) && !board.plannedWhileTransportMoving && !board.needsNewPlan()
				&& board.isAtWalkEnd();
	}

	public static boolean isBoarding(final CUnit passenger, final CUnit transport) {
		CBehavior behavior = passenger.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		return (behavior instanceof CBehaviorBoard) && (((CBehaviorBoard) behavior).getTransport() == transport);
	}
}
