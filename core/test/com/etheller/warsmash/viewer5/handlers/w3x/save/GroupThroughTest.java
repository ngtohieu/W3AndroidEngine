package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Selections of units of every size sent through narrow places: all of them get to the far side and to the ground of
 * their own, and two games and one loaded in the middle go the same way.
 */
class GroupThroughTest {
	private static final int GO = 5;
	private static final int CLOSES = 120;
	private static final int MOST = 12000;
	/** Of two hundred units with places next to each other a few find theirs shut by those that stand already. */
	private static final int MOST_AWAY = 6;

	private static final short STONE = PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE | PathingFlags.UNBUILDABLE;

	enum Through implements OldSaveWorld.Ground {
		RAMP, GAP, WAY_GATE, WALL;

		@Override
		public short pathing(final int cellX, final int cellY) {
			if ((cellX < 60) || (cellX >= 64)) {
				return PathingFlags.UNSWIMABLE;
			}
			final boolean open = this == RAMP ? (cellY >= 60) && (cellY < 68)
					: this == GAP ? (cellY >= 60) && (cellY < 64)
							: (this == WALL) && (((cellY >= 32) && (cellY < 36)) || ((cellY >= 92) && (cellY < 96)));
			return open ? PathingFlags.UNSWIMABLE : STONE;
		}

		@Override
		public int layer(final int column, final int row) {
			return (this == RAMP) && (column > 15) ? 3 : 2;
		}

		@Override
		public boolean ramp(final int column, final int row) {
			return (this == RAMP) && ((column == 15) || (column == 16)) && (row >= 15) && (row <= 17);
		}
	}

	static class March extends ContinuedGameTest.Scripted {
		private static final String QUIET = OldSaveWorld.FIGHTER + "\nacquire=0\n";
		private final Through through;
		private final int count;
		private final boolean onePoint;
		final List<Integer> walkers = new ArrayList<>();

		March(final Through through, final int count, final boolean onePoint) {
			super("function main takes nothing returns nothing", "endfunction");
			this.through = through;
			this.count = count;
			this.onePoint = onePoint;
		}

		@Override
		OldSaveWorld.Ground ground() {
			return this.through;
		}

		@Override
		String units() {
			final StringBuilder types = new StringBuilder();
			for (final int size : new int[] { 8, 16, 32, 48 }) {
				types.append(String.format("[xw%02d]%n%s", size, QUIET.replace("collision=16", "collision=" + size)))
						.append('\n');
			}
			return types + "[xg01]\nisbldg=1\nHP=1500\ndefType=fort\ncollision=0\nmovetp=\nspd=0\ntargType=structure\n"
					+ "race=human\nabilList=Awrp\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String abilities() {
			return "[Awrp]\ncode=Awrp\nlevels=1\nDataA1=300\nDataB1=300\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				this.walkers.clear();
				for (int i = 0; i < this.count; i++) {
					// one in four of every size, but few of the largest
					final int size = (i % 12) == 11 ? 48 : (i % 4) == 3 ? 32 : (i % 4) == 2 ? 8 : 16;
					final int across = this.count > 100 ? 16 : 8;
					this.walkers.add(game.place(String.format("xw%02d", size), 0, 1580 - ((i / across) * 110),
							(2048 - (across * 55)) + ((i % across) * 110)).getHandleId());
				}
				if (this.through == Through.WAY_GATE) {
					final CUnit gate = game.place("xg01", 15, 1700, 2048);
					final CAbilityWayGate way = gate.getFirstAbilityOfType(CAbilityWayGate.class);
					way.setDestination(new AbilityPointTarget(2350, 2048));
					way.setGateEnabled(true);
				}
			}
			if (this.through == Through.WALL) {
				moveDoor(step, game);
			}
			if (step == GO) {
				for (int first = 0; first < this.count; first += 12) {
					order(game, first, Math.min(this.count, first + 12));
				}
			}
		}

		/** One of the two ways is closed, each in turn, once nobody is in it. */
		private void moveDoor(final int step, final ContinuedGame game) {
			final float y = ((step / CLOSES) % 2) == 0 ? 1088 : 3008;
			for (final CDestructable door : game.game.getDestructables()) {
				if (!door.isDead() && (door.getY() == y)) {
					return;
				}
			}
			for (final CUnit unit : game.game.getUnits()) {
				if ((Math.abs(unit.getX() - 1984) < 160) && (Math.abs(unit.getY() - y) < 160)) {
					return;
				}
			}
			for (final CDestructable door : game.game.getDestructables()) {
				if (!door.isDead()) {
					door.setLife(game.game, 0);
				}
			}
			game.game.createDestructable(War3ID.fromString("xt01"), 1984, y, 0, 1, 0);
		}

		private float goalX(final int squad) {
			return this.onePoint ? 3200 : 2800 + ((squad / 5) * 440);
		}

		private float goalY(final int squad) {
			return this.onePoint ? 2048 : 2048 + (((squad % 5) - 2) * 760);
		}

		private void order(final ContinuedGame game, final int first, final int end) {
			final List<CUnit> units = new ArrayList<>();
			for (int i = first; i < end; i++) {
				units.add(game.game.getUnit(this.walkers.get(i)));
			}
			final float[] slots = CGroupMove.slots(game.game, units, goalX(first / 12), goalY(first / 12));
			final int[] handles = new int[units.size()];
			final int[] with = new int[units.size()];
			final float[] xs = new float[units.size()];
			final float[] ys = new float[units.size()];
			for (int i = 0; i < handles.length; i++) {
				handles[i] = units.get(i).getHandleId();
				with[i] = units.get(i).getFirstAbilityOfType(
						com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove.class).getHandleId();
				xs[i] = slots[i * 2];
				ys[i] = slots[(i * 2) + 1];
			}
			game.command(0, player -> player.issueGroupPointOrder(handles, with, OrderIds.move, xs, ys, false));
		}
	}

	private static boolean overlap(final PathingGrid grid, final CUnit one, final CUnit other) {
		final int cells = PathingGrid.getFootprintCells(one.getUnitType().getCollisionSize());
		final int others = PathingGrid.getFootprintCells(other.getUnitType().getCollisionSize());
		final int x = grid.getFootprintCellX(one.getX(), cells);
		final int y = grid.getFootprintCellY(one.getY(), cells);
		final int otherX = grid.getFootprintCellX(other.getX(), others);
		final int otherY = grid.getFootprintCellY(other.getY(), others);
		return (x < (otherX + others)) && (otherX < (x + cells)) && (y < (otherY + others)) && (otherY < (y + cells));
	}

	static String play(final March story, final int most) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		final StringBuilder wrong = new StringBuilder();
		final StringBuilder away = new StringBuilder();
		final PathingGrid grid = game.game.getPathingGrid();
		game.playTo(GO);
		int step = GO;
		int walking = story.count;
		long slowest = 0;
		int slowestStep = 0;
		final long begin = System.nanoTime();
		int half = 0;
		while ((walking > 0) && (step < most)) {
			final long start = System.nanoTime();
			game.playTo(++step);
			final long took = System.nanoTime() - start;
			if (took > slowest) {
				slowest = took;
				slowestStep = step;
			}
			walking = 0;
			for (final int handle : story.walkers) {
				walking += game.game.getUnit(handle).getCurrentBehavior() instanceof CBehaviorMove ? 1 : 0;
			}
			if ((half == 0) && (walking <= (story.count / 2))) {
				half = step;
			}
		}
		final long took = System.nanoTime() - begin;
		int far = 0;
		int here = 0;
		for (int i = 0; i < story.count; i++) {
			final CUnit unit = game.game.getUnit(story.walkers.get(i));
			final String at = " " + i + " " + unit.getTypeId() + " at " + unit.getX() + "," + unit.getY() + " "
					+ unit.getCurrentBehavior().getClass().getSimpleName() + "\n";
			if (unit.getX() < 2048) {
				here++;
				wrong.append("on the near side:" + at);
			}
			else if (unit.distance(story.goalX(i / 12), story.goalY(i / 12)) > 600) {
				far++;
				away.append("away from its place:" + at);
			}
			if (!grid.isPathable(unit.getX(), unit.getY(), unit.getMovementType(), unit.getUnitType().getCollisionSize())) {
				wrong.append("in a closed cell:" + at);
			}
			for (int j = 0; j < i; j++) {
				if (overlap(grid, unit, game.game.getUnit(story.walkers.get(j)))) {
					wrong.append("in " + j + ":" + at);
				}
			}
		}
		if (story.onePoint || ((story.count == 200) && (far <= MOST_AWAY))) {
			away.setLength(0);
		}
		if (walking > 0) {
			wrong.append("still walking: " + walking + "\n");
		}
		System.out.println(String.format(Locale.ROOT,
				"%s %d%s: steps %d, half %d, walking %d, near side %d, away %d, slowest %.1f ms at %d, mean %.2f ms",
				story.through, story.count, story.onePoint ? " to one point" : "", step, half, walking, here, far,
				slowest / 1e6, slowestStep, took / 1e6 / (step - GO)));
		game.close();
		return wrong.append(away).toString();
	}

	@ParameterizedTest
	@EnumSource(Through.class)
	void allGetThrough(final Through through) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final boolean onePoint : new boolean[] { false, true }) {
			for (final int count : new int[] { 12, 48, 200 }) {
				final String said = play(new March(through, count, onePoint), MOST);
				if (!said.isEmpty()) {
					wrong.append(through + " " + count + (onePoint ? " to one point" : "") + ":\n" + said);
				}
			}
		}
		assertEquals("", wrong.toString());
	}

	@ParameterizedTest
	@EnumSource(Through.class)
	void twoGamesGoTheSameWay(final Through through) throws IOException {
		assertEquals(checksums(new March(through, 48, false)), checksums(new March(through, 48, false)));
	}

	private static List<Integer> checksums(final March story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		final List<Integer> sums = new ArrayList<>();
		for (int step = GO; step < 900; step += 25) {
			game.playTo(step);
			sums.add(game.checksum());
		}
		game.close();
		return sums;
	}

	@ParameterizedTest
	@EnumSource(Through.class)
	void aLoadedGameGoesOnTheSame(final Through through) throws IOException {
		assertEquals("", ContinuedGame.differences(new March(through, 48, false), 60, 460, 100, 600));
		assertEquals("", ContinuedGame.differences(new March(through, 200, true), 700, 701, 100, 800));
	}
}
