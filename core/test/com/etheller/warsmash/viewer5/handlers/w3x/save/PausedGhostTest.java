package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** A unit whose invisibility ends while it is paused: the pause changes how it is drawn. */
class PausedGhostTest {
	@Test
	void anInvisibleGhostIsPausedAndLetGo() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "acquire=0");
			}

			@Override
			String script() {
				return String.join("\n", "native PauseUnit takes unit u, boolean b returns nothing",
						"native BlzPauseUnitEx takes unit u, boolean b returns nothing", "");
			}
		});
		game.playTo(2);
		final CUnit unit = game.place("x001", 0, 1000, 1000);
		game.playTo(4);
		unit.addStateModBuff(new StateModBuff(StateModBuffType.INVISIBLE, 1 | StateModBuff.INVISIBLE_UNLESS_PAUSED));
		unit.computeUnitState(game.game, StateModBuffType.INVISIBLE);
		for (final String pause : new String[] { "PauseUnit", "BlzPauseUnitEx" }) {
			assertTrue(isInvisible(unit), pause);
			game.call(pause, unit, true);
			assertTrue(unit.isPaused(), pause);
			assertFalse(isInvisible(unit), pause);
			game.call(pause, unit, false);
			assertFalse(unit.isPaused(), pause);
		}
	}

	private static boolean isInvisible(final CUnit unit) {
		return ((byte) TestObjects.get(TestObjects.get(unit, "visibility"), "invisLevels")) != 0;
	}
}
