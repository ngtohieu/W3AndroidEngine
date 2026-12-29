package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;

/** The rounds of gold workers: the wait in front of the mine, the time inside and the walking speed set at each arrival. */
class MineRhythmTest {
	private static final War3ID ID = War3ID.fromString("ngol");
	private static final int STEPS_A_SECOND = Math.round(1 / WarsmashConstants.SIMULATION_STEP_TIME);
	private static final int OWN_SPEED = 200;
	private static final int GOLD = 10;

	private static final CUnitAnimationListener ANIMATIONS = (CUnitAnimationListener) Proxy.newProxyInstance(
			CUnitAnimationListener.class.getClassLoader(), new Class<?>[] { CUnitAnimationListener.class },
			(proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);

	private static final class TestSimulation extends CSimulation {
		private List<CUnit> present;

		private TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public CUnit getUnit(final int handleId) {
			for (final CUnit unit : this.present) {
				if (unit.getHandleId() == handleId) {
					return unit;
				}
			}
			return null;
		}

		@Override
		public void unitRepositioned(final CUnit unit) {
		}
	}

	private static class TestUnit extends CUnit {
		private TestUnit(final int handleId) {
			super(handleId, 0, 0f, 0f, 100f, ID, 0f, 0f, 100, 0f, 0, 0, 0, 0, unitType());
		}

		@Override
		public CUnitAnimationListener getUnitAnimationListener() {
			return ANIMATIONS;
		}

		@Override
		public CBehavior pollNextOrderBehavior(final CSimulation game) {
			return null;
		}

		@Override
		public void setInvulnerableSource(final CSimulation game, final StateModBuff source,
				final boolean active) {
		}

		@Override
		public void endInsideInvulnerable(final CSimulation game) {
		}
	}

	/** Walks a straight way from the mine to the hall and back at its current speed. */
	private final class Worker extends TestUnit {
		private final CAbilityHarvest harvest = new CAbilityHarvest(1, ID, ID, 1, GOLD, 0, 100f, 1f);
		private final CBehaviorHarvest behavior = new CBehaviorHarvest(this, this.harvest);
		private final float round;
		private float left;
		private boolean unloaded;
		private boolean leftTheLine;
		private int delivered;
		private final List<Integer> entries = new ArrayList<>();

		private Worker(final int handleId, final float round, final float left) {
			super(handleId);
			this.round = round;
			this.left = left;
			TestObjects.set(TestObjects.get(this, "stats"), "baseSpeed", OWN_SPEED);
			TestObjects.set(TestObjects.get(this, "stats"), "maxSpeed", 522);
			TestObjects.set(this, "finalSpeed", OWN_SPEED);
			TestObjects.set(this.harvest, "behaviorHarvest", this.behavior);
			TestObjects.set(this.behavior, "simulation", MineRhythmTest.this.game);
			TestObjects.set(this.behavior, "target", MineRhythmTest.this.mineUnit);
		}

		@Override
		public CBehavior getCurrentBehavior() {
			return this.leftTheLine ? null : this.behavior;
		}

		@Override
		public boolean canReach(final AbilityTarget target, final float range) {
			return this.left <= 0;
		}

		private void step() {
			if (!this.leftTheLine) {
				if (this.harvest.getCarriedResourceAmount() > 0) {
					this.left = this.round;
					this.unloaded = false;
					this.harvest.setCarriedResources(null, 0);
				}
				if (this.left > 0) {
					this.left -= getSpeed() * WarsmashConstants.SIMULATION_STEP_TIME;
					if (!this.unloaded && (this.left <= (this.round / 2))) {
						this.unloaded = true;
						this.delivered += GOLD;
					}
				}
				if (this.left <= 0.01f) {
					this.left = 0;
					this.behavior.accept(MineRhythmTest.this.mineUnit);
				}
			}
			this.harvest.onTick(MineRhythmTest.this.game, this);
		}
	}

	private final TestSimulation game = TestObjects.allocate(TestSimulation.class);
	private final CUnit mineUnit = new TestUnit(1);
	private final CAbilityGoldMine mine = new CAbilityGoldMine(2, ID, ID, 1000000, 1f, 1);
	private final List<Worker> workers = new ArrayList<>();
	private boolean mineFirst;

	MineRhythmTest() {
		this.game.present = new ArrayList<>();
		this.mineUnit.getAbilities().add(this.mine);
	}

	private static CUnitType unitType() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return type;
	}

	private Worker worker(final float roundSeconds, final float arrivesAfterSeconds) {
		final Worker worker = new Worker(10 + this.workers.size(), roundSeconds * OWN_SPEED,
				arrivesAfterSeconds * OWN_SPEED);
		this.workers.add(worker);
		this.game.present.add(worker);
		return worker;
	}

	private void run(final int steps) {
		for (int i = 0; i < steps; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			if (this.mineFirst) {
				stepMine();
			}
			for (final Worker worker : this.workers) {
				final boolean inside = worker.isHidden();
				worker.step();
				if (!inside && worker.isHidden()) {
					worker.entries.add(this.game.getGameTurnTick());
				}
			}
			if (!this.mineFirst) {
				stepMine();
			}
		}
	}

	private void stepMine() {
		final List<Integer> before = new ArrayList<>();
		for (final Worker worker : this.workers) {
			before.add(worker.behavior.getPopoutFromMineTurnTick());
		}
		this.mine.onTick(this.game, this.mineUnit);
		for (int i = 0; i < before.size(); i++) {
			final Worker worker = this.workers.get(i);
			if (worker.isHidden() && (before.get(i) == 0)) {
				worker.entries.add(this.game.getGameTurnTick());
			}
		}
	}

	private void arriveAt(final CAbilityHarvest harvest, final CUnit unit, final float seconds) {
		TestObjects.set(this.game, "gameTurnTick", 100 + Math.round(seconds * STEPS_A_SECOND));
		harvest.onMineArrival(this.game, unit, 1f);
	}

	private void comeOut(final CAbilityHarvest harvest) {
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + STEPS_A_SECOND);
		harvest.onMineExit();
	}

	@ParameterizedTest
	@CsvSource({ "1,20,true", "3,60,true", "5,100,true", "1,20,false", "3,60,false", "5,100,false" })
	void eachOfUpToFiveWorkersBringsTwoGoldASecond(final int count, final int goldInTenSeconds,
			final boolean mineFirst) {
		this.mineFirst = mineFirst;
		for (int i = 0; i < count; i++) {
			worker(3.6f, 0.2f * (i + 1));
		}
		run(60 * STEPS_A_SECOND);
		final int before = delivered();
		run(60 * STEPS_A_SECOND);
		assertEquals(goldInTenSeconds, (delivered() - before) / 6f, 2f);
	}

	private int delivered() {
		int gold = 0;
		for (final Worker worker : this.workers) {
			gold += worker.delivered;
		}
		return gold;
	}

	@Test
	void aTripShorterThanTheTargetSlowsTheWorkerDown() {
		final Worker worker = worker(1, 1);
		arriveAt(worker.harvest, worker, 0);
		assertEquals(OWN_SPEED, worker.getSpeed());
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 4);
		assertEquals(0.75f * OWN_SPEED, worker.getSpeed(), 1f);
	}

	@Test
	void theLeastSpeedOfASlowedUnitDoesNotHoldTheRoundUp() {
		for (int i = 0; i < 3; i++) {
			TestObjects.set(TestObjects.get(worker(2.4f, 0.2f * (i + 1)), "stats"), "minSpeed", 150);
		}
		run(60 * STEPS_A_SECOND);
		assertEquals(120, this.workers.get(0).getSpeed(), 3f);
		final int before = delivered();
		run(60 * STEPS_A_SECOND);
		assertEquals(60, (delivered() - before) / 6f, 2f);
	}

	@Test
	void aSlowAloneStillLeavesTheLeastSpeed() {
		final Worker worker = worker(1, 1);
		TestObjects.set(TestObjects.get(worker, "stats"), "minSpeed", 150);
		worker.addNonStackingStatBuff(this.game, new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "slow", -0.5f));
		assertEquals(150, worker.getSpeed());
		arriveAt(worker.harvest, worker, 0);
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 4);
		assertEquals(0.75f * 150, worker.getSpeed(), 1f);
	}

	@Test
	void theMeanOfTheLastTwoTripsCountsAsWalkedAtTheOwnSpeed() {
		final Worker worker = worker(1, 1);
		arriveAt(worker.harvest, worker, 0);
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 4);
		comeOut(worker.harvest);
		// 5 seconds at the own speed take 6.65 at three quarters of it.
		arriveAt(worker.harvest, worker, 4 + 1 + 6.65f);
		assertEquals(OWN_SPEED, worker.getSpeed(), 1f);
	}

	@Test
	void theWaitForAPlaceBelongsToTheTrip() {
		final Worker first = worker(1000, 0.05f);
		final Worker second = worker(3, 0.05f);
		run(2 * STEPS_A_SECOND);
		assertEquals(OWN_SPEED, second.getSpeed());
		run((3 * STEPS_A_SECOND) + 2);
		assertEquals(OWN_SPEED, second.getSpeed(), 4f);
		assertEquals(2, second.entries.size());
		assertEquals(1, first.entries.size());
	}

	/** A way of three seconds at the worker's own speed, slow or aura included, wants three quarters of that speed. */
	private void assertRoundsKeepTheirSpeed(final Worker worker, final float ownSpeed, final float roundSpeed) {
		assertEquals(ownSpeed, worker.getSpeed(), 0.01f);
		float seconds = 0;
		arriveAt(worker.harvest, worker, seconds);
		for (int round = 1; round <= 4; round++) {
			comeOut(worker.harvest);
			seconds += 1 + ((3 * ownSpeed) / worker.getSpeed());
			arriveAt(worker.harvest, worker, seconds);
			assertEquals(roundSpeed, worker.getSpeed(), 1f, "round " + round);
		}
	}

	@Test
	void aSlowedWorkerKeepsTheSpeedOfItsRound() {
		final Worker worker = worker(1, 1);
		worker.addNonStackingStatBuff(this.game, new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "slow", -0.4f));
		assertRoundsKeepTheirSpeed(worker, 0.6f * OWN_SPEED, (0.6f - 0.25f) * OWN_SPEED);
	}

	@Test
	void aWorkerWithASpeedAuraKeepsTheSpeedOfItsRound() {
		final Worker worker = worker(1, 1);
		worker.addNonStackingStatBuff(this.game, new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "aura", 0.3f));
		assertRoundsKeepTheirSpeed(worker, 1.3f * OWN_SPEED, (1.3f - 0.25f) * OWN_SPEED);
	}

	@Test
	void aWorkerSlowedAfterARoundWalksTheSameWay() {
		final Worker worker = worker(1, 1);
		arriveAt(worker.harvest, worker, 0);
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 4);
		comeOut(worker.harvest);
		worker.addNonStackingStatBuff(this.game, new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "slow", -0.25f));
		// the way of 600 at half the own speed
		arriveAt(worker.harvest, worker, 4 + 1 + 6);
		// 600 in 4 seconds is as fast as the slowed worker walks
		assertEquals(0.75f * OWN_SPEED, worker.getSpeed(), 1f);
	}

	@Test
	void aRoundLongerThanTheClockStartsAnew() {
		final Worker worker = worker(1, 1);
		arriveAt(worker.harvest, worker, 0);
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 4);
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 14.05f);
		assertEquals(OWN_SPEED, worker.getSpeed());
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 18.05f);
		assertEquals(0.75f * OWN_SPEED, worker.getSpeed(), 1f);
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void theSecondOfTwoWorkersGoesInTheMomentTheFirstComesOut(final boolean mineFirst) {
		this.mineFirst = mineFirst;
		final Worker first = worker(3, 0.05f);
		final Worker second = worker(3, 0.05f);
		run(2 * STEPS_A_SECOND);
		assertEquals(STEPS_A_SECOND, second.entries.get(0) - first.entries.get(0));
	}

	@Test
	void theWorkerWaitingLongestGoesInFirst() {
		this.mineFirst = true;
		worker(1000, 0.05f);
		final Worker late = worker(1000, 0.4f);
		final Worker early = worker(1000, 0.2f);
		run(4 * STEPS_A_SECOND);
		assertEquals(STEPS_A_SECOND, late.entries.get(0) - early.entries.get(0));
	}

	@Test
	void aWorkerThatLeftTheLineDoesNotGoIn() {
		worker(1000, 0.05f);
		final Worker gone = worker(1000, 0.2f);
		final Worker next = worker(1000, 0.4f);
		run(STEPS_A_SECOND / 2);
		gone.leftTheLine = true;
		run(STEPS_A_SECOND);
		assertFalse(gone.isHidden());
		assertTrue(next.isHidden());
	}

	/** A worker with a speed of its round that waits in the line of the mine. */
	private Worker waitingWorker() {
		final Worker worker = worker(1, 1);
		arriveAt(worker.harvest, worker, 0);
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 4);
		assertEquals(0.75f * OWN_SPEED, worker.getSpeed(), 1f);
		return worker;
	}

	@Test
	void aWorkerSentFromTheLineToAnotherMineArrivesThereForTheFirstTime() {
		final Worker worker = waitingWorker();
		worker.behavior.reset(this.game, new TestUnit(3));
		assertEquals(OWN_SPEED, worker.getSpeed());
		arriveAt(worker.harvest, worker, 7);
		assertEquals(OWN_SPEED, worker.getSpeed());
		comeOut(worker.harvest);
		// three seconds of way since that arrival
		arriveAt(worker.harvest, worker, 11);
		assertEquals(0.75f * OWN_SPEED, worker.getSpeed(), 1f);
	}

	@Test
	void aWorkerThatWentAwayFromTheLineForAMomentArrivesForTheFirstTime() {
		final Worker worker = waitingWorker();
		worker.left = 50;
		worker.behavior.reset(this.game, this.mineUnit);
		arriveAt(worker.harvest, worker, 5);
		assertEquals(OWN_SPEED, worker.getSpeed());
		comeOut(worker.harvest);
		arriveAt(worker.harvest, worker, 9);
		assertEquals(0.75f * OWN_SPEED, worker.getSpeed(), 1f);
	}

	@Test
	void anOrderToTheMineTheWorkerWaitsAtChangesNothing() {
		final Worker worker = waitingWorker();
		worker.left = 0;
		worker.behavior.reset(this.game, this.mineUnit);
		arriveAt(worker.harvest, worker, 5);
		assertEquals(0.75f * OWN_SPEED, worker.getSpeed(), 1f);
	}
}
