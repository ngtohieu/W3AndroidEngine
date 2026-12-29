package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * The ground closes under units that stand, walk, fight and cast, and opens again: an order takes every one of them off
 * it, the ground is what it was before, and a game saved in the middle goes on the same.
 */
class GroundChangedUnderUnitsTest {
	private static final int CLOSED = 14;
	private static final int ORDERED = 60;
	private static final int OPEN = 160;
	private static final int END = 260;
	private static final int CELLS = 128;

	private enum Kind {
		IDLE("x001", 0), MOVE("x001", 107), PATROL("x001", 74), HOLD("x001", 0), ATTACK("x001", 0), CHASE("x001", 91),
		CAST("x003", 0), PAUSED("x001", 0), FLYER("x0f1", 107), AMPHIBIOUS("x0a1", 107), NO_PATHING("x001", 107),
		ATTACK_MOVE("x001", 91), LARGE("x0g1", 107), DEAD("x001", 0);

		private final String type;
		/** How far it has come when the ground closes. */
		private final float walked;

		Kind(final String type, final float walked) {
			this.type = type;
			this.walked = walked;
		}

		float x() {
			return 500 + ((ordinal() % 3) * 1200);
		}

		float y() {
			return 500 + ((ordinal() / 3) * 700);
		}
	}

	/** A building a script makes goes beside the units on its place, but not beside a hidden one. */
	private static final String OVER_UNITS = "call ShowUnit(u, false)\nset b[n] = CreateUnit(Player(15), 'x0b1', x, y, 0)"
			+ "\ncall ShowUnit(u, true)";

	private enum Change {
		TREE_MADE(null, "set d[n] = CreateDestructable('xt01', x, y, 0, 1, 0)", "call RemoveDestructable(d[n])"),
		TREE_MADE_AND_KILLED(null, "set d[n] = CreateDestructable('xt01', x, y, 0, 1, 0)", "call KillDestructable(d[n])"),
		TREE_COMES_BACK(Standing.TREES, "call DestructableRestoreLife(t, 50, true)", "call SetDestructableLife(t, 0)"),
		TREE_COMES_BACK_AND_IS_REMOVED(Standing.TREES, "call DestructableRestoreLife(t, 50, true)",
				"call RemoveDestructable(t)"),
		TREE_COMES_BACK_AHEAD(Standing.TREES_AHEAD, "call DestructableRestoreLife(t, 50, true)",
				"call KillDestructable(t)"),
		GATE(Standing.TREES,
				"call DestructableRestoreLife(t, 50, false)\ncall SetDestructableInvulnerable(t, true)",
				"call KillDestructable(t)"),
		BRIDGE(Standing.BRIDGES, "call KillDestructable(t)", "call DestructableRestoreLife(t, 50, false)"),
		BUILDING(null, OVER_UNITS, "call KillUnit(b[n])"),
		BUILDING_REMOVED(null, OVER_UNITS, "call RemoveUnit(b[n])"),
		TERRAIN(null, "call Square(x, y, false)", "call Square(px[n], py[n], true)");

		/** What stands where the units are when the ground closes; null when the script makes it there and then. */
		private final Standing standing;
		private final String closed;
		private final String opened;

		Change(final Standing standing, final String closed, final String opened) {
			this.standing = standing;
			this.closed = closed;
			this.opened = opened;
		}

		private String ofUnits(final String lines) {
			return this.standing == null ? lines : "";
		}

		private String ofStanding(final String lines) {
			return this.standing == null ? "" : lines;
		}
	}

	private enum Standing {
		/** Dead ones. */
		TREES,
		/** Dead ones, a little farther on the way of those that walk. */
		TREES_AHEAD,
		/** They close the ground when they die. */
		BRIDGES;
	}

	private static final class Ground extends ContinuedGameTest.Scripted {
		private static final War3ID TREE = War3ID.fromString("xt01");
		private static final War3ID BRIDGE = War3ID.fromString("xt02");
		private static final String QUIET = OldSaveWorld.FIGHTER + "\nacquire=0\n";

		private final int[] handles = new int[Kind.values().length];
		private final Change change;

		Ground(final Change change) {
			super("type destructable extends widget",
					"native SetTerrainPathable takes real x, real y, pathingtype t, boolean flag returns nothing",
					"native ConvertPathingType takes integer i returns pathingtype",
					"native CreateDestructable takes integer id, real x, real y, real f, real s, integer v returns destructable",
					"native KillDestructable takes destructable d returns nothing",
					"native RemoveDestructable takes destructable d returns nothing",
					"native DestructableRestoreLife takes destructable d, real life, boolean birth returns nothing",
					"native SetDestructableLife takes destructable d, real l returns nothing",
					"native SetDestructableInvulnerable takes destructable d, boolean b returns nothing",
					"native EnumDestructablesInRect takes rect r, boolexpr f, code a returns nothing",
					"native GetEnumDestructable takes nothing returns destructable",
					"native GetUnitY takes unit u returns real",
					"native ShowUnit takes unit u, boolean show returns nothing", //
					"globals", "destructable array d", "unit array b", "integer n = 0", "group g = null", "real array px",
					"real array py", "endglobals", "function Square takes real x, real y, boolean flag returns nothing",
					"local integer i = 0", "loop", "exitwhen i == 16",
					"call SetTerrainPathable(x - 48 + (i - (i / 4) * 4) * 32, y - 48 + (i / 4) * 32, ConvertPathingType(1), flag)",
					"set i = i + 1", "endloop", "endfunction", "function Each takes nothing returns nothing",
					"local unit u = GetEnumUnit()", "local real x = GetUnitX(u)", "local real y = GetUnitY(u)",
					"set px[n] = x", "set py[n] = y", change.ofUnits(change.closed), "set n = n + 1", "set u = null",
					"endfunction", "function CloseStanding takes nothing returns nothing",
					"local destructable t = GetEnumDestructable()", change.ofStanding(change.closed), "endfunction",
					"function OpenStanding takes nothing returns nothing",
					"local destructable t = GetEnumDestructable()", change.ofStanding(change.opened), "endfunction",
					"function Close takes nothing returns nothing", "call ForGroup(g, function Each)",
					"call EnumDestructablesInRect(Rect(0, 0, 4096, 4096), null, function CloseStanding)", "endfunction", "function Open takes nothing returns nothing",
					"call EnumDestructablesInRect(Rect(0, 0, 4096, 4096), null, function OpenStanding)", "loop", "exitwhen n == 0",
					"set n = n - 1", change.ofUnits(change.opened), "endloop", "endfunction", "function main takes nothing returns nothing",
					"set g = CreateGroup()", "call TimerStart(CreateTimer(), " + (CLOSED * 0.05) + ", false, function Close)",
					"call TimerStart(CreateTimer(), " + (OPEN * 0.05) + ", false, function Open)", "endfunction");
			this.change = change;
		}

		@Override
		String script() {
			return super.script().replaceFirst("type fogstate", "type pathingtype extends handle\ntype fogstate");
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]\n" + QUIET,
					"[x003]\n" + QUIET + "manaN=900\nmana0=900\nabilList=AHbz", "[x005]\n" + QUIET + "weapsOn=0",
					"[x0f1]\n" + QUIET.replace("movetp=foot", "movetp=fly") + "moveHeight=200",
					"[x0a1]\n" + QUIET.replace("movetp=foot", "movetp=amph"),
					"[x0g1]\n" + QUIET.replace("collision=16", "collision=48"), "[x0b1]", "isbldg=1", "HP=1500",
					"defType=fort", "collision=72", "sight=900", "nsight=600", "targType=structure", "pathTex=own4",
					"race=human", "");
		}

		@Override
		String abilities() {
			return String.join("\n", "[AHbz]", "code=AHbz", "levels=1", "Rng1=900", "Cast1=1", "Area1=200",
					"Cost1=10", "Cool1=3", "DataA1=8", "DataB1=1", "DataC1=3", "DataD1=0.5", "DataE1=0.5", "DataF1=100",
					"targs1=ground,enemy", "");
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n[xt02]\nHP=50\ntargType=bridge\npathTexDeath=own4\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			if (this.change.standing == null) {
				return;
			}
			final PathingGrid grid = game.game.getPathingGrid();
			for (final Kind kind : Kind.values()) {
				final float x = kind.x() + kind.walked + (this.change.standing == Standing.TREES_AHEAD ? 200 : 0);
				final RemovablePathingMapInstance pathing = grid.createRemovablePathingOverlayTexture(x, kind.y(), 0,
						OldSaveWorld.footprint(4));
				if (this.change.standing == Standing.BRIDGES) {
					game.game.internalCreateDestructable(BRIDGE, x, kind.y(), null, pathing);
				}
				else {
					pathing.add();
					game.game.internalCreateDestructable(TREE, x, kind.y(), pathing, null).setLife(game.game, 0);
				}
			}
		}

		CUnit of(final ContinuedGame game, final Kind kind) {
			return (CUnit) game.game.getWidget(this.handles[kind.ordinal()]);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 3) {
				for (final Kind kind : Kind.values()) {
					this.handles[kind.ordinal()] = game.place(kind.type, 0, kind.x(), kind.y()).getHandleId();
				}
				game.place("x005", 1, Kind.ATTACK.x() + 70, Kind.ATTACK.y());
				game.place("x005", 1, Kind.CHASE.x() + 600, Kind.CHASE.y() + 30);
			}
			else if (step == 5) {
				for (final Kind kind : Kind.values()) {
					((UnitGroup) game.global("g")).add(of(game, kind));
					order(game, kind, of(game, kind), kind.x(), kind.y());
				}
			}
			else if (step == ORDERED) {
				for (final Kind kind : Kind.values()) {
					if (isOrdered(kind)) {
						game.order(of(game, kind), "CAbilityMove", OrderIds.move, kind.x(), kind.y() + 250, false);
					}
				}
			}
		}

		private void order(final ContinuedGame game, final Kind kind, final CUnit unit, final float x, final float y) {
			switch (kind) {
			case NO_PATHING:
				unit.setPathingDisabled(true);
				game.order(unit, "CAbilityMove", OrderIds.move, x + 900, y + 60, false);
				break;
			case MOVE:
			case FLYER:
			case AMPHIBIOUS:
			case LARGE:
				game.order(unit, "CAbilityMove", OrderIds.move, x + 900, y + 60, false);
				break;
			case ATTACK_MOVE:
				game.order(unit, "CAbilityAttack", OrderIds.attack, x + 900, y + 60, false);
				break;
			case PATROL:
				game.order(unit, "CAbilityMove", OrderIds.patrol, x + 300, y + 60, false);
				break;
			case HOLD:
				game.order(unit, "CAbilityMove", OrderIds.holdposition, false);
				break;
			case ATTACK:
				game.order(unit, "CAbilityAttack", OrderIds.attack, game.unit("x005", 1, 0).getHandleId(), false);
				break;
			case CHASE:
				game.order(unit, "CAbilityAttack", OrderIds.attack, game.unit("x005", 1, 1).getHandleId(), false);
				break;
			case CAST:
				game.order(unit, "AHbz", OrderIds.blizzard, x + 300, y, false);
				break;
			case PAUSED:
				unit.setPaused(true, game.game);
				break;
			case DEAD:
				unit.kill(game.game);
				break;
			default:
				break;
			}
		}
	}

	private static boolean isOrdered(final Kind kind) {
		return (kind != Kind.PAUSED) && (kind != Kind.DEAD);
	}

	private static boolean[] open(final PathingGrid grid) {
		final boolean[] open = new boolean[CELLS * CELLS];
		for (int i = 0; i < open.length; i++) {
			open[i] = grid.isPathable(((i % CELLS) * 32) + 16, ((i / CELLS) * 32) + 16, MovementType.FOOT);
		}
		return open;
	}

	@ParameterizedTest
	@EnumSource(Change.class)
	void anOrderTakesUnitsOffClosedGround(final Change change) throws IOException {
		final Ground story = new Ground(change);
		final ContinuedGame game = new ContinuedGame(story);
		final PathingGrid grid = game.game.getPathingGrid();
		game.playTo(CLOSED - 2);
		final boolean[] before = open(grid);
		game.playTo(CLOSED + 1);
		final List<String> stuck = new ArrayList<>();
		if (change != Change.TREE_COMES_BACK_AHEAD) {
			assertTrue(!grid.isPathable(Kind.IDLE.x(), Kind.IDLE.y(), MovementType.FOOT), "the ground is closed");
		}
		game.playTo(OPEN - 1);
		for (final Kind kind : Kind.values()) {
			final CUnit unit = story.of(game, kind);
			if (isOrdered(kind) && !grid.isPathable(unit.getX(), unit.getY(), unit.getMovementType(),
					unit.getUnitType().getCollisionSize())) {
				stuck.add(kind + " at " + unit.getX() + "," + unit.getY());
			}
			if (isOrdered(kind) && (Math.abs(unit.getY() - (kind.y() + 250)) > 40)) {
				stuck.add(kind + " did not get to its place, " + unit.getX() + "," + unit.getY());
			}
		}
		assertEquals(List.of(), stuck);
		game.playTo(END);
		assertArrayEquals(before, open(grid));
		game.close();
	}

	@ParameterizedTest
	@EnumSource(Change.class)
	void goesOnTheSameAfterALoad(final Change change) throws IOException {
		assertEquals("", ContinuedGame.differences(new Ground(change), CLOSED - 1, OPEN + 7, 14, END));
	}
}
