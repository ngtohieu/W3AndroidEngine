package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilityCastOnEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A game saved while units cast without orders, with channels running, missiles in the air and pauses, goes on the same. */
class EventCastSavedTest {
	private static final class Casts extends BehaviorSpells {
		Casts() {
			super("AHfs", "AOsh", "AOhw");
		}

		@Override
		String units() {
			return super.units() + type("x0e1", "abilList=e001,e002,e003") + type("x0e2", "abilList=e004,e005,e006");
		}

		private static String passive(final String id, final String code, final String cast, final int chance,
				final String target, final float pause, final String more) {
			return "[" + id + "]\ncode=" + code + "\nlevels=1\nDataA1=" + cast + "\nDataB1=" + chance + "\nDataC1=" + target
					+ "\nCool1=" + pause + "\n" + more + "\n";
		}

		@Override
		String abilities() {
			return super.abilities() + "\n[AHtb]\ncode=AHtb\nlevels=1\nDataA1=20\nDur1=1\nHeroDur1=1\nRng1=600\n"
					+ "Missilespeed=200\nMissileHoming=1\nBuffID1=BPSE\ntargs1=ground,air,enemy,organic,mechanical\n"
					+ passive("e001", "Aoas", "AHfs", 100, "1", 3, "") + passive("e002", "Aoas", "AHtb", 50, "1", 0.5f, "")
					+ passive("e003", "Atds", "AOhw", 40, "", 1, "DataD1=1")
					+ passive("e004", "Aoas", "AOsh", 30, "1", 0, "DataD1=30")
					+ passive("e005", "Atds", "AHtb", 100, "1", 2, "DataD1=2")
					+ passive("e006", "Atds", "AHfs", 30, "1", 4, "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 3; i++) {
					game.place("x0e1", 0, 1000, 1000 + (i * 100));
					game.place("x0e2", 1, 1100, 1000 + (i * 100));
				}
			}
			if (step == 5) {
				for (int i = 0; i < 3; i++) {
					game.order(game.unit("x0e1", 0, i), "CAbilityAttack", OrderIds.attack,
							game.unit("x0e2", 1, i).getHandleId(), false);
					game.order(game.unit("x0e2", 1, i), "CAbilityAttack", OrderIds.attack,
							game.unit("x0e1", 0, i).getHandleId(), false);
				}
			}
		}
	}

	@Test
	void aGameSavedInTheMiddleOfSuchCastsGoesOnTheSame() throws IOException {
		assertEquals("", ContinuedGame.differences(new Casts(), 15, 160, 5, 260));
	}

	@Test
	void theUnitsOfThatGameDoCast() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Casts());
		int channels = 0;
		int missiles = 0;
		for (int step = 1; step <= 200; step++) {
			game.playTo(step);
			for (final CUnit unit : game.game.getUnits()) {
				for (final CAbilityCastOnEvent ability : unit.getEventCasts()) {
					final Object cast = TestObjects.get(ability, "cast");
					channels += (cast != null) && (boolean) TestObjects.get(cast, "channeling") ? 1 : 0;
				}
			}
			missiles += game.game.getProjectiles().isEmpty() ? 0 : 1;
		}
		game.close();
		assertTrue(channels > 20, "" + channels);
		assertTrue(missiles > 20, "" + missiles);
	}
}
