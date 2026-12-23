package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Ships and zeppelins that take units aboard and put them down along a coast, and units that swim, hover and sail, while
 * a script does something to them: nobody is lost, stands in another or where it cannot stand, and a game saved around
 * that moment goes on the same.
 */
class ShoreTransportsTest {
	private static final int CAST = 8;
	private static final int WALK = 330;
	private static final int END = 480;
	private static final int REGIONS = 64;
	private static final int ABOARD = 6;
	private static final short DEEP = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;
	private static final short SHALLOW = PathingFlags.UNBUILDABLE;
	private static final short LAND = PathingFlags.UNSWIMABLE;
	private static final short ROCK = PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE | PathingFlags.UNBUILDABLE;

	enum Mover {
		SHIP_ALL, SHIP_ONE, SHIP_LOADS, SHIP_DIES, AIR_ALL, AIR_ONE, AIR_LOADS, AIR_DIES, SWIMMER, HOVERER, SAILOR;

		float y() {
			return 190 + (ordinal() * 332);
		}

		boolean carries() {
			return ordinal() <= AIR_DIES.ordinal();
		}
	}

	enum Where implements OldSaveWorld.Ground {
		LAND(2000), SHALLOWS(1700), WATER(1000), TREES(2000), CLIFF(2060), RAMP(1856), CROWD(2000), EDGE(4030),
		ISLET(1800);

		final float x;

		Where(final float x) {
			this.x = x;
		}

		/** The first cell of the land. */
		int coast() {
			return this == EDGE ? 124 : 56;
		}

		@Override
		public short pathing(final int cellX, final int cellY) {
			if (this == ISLET) {
				for (final Mover mover : Mover.values()) {
					if ((Math.abs((cellX - 56) + 0.5f) < 2) && (Math.abs((cellY - (int) (mover.y() / 32)) + 0.5f) < 2)) {
						return ShoreTransportsTest.LAND;
					}
				}
				return DEEP;
			}
			if (cellX < (coast() - 5)) {
				return DEEP;
			}
			if (cellX < coast()) {
				return SHALLOW;
			}
			return ((this == CLIFF) || (this == RAMP)) && (cellX < 60) && !((this == RAMP) && onRamp(cellY / 4)) ? ROCK
					: ShoreTransportsTest.LAND;
		}

		private static boolean onRamp(final int row) {
			for (final Mover mover : Mover.values()) {
				if ((int) (mover.y() / 128) == row) {
					return true;
				}
			}
			return false;
		}

		@Override
		public int layer(final int column, final int row) {
			return ((this == CLIFF) || (this == RAMP)) && (column > 14) ? 3 : 2;
		}

		@Override
		public boolean ramp(final int column, final int row) {
			return (this == RAMP) && ((column == 14) || (column == 15)) && (onRamp(row) || onRamp(row - 1));
		}
	}

	enum Event {
		NOTHING(""), PLACED("call SetUnitPosition(u, coast + 60, GetUnitY(u))"),
		PLACED_AT_SEA("call SetUnitPosition(u, coast - 500, GetUnitY(u))"), REMOVED("call RemoveUnit(u)"),
		KILLED("call KillUnit(u)"), PAUSED("call PauseUnit(u, true)"), GIVEN("call SetUnitOwner(u, Player(1), true)"),
		STOPPED("call IssueImmediateOrderById(u, " + OrderIds.stop + ")");

		private final String line;

		Event(final String line) {
			this.line = line;
		}
	}

	enum When {
		SETTING_OUT(14), ARRIVING(65), PUTTING_DOWN(84);

		private final int step;

		When(final int step) {
			this.step = step;
		}
	}

	enum Whom {
		CARRIERS, CARRIED
	}

	static class Trip extends ContinuedGameTest.Scripted {
		private static final String QUIET = OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\nmanaN=900\nmana0=900\n";
		private final Where where;
		final int[] carriers = new int[Mover.values().length];
		final List<List<Integer>> carried = new ArrayList<>();

		Trip(final Where where, final Event event, final When when, final Whom whom) {
			super("native GetTriggeringRegion takes nothing returns region", "native GetUnitY takes unit u returns real",
					"native SetUnitPosition takes unit u, real x, real y returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
					"native PauseUnit takes unit u, boolean b returns nothing",
					"native IssueImmediateOrderById takes unit u, integer i returns boolean", "globals",
					"real coast = " + (where.coast() * 32), "integer base = 0", "group carriers = null", "group carried = null", "endglobals",
					"function Tell takes string what returns nothing",
					"call Say(what + \" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \""
							+ " + I2S((GetHandleId(GetTriggeringRegion()) - base) / 4))",
					"endfunction", "function In takes nothing returns nothing", "call Tell(\"in\")", "endfunction",
					"function Out takes nothing returns nothing", "call Tell(\"out\")", "endfunction",
					"function Each takes nothing returns nothing", "local unit u = GetEnumUnit()", event.line, "set u = null",
					"endfunction", "function EachOn takes nothing returns nothing", "call PauseUnit(GetEnumUnit(), false)",
					"endfunction", "function Go takes nothing returns nothing", "call ForGroup(" + whom + ", function Each)",
					"endfunction", "function GoOn takes nothing returns nothing",
					event == Event.PAUSED ? "call ForGroup(" + whom + ", function EachOn)" : "", "endfunction",
					"function main takes nothing returns nothing", "local integer i = 0", "local region r",
					"local trigger a = CreateTrigger()", "local trigger b = CreateTrigger()",
					"set carriers = CreateGroup()", "set carried = CreateGroup()", "call TriggerAddAction(a, function In)",
					"call TriggerAddAction(b, function Out)", "loop", "exitwhen i == " + REGIONS, "set r = CreateRegion()",
					"if i == 0 then", "set base = GetHandleId(r)", "endif",
					"call RegionAddRect(r, Rect((i - (i / 8) * 8) * 512, (i / 8) * 512, (i - (i / 8) * 8) * 512 + 511,"
							+ " (i / 8) * 512 + 511))",
					"call TriggerRegisterEnterRegion(a, r, null)", "call TriggerRegisterLeaveRegion(b, r, null)",
					"set i = i + 1", "endloop",
					"call TimerStart(CreateTimer(), " + (when.step * 0.05) + ", false, function Go)",
					"call TimerStart(CreateTimer(), " + ((when.step + 60) * 0.05) + ", false, function GoOn)", "endfunction");
			this.where = where;
		}

		@Override
		String script() {
			return super.script().replace("ForGroup(CARRIERS", "ForGroup(carriers").replace("ForGroup(CARRIED",
					"ForGroup(carried");
		}

		@Override
		OldSaveWorld.Ground ground() {
			return this.where;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		private static String type(final String type, final String movement, final String abilities) {
			return "[" + type + "]\n" + QUIET.replace("movetp=foot", "movetp=" + movement) + "abilList=" + abilities + "\n";
		}

		@Override
		String units() {
			return type("x001", "foot", "") + type("xs01", "float", "Acar,Aloa,Adro").replace("collision=16", "collision=32")
					+ type("xa01", "fly", "Acar,Aloa,Adro") + type("xn01", "amph", "AEbl") + type("xh01", "hover", "AEbl")
					+ type("xb01", "float", "AEbl");
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		private static String ability(final String id, final String... data) {
			return "[" + id + "]\ncode=" + id + "\nlevels=1\nCost1=0\nCool1=0\n" + String.join("\n", data)
					+ "\ntargs1=ground,air,structure,friend,self,player,neutral,organic,mechanical,tree,vuln,invu,enemies\n";
		}

		@Override
		String abilities() {
			return ability("AEbl", "DataA1=9000", "DataB1=0", "Rng1=9000", "Dur1=0.6", "HeroDur1=0.6")
					+ ability("Acar", "DataA1=8", "Dur1=0.4", "Rng1=150", "Area1=250") + ability("Aloa", "Rng1=250")
					+ ability("Adro", "Rng1=250");
		}

		private CUnit make(final ContinuedGame game, final String type, final float x, final float y) {
			final CUnit unit = game.place(type, 0, x, y);
			// Unlike a script this story makes its units without telling the regions.
			unit.setPoint(unit.getX(), unit.getY(), game.game.getWorldCollision(), game.game.getRegionManager());
			return unit;
		}

		private void make(final ContinuedGame game, final Mover mover) {
			final float coast = this.where.coast() * 32;
			final float y = mover.y();
			final float to = this.where.x;
			final List<Integer> handles = new ArrayList<>();
			if (this.where == Where.CROWD) {
				for (int i = 0; i < 9; i++) {
					make(game, "x001", (to - 64) + ((i % 3) * 64), (y - 64) + ((i / 3) * 64));
				}
			}
			else if (this.where == Where.TREES) {
				for (int i = 0; i < 2; i++) {
					game.game.createDestructable(War3ID.fromString("xt01"), (to - 128) + (i * 128), y, 0, 1, 0);
				}
			}
			final boolean atSea = (mover == Mover.SHIP_ALL) || (mover == Mover.SHIP_LOADS) || (mover == Mover.AIR_ALL)
					|| (mover == Mover.AIR_LOADS);
			final CUnit carrier;
			switch (mover) {
			case SWIMMER:
			case HOVERER:
			case SAILOR:
				carrier = make(game, mover == Mover.SWIMMER ? "xn01" : mover == Mover.HOVERER ? "xh01" : "xb01",
						mover != Mover.HOVERER ? coast - 900 : this.where == Where.ISLET ? coast : coast - 80, y);
				handles.add(carrier.getHandleId());
				break;
			default:
				final boolean flies = mover.ordinal() >= Mover.AIR_ALL.ordinal();
				carrier = make(game, flies ? "xa01" : "xs01", atSea ? coast - 900 : flies ? to : coast - 192, y);
				final boolean loads = (mover == Mover.SHIP_LOADS) || (mover == Mover.AIR_LOADS);
				for (int i = 0; i < (loads ? 3 : ABOARD); i++) {
					final CUnit unit = make(game, "x001",
							(this.where == Where.ISLET ? coast - 32 : (this.where == Where.CLIFF) || (this.where == Where.RAMP) ? coast + 160 : coast + 36)
									+ ((i % 2) * 64),
							(y + ((i / 2) * 64)) - (this.where == Where.TREES ? 176 : 32));
					if (!loads) {
						CAbilityLoad.loadUnit(game.game, carrier, unit, false);
					}
					handles.add(unit.getHandleId());
				}
			}
			this.carriers[mover.ordinal()] = carrier.getHandleId();
			this.carried.add(handles);
		}

		CUnit carrier(final ContinuedGame game, final Mover mover) {
			return unit(game, this.carriers[mover.ordinal()]);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 3) {
				this.carried.clear();
				for (final Mover mover : Mover.values()) {
					make(game, mover);
				}
			}
			else if (step == 5) {
				for (final Mover mover : Mover.values()) {
					((UnitGroup) game.global("carriers")).add(carrier(game, mover));
					for (final int handle : this.carried.get(mover.ordinal())) {
						((UnitGroup) game.global("carried")).add(unit(game, handle));
					}
				}
			}
			else if (step == CAST) {
				for (final Mover mover : Mover.values()) {
					set(game, mover, carrier(game, mover));
				}
			}
			else if (step == WALK) {
				for (final Mover mover : Mover.values()) {
					for (final int handle : this.carried.get(mover.ordinal())) {
						final CUnit unit = unit(game, handle);
						if ((unit != null) && !unit.isDead() && !unit.isHidden()) {
							unit.order(game.game, OrderIds.move, goal(unit, mover, handle));
						}
					}
				}
			}
		}

		private AbilityPointTarget goal(final CUnit unit, final Mover mover, final int handle) {
			final int place = this.carried.get(mover.ordinal()).indexOf(handle);
			final float coast = this.where.coast() * 32;
			if (unit.getMovementType() == PathingGrid.MovementType.FLOAT) {
				return new AbilityPointTarget(coast - 700, mover.y() + 166);
			}
			// Two cells free between any two of them.
			return this.where == Where.EDGE ? new AbilityPointTarget(4030, (mover.y() - 100) + (place * 128))
					: new AbilityPointTarget(2200 + ((place % 3) * 128), mover.y() + 40 + ((place / 3) * 128));
		}

		boolean isAtGoal(final CUnit unit, final Mover mover, final int handle) {
			final AbilityPointTarget goal = goal(unit, mover, handle);
			// A long way round a crowd near its goal is not walked, and none over the next ramp for one held up on this one.
			return unit.distance(goal.x, goal.y) < ((this.where == Where.CROWD) || (this.where == Where.RAMP) ? 384 : 200);
		}

		private void set(final ContinuedGame game, final Mover mover, final CUnit carrier) {
			final float y = mover.y();
			final List<Integer> units = this.carried.get(mover.ordinal());
			switch (mover) {
			case SHIP_ALL:
			case AIR_ALL:
				game.order(carrier, "Adro", OrderIds.unloadall, this.where.x, y, false);
				break;
			case SHIP_ONE:
			case AIR_ONE:
				for (final int unit : units.subList(0, 3)) {
					game.order(carrier, "Acar", OrderIds.unload, unit, false);
				}
				break;
			case SHIP_LOADS:
			case AIR_LOADS:
				for (int i = 0; i < units.size(); i++) {
					game.order(carrier, "Aloa", OrderIds.load, units.get(i), i > 0);
				}
				break;
			case SWIMMER:
			case HOVERER:
			case SAILOR:
				game.order(carrier, "AEbl", OrderIds.blink, this.where.x, y, false);
				break;
			default:
				break;
			}
		}
	}

	private static CUnit unit(final ContinuedGame game, final int handle) {
		final CWidget widget = game.game.getWidget(handle);
		return widget instanceof CUnit ? (CUnit) widget : null;
	}

	private static boolean stands(final ContinuedGame game, final CUnit unit) {
		return game.game.getPathingGrid().isPathable(unit.getX(), unit.getY(), unit.getMovementType(),
				unit.getUnitType().getCollisionSize());
	}

	private static boolean overlap(final ContinuedGame game, final CUnit one, final CUnit other) {
		final PathingGrid grid = game.game.getPathingGrid();
		final int cells = PathingGrid.getFootprintCells(one.getUnitType().getCollisionSize());
		return (Math.abs(grid.getFootprintCellX(one.getX(), cells) - grid.getFootprintCellX(other.getX(), cells)) < cells)
				&& (Math.abs(
						grid.getFootprintCellY(one.getY(), cells) - grid.getFootprintCellY(other.getY(), cells)) < cells);
	}

	static String play(final Where where, final Event event, final When when, final Whom whom)
			throws IOException {
		final Trip story = new Trip(where, event, when, whom);
		final ContinuedGame game = new ContinuedGame(story);
		final List<String> wrong = new ArrayList<>();
		game.playTo(4);
		final List<Integer> handles = new ArrayList<>();
		final List<Mover> movers = new ArrayList<>();
		for (final Mover mover : Mover.values()) {
			for (final int handle : story.carried.get(mover.ordinal())) {
				handles.add(handle);
				movers.add(mover);
			}
		}
		final float[] walkFrom = new float[handles.size()];
		final Map<Integer, Set<Integer>> told = new HashMap<>();
		int heard = 0;
		for (int step = 5; step <= END; step++) {
			if (step == (CAST + 1)) {
				for (final Mover mover : new Mover[] { Mover.SHIP_DIES, Mover.AIR_DIES }) {
					story.carrier(game, mover).kill(game.game);
				}
			}
			game.playTo(step);
			for (; heard < game.said.size(); heard++) {
				final String[] words = game.said.get(heard).substring(game.said.get(heard).indexOf(' ') + 1).split(" ");
				final Set<Integer> in = told.computeIfAbsent(Integer.parseInt(words[1]), key -> new TreeSet<>());
				if (!("in".equals(words[0]) ? in.add(Integer.parseInt(words[2])) : in.remove(Integer.parseInt(words[2])))) {
					wrong.add("step " + step + ": " + words[1] + " told twice " + words[0] + " " + words[2]);
				}
			}
			for (int i = 0; i < handles.size(); i++) {
				final CUnit unit = unit(game, handles.get(i));
				if ((unit == null) || unit.isRemovedFromGame()) {
					continue;
				}
				final String what = "step " + step + ": " + movers.get(i) + " " + i;
				ScriptPlacedUnitsTest.checkPlace(game, unit, what, wrong);
				if (unit.isDead()) {
					continue;
				}
				// A script's move is told to the triggers when the unit has its next turn.
				if ((step != when.step) && !unit.isHidden() && !told.getOrDefault(unit.getHandleId(), Set.of())
						.equals(ScriptPlacedUnitsTest.regionsAt(unit))) {
					wrong.add(what + " told to be in " + told.get(unit.getHandleId()) + ", is in "
							+ ScriptPlacedUnitsTest.regionsAt(unit));
				}
				final CUnit carrier = story.carrier(game, movers.get(i));
				if (unit.isLoaded() && ((carrier == null) || carrier.isDead() || !carrier.getCargoData().contains(unit))) {
					wrong.add(what + " is aboard of nothing");
				}
				if (!unit.isLoaded() && unit.isHidden() && (event != Event.REMOVED)) {
					wrong.add(what + " is hidden outside");
				}
				if (unit.isLoaded() || (step < WALK)) {
					continue;
				}
				if (step == WALK) {
					walkFrom[i] = (where == Where.CLIFF) && (unit.getX() < 1800) ? -1 : unit.getY();
					if (unit.isPaused()) {
						wrong.add(what + " is paused");
					}
					// With no free place within reach of the search a passenger stays where its carrier went.
					if (!stands(game, unit)
							&& ((where != Where.ISLET) || ((event != Event.REMOVED) && (event != Event.KILLED)))) {
						wrong.add(what + " stands on closed ground at " + unit.getX() + "," + unit.getY());
					}
					for (int j = 0; j < i; j++) {
						final CUnit other = unit(game, handles.get(j));
						if ((where != Where.ISLET) && (other != null) && !other.isDead() && !other.isHidden() && overlap(game, unit, other)) {
							wrong.add(what + " stands in " + j + " at " + unit.getX() + "," + unit.getY());
						}
					}
				}
				else if ((step == END) && (where != Where.ISLET) && (where != Where.EDGE) && (event != Event.GIVEN)
						&& ((where != Where.CLIFF) || (walkFrom[i] >= 0))
						&& !story.isAtGoal(unit, movers.get(i), handles.get(i))) {
					wrong.add(what + " did not walk on from y " + walkFrom[i] + " to " + unit.getX() + "," + unit.getY());
				}
			}
		}
		game.close();
		final Set<String> seen = new TreeSet<>();
		wrong.removeIf(line -> !seen.add(line.replaceAll("[0-9.]+", "")));
		return String.join("\n", wrong.subList(0, Math.min(30, wrong.size())));
	}

	@ParameterizedTest
	@EnumSource(Event.class)
	void nobodyIsLostOrStuck(final Event event) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Where where : Where.values()) {
			for (final When when : When.values()) {
				for (final Whom whom : Whom.values()) {
					if ((event == Event.NOTHING) && ((when != When.SETTING_OUT) || (whom != Whom.CARRIERS))) {
						continue;
					}
					// All passengers put on one point do not fit on an islet.
					if ((where == Where.ISLET) && (event == Event.PLACED) && (whom == Whom.CARRIED)) {
						continue;
					}
					final String said = play(where, event, when, whom);
					if (!said.isEmpty()) {
						wrong.append(where + " " + when + " " + whom + ": " + said + "\n");
					}
				}
			}
		}
		assertEquals("", wrong.toString());
	}

	@ParameterizedTest
	@EnumSource(Where.class)
	void goesOnTheSameAfterALoad(final Where where) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Event event : Event.values()) {
			final When when = When.values()[(where.ordinal() + event.ordinal()) % 3];
			for (final Whom whom : Whom.values()) {
				wrong.append(ContinuedGame.differences(new Trip(where, event, when, whom), when.step - 2, when.step + 34, 9,
						when.step + 110));
			}
		}
		assertEquals("", wrong.toString());
	}

	/** Walks queued behind the first one, given before and while the units are called aboard. */
	@ParameterizedTest
	@EnumSource(value = Mover.class, names = { "SHIP_LOADS", "AIR_LOADS" })
	void walksQueuedBeforeBoardingLoseNobody(final Mover mover) throws IOException {
		final Trip story = new Trip(Where.LAND, Event.NOTHING, When.ARRIVING, Whom.CARRIERS) {
			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if ((step == 12) || (step == 60)) {
					for (final int handle : this.carried.get(mover.ordinal())) {
						final CUnit unit = unit(game, handle);
						game.order(unit, "CAbilityMove", OrderIds.move, unit.getX() + 40, unit.getY(), true);
						game.order(unit, "CAbilityMove", OrderIds.move, 2500, unit.getY() + 100, true);
					}
				}
				else if (step == 230) {
					game.order(carrier(game, mover), "Adro", OrderIds.unloadall, 2000, mover.y(), false);
				}
			}
		};
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(229);
		final CUnit carrier = story.carrier(game, mover);
		assertEquals(3, carrier.getCargoData().getCargoCount());
		game.playTo(320);
		assertEquals(0, carrier.getCargoData().getCargoCount());
		for (final int handle : story.carried.get(mover.ordinal())) {
			final CUnit unit = unit(game, handle);
			assertEquals("false false true", unit.isHidden() + " " + unit.isLoaded() + " " + stands(game, unit));
		}
		game.close();
		assertEquals("", ContinuedGame.differences(story, 10, 250, 24, 320));
	}
}
