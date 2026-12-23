package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Units that spells, gates and transports put somewhere, on free and on closed ground, at the edge of the map and into
 * a crowd, while a script does something to them on the way or as they arrive: the place, the unit tree and the regions
 * the unit is told to be in agree, it can walk on from there, and a game saved around that moment goes on the same.
 */
class SpellPlacedUnitsTest {
	private static final int CAST = 8;
	private static final int MIDDLE = 14;
	private static final int WALK = 170;
	private static final int END = 270;
	private static final int REGIONS = 64;

	private enum Mover {
		BLINK, TOWN_PORTAL, MASS_TELEPORT, WAY_GATE, UNLOAD, UNLOAD_ONE, STAND_DOWN, RECALL, STAFF, CYCLONE, BURROW,
		DEVOUR, ROOT, BUILDING_DIES;

		private float y() {
			return 200 + (ordinal() * 272);
		}
	}

	private enum Where {
		FREE, TREE, EDGE, CROWD;

		private float x() {
			return this == EDGE ? 4080 : 2700;
		}
	}

	private enum Event {
		NOTHING(""), PLACED("call SetUnitPosition(u, 1700, GetUnitY(u))"),
		PLACED_BY_X("call SetUnitX(u, 1700)"), REMOVED("call RemoveUnit(u)"), KILLED("call KillUnit(u)"),
		PAUSED("call PauseUnit(u, true)"), GIVEN("call SetUnitOwner(u, Player(1), true)"),
		ORDERED("call IssuePointOrderById(u, " + OrderIds.move + ", 1700, GetUnitY(u))");

		private final String line;

		Event(final String line) {
			this.line = line;
		}
	}

	private enum When {
		CASTER_IN_THE_MIDDLE, MOVED_IN_THE_MIDDLE, ARRIVING, LEAVING
	}

	static final class Cast extends ContinuedGameTest.Scripted {
		private static final String QUIET = OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\nmanaN=900\nmana0=900\n";
		private static final String BUILDING = String.join("\n", "isbldg=1", "HP=1500", "defType=fort", "collision=72",
				"sight=900", "nsight=600", "targType=structure", "pathTex=own4", "race=human", "bldtm=6", "goldcost=10",
				"");
		private final Where where;
		private final When when;
		/** By their movers: the one that casts or carries, and those that are moved. */
		private final int[] casters = new int[Mover.values().length];
		final List<List<Integer>> moved = new ArrayList<>();

		Cast(final Where where, final Event event, final When when) {
			super("native GetTriggeringRegion takes nothing returns region", "native GetUnitY takes unit u returns real",
					"native SetUnitX takes unit u, real x returns nothing",
					"native SetUnitPosition takes unit u, real x, real y returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
					"native PauseUnit takes unit u, boolean b returns nothing",
					"native IsUnitInGroup takes unit u, group g returns boolean",
					"native GroupRemoveUnit takes group g, unit u returns nothing",
					"native IssuePointOrderById takes unit u, integer i, real x, real y returns boolean", "globals",
					"integer base = 0", "group casters = null", "group moved = null", "group paused = null",
					"boolean armed = false", "endglobals", "function Act takes unit u returns nothing",
					"call GroupAddUnit(paused, u)", event.line, "endfunction",
					"function Tell takes string what returns nothing",
					"call Say(what + \" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \""
							+ " + I2S((GetHandleId(GetTriggeringRegion()) - base) / 4))",
					"endfunction", "function Meet takes nothing returns nothing", "local unit u = GetTriggerUnit()",
					"if armed and IsUnitInGroup(u, moved) then", "call GroupRemoveUnit(moved, u)", "call Act(u)", "endif",
					"set u = null", "endfunction", "function In takes nothing returns nothing", "call Tell(\"in\")",
					when == When.ARRIVING ? "call Meet()" : "", "endfunction", "function Out takes nothing returns nothing",
					"call Tell(\"out\")", when == When.LEAVING ? "call Meet()" : "", "endfunction",
					"function Each takes nothing returns nothing", "call Act(GetEnumUnit())", "endfunction",
					"function Go takes nothing returns nothing",
					when == When.CASTER_IN_THE_MIDDLE ? "call ForGroup(casters, function Each)"
							: when == When.MOVED_IN_THE_MIDDLE ? "call ForGroup(moved, function Each)" : "",
					"endfunction", "function EachOn takes nothing returns nothing", "call PauseUnit(GetEnumUnit(), false)",
					"endfunction", "function GoOn takes nothing returns nothing",
					event == Event.PAUSED ? "call ForGroup(paused, function EachOn)" : "", "endfunction",
					"function Arm takes nothing returns nothing", "set armed = true", "endfunction",
					"function main takes nothing returns nothing", "local integer i = 0", "local region r",
					"local trigger a = CreateTrigger()", "local trigger b = CreateTrigger()", "set casters = CreateGroup()",
					"set moved = CreateGroup()", "set paused = CreateGroup()", "call TriggerAddAction(a, function In)",
					"call TriggerAddAction(b, function Out)", "loop", "exitwhen i == " + REGIONS, "set r = CreateRegion()",
					"if i == 0 then", "set base = GetHandleId(r)", "endif",
					"call RegionAddRect(r, Rect((i - (i / 8) * 8) * 512, (i / 8) * 512, (i - (i / 8) * 8) * 512 + 511,"
							+ " (i / 8) * 512 + 511))",
					"call TriggerRegisterEnterRegion(a, r, null)", "call TriggerRegisterLeaveRegion(b, r, null)",
					"set i = i + 1", "endloop", "call TimerStart(CreateTimer(), " + (MIDDLE * 0.05) + ", false, function Go)",
					"call TimerStart(CreateTimer(), 0.35, false, function Arm)",
					"call TimerStart(CreateTimer(), 7, false, function GoOn)", "endfunction");
			this.where = where;
			this.when = when;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		private static String caster(final String type, final String abilities) {
			return "[" + type + "]\n" + QUIET + "abilList=" + abilities + "\n";
		}

		@Override
		String units() {
			return "[x001]\n" + QUIET + caster("xc00", "AEbl") + caster("xc01", "AItp") + caster("xc02", "AHmt")
					+ caster("xc03", "") + caster("xc04", "Acar,Aloa,Adro").replace("movetp=foot", "movetp=fly")
					+ caster("xc07", "AIrt") + caster("xc08", "ANpr") + caster("xc09", "Acyc") + caster("xc10", "Abur")
					+ caster("xc1b", "Abur") + caster("xc11", "Adev,Advc") + "[xc12]\n" + QUIET.replace("collision=16", "")
					+ BUILDING + "abilList=Aroo\n[xc06]\n" + BUILDING + "abilList=Abun,Astd\n[x0h1]\n" + BUILDING + "type=townhall\n"
					+ "[x0g1]\n" + BUILDING + "abilList=Awrp\n";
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
					+ ability("AItp", "DataA1=3", "DataB1=0", "Area1=110", "Rng1=9000", "Cast1=0.6")
					+ ability("AHmt", "DataA1=3", "DataB1=0.6", "DataC1=1", "Area1=110", "Rng1=9000")
					+ ability("AIrt", "DataA1=3", "DataB1=1", "Area1=110", "Rng1=9000", "Cast1=0.2")
					+ ability("ANpr", "Rng1=9000", "Cast1=0.2")
					+ ability("Acyc", "Rng1=9000", "Dur1=2", "HeroDur1=2", "DataA1=1")
					+ ability("Abur", "DataA1=xc10", "UnitID1=xc1b", "Dur1=0.5", "HeroDur1=0.5")
					+ ability("Adev", "Rng1=200", "DataA1=5") + ability("Advc", "DataA1=1", "DataB1=5")
					+ ability("Aroo", "DataA1=1", "DataB1=1", "DataC1=0", "DataD1=0", "Dur1=0.5", "HeroDur1=0.5")
					+ ability("Acar", "DataA1=8", "Dur1=0.4", "Rng1=150") + ability("Aloa", "Rng1=250")
					+ ability("Adro", "Rng1=250") + ability("Abun", "DataA1=4", "Dur1=0.4", "Rng1=300")
					+ ability("Astd") + ability("Awrp", "DataA1=400", "DataB1=400", "Rng1=120");
		}

		private CUnit make(final ContinuedGame game, final String type, final float x, final float y) {
			final CUnit unit = game.place(type, 0, x, y);
			// Unlike a script this story makes its units without telling the regions.
			unit.setPoint(unit.getX(), unit.getY(), game.game.getWorldCollision(), game.game.getRegionManager());
			return unit;
		}

		private void make(final ContinuedGame game, final Mover mover) {
			final float from = 700;
			final float to = this.where.x();
			final float y = mover.y();
			final List<CUnit> units = new ArrayList<>();
			CUnit caster = null;
			switch (mover) {
			case BLINK:
				caster = make(game, "xc00", from, y);
				units.add(caster);
				break;
			case TOWN_PORTAL:
				caster = make(game, "xc01", from, y);
				units.add(caster);
				units.add(make(game, "x001", from + 64, y));
				game.place("x0h1", 0, to - (this.where == Where.EDGE ? 48 : 0), y);
				break;
			case MASS_TELEPORT:
				caster = make(game, "xc02", from, y);
				units.add(caster);
				units.add(make(game, "x001", from + 64, y));
				make(game, "x001", to, y);
				break;
			case WAY_GATE:
				caster = make(game, "xc03", from, y);
				units.add(caster);
				final CAbilityWayGate gate = game.place("x0g1", 15, from + 160, y)
						.getFirstAbilityOfType(CAbilityWayGate.class);
				gate.setDestination(new AbilityPointTarget(to, y));
				gate.setGateEnabled(true);
				break;
			case UNLOAD:
			case UNLOAD_ONE:
				caster = make(game, "xc04", mover == Mover.UNLOAD ? to - 300 : to, y);
				units.addAll(aboard(game, caster));
				break;
			case STAND_DOWN:
			case BUILDING_DIES:
				caster = game.place("xc06", 0, to - (this.where == Where.EDGE ? 48 : 0), y);
				units.addAll(aboard(game, caster));
				break;
			case RECALL:
				caster = make(game, "xc07", to, y);
				units.add(make(game, "x001", from, y));
				units.add(make(game, "x001", from + 64, y));
				break;
			case STAFF:
				caster = make(game, "xc08", from, y);
				units.add(make(game, "x001", from + 64, y));
				break;
			case CYCLONE:
				caster = make(game, "xc09", from, y);
				units.add(make(game, "x001", to, y));
				break;
			case BURROW:
				caster = make(game, "xc10", to, y);
				units.add(caster);
				break;
			case DEVOUR:
				caster = make(game, "xc11", to, y);
				units.add(make(game, "x001", to - 100, y));
				break;
			case ROOT:
				caster = make(game, "xc12", 2304, y);
				units.add(caster);
				break;
			default:
				throw new IllegalStateException();
			}
			this.casters[mover.ordinal()] = caster.getHandleId();
			final List<Integer> handles = new ArrayList<>();
			for (final CUnit unit : units) {
				handles.add(unit.getHandleId());
			}
			this.moved.add(handles);
			if (this.where == Where.CROWD) {
				for (int i = 0; i < 9; i++) {
					make(game, "x001", (to - 64) + ((i % 3) * 64), (y - 64) + ((i / 3) * 64));
				}
			}
		}

		private List<CUnit> aboard(final ContinuedGame game, final CUnit transport) {
			final List<CUnit> units = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				final CUnit unit = make(game, "x001", 700 + (i * 64), transport.getY());
				CAbilityLoad.loadUnit(game.game, transport, unit, false);
				units.add(unit);
			}
			return units;
		}

		CUnit caster(final ContinuedGame game, final Mover mover) {
			return unit(game, this.casters[mover.ordinal()]);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 3) {
				this.moved.clear();
				for (final Mover mover : Mover.values()) {
					make(game, mover);
				}
			}
			else if (step == 5) {
				for (final Mover mover : Mover.values()) {
					((UnitGroup) game.global("casters")).add(caster(game, mover));
					for (final int handle : this.moved.get(mover.ordinal())) {
						((UnitGroup) game.global("moved")).add(unit(game, handle));
					}
				}
			}
			else if (step == CAST) {
				for (final Mover mover : Mover.values()) {
					cast(game, mover, caster(game, mover));
				}
			}
			else if (step == 12) {
				if (this.where == Where.TREE) {
					for (final Mover mover : Mover.values()) {
						game.game.createDestructable(War3ID.fromString("xt01"), this.where.x(), mover.y(), 0, 1, 0);
					}
				}
			}
			else if (step == 20) {
				final CUnit cycloned = unit(game, this.moved.get(Mover.CYCLONE.ordinal()).get(0));
				if ((cycloned != null) && !cycloned.isDead()) {
					cycloned.order(game.game, OrderIds.move, new AbilityPointTarget(1900, cycloned.getY()));
				}
			}
			else if (step == 50) {
				for (final Mover mover : new Mover[] { Mover.BURROW, Mover.ROOT, Mover.DEVOUR, Mover.BUILDING_DIES }) {
					final CUnit unit = caster(game, mover);
					if ((unit == null) || unit.isDead() || unit.isRemovedFromGame() || (unit.getPlayerIndex() != 0)
							|| unit.isPaused()) {
						continue;
					}
					if (mover == Mover.BURROW) {
						game.order(unit, "Abur", OrderIds.unburrow, false);
					}
					else if (mover == Mover.ROOT) {
						game.order(unit, "Aroo", OrderIds.root, this.where == Where.EDGE ? 4032 : 2688, 32 * Math.round(mover.y() / 32),
								false);
					}
					else {
						unit.kill(game.game);
					}
				}
			}
			else if (step == WALK) {
				for (final Mover mover : Mover.values()) {
					for (final int handle : this.moved.get(mover.ordinal())) {
						final CUnit unit = unit(game, handle);
						if ((unit != null) && !unit.isDead() && !unit.isBuilding()) {
							unit.order(game.game, OrderIds.move, new AbilityPointTarget(unit.getX() - 200, unit.getY()));
						}
					}
				}
			}
		}

		private void cast(final ContinuedGame game, final Mover mover, final CUnit caster) {
			final float to = this.where.x();
			final float y = mover.y();
			final int target = this.moved.get(mover.ordinal()).get(0);
			switch (mover) {
			case BLINK:
				game.order(caster, "AEbl", OrderIds.blink, to, y, false);
				game.order(caster, "CAbilityMove", OrderIds.move, to - 200, y, true);
				break;
			case TOWN_PORTAL:
				game.order(caster, "AItp", OrderIds.itemtownportal, game.unit("x0h1", 0, 0).getHandleId(), false);
				game.order(caster, "CAbilityMove", OrderIds.move, to - 200, y, true);
				break;
			case MASS_TELEPORT:
				game.order(caster, "AHmt", OrderIds.massteleport, nearest(game, caster, to, y).getHandleId(), false);
				game.order(caster, "CAbilityMove", OrderIds.move, to - 200, y, true);
				break;
			case WAY_GATE:
				game.order(caster, "CAbilityMove", OrderIds.smart, game.unit("x0g1", 15, 0).getHandleId(), false);
				game.order(caster, "CAbilityMove", OrderIds.move, to - 200, y, true);
				break;
			case UNLOAD:
				game.order(caster, "Adro", OrderIds.unloadall, to, y, false);
				break;
			case UNLOAD_ONE:
				game.order(caster, "Acar", OrderIds.unload, target, false);
				break;
			case STAND_DOWN:
				game.order(caster, "Astd", OrderIds.standdown, false);
				break;
			case RECALL:
				game.order(caster, "AIrt", OrderIds.itemrecall, 700, y, false);
				break;
			case STAFF:
				game.order(caster, "ANpr", OrderIds.preservation, target, false);
				break;
			case CYCLONE:
				game.order(caster, "Acyc", OrderIds.cyclone, target, false);
				break;
			case BURROW:
				game.order(caster, "Abur", OrderIds.burrow, false);
				break;
			case DEVOUR:
				game.order(caster, "Adev", OrderIds.devour, target, false);
				break;
			case ROOT:
				game.order(caster, "Aroo", OrderIds.unroot, false);
				break;
			default:
				break;
			}
		}

		private static CUnit nearest(final ContinuedGame game, final CUnit than, final float x, final float y) {
			CUnit best = null;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if ((unit != than) && ((best == null) || (unit.distance(x, y) < best.distance(x, y)))) {
					best = unit;
				}
			}
			return best;
		}
	}

	/** The one that swallowed it was paused when the others were killed; a transport put elsewhere comes too late. */
	private static boolean isStillHeld(final Event event, final When when, final Mover mover) {
		return (when == When.CASTER_IN_THE_MIDDLE) && (((event == Event.PAUSED) && (mover == Mover.DEVOUR))
				|| (event.name().startsWith("PLACED") && (mover == Mover.UNLOAD)));
	}

	/** The unit, or null: once a removed one is forgotten its handle goes to something else. */
	private static CUnit unit(final ContinuedGame game, final int handle) {
		final CWidget widget = game.game.getWidget(handle);
		return widget instanceof CUnit ? (CUnit) widget : null;
	}

	private static String play(final Where where, final Event event, final When when) throws IOException {
		final Cast story = new Cast(where, event, when);
		final ContinuedGame game = new ContinuedGame(story);
		final List<String> wrong = new ArrayList<>();
		game.playTo(4);
		final List<Integer> handles = new ArrayList<>();
		final List<Mover> movers = new ArrayList<>();
		final List<Set<Integer>> told = new ArrayList<>();
		for (final Mover mover : Mover.values()) {
			for (final int handle : story.moved.get(mover.ordinal())) {
				handles.add(handle);
				movers.add(mover);
				told.add(new TreeSet<>());
			}
		}
		// An event that moves the unit again is told before the rest of the outer move, which is not what this is about.
		final boolean movedByItsOwnRegionEvent = (event != Event.NOTHING)
				&& ((when == When.ARRIVING) || (when == When.LEAVING));
		final int[] late = new int[handles.size()];
		final float[] walkFrom = new float[handles.size()];
		int read = 0;
		for (int step = 5; step <= END; step++) {
			game.playTo(step);
			for (; read < game.said.size(); read++) {
				final String[] words = game.said.get(read).split(" ");
				final int at = words[1].equals("event") ? -1 : handles.indexOf(Integer.parseInt(words[2]));
				if ((at >= 0) && !movedByItsOwnRegionEvent && (words[1].equals("in") ? !told.get(at).add(Integer.parseInt(words[3]))
						: !told.get(at).remove(Integer.parseInt(words[3])))) {
					wrong.add("step " + step + ": " + movers.get(at) + " told twice " + game.said.get(read));
				}
			}
			for (int i = 0; i < handles.size(); i++) {
				final CUnit unit = unit(game, handles.get(i));
				if ((unit == null) || unit.isRemovedFromGame()) {
					continue;
				}
				final String what = "step " + step + ": " + movers.get(i) + " " + i;
				ScriptPlacedUnitsTest.checkPlace(game, unit, what, wrong);
				// A script's move is told to the triggers when the unit has its next turn.
				late[i] = told.get(i).equals(ScriptPlacedUnitsTest.regionsAt(unit)) ? 0 : late[i] + 1;
				if ((late[i] > 1) && !movedByItsOwnRegionEvent) {
					wrong.add(what + " told to be in " + told.get(i) + ", is in " + ScriptPlacedUnitsTest.regionsAt(unit));
				}
				if ((step < WALK) || unit.isDead() || unit.isLoaded() || isStillHeld(event, when, movers.get(i))) {
					continue;
				}
				if (step == WALK) {
					walkFrom[i] = unit.getX();
					if (unit.isHidden() || unit.isPaused()) {
						wrong.add(what + " hidden " + unit.isHidden() + ", paused " + unit.isPaused());
					}
					final PathingGrid grid = game.game.getPathingGrid();
					// A tree that comes up under a unit does not move it.
					final boolean stands = (movers.get(i) == Mover.UNLOAD_ONE) || (movers.get(i) == Mover.BURROW)
							|| (movers.get(i) == Mover.WAY_GATE)
							|| ((event != Event.NOTHING) && (where == Where.TREE));
					if (!unit.isBuilding() && !stands && !grid.isPathable(unit.getX(), unit.getY(), unit.getMovementType(),
							unit.getUnitType().getCollisionSize())) {
						wrong.add(what + " stands on closed ground at " + unit.getX() + "," + unit.getY());
					}
				}
				else if ((step == END) && !game.game.getPlayer(unit.getPlayerIndex()).getFogOfWar().isVisible(
						game.game, game.game.getPathingGrid(), unit.getX(), unit.getY())) {
					wrong.add(what + " does not see its own place");
				}
				else if ((step == END) && (event != Event.GIVEN) && !unit.isBuilding() && (walkFrom[i] - unit.getX() < 60)) {
					wrong.add(what + " did not walk on from " + walkFrom[i] + " to " + unit.getX());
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
	void placeTreeAndRegionsAgree(final Event event) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Where where : Where.values()) {
			for (final When when : When.values()) {
				final String said = play(where, event, when);
				if (!said.isEmpty()) {
					wrong.append(where).append(' ').append(when).append(": ").append(said).append('\n');
				}
			}
		}
		assertEquals("", wrong.toString());
	}

	@ParameterizedTest
	@EnumSource(Event.class)
	void goesOnTheSameAfterALoad(final Event event) throws IOException {
		for (final Where where : new Where[] { Where.TREE, Where.CROWD }) {
			for (final When when : new When[] { When.MOVED_IN_THE_MIDDLE, When.ARRIVING }) {
				assertEquals("", ContinuedGame.differences(new Cast(where, event, when), CAST + 1, 63, 9, 110),
						where + " " + when);
			}
		}
	}

	@Test
	void everySpellTakesItsUnitsThere() throws IOException {
		final Cast story = new Cast(Where.FREE, Event.NOTHING, When.ARRIVING);
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(WALK);
		for (final Mover mover : Mover.values()) {
			final CUnit unit = unit(game, story.moved.get(mover.ordinal()).get(0));
			if (mover.ordinal() <= Mover.WAY_GATE.ordinal()) {
				// These cast themselves and have a walk back to there queued behind the spell.
				assertEquals(2500, unit.getX(), 20, mover.toString());
			}
			else {
				// A cycloned unit walks where it was sent while it was up.
				assertEquals(mover == Mover.CYCLONE ? 1914 : 2650, unit.getX(), 60, mover.toString());
			}
			// The staff sends to the first of the halls, the one of the town portal.
			assertEquals((mover == Mover.STAFF ? Mover.TOWN_PORTAL : mover).y(), unit.getY(), 130, mover.toString());
		}
		game.close();
	}
}
