package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.DAY;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.SECOND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Critters and the four neutral players: what they take from the game, and alliances a script changes. */
class NeutralPlayersTest {
	private static final int PASSIVE = 15;

	private static final class CountingRandom extends Random {
		private static final long serialVersionUID = 1L;
		private int numbers;

		private CountingRandom() {
			super(5);
		}

		@Override
		protected int next(final int bits) {
			this.numbers++;
			return super.next(bits);
		}
	}

	private static CSimulation newGame() throws Exception {
		final String critter = ComputerPlayersEnduranceTest.unit("crit", 40, 270, 16, 1, 90, 1.35f, false)
				.replaceAll("(?m)^abilList=.*\n", "").replaceAll("(?m)^weapsOn=.*\n", "weapsOn=0\n")
				+ "abilList=Awan\nrace=critters\ncanFlee=1\n";
		final CSimulation game = CreepCampStatesTest.newGame(DAY, critter, "[Awan]\ncode=Awan\nlevels=1\n");
		game.setPlayableMapArea(game.getEntireMapBounds());
		return game;
	}

	private static int walks(final List<CUnit> units) {
		int walks = 0;
		for (final CUnit unit : units) {
			walks += ((CBehaviorMove) TestObjects.get(unit, "moveBehavior")).getResetCount();
		}
		return walks;
	}

	private static void setAllied(final CSimulation game, final int player, final int other, final boolean allied) {
		game.getPlayer(player).setAlliance(other, CAllianceType.PASSIVE, allied);
		game.getPlayer(other).setAlliance(player, CAllianceType.PASSIVE, allied);
	}

	@Test
	void eachWalkOfACritterTakesThreeRandomNumbers() throws Exception {
		final CSimulation game = newGame();
		final List<CUnit> critters = new ArrayList<>();
		for (int i = 0; i < 200; i++) {
			critters.add(unit(game, "crit", PASSIVE, 600 + ((i % 20) * 320), 600 + ((i / 20) * 640)));
		}
		run(game, 20 * SECOND);
		final CountingRandom random = new CountingRandom();
		TestObjects.set(game, "seededRandom", random);
		final int before = walks(critters);
		run(game, 60 * SECOND);
		final int walks = walks(critters) - before;
		assertTrue((walks > (200 * 5)) && (walks < (200 * 10)), walks + " walks");
		// Those still waiting at either end have taken the number for their wait but not those for the walk.
		assertEquals(3 * walks, random.numbers, 200);
	}

	@Test
	void aCritterThatCannotWalkTakesNoRandomNumbers() throws Exception {
		final CSimulation game = newGame();
		final CUnit paused = unit(game, "crit", PASSIVE, 3000, 3000);
		final CUnit dead = unit(game, "crit", PASSIVE, 4000, 3000);
		run(game, 5);
		paused.setPaused(true, game);
		dead.kill(game);
		final CountingRandom random = new CountingRandom();
		TestObjects.set(game, "seededRandom", random);
		run(game, 30 * SECOND);
		assertEquals(0, random.numbers);
	}

	@Test
	void aNeutralPlayerFightsWhomAScriptMakesItsEnemyOnly() throws Exception {
		for (int neutral = 12; neutral <= PASSIVE; neutral++) {
			final CSimulation game = newGame();
			setAllied(game, neutral, 0, true);
			final CUnit theirs = unit(game, "crp1", neutral, 3000, 3000);
			final CUnit ours = unit(game, "ha01", 0, 3300, 3000);
			run(game, 6 * SECOND);
			assertEquals(theirs.getMaximumLife(), theirs.getLife(), "player " + neutral);
			assertEquals(ours.getMaximumLife(), ours.getLife(), "player " + neutral);
			setAllied(game, neutral, 0, false);
			run(game, 6 * SECOND);
			assertTrue(theirs.getLife() < theirs.getMaximumLife(), "player " + neutral);
			assertTrue(ours.getLife() < ours.getMaximumLife(), "player " + neutral);
		}
	}
}
