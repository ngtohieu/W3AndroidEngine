package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Units a script put on ground they cannot walk on, or onto each other, when it pauses or orders them. */
class ClosedGroundTest {
	private static final float CLOSED = 1504;

	private static ContinuedGame world(final int width) throws IOException {
		final ContinuedGame world = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "acquire=0");
			}

			@Override
			String script() {
				return String.join("\n", "native PauseUnit takes unit u, boolean b returns nothing",
						"native SetUnitX takes unit u, real x returns nothing",
						"native SetUnitY takes unit u, real y returns nothing",
						"native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean",
						"native IssueImmediateOrderById takes unit u, integer id returns boolean", "");
			}
		});
		world.playTo(2);
		for (float x = (CLOSED - (width / 2)) + 16; x < (CLOSED + (width / 2)); x += 32) {
			for (float y = (CLOSED - (width / 2)) + 16; y < (CLOSED + (width / 2)); y += 32) {
				world.game.getPathingGrid().setTerrainFlag(x, y, PathingFlags.UNWALKABLE, true);
			}
		}
		return world;
	}

	private static CUnit put(final ContinuedGame game, final float x, final float y) {
		final CUnit unit = game.place("x001", 0, 800, 800);
		game.call("SetUnitX", unit, x);
		game.call("SetUnitY", unit, y);
		return unit;
	}

	private static String place(final CUnit unit) {
		return unit.getX() + "," + unit.getY();
	}

	/** An actor of a scene on closed ground of this width round it, and how far aside the call puts it. */
	private static String aside(final int width, final String call) throws IOException {
		final ContinuedGame game = world(width);
		final CUnit unit = put(game, CLOSED, CLOSED);
		game.playTo(20);
		assertEquals(CLOSED + "," + CLOSED, place(unit), "without an order it stays");
		if (call.equals("PauseUnit")) {
			game.call(call, unit, true);
		}
		else if (call.equals("stop") || call.equals("hold")) {
			game.call("IssueImmediateOrderById", unit, call.equals("stop") ? OrderIds.stop : OrderIds.holdposition);
		}
		else {
			game.call("IssuePointOrderById", unit, call.equals("move") ? OrderIds.move : OrderIds.smart, 2400f,
					CLOSED);
		}
		final String aside = Math.abs(unit.getX() - CLOSED) + "," + Math.abs(unit.getY() - CLOSED);
		final String there = place(unit);
		game.playTo(30);
		if (width == 640) {
			assertEquals(0, unit.getCurrentOrderId() == OrderIds.move ? 1 : 0, "the walk is given up");
			assertEquals(there, place(unit));
		}
		game.playTo(200);
		if ((width != 640) && (call.equals("move") || call.equals("smart"))) {
			assertEquals(2400, unit.getX(), 40, "it walks from there");
		}
		else {
			assertEquals(there, place(unit));
		}
		game.close();
		return aside;
	}

	/** Measured on 1.29: at once to a free place at most 128 away, or not at all. */
	@Test
	void aUnitOnClosedGroundGoesToAFreePlaceNearWithItsNextOrder() throws IOException {
		for (final String call : new String[] { "PauseUnit", "stop", "hold", "move", "smart" }) {
			assertEquals("80.0,112.0", aside(192, call), call);
			assertEquals("0.0,0.0", aside(640, call), call);
		}
	}

	@Test
	void aUnitOverAnotherOnOpenGroundStillGoesBesideIt() throws IOException {
		final ContinuedGame game = world(0);
		final CUnit under = put(game, 1000, 1000);
		final CUnit over = put(game, 1000, 1000);
		game.call("PauseUnit", over, true);
		assertEquals("1000.0,1000.0", place(under));
		assertTrue(Math.hypot(over.getX() - 1000, over.getY() - 1000) >= 31, place(over));
	}
}
