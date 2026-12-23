package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * A script bends the ground or changes its type under units that stand, walk and fly, a corpse and an item: the heights
 * scripts read follow at once, and nobody walks, stands or fights otherwise for it.
 */
class GroundShapedByScriptTest {
	private static final int END = 160;

	private enum Shape {
		NONE(""), CRATER("call TerrainDeformCrater(1000, 1000, 700, 120, 1500, true)"),
		RIPPLE("call TerrainDeformRipple(1000, 1000, 700, 90, 4000, 3, 1, 1, 0.2, false)"),
		WAVE("call TerrainDeformWave(400, 1000, 1, 0, 1500, 500, 500, 90, 200, 2)"),
		RANDOM("call TerrainDeformRandom(1000, 1000, 700, -40, 40, 4000, 200)"),
		STOPPED("call TerrainDeformStop(TerrainDeformCrater(1000, 1000, 700, 120, 9000, true), 1000)"),
		WEATHER("call EnableWeatherEffect(AddWeatherEffect(Rect(500, 500, 1500, 1500), 'RAhr'), true)"),
		TYPE("call SetTerrainType(1000, 1000, 'Ldrt', -1, 5, 1)"),
		TYPE_AND_BLIGHT("call SetTerrainType(1000, 1000, 'Ldrt', 0, 5, 1)\ncall SetBlight(Player(0), 1000, 1000, 500, true)"
				+ "\ncall SetTerrainType(1000, 1000, 'Lgrs', 0, 3, 0)");

		private final String line;

		Shape(final String line) {
			this.line = line;
		}
	}

	private static final class Shaped extends ContinuedGameTest.Scripted {
		Shaped(final Shape shape) {
			super("type weathereffect extends handle", "type texttag extends handle",
					"native AddWeatherEffect takes rect r, integer id returns weathereffect",
					"native EnableWeatherEffect takes weathereffect w, boolean b returns nothing",
					"native CreateTextTag takes nothing returns texttag",
					"native SetTextTagPos takes texttag t, real x, real y, real z returns nothing",
					"native BlzGetUnitZ takes unit u returns real",
					"native Location takes real x, real y returns location",
					"native GetLocationZ takes location l returns real",
					"native TerrainDeformRipple takes real x, real y, real r, real d, integer ms, integer count, real space, real time, real start, boolean limit returns terraindeformation",
					"native TerrainDeformRandom takes real x, real y, real r, real min, real max, integer ms, integer every returns terraindeformation",
					"native SetTerrainType takes real x, real y, integer t, integer v, integer area, integer shape returns nothing",
					"native SetBlight takes player p, real x, real y, real r, boolean add returns nothing",
					"native KillUnit takes unit u returns nothing",
					"native CreateItem takes integer id, real x, real y returns item", "globals", "unit stands = null",
					"unit flies = null", "unit walks = null", "unit corpse = null", "real standsZ = 0", "real fliesZ = 0",
					"real walksZ = 0", "real corpseZ = 0", "real stale = 0", "boolean tagsFirst = false",
					"texttag early = null", "texttag late = null", "endglobals",
					"function Read takes unit u returns real", "local real z = BlzGetUnitZ(u)",
					"call GetLocationZ(Location(1000, 1000))", "if z != BlzGetUnitZ(u) then", "set stale = stale + 1",
					"endif", "return z", "endfunction", "function Tags takes nothing returns nothing",
					"call SetTextTagPos(early, 1000, 1000, 0)", "call GetLocationZ(Location(1000, 1000))",
					"call SetTextTagPos(late, 1000, 1000, 0)", "endfunction",
					// What is read first in a step has to bring the ground up to it: the tags and the units by turns.
					"function Look takes nothing returns nothing", "set tagsFirst = not tagsFirst", "if tagsFirst then",
					"call Tags()", "endif",
					"set standsZ = Read(stands)", "set fliesZ = Read(flies)", "set walksZ = Read(walks)",
					"set corpseZ = Read(corpse)", "if not tagsFirst then", "call Tags()", "endif", "endfunction", "function Shape takes nothing returns nothing", shape.line,
					"endfunction", "function main takes nothing returns nothing",
					"set early = CreateTextTag()", "set late = CreateTextTag()",
					"call TimerStart(CreateTimer(), 0.05, true, function Look)",
					"set stands = CreateUnit(Player(0), 'x001', 1000, 1000, 0)",
					"set flies = CreateUnit(Player(0), 'x002', 1100, 1000, 0)",
					"set walks = CreateUnit(Player(0), 'x001', 300, 900, 0)",
					"set corpse = CreateUnit(Player(0), 'x001', 900, 1100, 0)", "call KillUnit(corpse)",
					"call CreateItem('i001', 1000, 1100)", "call TimerStart(CreateTimer(), 1, false, function Shape)",
					"endfunction");
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n[x002]\n" + OldSaveWorld.FIGHTER
					.replace("movetp=foot", "movetp=fly") + "\nacquire=0\nmoveHeight=240\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 15) {
				game.order((CUnit) game.global("walks"), "CAbilityMove", OrderIds.move, 1700, 1050, false);
			}
			else if (step == 40) {
				game.order((CUnit) game.global("flies"), "CAbilityMove", OrderIds.move, 400, 1300, false);
			}
		}
	}

	/** Where everybody was in every step. */
	private static List<String> places(final Shape shape) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shaped(shape));
		final List<String> places = new ArrayList<>();
		for (int step = 3; step <= END; step++) {
			game.playTo(step);
			final StringBuilder row = new StringBuilder("step " + step + ":");
			for (final CUnit unit : game.game.getUnits()) {
				row.append(" " + unit.getX() + "," + unit.getY() + "," + unit.getFacing() + "," + unit.getFlyHeight() + ","
						+ unit.getLife());
			}
			for (final CItem item : game.game.getItems()) {
				row.append(" item " + item.getX() + "," + item.getY());
			}
			places.add(row.toString());
		}
		game.close();
		return places;
	}

	@ParameterizedTest
	@EnumSource(Shape.class)
	void nobodyGoesAnotherWay(final Shape shape) throws IOException {
		assertEquals(places(Shape.NONE), places(shape));
	}

	@ParameterizedTest
	@EnumSource(Shape.class)
	void heightsFollowTheGroundInTheSameStep(final Shape shape) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shaped(shape));
		game.playTo(15);
		final double before = number(game, "standsZ");
		assertEquals(240, number(game, "fliesZ") - before, 1);
		double lowest = before;
		double highest = before;
		for (int step = 16; step <= END; step++) {
			game.playTo(step);
			lowest = Math.min(lowest, number(game, "standsZ"));
			highest = Math.max(highest, number(game, "standsZ"));
			assertEquals(((TextTag) game.global("late")).getPosition(), ((TextTag) game.global("early")).getPosition());
		}
		// A crater, a ripple, a wave and random ground move the unit's ground; a change of its type does not.
		if (shape.line.contains("Deform")) {
			assertNotEquals(highest, lowest, 1);
		}
		else {
			assertEquals(highest, lowest);
		}
		assertEquals(0, number(game, "stale"), "heights read before the ground was brought up to the step");
		game.close();
	}

	private static double number(final ContinuedGame game, final String name) {
		return game.game.getGlobalScope().getGlobal(name).visit(RealJassValueVisitor.getInstance());
	}

	@ParameterizedTest
	@EnumSource(Shape.class)
	void goesOnTheSameAfterALoad(final Shape shape) throws IOException {
		assertEquals("", ContinuedGame.differences(new Shaped(shape), 19, 100, 9, END));
	}
}
