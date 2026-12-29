package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The buff Spell Steal takes flies to its receiver with the speed the ability's data give. */
class StolenBuffFlightTest {
	private static final int ORDER = 5;
	private static final int GAP = 500;
	private static final int MANA_LEFT = 25;

	private static class Theft extends ContinuedGame.Story {
		private final int speed;

		private Theft(final int speed) {
			this.speed = speed;
		}

		@Override
		String units() {
			final String unit = "\nHP=500\nmovetp=foot\nspd=0\ncollision=16\ntargType=ground\nsight=1800\nnsight=1800"
					+ "\nrace=human\ncastpt=0\npropWin=180\ndeath=2\nabilList=";
			return "[x0b1]" + unit + "xsps\nmanaN=100\nmana0=100\n[x0v1]" + unit + "\n[x0r1]" + unit + "\n";
		}

		@Override
		String abilities() {
			return "[xsps]\ncode=Asps\nlevels=1\nRng1=700\nArea1=700\ntargs1=ground,friend,enemies\nCost1=75\nMissilespeed=" + this.speed
					+ "\nMissileHoming=1\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0b1", 0, 1000, 1000);
				final CUnit victim = game.place("x0v1", 0, 1200, 1000);
				game.place("x0r1", 1, 1200, 1000 + GAP);
				victim.add(game.game, new CBuffSlow(game.game.getHandleIdAllocator().createId(), War3ID.fromString("Bslo"),
						60, 0.2f, 0.5f));
			}
			if (step == ORDER) {
				assertTrue(game.unit("x0b1", 0, 0).order(game.game, OrderIds.spellsteal, game.unit("x0v1", 0, 0)));
			}
		}
	}

	private static boolean isSlowed(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuffSlow) {
				return true;
			}
		}
		return false;
	}

	/** The step in which the caster has paid for its spell. */
	private static int stepOfEffect(final ContinuedGame game) throws IOException {
		int step = ORDER;
		while (game.unit("x0b1", 0, 0).getMana() == 100) {
			game.playTo(++step);
			assertTrue(step < 100);
		}
		return step;
	}

	@Test
	void theOldOwnerHasItUntilItHasFlownToTheReceiver() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Theft(1000));
		game.playTo(ORDER);
		int step = stepOfEffect(game);
		final int stolen = step;
		while (isSlowed(game.unit("x0v1", 0, 0))) {
			assertFalse(isSlowed(game.unit("x0r1", 1, 0)));
			game.playTo(++step);
			assertTrue(step < 100);
		}
		assertTrue(isSlowed(game.unit("x0r1", 1, 0)));
		// 500 at 1000 a second: half a second, ten steps
		assertEquals(10, step - stolen, 1);
		assertEquals(0, game.unit("x0r1", 1, 0).getCurrentOrderId());
		game.close();
	}

	@Test
	void withoutAMissileInTheDataItChangesHandsAtOnce() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Theft(0));
		game.playTo(ORDER);
		game.playTo(stepOfEffect(game) + 1);
		assertTrue(isSlowed(game.unit("x0r1", 1, 0)));
		assertFalse(isSlowed(game.unit("x0v1", 0, 0)));
		game.close();
	}

	@Test
	void theOldOwnerKeepsItWhenTheReceiverDiesOnTheWay() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Theft(1000));
		game.playTo(ORDER);
		final int stolen = stepOfEffect(game);
		final CUnit receiver = game.unit("x0r1", 1, 0);
		game.playTo(stolen + 3);
		receiver.kill(game.game);
		game.playTo(stolen + 100);
		assertFalse(isSlowed(receiver));
		assertTrue(isSlowed(game.unit("x0v1", 0, 0)));
		assertEquals(MANA_LEFT, game.unit("x0b1", 0, 0).getMana(), 0.01);
		game.close();
	}

	@Test
	void whatTheOldOwnerHasLostMeanwhileDoesNotArrive() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Theft(1000));
		game.playTo(ORDER);
		final int stolen = stepOfEffect(game);
		final CUnit owner = game.unit("x0v1", 0, 0);
		game.playTo(stolen + 3);
		owner.remove(game.game, owner.getFirstAbilityOfType(CBuffSlow.class));
		game.playTo(stolen + 30);
		assertFalse(isSlowed(game.unit("x0r1", 1, 0)));
		game.close();
	}

	/** Two Spell Breakers after the one buff, the second ordered some steps after the first. */
	private static final class TwoThieves extends Theft {
		private final int after;

		private TwoThieves(final int after) {
			super(1000);
			this.after = after;
		}

		@Override
		String units() {
			return super.units().replace("castpt=0", "castpt=0.3");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step == 1) {
				game.place("x0b1", 0, 1000, 900);
			}
			if (step == (ORDER + this.after)) {
				assertTrue(game.unit("x0b1", 0, 1).order(game.game, OrderIds.spellsteal, game.unit("x0v1", 0, 0)));
			}
		}
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 4 })
	void aBuffThatIsBeingStolenIsNotStolenAgainAndTheSecondThiefPaysNothing(final int after) throws IOException {
		final ContinuedGame game = new ContinuedGame(new TwoThieves(after));
		game.playTo(ORDER + after + 1);
		final CUnit second = game.unit("x0b1", 0, 1);
		assertEquals(OrderIds.spellsteal, second.getCurrentOrderId());
		assertTrue(isSlowed(game.unit("x0v1", 0, 0)));
		game.playTo(ORDER + after + 8);
		assertTrue(isSlowed(game.unit("x0v1", 0, 0)));
		assertEquals(0, second.getCurrentOrderId());
		game.playTo(ORDER + 60);
		assertTrue(isSlowed(game.unit("x0r1", 1, 0)));
		assertFalse(isSlowed(game.unit("x0v1", 0, 0)));
		assertEquals(MANA_LEFT, game.unit("x0b1", 0, 0).getMana(), 0.01);
		assertEquals(100, second.getMana(), 0.01);
		game.close();
	}

	@Test
	void aSavedGameGoesOnWithTheFlight() throws IOException {
		assertEquals("", ContinuedGame.differences(new Theft(1000), ORDER + 2, ORDER + 40, 3, ORDER + 60));
	}
}
