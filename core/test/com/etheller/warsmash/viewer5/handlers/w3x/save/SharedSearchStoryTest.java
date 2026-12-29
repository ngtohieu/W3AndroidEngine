package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * The units of six players look for long ways to places others have taken, so that their searches wait for each other and
 * go on over several steps: in both script languages, saved at any step and replayed.
 */
class SharedSearchStoryTest {
	private static final int SEARCHING = 6;
	private static final int END = 240;
	private static final int WALL_CELLS = 24;

	private static final String SCRIPT = String.join("\n",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
			"native GetUnitX takes unit u returns real", "native GetUnitY takes unit u returns real",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing", "globals", "integer count = 0",
			"unit array who", "endglobals", "function ModuloInteger takes integer a, integer b returns integer",
			"return a - a / b * b", "endfunction", "function Next takes nothing returns nothing", "local integer i = 0",
			"local integer side = 0", "set count = count + 1", "loop", "exitwhen i > 35", "set side = ModuloInteger(i / 6 + count, 2)",
			"call IssuePointOrder(who[i], \"move\", 500 + 3000 * side, 700 + 500 * ModuloInteger(count, 3))",
			"set i = i + 5", "endloop", "call Say(R2S(GetUnitX(who[0])) + \" \" + R2S(GetUnitY(who[35])))", "endfunction",
			"function main takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i > 35",
			"set who[i] = CreateUnit(Player(i / 6), 'x001', 500 + 3000 * ModuloInteger(i / 6, 2) + 70 * (i - i / 6 * 6), 500 + 450 * (i / 6), 0)",
			"set i = i + 1", "endloop", "call TimerStart(CreateTimer(), 1.5, true, function Next)", "endfunction", "");

	private static final class Told extends SameScriptBothWays.Told {
		private final boolean played;

		/** @param played whether the players give orders; in a replay they come from there */
		Told(final boolean played) {
			super(SCRIPT);
			this.played = played;
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nweapsOn=0\nacquire=0\n";
		}

		/** Walls across the map, open at one end each, by turns at the top and at the bottom. */
		@Override
		OldSaveWorld.Ground ground() {
			return (cellX, cellY) -> {
				final int wall = cellX / WALL_CELLS;
				final boolean open = (wall & 1) == 0 ? cellY < 12 : cellY >= (OldSaveWorld.CELLS - 12);
				return (short) ((wall > 0) && ((cellX % WALL_CELLS) < 2) && !open ? 0xCA : 0x40);
			};
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (!this.played || (step < 20) || ((step % 35) != 20)) {
				return;
			}
			for (int player = 0; player < 2; player++) {
				for (int i = 0; i < SEARCHING; i++) {
					final CUnit unit = game.unit("x001", player, i);
					game.order(unit, "CAbilityMove", OrderIds.move, 2000, 2000 - (player * 900), false);
				}
			}
		}
	}

	private static int waiting(final ContinuedGame game) {
		int players = 0;
		for (final Object processor : (Object[]) TestObjects.get(game.game, "pathfindingProcessors")) {
			if ((processor != null) && ((Iterable<?>) TestObjects.get(processor, "moveQueue")).iterator().hasNext()) {
				players++;
			}
		}
		return players;
	}

	@Test
	void theSearchesWaitForEachOther() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Told(true));
		int steps = 0;
		int most = 0;
		for (int step = 1; step <= END; step++) {
			game.playTo(step);
			final int waiting = waiting(game);
			steps += waiting > 1 ? 1 : 0;
			most = Math.max(most, waiting);
		}
		assertEquals(6, most);
		assertTrue(steps > 60, steps + " steps with several players waiting");
		game.close();
	}

	@Test
	void bothLanguagesTellTheSameAndSoDoesASave() throws IOException {
		SameScriptBothWays.assertAlike(() -> new Told(true), END, 21, 32, 62, 95);
	}

	@Test
	void aSaveFromAnyStepGoesOnTheSameWay() throws IOException {
		assertEquals("", ContinuedGame.differences(new Told(true), 1, END - 20, 3, END));
	}

	@Test
	void theReplayGoesTheSameWay() throws IOException {
		ReplayedStory.assertGoesTheSameWay(new Told(true), new Told(false), END, 2 * SEARCHING * ((END + 14) / 35));
	}
}
