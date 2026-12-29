package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Units that change how they move while they stand or walk, over ground their other form cannot stand on: where they are
 * then, what they hold, that others walk round them, and that a game saved around the change goes on the same.
 */
class ChangedWalkTest {
	private static final int CHANGE = 70;
	private static final int BACK = 190;
	private static final int WALK = 260;
	private static final int END = 520;
	private static final int GOAL = 3400;

	enum Mover {
		BURROWS("Abur", OrderIds.burrow, OrderIds.unburrow), GROWS("Abrf", OrderIds.bearform, OrderIds.unbearform),
		FLIES("Arav", OrderIds.ravenform, OrderIds.unravenform),
		FADES("Aetf", OrderIds.etherealform, OrderIds.unetherealform), UPROOTS("Aroo", OrderIds.unroot, OrderIds.root),
		DEMON("AEme", OrderIds.metamorphosis, 0), SHEEP("Aply", OrderIds.polymorph, 0),
		FLYING_SHEEP("Aply", OrderIds.polymorph, 0), SWIMMING_SHEEP("Aply", OrderIds.polymorph, 0);

		final String ability;
		final int there;
		final int back;

		Mover(final String ability, final int there, final int back) {
			this.ability = ability;
			this.there = there;
			this.back = back;
		}

		float y() {
			return 224 + (ordinal() * 416);
		}
	}

	enum Where implements OldSaveWorld.Ground {
		OPEN, LAKE, TREES, CROWD, ROCK;

		@Override
		public short pathing(final int cellX, final int cellY) {
			if (((this != LAKE) && (this != ROCK)) || (cellX < 48) || (cellX >= 72) || (((cellY / 13) * 13) + 9 < cellY)) {
				return PathingFlags.UNSWIMABLE;
			}
			return this == LAKE ? WATER : STONE;
		}
	}

	private static final short WATER = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;
	private static final short STONE = PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE | PathingFlags.UNBUILDABLE;

	enum How {
		STANDING, WALKING, STOPPED_THERE
	}

	static class Changes extends ContinuedGameTest.Scripted {
		private static final String QUIET = OldSaveWorld.FIGHTER + "\nacquire=0\nmanaN=900\nmana0=900\n";
		private static final String BUILDING = String.join("\n", "isbldg=1", "HP=1500", "defType=fort", "collision=72",
				"sight=900", "nsight=600", "targType=structure", "pathTex=own4", "race=human", "bldtm=6", "goldcost=10",
				"");
		private final Where where;
		private final How how;
		final int[] movers = new int[Mover.values().length];
		final int[] walkers = new int[Mover.values().length];
		private final int[] casters = new int[Mover.values().length];

		Changes(final Where where, final How how) {
			super("function main takes nothing returns nothing", "endfunction");
			this.where = where;
			this.how = how;
		}

		@Override
		OldSaveWorld.Ground ground() {
			return this.where;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return "MorphLandClosest=1\n";
		}

		private static String type(final String type, final String changes, final String to) {
			return "[" + type + "]\n" + QUIET.replace(changes.isEmpty() ? "\0" : changes, to) + "abilList=";
		}

		@Override
		String units() {
			return type("x001", "", "") + "\n" + type("xs00", "", "") + "Aply\n" + type("xa00", "", "") + "Abur\n"
					+ type("xb00", "", "") + "Abur\n" + type("xa01", "", "") + "Abrf\n"
					+ type("xb01", "collision=16", "collision=48") + "Abrf\n" + type("xa02", "", "") + "Arav\n"
					+ type("xb02", "movetp=foot", "movetp=fly\nmoveHeight=200") + "Arav\n" + type("xa03", "", "") + "Aetf\n"
					+ type("xb03", "", "") + "Aetf\n[xa04]\n" + QUIET.replace("collision=16", "") + BUILDING + "abilList=Aroo\n"
					+ type("xa05", "", "") + "AEme\n" + type("xb05", "movetp=foot", "movetp=hover") + "\n"
					+ type("xa06", "", "") + "\n" + type("xa07", "movetp=foot", "movetp=fly\nmoveHeight=200") + "\n"
					+ type("xa08", "movetp=foot", "movetp=amph") + "\n" + type("xt06", "", "") + "\n"
					+ type("xt07", "movetp=foot", "movetp=fly\nmoveHeight=200") + "\n"
					+ type("xt08", "movetp=foot", "movetp=amph") + "\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		private static String ability(final String id, final String... data) {
			return "[" + id + "]\ncode=" + id + "\nlevels=1\nCost1=0\nCool1=0\n" + String.join("\n", data)
					+ "\ntargs1=ground,air,structure,friend,self,player,neutral,organic,mechanical,tree,vuln,invu,enemies\n";
		}

		private static String form(final String id, final int number, final float takes, final float lasts) {
			return ability(id, "DataA1=xa0" + number, "UnitID1=xb0" + number, "Dur1=" + takes,
					"HeroDur1=" + lasts);
		}

		@Override
		String abilities() {
			return form("Abur", 0, 0.5f, 0) + form("Abrf", 1, 1, 0) + form("Arav", 2, 1, 0) + form("Aetf", 3, 0.5f, 0)
					+ form("AEme", 5, 0.5f, 5)
					+ ability("Aroo", "DataA1=1", "DataB1=1", "DataC1=0", "DataD1=0", "Dur1=0.5", "HeroDur1=0.5")
					+ ability("Aply", "Rng1=9000", "Dur1=6", "HeroDur1=6", "DataA1=9", "DataB1=xt06", "DataC1=xt07",
							"DataD1=xt08", "DataE1=xt08", "BuffID1=Bply");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 3) {
				for (final Mover mover : Mover.values()) {
					make(game, mover);
				}
			}
			for (final Mover mover : Mover.values()) {
				final int i = mover.ordinal();
				final CUnit unit = unit(game, this.movers[i]);
				if ((step == 8) && (this.how != How.STANDING)) {
					walk(game, unit, 2400, mover.y());
				}
				else if (step == CHANGE) {
					change(game, mover, unit, true);
				}
				else if ((step == (CHANGE + 30)) && (this.how != How.STANDING)) {
					walk(game, unit, this.how == How.WALKING ? 2800 : 1900, mover.y());
				}
				else if ((step == (CHANGE + 40)) && (this.walkers[i] != 0)) {
					walk(game, unit(game, this.walkers[i]), 900, mover.y());
				}
				else if (step == BACK) {
					change(game, mover, unit, false);
				}
				else if (step == WALK) {
					walk(game, unit, GOAL, mover.y());
				}
			}
		}

		private void make(final ContinuedGame game, final Mover mover) {
			final int i = mover.ordinal();
			final float x = this.how == How.STANDING ? (mover == Mover.FLYING_SHEEP ? 1900 : 1360) : 1200;
			this.movers[i] = game.place("xa0" + i, 0, mover == Mover.UPROOTS ? 1216 : x, mover.y())
					.getHandleId();
			this.walkers[i] = this.where == Where.OPEN ? game.place("x001", 0, GOAL, mover.y()).getHandleId() : 0;
			this.casters[i] = i > 5 ? game.place("xs00", 1, 700, mover.y()).getHandleId() : 0;
			if (this.where == Where.CROWD) {
				for (int k = 0; k < 15; k++) {
					game.place("x001", 0, 1700 + ((k % 5) * 64), (mover.y() - 64) + ((k / 5) * 64));
				}
			}
			else if (this.where == Where.TREES) {
				for (int k = 0; k < 3; k++) {
					game.game.createDestructable(War3ID.fromString("xt01"), 1728 + (k * 128), mover.y(), 0, 1, 0);
				}
			}
		}

		private static void walk(final ContinuedGame game, final CUnit unit, final float x, final float y) {
			if ((unit != null) && (unit.getMoveBehavior() != null)) {
				unit.order(game.game, OrderIds.move, new AbilityPointTarget(x, y));
			}
		}

		private void change(final ContinuedGame game, final Mover mover, final CUnit unit, final boolean there) {
			if (mover.ordinal() > Mover.DEMON.ordinal()) {
				if (there) {
					game.order(unit(game, this.casters[mover.ordinal()]), "Aply", mover.there, unit.getHandleId(), false);
				}
			}
			else if (there) {
				game.order(unit, mover.ability, mover.there, false);
			}
			else if (mover == Mover.UPROOTS) {
				game.order(unit, mover.ability, mover.back, 32 * Math.round(unit.getX() / 32),
						32 * Math.round(unit.getY() / 32), false);
			}
			else if (mover.back != 0) {
				game.order(unit, mover.ability, mover.back, false);
			}
		}
	}

	private static CUnit unit(final ContinuedGame game, final int handle) {
		final CWidget widget = game.game.getWidget(handle);
		return widget instanceof CUnit ? (CUnit) widget : null;
	}

	/** The trees a unit is in and its square there, against those of a new world with the unit where it stands. */
	private static String held(final ContinuedGame game, final CUnit unit) {
		final Object placement = TestObjects.get(unit, "placement");
		final Rectangle square = unit.getCollisionRectangle();
		final String is = square + " in " + TestObjects.get(placement, "collisionTrees");
		final Object trees = TestObjects.get(placement, "collisionTrees");
		TestObjects.set(placement, "collisionTrees", 0);
		TestObjects.set(placement, "collisionRectangle", null);
		new CWorldCollision(new Rectangle(0, 0, 4096, 4096),
				(float) TestObjects.get(game.game.getWorldCollision(), "maxCollisionRadius")).addUnit(unit);
		final Rectangle fresh = unit.getCollisionRectangle();
		final String should = fresh + " in " + TestObjects.get(placement, "collisionTrees");
		TestObjects.set(placement, "collisionTrees", trees);
		TestObjects.set(placement, "collisionRectangle", square);
		if ((square != null) && trees.toString().equals(should.substring(should.lastIndexOf(' ') + 1))
				&& (Math.abs(square.x - fresh.x) < 0.01) && (Math.abs(square.y - fresh.y) < 0.01)
				&& (square.width == fresh.width) && (square.height == fresh.height)) {
			return "";
		}
		return " holds " + is + " instead of " + should;
	}

	/** How many cells of the lane buildings and trees close. */
	private static int closedCells(final ContinuedGame game, final Mover mover) {
		final byte[] closed = (byte[]) TestObjects.get(game.game.getPathingGrid(), "dynamicPathingOverlay");
		int count = 0;
		for (int i = mover.ordinal() * 13 * 128; i < ((mover.ordinal() + 1) * 13 * 128); i++) {
			count += (closed[i] & PathingFlags.UNWALKABLE) != 0 ? 1 : 0;
		}
		return count;
	}

	private static boolean stands(final ContinuedGame game, final CUnit unit) {
		return game.game.getPathingGrid().isPathable(unit.getX(), unit.getY(), unit.getMovementType(),
				unit.getUnitType().getCollisionSize());
	}

	private static boolean onGround(final CUnit unit) {
		return !unit.isDead() && !unit.isHidden() && !unit.isBuilding() && (unit.getMovementType() != MovementType.FLY);
	}

	private static boolean overlap(final ContinuedGame game, final CUnit one, final CUnit other) {
		final PathingGrid grid = game.game.getPathingGrid();
		final int cells = PathingGrid.getFootprintCells(one.getUnitType().getCollisionSize());
		final int others = PathingGrid.getFootprintCells(other.getUnitType().getCollisionSize());
		final int x = grid.getFootprintCellX(one.getX(), cells);
		final int y = grid.getFootprintCellY(one.getY(), cells);
		final int otherX = grid.getFootprintCellX(other.getX(), others);
		final int otherY = grid.getFootprintCellY(other.getY(), others);
		return (x < (otherX + others)) && (otherX < (x + cells)) && (y < (otherY + others)) && (otherY < (y + cells));
	}

	/**
	 * A unit that grows between others or beside closed ground stays there until its next order, in a gap too narrow for
	 * it with no free place near until it is small again, and one that takes root
	 * goes to its place before what is there has made room.
	 */
	private static boolean mayOverlap(final Where where, final Mover mover, final int step) {
		final boolean inGap = (where == Where.LAKE) || (where == Where.ROCK);
		return (mover == Mover.GROWS) && (step > CHANGE) && (step <= (inGap ? BACK + 20 : CHANGE + 30))
				|| (mover == Mover.UPROOTS) && (step > BACK) && (step <= (BACK + 24));
	}

	static String play(final Where where, final How how) throws IOException {
		final Changes story = new Changes(where, how);
		final ContinuedGame game = new ContinuedGame(story);
		final List<String> wrong = new ArrayList<>();
		for (int step = 5; step <= END; step++) {
			game.playTo(step);
			for (final Mover mover : Mover.values()) {
				final CUnit unit = unit(game, story.movers[mover.ordinal()]);
				final String what = "step " + step + ": " + mover;
				ScriptPlacedUnitsTest.checkPlace(game, unit, what, wrong);
				final String held = held(game, unit);
				if (!held.isEmpty()) {
					wrong.add(what + held);
				}
				if (onGround(unit) && !mayOverlap(where, mover, step)) {
					if (!stands(game, unit)) {
						wrong.add(what + " stands on closed ground at " + unit.getX() + "," + unit.getY() + " as "
								+ unit.getTypeId());
					}
					for (final Object any : game.game.getUnits()) {
						final CUnit other = (CUnit) any;
						if ((other != unit) && onGround(other) && overlap(game, unit, other)) {
							wrong.add(what + " stands in another at " + unit.getX() + "," + unit.getY());
						}
					}
				}
				if ((mover == Mover.UPROOTS) && !mayOverlap(where, mover, step)) {
					final int closed = closedCells(game, mover) - (where == Where.TREES ? 48 : 0);
					if (closed != (unit.isBuilding() ? 16 : 0)) {
						wrong.add(what + " closes " + closed + " cells, building " + unit.isBuilding());
					}
				}
				if ((step == END) && (unit.getMoveBehavior() != null) && !unit.isBuilding()
						&& (unit.distance(GOAL, mover.y()) > 40)) {
					wrong.add(what + " did not get to its goal but to " + unit.getX() + "," + unit.getY());
				}
				if ((step == END) && (story.walkers[mover.ordinal()] != 0)
						&& (unit(game, story.walkers[mover.ordinal()]).distance(900, mover.y()) > 40)) {
					wrong.add(what + "'s walker did not get to its goal");
				}
			}
		}
		game.close();
		final Set<String> seen = new TreeSet<>();
		wrong.removeIf(line -> !seen.add(line.replaceAll("[0-9.]+", "")));
		return String.join("\n", wrong.subList(0, Math.min(30, wrong.size())));
	}

	@ParameterizedTest
	@EnumSource(Where.class)
	void standsWhereItsNewFormCan(final Where where) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final How how : How.values()) {
			final String said = play(where, how);
			if (!said.isEmpty()) {
				wrong.append(where + " " + how + ": " + said + "\n");
			}
		}
		assertEquals("", wrong.toString());
	}

	@ParameterizedTest
	@EnumSource(Where.class)
	void goesOnTheSameAfterALoad(final Where where) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final How how : How.values()) {
			wrong.append(ContinuedGame.differences(new Changes(where, how), CHANGE - 1, CHANGE + 41, 7, BACK + 5));
			wrong.append(ContinuedGame.differences(new Changes(where, how), BACK - 1, BACK + 41, 7, WALK + 60));
		}
		assertEquals("", wrong.toString());
	}
}
