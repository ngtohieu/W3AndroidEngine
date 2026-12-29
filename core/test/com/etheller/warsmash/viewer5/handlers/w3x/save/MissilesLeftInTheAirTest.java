package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileBounce;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileSplash;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Missiles in the air while the game ends, is saved or makes something else of the unit they fly to. */
class MissilesLeftInTheAirTest {
	private static final String[] ATTACKERS = { "x0a4", "x0a5", "x0a6", "x0a7", "x0a8" };
	private static final String[] FORMS = { "x0c1", "x0g1", "x0g2", "x0g3" };

	private static class Shot extends AttackInItsEventsTest.Fight {
		private final String attacker;
		private final String form;
		private final int changeStep;

		private Shot(final String attacker, final String form, final int changeStep) {
			this.attacker = attacker;
			this.form = form;
			this.changeStep = changeStep;
		}

		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\nregenHP=0\nHP=300\n";
			return super.units() + String.join("\n", "\n[x0g0]", man, "[x0g1]", man, "isbldg=1", "[x0g2]",
					man.replace("movetp=foot", "movetp=fly"), "targType=air", "moveHeight=200", "[x0g3]", man, "defType=divine");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place(this.attacker, 0, 1000, 1000);
				for (int i = 0; i < 3; i++) {
					game.place("x0g0", 1, 1500, 1000 + (i * 70));
				}
			}
			if (step == 3) {
				game.order(game.unit(this.attacker, 0, 0), "CAbilityAttack", OrderIds.attack,
						game.unit("x0g0", 1, 0).getHandleId(), false);
			}
			// one attack only
			if (step == 15) {
				game.unit(this.attacker, 0, 0).setPaused(true, game.game);
			}
			if (step == this.changeStep) {
				game.unit("x0g0", 1, 0).setTypeId(game.game, War3ID.fromString(this.form), true);
			}
		}
	}

	@Test
	void whateverTheTargetIsMadeOfTheMissileLandsAndASavedGameGoesOnTheSame() throws IOException {
		final StringBuilder report = new StringBuilder();
		for (final String attacker : ATTACKERS) {
			for (final String form : FORMS) {
				for (int step = 14; step <= 20; step += 3) {
					final Shot shot = new Shot(attacker, form, step);
					final ContinuedGame game = new ContinuedGame(shot);
					game.playTo(step);
					final String name = attacker + " " + form + " " + step;
					assertFalse(game.game.getProjectiles().isEmpty(), name + ": no missile in the air");
					final CUnit target = game.unit("x0g0", 1, 0);
					game.playTo(90);
					assertTrue(game.game.getProjectiles().isEmpty(), name + ": still in the air");
					assertEquals(form, target.getTypeId().toString());
					report.append(ContinuedGame.differences(shot, step - 1, step + 7, 2, 90));
				}
			}
		}
		assertEquals("", report.toString());
	}

	@Test
	void aGameThatEndsWithMissilesInTheAirIsNotKept() throws Exception {
		for (final Class<?> attack : new Class<?>[] { CUnitAttackMissileSplash.class, CUnitAttackMissileBounce.class }) {
			final ContinuedGame game = new ContinuedGame(
					new Shot(attack == CUnitAttackMissileSplash.class ? "x0a8" : "x0a7", "x0c1", -1));
			attack.getMethod("releaseStaticReferences").invoke(null);
			game.playTo(20);
			Object left = null;
			for (int step = 21; (step < 60) && (left == null); step++) {
				game.playTo(step);
				left = simulationIn(attack);
			}
			assertNotNull(left);
			attack.getMethod("releaseStaticReferences").invoke(null);
			assertNull(simulationIn(attack));
		}
	}

	private static Object simulationIn(final Class<?> attack) throws ReflectiveOperationException {
		final Field instance = attack.getDeclaredClasses()[0].getDeclaredField("INSTANCE");
		instance.setAccessible(true);
		return TestObjects.get(instance.get(null), "simulation");
	}
}
