package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CWayGatePoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateEdges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.PlayerSearches.Kind;

/**
 * Answers the path searches of ground units with the two-stage search instead of CPathfindingProcessor, off unless the
 * game is started with warsmash.path.twostage=true. A unit gets its long way first and then the pieces of it that the
 * local searches find round the other units, each when it has walked the one before (see {@link LongWay}). Searches
 * whose answer was measured in the original are left to CPathfindingProcessor.
 */
public final class TwoStagePathing {
	private static final boolean ENABLED = Boolean.getBoolean("warsmash.path.twostage");

	private static final class Search {
		private final boolean isLong;
		private final CUnit targetUnit;
		private final CPathPoint goal;
		private final MovementType movementType;
		private final float collisionRadius;
		private final boolean allowSmoothing;
		private final CBehaviorMove move;

		private Search(final boolean isLong, final CUnit targetUnit, final CPathPoint goal,
				final MovementType movementType, final float collisionRadius, final boolean allowSmoothing,
				final CBehaviorMove move) {
			this.isLong = isLong;
			this.targetUnit = targetUnit;
			this.goal = goal;
			this.movementType = movementType;
			this.collisionRadius = collisionRadius;
			this.allowSmoothing = allowSmoothing;
			this.move = move;
		}

		private Search as(final boolean asLong) {
			return new Search(asLong, this.targetUnit, this.goal, this.movementType, this.collisionRadius,
					this.allowSmoothing, this.move);
		}
	}

	private static final class Player {
		private final PlayerSearches<Search> searches = new PlayerSearches<>();
		/** In the order they were asked for: they join a queue once the gap since the unit's last search is over. */
		private final List<Search> early = new ArrayList<>();
	}

	private final PathingGrid grid;
	private final CWorldCollision worldCollision;
	private final Player[] players;
	@SavedTransient
	private transient TwoStageSearch search;
	@SavedTransient
	private transient UnitField field;

	public TwoStagePathing(final PathingGrid grid, final CWorldCollision worldCollision, final int playerCount) {
		this.grid = grid;
		this.worldCollision = worldCollision;
		this.players = new Player[playerCount];
	}

	public static boolean isEnabled() {
		return ENABLED;
	}

	/** Units that are compared by the cells they stand on; the others keep the other search. */
	public static boolean handles(final MovementType movementType) {
		return (movementType == MovementType.FOOT) || (movementType == MovementType.HORSE)
				|| (movementType == MovementType.HOVER) || (movementType == MovementType.AMPHIBIOUS);
	}

	/** The number of the last walk tick before the end of a game step. */
	public static int walkTick(final CSimulation simulation, final int step) {
		return simulation.getUnitClock().indexAt((step + 1) * (double) WarsmashConstants.SIMULATION_STEP_TIME);
	}

	/**
	 * Puts the search of a unit in its player's queue; {@link #update} answers it. A unit that still has its long way
	 * makes a local search only. Returns false for a search that is left to CPathfindingProcessor.
	 */
	public boolean request(final CSimulation simulation, final CUnit targetUnit, final CPathPoint goal,
			final MovementType movementType, final float collisionRadius, final boolean allowSmoothing,
			final CBehaviorMove move) {
		if (!handles(movementType)
				|| isMeasured(simulation, targetUnit, goal, movementType, collisionRadius, move)) {
			return false;
		}
		final int playerIndex = move.getUnit().getPlayerIndex();
		if (this.players[playerIndex] == null) {
			this.players[playerIndex] = new Player();
		}
		this.players[playerIndex].early.add(new Search(
				!move.getLongWay().leadsTo(this.grid, goal, targetUnit, movementType, collisionRadius), targetUnit,
				goal, movementType, collisionRadius, allowSmoothing, move));
		return true;
	}

	/**
	 * The searches with rules of their own in CPathfindingProcessor, which were measured: those of wandering neutral
	 * units, onto blocked ground or a place that a standing unit takes, and for an attack on a standing unit. Walls
	 * made by scripts only show in the search.
	 */
	private boolean isMeasured(final CSimulation simulation, final CUnit targetUnit, final CPathPoint goal,
			final MovementType movementType, final float collisionRadius, final CBehaviorMove move) {
		if (CPathfindingProcessor.searchesShort(simulation, move.getUnit())) {
			return true;
		}
		if (targetUnit != null) {
			return move.walksRowsToStandingTarget(simulation);
		}
		return !this.grid.isPathable(goal.x, goal.y, movementType, collisionRadius)
				|| this.worldCollision.intersectsFootprintOtherThan(this.grid, goal.x, goal.y,
						PathFootprint.cells(collisionRadius), move.getUnit(), null, movementType,
						simulation.getGameTurnTick());
	}

	/** Takes the search of a unit back, also one it asked for under an owner it had before. */
	public void withdraw(final CBehaviorMove move) {
		for (final Player player : this.players) {
			if (player != null) {
				player.early.removeIf((early) -> early.move == move);
				player.searches.withdraw(move.getUnit());
			}
		}
	}

	public int getQueueLength(final int playerIndex) {
		final Player player = this.players[playerIndex];
		return player == null ? 0 : player.early.size() + player.searches.size();
	}

	public void update(final CSimulation simulation) {
		final int step = simulation.getGameTurnTick();
		final int last = walkTick(simulation, step);
		for (int tick = walkTick(simulation, step - 1) + 1; tick <= last; tick++) {
			for (final Player player : this.players) {
				if (player != null) {
					player.searches.beginTick(tick);
					queue(player, tick);
					runAll(player, Kind.CHEAP_LONG, tick, simulation);
					runAll(player, Kind.LONG, tick, simulation);
					runAll(player, Kind.LONG_TO_UNIT, tick, simulation);
					// a unit that got its long way goes on to its first local search
					queue(player, tick);
					runAll(player, Kind.LOCAL, tick, simulation);
				}
			}
		}
	}

	private static void queue(final Player player, final int tick) {
		if (player.early.isEmpty()) {
			return;
		}
		int left = 0;
		for (int i = 0; i < player.early.size(); i++) {
			final Search next = player.early.get(i);
			final LongWay longWay = next.move.getLongWay();
			if (!(next.isLong ? longWay.isLongGapOver(tick) : longWay.isLocalGapOver(tick))) {
				player.early.set(left++, next);
			}
			else if (next.isLong) {
				player.searches.putLong(
						PlayerSearches.longKind(PathSearchConstants.LONG_LIMIT_MOVE, next.targetUnit != null),
						next.move.getUnit(), next);
			}
			else {
				player.searches.get(Kind.LOCAL).put(next.move.getUnit(), next);
			}
		}
		player.early.subList(left, player.early.size()).clear();
	}

	private void runAll(final Player player, final Kind kind, final int tick, final CSimulation simulation) {
		final SearchPot<Search> pot = player.searches.get(kind);
		for (Search next = pot.takeNext(); next != null; next = pot.takeNext()) {
			if (this.search == null) {
				this.search = new TwoStageSearch(this.grid);
				this.field = new UnitField();
			}
			if (next.isLong) {
				searchLong(next, player, pot, tick, simulation);
			}
			else {
				searchPiece(next, player, pot, tick, simulation);
			}
		}
	}

	private void searchLong(final Search next, final Player player, final SearchPot<Search> pot, final int tick,
			final CSimulation simulation) {
		final CBehaviorMove move = next.move;
		final CUnit unit = move.getUnit();
		final LongWay longWay = move.getLongWay();
		final WayGateEdges gates = move.mayTakeWayGates() ? WayGateEdges.of(simulation.getWayGates(), this.grid,
				next.movementType, next.goal.x, next.goal.y) : null;
		this.search.findLongWay(next.movementType, next.collisionRadius, unit.getX(), unit.getY(), next.goal.x,
				next.goal.y, PathSearchConstants.LONG_LIMIT_MOVE, gates);
		final LongSearch longSearch = this.search.getLongSearch();
		pot.use(longSearch.getNodesTaken());
		longWay.longSearched(tick, longSearch.getNodesTaken());
		if (longSearch.hasMetScripted()) {
			// how far a unit finds its way round such a wall was measured: the other search has the rule for it
			longWay.forget();
			simulation.findPathOnCells(unit, next.targetUnit, unit.getX(), unit.getY(), next.goal, next.movementType,
					next.collisionRadius, next.allowSmoothing, move);
			return;
		}
		final boolean reached = longSearch.isReached();
		longWay.getPoints().copyAfterStart(this.search.getLongWay());
		if (!move.longWayFound(next.goal, longWay.getPoints(), reached, simulation)) {
			longWay.forget();
			return;
		}
		longWay.setGoal(next.goal, next.targetUnit, next.movementType, next.collisionRadius,
				this.grid.getOverlayVersion());
		longWay.begin(reached, unit.getX(), unit.getY());
		if (longWay.hasMore()) {
			player.early.add(next.as(false));
		}
		else {
			answer(next, new ArrayList<>(), false, simulation);
			longWay.setPiece(true, false, true, false);
		}
	}

	private void searchPiece(final Search next, final Player player, final SearchPot<Search> pot, final int tick,
			final CSimulation simulation) {
		final CUnit unit = next.move.getUnit();
		final LongWay longWay = next.move.getLongWay();
		this.field.set(this.grid, this.worldCollision, next.movementType, next.collisionRadius, unit, next.targetUnit,
				simulation.getGameTurnTick());
		longWay.aim(this.grid, this.field);
		findPiece(unit, longWay, pot);
		if ((this.search.getWay().size() == 0) && !this.search.getLocalSearch().isAtTarget() && longWay.hasMore()
				&& (longWay.getGate() == null)) {
			// something stands on the point ahead, or before it: the way may still lead past that
			longWay.goAhead(this.grid, this.field);
			findPiece(unit, longWay, pot);
		}
		this.field.clearUnits();
		longWay.localSearched(tick, pot.getUsed());
		final boolean atTarget = this.search.getLocalSearch().isAtTarget();
		final boolean toAhead = this.search.getLocalSearch().isReached();
		final SearchPath way = this.search.getWay();
		final boolean moves = way.size() > 0;
		if (!moves && !atTarget && (longWay.getTerrainVersion() != this.grid.getOverlayVersion())) {
			// something was built on the long way since it was found
			longWay.forget();
			player.early.add(next.as(true));
			return;
		}
		final boolean goesOn = moves && !atTarget && longWay.hasMore();
		final List<CPathPoint> points = new ArrayList<>(way.size());
		final CWayGatePoint gate = toAhead ? longWay.getGate() : null;
		for (int i = 0; i < way.size(); i++) {
			points.add((gate != null) && (i == (way.size() - 1)) ? gate : new CPathPoint(way.getX(i), way.getY(i)));
		}
		answer(next, points, goesOn || atTarget || (toAhead && longWay.isReached() && !longWay.hasMore()),
				simulation);
		final boolean more = longWay.hasMore();
		longWay.setPiece(toAhead, goesOn, !atTarget && !longWay.isReached() && !more, !moves && !atTarget && more);
	}

	private void findPiece(final CUnit unit, final LongWay longWay, final SearchPot<Search> pot) {
		this.search.findPiece(this.field, unit.getX(), unit.getY(), longWay.getAheadX(), longWay.getAheadY());
		pot.use(this.search.getLocalNodes());
	}

	private static void answer(final Search next, final List<CPathPoint> points, final boolean reachesGoal,
			final CSimulation simulation) {
		if (points.isEmpty()) {
			// a unit that stays gets the point it stands on
			points.add(new CPathPoint(next.move.getUnit().getX(), next.move.getUnit().getY()));
		}
		next.move.wayPieceFound(next.goal, points, reachesGoal, simulation);
	}
}
