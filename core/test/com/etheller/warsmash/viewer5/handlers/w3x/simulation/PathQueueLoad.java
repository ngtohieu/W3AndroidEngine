package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.PathfindingJob;

/**
 * Computer sides that send their units across a map of long walls with narrow gaps, as in a match of computers against
 * computers: groups ordered on at every turn of the side's plan, units that stop to fight and die on the way, points
 * that are walled off and gaps that standing units close.
 */
public final class PathQueueLoad implements WalkingWorld.Watcher {
	public static final int CELLS = 320;
	private static final int WALL_EVERY = 20;
	private static final int GROUP = 12;
	private static final int ORDER_TICKS = 160;
	private static final float CELL = 32f;
	/** Walled off rooms, in the middle of a lane. */
	private static final int ROOMS = 5;
	private static final int ROOM = 8;

	/** What became of the searches of a side. */
	public static final class Side {
		public int asked;
		public int answered;
		public int dropped;
		public long nodes;
		public final List<Integer> waits = new ArrayList<>();
		public int sameGoalNearby;
	}

	public final WalkingWorld world;
	public final Side[] sides;
	/** The searches asked and answered in each step. */
	public final List<int[]> ticks = new ArrayList<>();
	public int noWay;
	private final List<List<CUnit>> units = new ArrayList<>();
	private final Map<PathfindingJob, Integer> queued = new IdentityHashMap<>();
	private final Map<CUnit, Integer> fightUntil = new IdentityHashMap<>();
	private final Set<CUnit> dead = Collections.newSetFromMap(new IdentityHashMap<>());
	private final Random random = new Random(7);
	private final short[] pathing;
	private final int[] groupPoint;
	private int tick;
	private long lastNodes;

	public PathQueueLoad(final int sideCount, final int unitCount) throws IOException {
		this.pathing = windingMap();
		this.world = new WalkingWorld(CELLS, this.pathing);
		this.world.watch(this);
		this.sides = new Side[sideCount];
		this.groupPoint = new int[sideCount];
		for (int side = 0; side < sideCount; side++) {
			this.sides[side] = new Side();
			final List<CUnit> own = new ArrayList<>();
			final float[] base = base(side);
			for (int i = 0; i < unitCount; i++) {
				own.add(this.world.unit(side, base[0] + ((i % 10) * 48f), base[1] + ((i / 10) * 48f), 0, 270,
						(i % 4) == 3 ? 32f : 16f, 0.6f, 1f));
			}
			this.units.add(own);
		}
		this.lastNodes = nodes();
	}

	/** The lower left corner of a side's base, between two walls. */
	private static float[] base(final int side) {
		final int lane = (side * 5) % 15;
		return new float[] { ((lane * WALL_EVERY) + 5) * CELL, (27 + (28 * ((side * 3) % 8))) * CELL };
	}

	private static int roomX(final int room) {
		return ((room * 3) * WALL_EVERY) + 7;
	}

	private static int roomY(final int room) {
		return 24 + (28 * (room + 2)) + 10;
	}

	private static short[] windingMap() {
		final short wall = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		final short[] cells = new short[CELLS * CELLS];
		for (int x = WALL_EVERY; x < CELLS; x += WALL_EVERY) {
			final boolean top = ((x / WALL_EVERY) % 2) == 0;
			for (int y = 0; y < CELLS; y++) {
				final int fromEnd = top ? CELLS - 1 - y : y;
				// the gap at one end, and a second one a third of the way along
				if (((fromEnd < 6) || (fromEnd > 9)) && ((fromEnd < 110) || (fromEnd > 113))) {
					cells[(y * CELLS) + x] = wall;
					cells[(y * CELLS) + x + 1] = wall;
				}
			}
		}
		// short walls that make each lane wind
		for (int x = 0; x < CELLS; x += WALL_EVERY) {
			for (int y = 24; y < (CELLS - 24); y += 28) {
				final int from = ((y / 28) % 2) == 0 ? 2 : 8;
				for (int i = from; i < (from + 12); i++) {
					cells[(y * CELLS) + Math.min(CELLS - 1, x + i)] = wall;
				}
			}
		}
		for (int room = 0; room < ROOMS; room++) {
			final int left = roomX(room);
			final int low = roomY(room);
			for (int i = 0; i < ROOM; i++) {
				cells[(low * CELLS) + left + i] = wall;
				cells[(((low + ROOM) - 1) * CELLS) + left + i] = wall;
				cells[((low + i) * CELLS) + left] = wall;
				cells[(((low + i) * CELLS) + left + ROOM) - 1] = wall;
			}
		}
		return cells;
	}

	private static long nodes() {
		try {
			final Field field = PerfStats.class.getDeclaredField("pathIterations");
			field.setAccessible(true);
			return field.getLong(null);
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static float distance(final CPathPoint a, final CPathPoint b) {
		return (float) StrictMath.hypot(a.x - b.x, a.y - b.y);
	}

	private float[] point(final int side, final int turn) {
		if ((turn % 7) == 6) {
			final int room = turn % ROOMS;
			return new float[] { (roomX(room) + 3) * CELL, (roomY(room) + 3) * CELL };
		}
		final float[] base = base((side + 1 + (turn % (this.sides.length - 1))) % this.sides.length);
		// mostly the ground before the base, now and then the middle of it, where its units stand
		return (turn % 5) == 4 ? base : new float[] { base[0], base[1] + (18 * CELL) };
	}

	/** One step of the match: the orders of the sides whose turn it is, then the units and their searches. */
	public void step() {
		for (int side = 0; side < this.sides.length; side++) {
			final List<CUnit> own = this.units.get(side);
			for (int from = 0; from < own.size(); from += GROUP) {
				if (((this.tick + (side * 13) + (from * 3)) % ORDER_TICKS) == 0) {
					final int turn = (this.tick / ORDER_TICKS) + (from / GROUP);
					final float[] point = point(side, turn);
					for (int i = from; i < Math.min(own.size(), from + GROUP); i++) {
						final CUnit unit = own.get(i);
						if (!this.dead.contains(unit) && !this.fightUntil.containsKey(unit)) {
							this.world.order(unit, new AbilityPointTarget(point[0] + (((i - from) % 4) * 60f),
									point[1] + (((i - from) / 4) * 60f)));
						}
					}
				}
			}
			for (final CUnit unit : own) {
				if (this.dead.contains(unit)) {
					continue;
				}
				final Integer until = this.fightUntil.get(unit);
				if (until == null) {
					final int chance = this.random.nextInt(4000);
					if (chance < 10) {
						this.world.halt(unit);
						this.fightUntil.put(unit, this.tick + 40 + this.random.nextInt(200));
					}
				}
				else if (until <= this.tick) {
					this.fightUntil.remove(unit);
					if (this.random.nextInt(8) == 0) {
						this.dead.add(unit);
						TestObjects.set(unit, "life", 0f);
						this.world.simulation.getWorldCollision().removeUnit(unit);
					}
					else {
						final float[] point = point(side, this.random.nextInt(20));
						this.world.order(unit, new AbilityPointTarget(point[0], point[1]));
					}
				}
			}
		}
		this.ticks.add(new int[2]);
		this.world.step();
		this.tick++;
	}

	@Override
	public void asked(final int step) {
		final CPathfindingProcessor[] processors = this.world.simulation.getPathfindingProcessors();
		for (int side = 0; side < this.sides.length; side++) {
			if (processors[side] == null) {
				continue;
			}
			final Set<PathfindingJob> now = Collections.newSetFromMap(new IdentityHashMap<>());
			final List<PathfindingJob> queue = processors[side].getMoveQueue();
			now.addAll(queue);
			withdrawn(side, now);
			for (final PathfindingJob job : queue) {
				if (this.queued.putIfAbsent(job, step) == null) {
					this.sides[side].asked++;
					this.ticks.get(this.tick)[0]++;
					for (final PathfindingJob other : queue) {
						if ((other != job) && (distance(goal(job), goal(other)) < 200)
								&& (StrictMath.hypot(job.getStartX() - other.getStartX(),
										job.getStartY() - other.getStartY()) < 200)) {
							this.sides[side].sameGoalNearby++;
							break;
						}
					}
				}
			}
		}
	}

	private void withdrawn(final int side, final Set<PathfindingJob> now) {
		this.queued.keySet().removeIf(job -> (owner(job) == side) && !now.contains(job));
	}

	private static int owner(final PathfindingJob job) {
		return job.getIgnoreIntersectionsWithThisUnit().getPlayerIndex();
	}

	private static CPathPoint goal(final PathfindingJob job) {
		return (CPathPoint) TestObjects.get(job, "goal");
	}

	@Override
	public void searched(final int side) {
		final Set<PathfindingJob> left = Collections.newSetFromMap(new IdentityHashMap<>());
		left.addAll(this.world.simulation.getPathfindingProcessors()[side].getMoveQueue());
		for (final PathfindingJob job : new HashSet<>(this.queued.keySet())) {
			if ((owner(job) != side) || left.contains(job)) {
				continue;
			}
			final CUnit unit = job.getIgnoreIntersectionsWithThisUnit();
			if (!this.world.isWalking(unit)) {
				this.sides[side].dropped++;
			}
			else {
				this.sides[side].answered++;
				this.ticks.get(this.tick)[1]++;
				this.sides[side].waits.add(this.tick - this.queued.get(job));
				if (!(Boolean) TestObjects.get(unit.getMoveBehavior(), "pathReachesGoal")) {
					this.noWay++;
				}
			}
			this.queued.remove(job);
		}
		final long nodes = nodes();
		this.sides[side].nodes += nodes - this.lastNodes;
		this.lastNodes = nodes;
	}

	/** The longest a search still queued has waited so far. */
	public int longestWaiting() {
		int longest = 0;
		for (final int since : this.queued.values()) {
			longest = Math.max(longest, this.tick - since);
		}
		return longest;
	}

	public int waiting() {
		return this.queued.size();
	}

	public List<List<CUnit>> units() {
		return this.units;
	}
}
