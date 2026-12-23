package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.LinkedList;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.PlayerSearches.Kind;

/**
 * Answers the path searches of ground units with the two-stage search instead of CPathfindingProcessor. A trial for
 * comparing the two, off unless the game is started with warsmash.path.twostage=true: the units still walk and search
 * again as they do with the other search.
 */
public final class TwoStagePathing {
	private static final boolean ENABLED = Boolean.getBoolean("warsmash.path.twostage");

	private static final class Search {
		private final CUnit targetUnit;
		private final CPathPoint goal;
		private final MovementType movementType;
		private final float collisionRadius;
		private final CBehaviorMove move;

		private Search(final CUnit targetUnit, final CPathPoint goal, final MovementType movementType,
				final float collisionRadius, final CBehaviorMove move) {
			this.targetUnit = targetUnit;
			this.goal = goal;
			this.movementType = movementType;
			this.collisionRadius = collisionRadius;
			this.move = move;
		}
	}

	private final PathingGrid grid;
	private final CWorldCollision worldCollision;
	private final PlayerSearches<Search>[] players;
	@SavedTransient
	private transient TwoStageSearch search;
	@SavedTransient
	private transient UnitField field;

	@SuppressWarnings("unchecked")
	public TwoStagePathing(final PathingGrid grid, final CWorldCollision worldCollision, final int playerCount) {
		this.grid = grid;
		this.worldCollision = worldCollision;
		this.players = new PlayerSearches[playerCount];
	}

	public static boolean isEnabled() {
		return ENABLED;
	}

	/** Units that are compared by the cells they stand on; the others keep the other search. */
	public static boolean handles(final MovementType movementType) {
		return (movementType == MovementType.FOOT) || (movementType == MovementType.HORSE)
				|| (movementType == MovementType.HOVER) || (movementType == MovementType.AMPHIBIOUS);
	}

	/** Puts the search of a unit in its player's queue; {@link #update} answers it. */
	public void request(final int playerIndex, final CUnit targetUnit, final CPathPoint goal,
			final MovementType movementType, final float collisionRadius, final CBehaviorMove move) {
		if (this.players[playerIndex] == null) {
			this.players[playerIndex] = new PlayerSearches<>();
		}
		this.players[playerIndex].putLong(
				PlayerSearches.longKind(PathSearchConstants.LONG_LIMIT_MOVE, targetUnit != null), move.getUnit(),
				new Search(targetUnit, goal, movementType, collisionRadius, move));
	}

	public void withdraw(final int playerIndex, final CBehaviorMove move) {
		if (this.players[playerIndex] != null) {
			this.players[playerIndex].withdrawLong(move.getUnit());
		}
	}

	public int getQueueLength(final int playerIndex) {
		final PlayerSearches<Search> searches = this.players[playerIndex];
		return searches == null ? 0
				: searches.get(Kind.CHEAP_LONG).size() + searches.get(Kind.LONG).size()
						+ searches.get(Kind.LONG_TO_UNIT).size();
	}

	public void update(final CSimulation simulation) {
		for (final PlayerSearches<Search> searches : this.players) {
			if (searches == null) {
				continue;
			}
			searches.beginTick(simulation.getGameTurnTick());
			runAll(searches, Kind.CHEAP_LONG, simulation);
			runAll(searches, Kind.LONG, simulation);
			runAll(searches, Kind.LONG_TO_UNIT, simulation);
		}
	}

	private void runAll(final PlayerSearches<Search> searches, final Kind kind, final CSimulation simulation) {
		final SearchPot<Search> pot = searches.get(kind);
		for (Search next = pot.takeNext(); next != null; next = pot.takeNext()) {
			run(next, simulation);
			pot.use(this.search.getLongSearch().getNodesTaken());
			searches.get(Kind.LOCAL).use(this.search.getLocalNodes());
		}
	}

	private void run(final Search next, final CSimulation simulation) {
		if (this.search == null) {
			this.search = new TwoStageSearch(this.grid);
			this.field = new UnitField();
		}
		final CUnit unit = next.move.getUnit();
		this.field.set(this.grid, this.worldCollision, next.movementType, next.collisionRadius, unit, next.targetUnit,
				simulation.getGameTurnTick());
		this.search.findWay(this.field, next.movementType, next.collisionRadius, unit.getX(), unit.getY(), next.goal.x,
				next.goal.y, PathSearchConstants.LONG_LIMIT_MOVE);
		this.field.clearUnits();
		final SearchPath way = this.search.getWay();
		final LinkedList<CPathPoint> points = new LinkedList<>();
		// a unit that stays gets the point it stands on
		for (int i = Math.min(1, way.size() - 1); i < way.size(); i++) {
			points.add(new CPathPoint(way.getX(i), way.getY(i)));
		}
		next.move.pathFound(next.goal, points, this.search.isReached(), simulation);
	}
}
