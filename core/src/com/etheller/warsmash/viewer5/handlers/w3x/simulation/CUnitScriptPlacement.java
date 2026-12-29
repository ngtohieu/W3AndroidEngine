package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** What a unit does with its order when a script places it with SetUnitPosition or SetUnitPositionLoc. */
public final class CUnitScriptPlacement {
	private CUnitScriptPlacement() {
	}

	/**
	 * Ends what the unit is doing before a script moves it, as a stop order does: measured on 1.29, every living unit
	 * that is not paused raises the order event of a stop, also an idle one. SetUnitX and SetUnitY do not come here,
	 * they leave the order going. An action that cannot be interrupted goes on and is followed by the stop.
	 */
	public static void endOrder(final CUnit unit, final CSimulation game) {
		if (unit.isDead()) {
			return;
		}
		final COrderNoTarget stop = new COrderNoTarget(unit.getPlayerIndex(), 0, OrderIds.stop, false);
		if (!unit.isPaused()) {
			unit.fireOrderEvents(game, stop);
		}
		final CBehavior current = unit.getCurrentBehavior();
		if (unit.isDead() || (current == null)) {
			return;
		}
		if (current == unit.getStopBehavior()) {
			final COrder order = unit.getCurrentOrder();
			if ((order != null) && (order.getOrderId() == OrderIds.stop)) {
				unit.orders.lastStartedOrder = null;
			}
			return;
		}
		if (isCastEnding(unit, current)) {
			// The finish and endcast events show the order of the cast as the current one; once placed the unit has none.
			unit.orders.lastStartedOrder = null;
			unit.setEventOrderId(0);
			return;
		}
		// The lock of a channel refuses the stop of a player, not one the engine gives.
		final boolean locked = unit.isChannelOrdersLocked();
		if (locked) {
			unit.setChannelOrdersLocked(false);
		}
		unit.order(game, stop, false);
		if (locked) {
			unit.releaseChannelOrdersLock(game);
		}
		unit.orders.lastStartedOrder = null;
		if (unit.getCurrentBehavior() != current) {
			// Only then: an action that goes on still has to hand over to the next one when its update ends it.
			unit.walkInterrupted = true;
		}
	}

	/** SetUnitPosition keeps every unit inside the map, also one that needs no free ground; SetUnitX and SetUnitY do not. */
	public static void place(final CUnit unit, final float x, final float y, final CSimulation game) {
		unit.aggro.postLeft = false;
		final PathingGrid pathingGrid = game.getPathingGrid();
		unit.setPointAndCheckUnstuck(CUnitPlacement.insideMapX(pathingGrid, x), CUnitPlacement.insideMapY(pathingGrid, y),
				game);
	}

	/** SetUnitX: the unit goes on with its order, and an idle one keeps the post it goes back to after a fight. */
	public static void setX(final CUnit unit, final float x, final CSimulation game) {
		final boolean keepsPost = CUnitAggro.standsForItsPost(unit);
		unit.setX(x + unit.getStepRestX(game), game.getWorldCollision(), game.getRegionManager());
		if (keepsPost) {
			CUnitAggro.leavePost(unit);
		}
	}

	/** SetUnitY, see {@link #setX(CUnit, float, CSimulation)}. */
	public static void setY(final CUnit unit, final float y, final CSimulation game) {
		final boolean keepsPost = CUnitAggro.standsForItsPost(unit);
		unit.setY(y + unit.getStepRestY(game), game.getWorldCollision(), game.getRegionManager());
		if (keepsPost) {
			CUnitAggro.leavePost(unit);
		}
	}

	/**
	 * Whether a script places the unit from the finish or endcast event of a cast that is on its way out. Its order is
	 * over, but its behavior is still the current one: a stop would end it again and fire the same event without end.
	 */
	private static boolean isCastEnding(final CUnit unit, final CBehavior current) {
		if (current.getBehaviorCategory() != CBehaviorCategory.SPELL) {
			return false;
		}
		final COrder order = unit.getCurrentOrder();
		if (order == null) {
			// The unit still knows the order of the cast after an earlier placement in the same events took it away.
			return (unit.getEventOrderId() != 0) || ((unit.getCastOrderId() != 0) && current.interruptable());
		}
		return order.getOrderId() == OrderIds.stop;
	}

	/**
	 * Measured on 1.29: a cast whose unit a script places in the channel event ends with the endcast event and the finish
	 * event after it, with no cast or effect event. Another order, a stun or a lost ability ends it with the endcast alone.
	 */
	public static void finishCastStoppedInChannelEvent(final CUnit unit, final CSimulation game, final CAbility ability) {
		final COrder order = unit.getCurrentOrder();
		if (!unit.isDead() && (unit.getCurrentBehavior() == unit.getStopBehavior())
				&& ((order == null) || (order.getOrderId() == OrderIds.stop))
				&& unit.getAbilities().contains(ability)) {
			unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, ability, null);
		}
	}
}
