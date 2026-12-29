package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorBoardTransport;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold.CBehaviorLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/**
 * Which gold mine a worker belongs to: the one it is inside, walks to or stands at, or whose gold it is bringing home.
 * Only reads the simulation and allocates nothing.
 */
public final class MineWorkers {
	private MineWorkers() {
	}

	/**
	 * The mine the worker works for, or null. A mine under a building of another player is none of the worker's.
	 */
	static CUnit mineOf(final CUnit worker) {
		if (worker.isDead()) {
			return null;
		}
		final CUnit mine = goalOf(worker);
		if (mine == null) {
			return null;
		}
		final CAbilityOverlayedMine overlayed = mine.getOverlayedGoldMineData();
		if (overlayed != null) {
			return mine.getPlayerIndex() == worker.getPlayerIndex() ? mine : null;
		}
		return mine.getGoldMineData() != null ? mine : null;
	}

	private static CUnit goalOf(final CUnit worker) {
		final CUnit loadedIn = worker.getLoadedIn();
		if (loadedIn != null) {
			return entangled(loadedIn);
		}
		CBehavior behavior = worker.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (behavior instanceof CBehaviorHarvest) {
			return unitOf(((CBehaviorHarvest) behavior).getTarget());
		}
		if (behavior instanceof CBehaviorAcolyteHarvest) {
			return unitOf(((CBehaviorAcolyteHarvest) behavior).getTarget());
		}
		if (behavior instanceof CBehaviorBoardTransport) {
			// a Wisp on its way into an Entangled Gold Mine
			final CUnit transport = unitOf(((CBehaviorBoardTransport) behavior).getTarget());
			return transport == null ? null : entangled(transport);
		}
		if (behavior instanceof CBehaviorReturnResources) {
			final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
			if ((harvest != null) && (harvest.getCarriedResourceAmount() > 0)
					&& (harvest.getCarriedResourceType() == ResourceType.GOLD)) {
				return unitOf(harvest.getLastHarvestTarget());
			}
		}
		return null;
	}

	/**
	 * The Wisps an Entangled Gold Mine is just taking in. A Wisp that has arrived ends its own order and gives the mine
	 * one to load it, so for a step or more it stands there idle and is not inside yet.
	 */
	static int comingIn(final CSimulation game, final CUnit mine) {
		final CBehavior behavior = mine.getCurrentBehavior();
		if (!(behavior instanceof CBehaviorLoad) || (entangled(mine) == null)) {
			return 0;
		}
		int count = isComingIn(mine, ((CBehaviorLoad) behavior).getTarget()) ? 1 : 0;
		for (final COrder order : mine.getOrderQueue()) {
			if ((order.getOrderId() == OrderIds.smart) && isComingIn(mine, order.getTarget(game))) {
				count++;
			}
		}
		return count;
	}

	private static boolean isComingIn(final CUnit mine, final AbilityTarget target) {
		final CUnit wisp = unitOf(target);
		return (wisp != null) && !wisp.isDead() && (wisp.getPlayerIndex() == mine.getPlayerIndex())
				&& (wisp.getLoadedIn() == null) && (mineOf(wisp) == null);
	}

	private static CUnit entangled(final CUnit unit) {
		return unit.getOverlayedGoldMineData() instanceof CAbilityEntangledMine ? unit : null;
	}

	private static CUnit unitOf(final AbilityTarget target) {
		return target instanceof CUnit ? (CUnit) target : null;
	}

	/** The player's workers at one mine, for an interface that reads the running game and not its frames. */
	public static int count(final CSimulation game, final CUnit mine, final int player) {
		if ((mine.getGoldMineData() == null) && (mine.getOverlayedGoldMineData() == null)) {
			return 0;
		}
		return (mine.getPlayerIndex() == player ? comingIn(game, mine) : 0) + count(game.getUnits(), mine, player)
				+ count(game.getPendingNewUnits(), mine, player);
	}

	private static int count(final List<CUnit> units, final CUnit mine, final int player) {
		int count = 0;
		for (int i = 0, n = units.size(); i < n; i++) {
			final CUnit unit = units.get(i);
			if ((unit.getPlayerIndex() == player) && (mineOf(unit) == mine)) {
				count++;
			}
		}
		return count;
	}
}
