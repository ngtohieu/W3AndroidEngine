package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener.CPlayerStateNotifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The steps a Haunted Gold Mine of 10 gold a second for five Acolytes pays in, by how many of them work. */
class BlightedMineIntervalTest {
	private static final War3ID ID = War3ID.fromString("Abgm");
	private static final int FIRST_TICK = 100;
	private static final int START_GOLD = 1000000;
	private static final int GOLD = 10;
	private static final int STEPS_A_SECOND = Math.round(1 / WarsmashConstants.SIMULATION_STEP_TIME);

	/** The first payment comes this much later than an interval after the first Acolyte starts working. */
	private static final int FIRST_DELAY_STEPS = 6;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CUnit mineUnit = new CUnit(1, 0, 0, 0, 100f, ID, 0f, 0, 100, 0f, 0, 0, 0, 0, unitType());
	private final CAbilityGoldMine gold = new CAbilityGoldMine(2, ID, ID, START_GOLD, 1f, 1);
	private final CAbilityBlightedGoldMine mine = new CAbilityBlightedGoldMine(3, ID, ID, GOLD, 1f, 5, 100f);

	BlightedMineIntervalTest() {
		TestObjects.set(this.game, "gameTurnTick", FIRST_TICK);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "upkeepUsage", new int[] { 1000 });
		TestObjects.set(constants, "upkeepGoldTax", new float[] { 0f });
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "simulationRenderController", quiet(SimulationRenderController.class));
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(player, "scores", new int[CPlayerScore.values().length]);
		TestObjects.set(player, "stateNotifier", new CPlayerStateNotifier());
		TestObjects.set(this.game, "players", new ArrayList<>(Collections.singletonList(player)));
		this.mineUnit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.mine.setParentMine(null, this.gold);
	}

	private static CUnitType unitType() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return type;
	}

	private static <T> T quiet(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> null));
	}

	/** The steps of the next payments, counted from now. */
	private List<Integer> run(final int miners, final int steps) {
		TestObjects.set(this.mine, "currentActiveMinerCount", miners);
		final List<Integer> payments = new ArrayList<>();
		for (int i = 0; i < steps; i++) {
			final int before = this.gold.getGold();
			this.mine.onTick(this.game, this.mineUnit);
			if (this.gold.getGold() != before) {
				assertEquals(before - GOLD, this.gold.getGold());
				payments.add(i);
			}
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		}
		return payments;
	}

	private static List<Integer> gaps(final List<Integer> ticks) {
		final List<Integer> gaps = new ArrayList<>();
		for (int i = 1; i < ticks.size(); i++) {
			gaps.add(ticks.get(i) - ticks.get(i - 1));
		}
		return gaps;
	}

	@Test
	void threeOfFiveMinersPayExactlySixtyTimesInAHundredSeconds() {
		final List<Integer> payments = run(3, 110 * STEPS_A_SECOND);
		final int first = payments.get(0);
		final long inHundredSeconds = payments.stream()
				.filter(tick -> (tick > first) && (tick <= (first + (100 * STEPS_A_SECOND)))).count();
		assertEquals(60, inHundredSeconds);
		assertEquals(first + (100 * STEPS_A_SECOND), payments.get(60));
		assertEquals(Arrays.asList(33, 34, 33, 33, 34, 33), gaps(payments).subList(0, 6));
	}

	@Test
	void theSharesOfAStepAddUpWithoutDriftInALongGame() {
		final List<Integer> payments = run(3, 7200 * STEPS_A_SECOND);
		assertEquals(4200 * STEPS_A_SECOND, payments.get(2520) - payments.get(0));
		for (int i = 0; (i + 3) < payments.size(); i++) {
			assertEquals(5 * STEPS_A_SECOND, payments.get(i + 3) - payments.get(i));
		}
	}

	@Test
	void itWorksToTheEyeOnlyWhileAcolytesMine() {
		final EnumSet<SecondaryTag> tags = EnumSet.noneOf(SecondaryTag.class);
		final int[] played = new int[1];
		this.mineUnit.setUnitAnimationListener(CUnitAnimationListener.class.cast(Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "addSecondaryTag":
						return tags.add((SecondaryTag) args[0]);
					case "removeSecondaryTag":
						return tags.remove(args[0]);
					case "forceResetCurrentAnimation":
						played[0]++;
						return null;
					default:
						return null;
					}
				})));
		run(0, 10);
		assertEquals(EnumSet.noneOf(SecondaryTag.class), tags);
		run(2, 10);
		run(3, 10);
		assertEquals(EnumSet.of(SecondaryTag.WORK), tags);
		assertEquals(1, played[0], "the animation starts once");
		run(0, 10);
		assertEquals(EnumSet.noneOf(SecondaryTag.class), tags);
		assertEquals(2, played[0]);
	}

	@Test
	void intervalsOfWholeStepsStayAsTheyAre() {
		final int[][] minersAndSteps = { { 5, 20 }, { 4, 25 }, { 2, 50 }, { 1, 100 } };
		for (final int[] row : minersAndSteps) {
			final BlightedMineIntervalTest other = new BlightedMineIntervalTest();
			final List<Integer> payments = other.run(row[0], 7200 * STEPS_A_SECOND);
			assertEquals(row[1] + FIRST_DELAY_STEPS, payments.get(0));
			for (final int gap : gaps(payments)) {
				assertEquals(row[1], gap, row[0] + " miners");
			}
		}
	}

	@Test
	void aMineLeftByItsMinersOwesNothingToTheNextOnes() {
		run(3, 34 + FIRST_DELAY_STEPS);
		run(0, 1);
		final List<Integer> payments = run(3, 10 * STEPS_A_SECOND);
		assertEquals(33 + FIRST_DELAY_STEPS, payments.get(0));
		assertEquals(Arrays.asList(33, 34, 33), gaps(payments).subList(0, 3));
	}
}
