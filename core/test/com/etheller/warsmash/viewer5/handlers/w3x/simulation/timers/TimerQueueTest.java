package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/**
 * The timer part of a simulation step on a simulation without a map: timers started during a step join the queue at
 * the start of the next one, then every timer due by the step fires in order of its tick, in start order within a
 * tick.
 */
class TimerQueueTest {
	private CSimulation simulation;
	private final List<String> fired = new ArrayList<>();
	private final List<Integer> firedTicks = new ArrayList<>();

	private final class TestTimer extends CTimer {
		private final String name;
		private final Consumer<CSimulation> callback;

		TestTimer(final String name, final float timeout, final Consumer<CSimulation> callback) {
			this.name = name;
			this.callback = callback;
			setTimeoutTime(timeout);
		}

		TestTimer(final String name, final float timeout) {
			this(name, timeout, simulation -> {
			});
		}

		@Override
		public void onFire(final CSimulation simulation) {
			TimerQueueTest.this.fired.add(this.name);
			TimerQueueTest.this.firedTicks.add(simulation.getGameTurnTick());
			this.callback.accept(simulation);
		}
	}

	/** A game-time timer, like a script timer: it fires at its exact time inside a step. */
	private final class ExactTestTimer extends CTimer {
		private final String name;
		private final Consumer<CSimulation> callback;

		ExactTestTimer(final String name, final float timeout, final Consumer<CSimulation> callback) {
			this.name = name;
			this.callback = callback;
			setTimeoutTime(timeout);
		}

		@Override
		protected boolean isExactTiming() {
			return true;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			TimerQueueTest.this.fired.add(this.name);
			TimerQueueTest.this.firedTicks.add(simulation.getGameTurnTick());
			this.callback.accept(simulation);
		}
	}

	@BeforeEach
	void setUp() {
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "timerQueue", new CTimerQueue());
		TestObjects.set(this.simulation, "addedTimers", new ArrayList<CTimer>());
		TestObjects.set(this.simulation, "timerFiringExactTime", Double.NaN);
	}

	private void step() {
		TestObjects.set(this.simulation, "gameTurnTick", this.simulation.getGameTurnTick() + 1);
		TestObjects.call(this.simulation, "fireDueTimers", new Class<?>[0]);
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			step();
		}
	}

	private static int ticks(final float seconds) {
		return (int) (seconds / WarsmashConstants.SIMULATION_STEP_TIME);
	}

	@Test
	void firesByTickThenByStartOrder() {
		final TestTimer a = new TestTimer("a", 0.5f);
		final TestTimer b = new TestTimer("b", 0.2f);
		final TestTimer c = new TestTimer("c", 0.5f);
		final TestTimer d = new TestTimer("d", 0.1f);
		for (final TestTimer timer : new TestTimer[] { a, b, c, d }) {
			timer.start(this.simulation);
		}
		steps(20);
		assertEquals(Arrays.asList("d", "b", "a", "c"), this.fired);
		assertEquals(Arrays.asList(ticks(0.1f), ticks(0.2f), ticks(0.5f), ticks(0.5f)), this.firedTicks);
	}

	@Test
	void restartMovesTheTimerBackInTheQueue() {
		final TestTimer a = new TestTimer("a", 0.3f);
		final TestTimer b = new TestTimer("b", 0.3f);
		a.start(this.simulation);
		b.start(this.simulation);
		steps(2);
		a.start(this.simulation);
		steps(20);
		assertEquals(Arrays.asList("b", "a"), this.fired);
		assertEquals(Arrays.asList(ticks(0.3f), 2 + ticks(0.3f)), this.firedTicks);
	}

	@Test
	void timerStartedInACallbackWaitsForTheNextStep() {
		final TestTimer later = new TestTimer("later", 0f);
		final TestTimer first = new TestTimer("first", 0.1f, simulation -> later.start(simulation));
		first.start(this.simulation);
		steps(10);
		assertEquals(Arrays.asList("first", "later"), this.fired);
		assertEquals(Arrays.asList(ticks(0.1f), ticks(0.1f) + 1), this.firedTicks);
	}

	private static TestTimer keyed(final TimerQueueTest test, final int name, final int tick, final double time,
			final long sequence) {
		final TestTimer timer = test.new TestTimer(Integer.toString(name), 0f);
		TestObjects.set(timer, "engineFireTick", tick);
		TestObjects.set(timer, "dueTime", time);
		TestObjects.set(timer, "sequence", sequence);
		return timer;
	}

	@Test
	void queueGivesTimersInTheOrderOfASortedListThatPutsEachBehindItsEquals() {
		final java.util.Random random = new java.util.Random(5);
		final CTimerQueue queue = new CTimerQueue();
		final List<CTimer> sorted = new ArrayList<>();
		for (int i = 0; i < 4000; i++) {
			if ((random.nextInt(4) == 0) && !sorted.isEmpty()) {
				final CTimer removed = sorted.remove(random.nextInt(sorted.size()));
				queue.remove(removed);
				continue;
			}
			final int tick = random.nextInt(20);
			final CTimer timer = keyed(this, i, tick, (tick * 0.05) - (random.nextInt(3) * 0.01), random.nextInt(4));
			queue.add(timer);
			int at = sorted.size();
			while ((at > 0) && after(sorted.get(at - 1), timer)) {
				at--;
			}
			sorted.add(at, timer);
		}
		assertEquals(sorted, queue.inOrder());
		final List<CTimer> polled = new ArrayList<>();
		while (!queue.isEmpty()) {
			polled.add(queue.poll());
		}
		assertEquals(sorted, polled);
	}

	@Test
	void firstTimersTakenBetweenAddsAndRemovalsAreThoseOfASortedList() {
		final java.util.Random random = new java.util.Random(11);
		final CTimerQueue queue = new CTimerQueue();
		final List<CTimer> sorted = new ArrayList<>();
		for (int i = 0; i < 20000; i++) {
			final int action = random.nextInt(8);
			if ((action < 3) && !sorted.isEmpty()) {
				assertEquals(sorted.remove(0), queue.poll());
			}
			else if ((action == 3) && !sorted.isEmpty()) {
				queue.remove(sorted.remove(random.nextInt(sorted.size())));
			}
			else if (action == 4) {
				assertEquals(sorted.size(), queue.size());
				assertEquals(sorted.isEmpty() ? null : sorted.get(0), queue.peek());
			}
			else {
				final int tick = (i / 100) + random.nextInt(5);
				final CTimer timer = keyed(this, i, tick, (tick * 0.05) - (random.nextInt(3) * 0.01),
						random.nextInt(4));
				queue.add(timer);
				int at = sorted.size();
				while ((at > 0) && after(sorted.get(at - 1), timer)) {
					at--;
				}
				sorted.add(at, timer);
			}
		}
		assertEquals(sorted, queue.inOrder());
	}

	private static boolean after(final CTimer a, final CTimer b) {
		if (a.getEngineFireTick() != b.getEngineFireTick()) {
			return a.getEngineFireTick() > b.getEngineFireTick();
		}
		if (a.getQueueTime() != b.getQueueTime()) {
			return a.getQueueTime() > b.getQueueTime();
		}
		return a.getSequence() > b.getSequence();
	}

	@Test
	void aRunningTimerGivenANewTimeoutFiresAtItCountedFromItsStart() {
		final TestTimer shortened = new TestTimer("shortened", 1.0f);
		final TestTimer lengthened = new TestTimer("lengthened", 0.25f);
		final TestTimer other = new TestTimer("other", 0.5f);
		shortened.start(this.simulation);
		lengthened.start(this.simulation);
		other.start(this.simulation);
		steps(2);
		this.simulation.changeTimerTimeout(shortened, 0.3f);
		this.simulation.changeTimerTimeout(lengthened, 0.75f);
		steps(20);
		assertEquals(Arrays.asList("shortened", "other", "lengthened"), this.fired);
		assertEquals(Arrays.asList(6, 10, 15), this.firedTicks);
	}

	@Test
	void timersOfAnEarlierSaveFireInTheOrderOfItsList() {
		final java.util.LinkedList<CTimer> saved = new java.util.LinkedList<>();
		for (int i = 0; i < 6; i++) {
			final TestTimer timer = keyed(this, i, 1 + (i / 2), 0, 0);
			timer.setQueueState(CSimulation.TIMER_ACTIVE);
			saved.add(timer);
		}
		TestObjects.set(this.simulation, "activeTimers", saved);
		steps(3);
		assertEquals(Arrays.asList("0", "1", "2", "3", "4", "5"), this.fired);
		assertEquals(Arrays.asList(1, 1, 2, 2, 3, 3), this.firedTicks);
	}

	@Test
	void zeroTimerStartedInAGameTimeCallbackFiresInTheSameStepWhenItFits() {
		final ExactTestTimer inside = new ExactTestTimer("inside", 0f, simulation -> {
		});
		final ExactTestTimer atEnd = new ExactTestTimer("atEnd", 0f, simulation -> {
		});
		// 0.12 s lies inside the third step, 0.15 s is its end.
		final ExactTestTimer middle = new ExactTestTimer("middle", 0.12f, simulation -> inside.start(simulation));
		final ExactTestTimer end = new ExactTestTimer("end", 0.15f, simulation -> atEnd.start(simulation));
		middle.start(this.simulation);
		end.start(this.simulation);
		steps(6);
		assertEquals(Arrays.asList("middle", "inside", "end", "atEnd"), this.fired);
		assertEquals(Arrays.asList(3, 3, 3, 4), this.firedTicks);
	}

	@Test
	void periodicTimerKeepsItsPlaceAmongTimersDueAtTheSameTime() {
		final ExactTestTimer periodic = new ExactTestTimer("periodic", 0.25f, simulation -> {
		});
		periodic.setRepeats(true);
		final ExactTestTimer oneShot = new ExactTestTimer("oneShot", 0.5f, simulation -> {
		});
		periodic.start(this.simulation);
		oneShot.start(this.simulation);
		steps(10);
		assertEquals(Arrays.asList("periodic", "periodic", "oneShot"), this.fired);
	}

	@Test
	void gameTimeAdditionsDropWhatDoesNotFit() {
		assertEquals(Math.nextDown(0.3f), CTimer.addTowardZero(0.1f, 0.2f));
		assertEquals(1f, CTimer.addTowardZero(1f, 1e-8f));
		assertEquals(0.25f, CTimer.addTowardZero(0f, 0.25f));
		// Six and twelve fires of a 0.05 s periodic timer started at 2 s, and a 0.3 s wait started at the sixth: the
		// wait ends one float step after the twelfth fire.
		double tick = 2;
		double sixth = 0;
		for (int i = 1; i <= 12; i++) {
			tick = CTimer.timeAfter(tick, 0.05f);
			if (i == 6) {
				sixth = tick;
			}
		}
		assertEquals(Math.nextUp((float) tick), (float) CTimer.timeAfter(sixth, 0.3f));
		// Past 300 s the time is counted within the next span, where a float holds it more finely.
		assertEquals(300.25, CTimer.timeAfter(300, 0.25f));
		assertEquals(3 * Math.ulp(300f), CTimer.timeAfter(600, 1e-4f) - 600, 1e-12);
	}

	@Test
	void theWholePartsOfALongWaitAddUpAsOneAfterAnother() {
		final java.util.Random random = new java.util.Random(11);
		for (int i = 0; i < 20000; i++) {
			double start = random.nextInt(4) * random.nextDouble() * 5000;
			if (random.nextBoolean()) {
				start = CTimer.timeAfter(start, random.nextFloat() * 3);
			}
			else if (random.nextInt(10) == 0) {
				start = Math.rint(start / 300) * 300 + (random.nextInt(3) * 1e-5);
			}
			double time = start;
			for (int parts = 0; parts < 40; parts++) {
				assertEquals(time, CTimer.timeAfterParts(start, parts), start + " and " + parts + " parts");
				time = CTimer.timeAfter(time, 120f);
			}
		}
		assertEquals(17895697 * 120.0, CTimer.timeAfterParts(0, 17895697));
	}

	/** A script starts one that never ends to read the time from. */
	@Test
	void aTimerOfManyYearsStartsAtOnce() {
		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(30), () -> {
			for (int i = 0; i < 10000; i++) {
				final CTimer timer = new CTimer() {
					@Override
					protected boolean isExactTiming() {
						return true;
					}

					@Override
					protected boolean waitsInParts() {
						return true;
					}

					@Override
					public void onFire(final CSimulation simulation) {
					}
				};
				timer.setTimeoutTime(1e9f);
				timer.start(this.simulation);
				assertEquals(1e9, timer.getQueueTime());
				timer.pause(this.simulation);
			}
		});
	}

	@Test
	void timerPausedByAnEarlierCallbackDoesNotFireThatStep() {
		final TestTimer second = new TestTimer("second", 0.2f);
		final TestTimer first = new TestTimer("first", 0.2f, simulation -> second.pause(simulation));
		first.start(this.simulation);
		second.start(this.simulation);
		steps(20);
		assertEquals(Arrays.asList("first"), this.fired);
		assertFalse(second.isRunning());
	}

	@Test
	void periodicTimerKeepsItsPeriod() {
		final TestTimer periodic = new TestTimer("periodic", 0.25f);
		periodic.setRepeats(true);
		periodic.start(this.simulation);
		final int period = ticks(0.25f);
		steps((3 * period) + 1);
		assertEquals(Arrays.asList(period, 2 * period, 3 * period), this.firedTicks);
	}

	@Test
	void decimalLengthsKeepTheirLastStep() {
		// As floats these are a little under a whole number of steps: 0.65 is 12.9999995 of them.
		final TestTimer a = new TestTimer("a", 0.65f);
		final TestTimer b = new TestTimer("b", 1.05f);
		final TestTimer c = new TestTimer("c", 2.1f);
		final TestTimer d = new TestTimer("d", 0.07f);
		for (final TestTimer timer : new TestTimer[] { a, b, c, d }) {
			timer.start(this.simulation);
		}
		steps(60);
		assertEquals(Arrays.asList("d", "a", "b", "c"), this.fired);
		assertEquals(Arrays.asList(1, 13, 21, 42), this.firedTicks);
		assertEquals(13, CTimer.wholeSteps(0.65f));
		assertEquals(0, CTimer.wholeSteps(0.04f));
		assertEquals(2000, CTimer.wholeSteps(100f));
	}

	@Test
	void killedPeriodicTimerStops() {
		final TestTimer periodic = new TestTimer("periodic", 0.1f);
		periodic.setRepeats(true);
		periodic.start(this.simulation);
		final int period = ticks(0.1f);
		steps((2 * period) + 1);
		periodic.kill(this.simulation);
		steps(5 * period);
		assertEquals(2, this.fired.size());
		assertFalse(periodic.isRunning());
	}
}
