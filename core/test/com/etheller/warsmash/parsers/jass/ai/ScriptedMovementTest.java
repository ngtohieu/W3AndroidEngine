package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/** Units a map script moves itself: knockbacks, dashes and missiles made of units. */
class ScriptedMovementTest {
	private static final String FLYER = "set f = CreateUnit(Player(0), 'flyr', 3000, 3000, 0)\n"
			+ "call SetUnitPathing(f, false)\n";

	private static ScriptedMap map(final String tick, final String main) throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
				ComputerPlayersEnduranceTest.unit("walk", 420, 270, 31, 1, 90, 1.35f, false)
						+ ComputerPlayersEnduranceTest.unit("flyr", 420, 270, 31, 1, 90, 1.35f, true),
				"", "", "", new CPathingTextures(null));
		return new ScriptedMap(game, "globals\nunit u\nunit f\ntimer t\ninteger n = 0\nendglobals\n"
				+ "function Tick takes nothing returns nothing\nset n = n + 1\n" + tick + "endfunction\n"
				+ "function main takes nothing returns nothing\n" + main
				+ "set t = CreateTimer()\ncall TimerStart(t, 0.03, true, function Tick)\nendfunction\n");
	}

	private static CUnit unit(final ScriptedMap map, final String type) {
		for (final CUnit unit : map.game.getUnits()) {
			if (unit.getTypeId().toString().equals(type)) {
				return unit;
			}
		}
		throw new AssertionError("no " + type);
	}

	@Test
	void walkersPassUnderAFlyerWithItsPathingOff() throws Exception {
		final ScriptedMap map = map("", FLYER + "set u = CreateUnit(Player(0), 'walk', 2600, 3000, 0)\n"
				+ "if IssuePointOrder(u, \"move\", 3400, 3000) then\nendif\n");
		ComputerPlayerNativesTest.run(map.game, 2);
		float aside = 0;
		for (int i = 0; i < 100; i++) {
			map.game.update();
			aside = Math.max(aside, Math.abs(unit(map, "walk").getY() - 3000));
		}
		assertTrue(unit(map, "walk").getX() > 3300, "it arrives");
		assertEquals(0, aside, 16, "nothing is in its way on the ground");
	}

	@Test
	void aUnitCanBePutUnderAFlyerWithItsPathingOff() throws Exception {
		final ScriptedMap map = map("if n == 5 then\ncall SetUnitPosition(u, 3000, 3000)\nendif\n",
				FLYER + "set u = CreateUnit(Player(0), 'walk', 2600, 3000, 0)\n");
		ComputerPlayerNativesTest.run(map.game, 20);
		assertEquals(3000, unit(map, "walk").getX());
		assertEquals(3000, unit(map, "walk").getY());
	}

	@Test
	void aFlyerWithItsPathingOffStillFlies() throws Exception {
		final ScriptedMap map = map("if n == 30 then\ncall SetUnitPathing(f, true)\nendif\n", FLYER);
		ComputerPlayerNativesTest.run(map.game, 10);
		assertEquals(MovementType.FLY, unit(map, "flyr").getMovementType(), "it sees from the air");
		ComputerPlayerNativesTest.run(map.game, 30);
		assertEquals(MovementType.FLY, unit(map, "flyr").getMovementType());
	}

	@Test
	void aFlyerWithItsPathingOffStillFliesAfterASpellThatPassesUnits() throws Exception {
		final ScriptedMap map = map("", FLYER);
		ComputerPlayerNativesTest.run(map.game, 10);
		final CUnit flyer = unit(map, "flyr");
		flyer.setNoCollisionMovementType(true);
		ComputerPlayerNativesTest.run(map.game, 1);
		flyer.setNoCollisionMovementType(false);
		ComputerPlayerNativesTest.run(map.game, 1);
		assertEquals(MovementType.FLY, flyer.getMovementType());
	}

	@Test
	void aKnockbackLeavesTheOrderGoing() throws Exception {
		final ScriptedMap map = map("if n < 30 then\ncall SetUnitX(u, GetUnitX(u) - 20)\nendif\n",
				"set u = CreateUnit(Player(0), 'walk', 3000, 3000, 0)\n"
						+ "if IssuePointOrder(u, \"move\", 4000, 3000) then\nendif\n");
		ComputerPlayerNativesTest.run(map.game, 15);
		assertTrue(unit(map, "walk").getX() < 3000, "thrown back");
		ComputerPlayerNativesTest.run(map.game, 200);
		assertEquals(4000, unit(map, "walk").getX(), 16);
	}

	/** A pad of a map that throws whoever steps on it to another place, with a bend of the way just inside. */
	@Test
	@SuppressWarnings("unchecked")
	void aUnitThrownElsewhereByARegionAtABendOfItsWayIsThrownOnce() throws Exception {
		for (final boolean bend : new boolean[] { false, true }) {
			final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
					ComputerPlayersEnduranceTest.unit("walk", 420, 270, 31, 1, 90, 1.35f, false), "", "", "",
					new CPathingTextures(null));
			final ScriptedMap map = new ScriptedMap(game, "globals\nunit u\ninteger n = 0\nendglobals\n"
					+ "function Pad takes nothing returns nothing\nset n = n + 1\ncall SetUnitX(u, 5000)\n"
					+ "call SetUnitY(u, 5000)\nendfunction\nfunction main takes nothing returns nothing\n"
					+ "local trigger a = CreateTrigger()\nlocal region r = CreateRegion()\n"
					+ "call RegionAddRect(r, Rect(2896, 2800, 3096, 3200))\n"
					+ "call TriggerRegisterEnterRegion(a, r, null)\ncall TriggerAddAction(a, function Pad)\n"
					+ "set u = CreateUnit(Player(0), 'walk', 2600, 3000, 0)\n"
					+ "if IssuePointOrder(u, \"move\", 3400, 3000) then\nendif\nendfunction\n");
			ComputerPlayerNativesTest.run(game, 6);
			final CUnit walker = unit(map, "walk");
			if (bend) {
				((List<CPathPoint>) TestObjects.get(walker.getMoveBehavior(), "path")).add(0,
						new CPathPoint(2883, 3000));
			}
			for (int i = 0; (i < 60) && (map.integer("n") == 0); i++) {
				game.update();
			}
			assertEquals(1, map.integer("n"));
			assertEquals(5000, walker.getX(), 30, "bend: " + bend);
			assertEquals(5000, walker.getY(), 30, "bend: " + bend);
			ComputerPlayerNativesTest.run(game, 10);
			assertEquals(1, map.integer("n"), "bend: " + bend);
			assertTrue(walker.getY() < 5000, "it keeps its order");
		}
	}

	@Test
	void aHundredUnitsMovedEveryTimerTickStayWhereTheyWereSetAndInTheRightRegions() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(2,
				ComputerPlayersEnduranceTest.unit("walk", 420, 270, 31, 1, 90, 1.35f, false), "", "", "",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game, "globals\nunit array u\nreal array vx\nreal array vy\n"
				+ "integer inside = 0\ntimer t\nendglobals\n"
				+ "function Enter takes nothing returns nothing\nset inside = inside + 1\nendfunction\n"
				+ "function Leave takes nothing returns nothing\nset inside = inside - 1\nendfunction\n"
				+ "function Tick takes nothing returns nothing\nlocal integer i = 0\nloop\nexitwhen i == 100\n"
				+ "if GetUnitX(u[i]) < 300 or GetUnitX(u[i]) > 7800 then\nset vx[i] = 0 - vx[i]\nendif\n"
				+ "if GetUnitY(u[i]) < 300 or GetUnitY(u[i]) > 7800 then\nset vy[i] = 0 - vy[i]\nendif\n"
				+ "call SetUnitX(u[i], GetUnitX(u[i]) + vx[i])\ncall SetUnitY(u[i], GetUnitY(u[i]) + vy[i])\n"
				+ "set i = i + 1\nendloop\nendfunction\n"
				+ "function Stop takes nothing returns nothing\ncall PauseTimer(t)\nendfunction\n"
				+ "function main takes nothing returns nothing\nlocal integer i = 0\n"
				+ "local trigger a = CreateTrigger()\nlocal trigger b = CreateTrigger()\nlocal region r = CreateRegion()\n"
				+ "call RegionAddRect(r, Rect(3008, 3008, 5024, 5024))\n"
				+ "call TriggerRegisterEnterRegion(a, r, null)\ncall TriggerRegisterLeaveRegion(b, r, null)\n"
				+ "call TriggerAddAction(a, function Enter)\ncall TriggerAddAction(b, function Leave)\n"
				+ "loop\nexitwhen i == 100\nset u[i] = CreateUnit(Player(0), 'walk', 2500 + 9 * i, 2600, 0)\n"
				+ "set vx[i] = 14 * Cos(i * 0.7)\nset vy[i] = 14 * Sin(i * 0.7)\nset i = i + 1\nendloop\n"
				+ "set t = CreateTimer()\ncall TimerStart(t, 0.03, true, function Tick)\n"
				+ "call TimerStart(CreateTimer(), 20, false, function Stop)\nendfunction\n");
		ComputerPlayerNativesTest.run(game, 410);
		int inside = 0;
		for (final CUnit unit : game.getUnits()) {
			if (unit.getTypeId().toString().equals("walk")) {
				final float x = unit.getX();
				final float y = unit.getY();
				inside += (x >= 3008) && (x < 5056) && (y >= 3008) && (y < 5056) ? 1 : 0;
				final int[] found = { 0 };
				game.getWorldCollision().enumUnitsInRect(new Rectangle(x - 1, y - 1, 2, 2),
						other -> {
							found[0] += other == unit ? 1 : 0;
							return false;
						});
				assertEquals(1, found[0], "found where it stands");
			}
		}
		assertTrue(inside > 0);
		assertEquals(inside, map.integer("inside"));
	}
}
