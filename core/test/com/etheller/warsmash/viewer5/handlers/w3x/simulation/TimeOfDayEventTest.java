package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CGameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** When the triggers on the time of day run; a day lasts 480 s, an hour 20 s. */
class TimeOfDayEventTest {
	/** The clock is a float that adds up the steps, so it drifts from the exact time: about 0.1 s in 1000 s. */
	private static final double TOLERANCE = 0.003;
	private static final double DRIFT = 1e-4;

	/** A script timer: it expires at its exact time, which may lie inside a step. */
	private static final class ExactTimer extends CTimer {
		private final Runnable callback;

		private ExactTimer(final Runnable callback) {
			this.callback = callback;
		}

		@Override
		protected boolean isExactTiming() {
			return true;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			this.callback.run();
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final GlobalScope scope = new JassProgram().getGlobalScope();
	private final List<Double> firedAt = new ArrayList<>();
	private final List<Float> readThere = new ArrayList<>();
	private Runnable whenFired = () -> {
	};

	TimeOfDayEventTest() {
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "removedDestructables",
				"projectiles", "newProjectiles", "unitInRangeEvents", "addedTimers", "addedOnTickTriggers",
				"removedOnTickTriggers", "postUpdateCallbacks", "runningPostUpdateCallbacks", "scriptTextTags",
				"timeOfDayVariableEvents", "gameStateVariableEvents" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "onTickTriggers", new LinkedList<>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "startTypeLastIndices",
				"queuedRequirementUpdates" }) {
			TestObjects.set(this.game, map, new HashMap<>());
		}
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "timeOfDayScale", 1f);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "terrainDeformations", new CTerrainDeformations());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 1024, 1024), 32));
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[0]);
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "globalScope", this.scope);
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "gameDayLength", 480f);
		TestObjects.set(constants, "gameDayHours", 24f);
		TestObjects.set(constants, "dawnTimeGameHours", 6f);
		TestObjects.set(constants, "duskTimeGameHours", 18f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "players",
				new ArrayList<>(List.of(new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null))));
	}

	private RemovableTriggerEvent on(final CLimitOp op, final double limit) {
		final Trigger trigger = new Trigger();
		trigger.addCondition(new TriggerBooleanExpression() {
			@Override
			public boolean evaluate(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
				TimeOfDayEventTest.this.firedAt.add(CTimer.currentTime(TimeOfDayEventTest.this.game));
				TimeOfDayEventTest.this.readThere.add(TimeOfDayEventTest.this.game.getScriptTimeOfDay());
				TimeOfDayEventTest.this.whenFired.run();
				return false;
			}
		});
		return this.game.registerGameStateEvent(this.scope, trigger, CGameState.TIME_OF_DAY, op, limit);
	}

	private void at(final double time, final Runnable callback) {
		new ExactTimer(callback).startAt(this.game, time);
	}

	private void runUntil(final double seconds) {
		while (this.game.getGameTurnTick() < Math.round(seconds / 0.05)) {
			this.game.update();
		}
	}

	private void assertFired(final double... times) {
		assertEquals(times.length, this.firedAt.size(), "fired at " + this.firedAt);
		for (int i = 0; i < times.length; i++) {
			assertEquals(times[i], this.firedAt.get(i), TOLERANCE + (times[i] * DRIFT), "fired at " + this.firedAt);
		}
	}

	@Test
	void firesAtTheMomentTheLimitIsReached() {
		for (final CLimitOp op : new CLimitOp[] { CLimitOp.GREATER_THAN, CLimitOp.GREATER_THAN_OR_EQUAL,
				CLimitOp.EQUAL }) {
			final TimeOfDayEventTest test = new TimeOfDayEventTest();
			test.game.setGameTimeOfDay(8);
			test.on(op, 9);
			test.runUntil(470);
			test.assertFired(20);
			assertTrue(test.readThere.get(0) >= 9, "reads " + test.readThere);
		}
	}

	@Test
	void equalToATimeBetweenTwoStepsIsNotMissed() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9.02);
		on(CLimitOp.EQUAL, 9.3333);
		runUntil(470);
		assertFired(20.4, 26.666);
	}

	@Test
	void aChangedScaleMovesTheMoment() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 9);
		at(10, () -> this.game.setTimeOfDayScale(2));
		runUntil(30);
		assertFired(15);
	}

	@Test
	void aScaleChangedInTheStepOfTheMomentMovesIt() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9.002);
		at(20.01, () -> this.game.setTimeOfDayScale(0.5f));
		runUntil(40);
		assertFired(20.07);
	}

	@Test
	void aChangeAtTheVeryMomentNeitherLosesNorRepeatsIt() {
		for (final double time : new double[] { 19.9999, 20, 20.00005, 20.0001, 20.02, 20.05 }) {
			for (final float scale : new float[] { 0.01f, 0.5f, 3 }) {
				final TimeOfDayEventTest test = new TimeOfDayEventTest();
				test.game.setGameTimeOfDay(8);
				test.on(CLimitOp.EQUAL, 9);
				test.at(time, () -> test.game.setTimeOfDayScale(scale));
				test.whenFired = () -> test.game.setTimeOfDayScale(1);
				test.runUntil(60);
				assertEquals(1, test.firedAt.size(), "changed to " + scale + " at " + time + ": " + test.firedAt);
			}
		}
	}

	@Test
	void aStoppedClockHoldsTheMomentBack() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9.002);
		at(20.02, () -> this.game.setTimeOfDaySuspended(true));
		at(25.01, () -> this.game.setTimeOfDaySuspended(false));
		runUntil(40);
		assertFired(25.03);
	}

	@Test
	void aConditionThatIsTrueAlreadyWaitsForTheNextCrossing() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 6);
		runUntil(960);
		assertFired(440, 920);
	}

	@Test
	void midnightTakesTheValueDown() {
		this.game.setGameTimeOfDay(23.9f);
		on(CLimitOp.LESS_THAN, 5);
		runUntil(400);
		assertFired(2);
	}

	@Test
	void aLimitRightAfterMidnightIsReachedInTheStepOfMidnight() {
		this.game.setGameTimeOfDay(23.9995f);
		on(CLimitOp.EQUAL, 0.0015);
		runUntil(400);
		assertFired(0.04);
	}

	@Test
	void notEqualNeverFires() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.NOT_EQUAL, 8);
		on(CLimitOp.NOT_EQUAL, 9);
		at(3, () -> this.game.setGameTimeOfDay(9));
		runUntil(500);
		assertFired();
	}

	@Test
	void aClockSetPastTheLimitFiresBeforeTheNativeReturns() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 12);
		on(CLimitOp.EQUAL, 13);
		on(CLimitOp.EQUAL, 12);
		on(CLimitOp.LESS_THAN, 12);
		at(3.01, () -> {
			this.game.setGameTimeOfDay(13);
			assertFired(3.01, 3.01);
			this.game.setGameTimeOfDay(10);
			assertFired(3.01, 3.01, 3.01);
		});
		runUntil(5);
		assertFired(3.01, 3.01, 3.01);
	}

	@Test
	void aSetClockCountsFromItsNewTime() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9);
		at(5.02, () -> this.game.setGameTimeOfDay(8.9f));
		at(6.03, () -> this.game.setGameTimeOfDay(8.999f));
		runUntil(30);
		assertFired(6.05);
	}

	@Test
	void aTriggerThatSetsTheClockBackToItsLimitRunsOnce() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9);
		this.whenFired = () -> this.game.setGameTimeOfDay(9);
		runUntil(30);
		assertFired(20);
	}

	@Test
	void anEventRegisteredExactlyOnTheLimitFires() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 8);
		runUntil(30);
		assertFired(0);
	}

	@Test
	void aRemovedEventDoesNotFire() {
		this.game.setGameTimeOfDay(8);
		final RemovableTriggerEvent event = on(CLimitOp.EQUAL, 9.002);
		at(20.01, event::remove);
		runUntil(30);
		assertFired();
	}
}
