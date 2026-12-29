package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import java.util.Set;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.Log;

public abstract class CTimer implements SavedAddedFields {
	private static final float MIN_SAME_TICK_TIMEOUT = 0.001f;
	/**
	 * A length read from data or a script as a decimal number of seconds is a float a little under it (0.65 is
	 * 12.9999995 steps), so it is counted with this much slack to keep its last step; the float's own error grows
	 * with the length, so the slack does too (past 1024 s a fixed one is too small).
	 */
	private static final double WHOLE_STEP_SLACK = 1e-3;
	private static final double WHOLE_STEP_RELATIVE_SLACK = 2e-7;
	private static final int EXACT_LENGTH_MAX_DECIMALS = 6;
	/** Half of a float's relative precision: a decimal this close to a float is the one it was written as. */
	private static final double FLOAT_HALF_RELATIVE_PRECISION = 0x1p-24;
	/** The shortest wait a game-time timer has: one started with 0 s still comes after the time it was started at. */
	private static final float MIN_EXACT_LENGTH = 1e-4f;
	/**
	 * Game-time expiries are float seconds counted from the start of a 300 s span, so they keep their precision in a
	 * long game; one past the span's end is carried into the next span without loss.
	 */
	private static final double TIME_SPAN = 300;
	/** A script timer longer than this waits in whole parts of it, then the rest. */
	private static final float SCRIPT_TIMER_PART = 120f;
	/** Float steps in a second between 256 and 512 s, where the largest sums within a span lie. */
	private static final double PART_SUM_STEPS = 0x1p15;

	private int engineFireTick;
	private double dueTime;
	private long sequence;
	private double scheduleTime;
	private float timeoutTime;
	private float segmentTime;
	private boolean running = false;
	private boolean repeats;
	private boolean paused;
	private float pausedElapsed;
	private float pausedRemaining;
	private int resumedFiresLeft;
	private int generation;
	private byte queueState;
	/** Kept by {@link CTimerQueue}: the timer's place in it and the key it was queued with. */
	int queueIndex;
	int queuedTick;
	double queuedTime;
	long queuedSequence;
	long queuedOrder;

	/** Where the simulation keeps this timer: {@link CSimulation#TIMER_NOT_QUEUED} and its siblings; set only by it. */
	public byte getQueueState() {
		return this.queueState;
	}

	public void setQueueState(final byte queueState) {
		this.queueState = queueState;
	}

	public void setTimeoutTime(final float timeoutTime) {
		this.timeoutTime = timeoutTime;
	}

	public void resetTimeoutTime(final float timeoutTime) {
		this.timeoutTime = timeoutTime;
		this.segmentTime = timeoutTime;
		if (isExactTiming()) {
			this.dueTime = dueAfter(this.scheduleTime, timeoutTime);
			this.engineFireTick = fireTickOf(this.dueTime);
		}
		else {
			this.engineFireTick = (int) Math.round(this.scheduleTime / WarsmashConstants.SIMULATION_STEP_TIME)
					+ wholeSteps(timeoutTime);
			this.dueTime = this.engineFireTick * (double) WarsmashConstants.SIMULATION_STEP_TIME;
		}
	}

	public boolean hasExactTiming() {
		return isExactTiming();
	}

	/**
	 * A timer that only drives the display (it reads the simulation, never changes it). The determinism checksum
	 * leaves it out, so a build that does that work somewhere else hashes the same.
	 */
	public boolean isRenderOnly() {
		return false;
	}

	/** The game time the timer was last started at. */
	public double getScheduleTime() {
		return this.scheduleTime;
	}

	public boolean isRepeats() {
		return this.repeats;
	}

	public boolean isPaused() {
		return this.paused;
	}

	public boolean isRunning() {
		return this.running;
	}

	public int getGeneration() {
		return this.generation;
	}

	public float getTimeoutTime() {
		return this.timeoutTime;
	}

	/**
	 * Script timers expire at their exact time, several times within one simulation step if the timeout is shorter
	 * than the step; engine timers keep whole steps.
	 */
	protected boolean isExactTiming() {
		return false;
	}

	/** Whether a resumed periodic timer comes once more after a full period (1.29: not one that has no callback). */
	protected boolean firesAgainAfterResume() {
		return true;
	}

	/** A script timer: a long wait is counted in parts of {@link #SCRIPT_TIMER_PART}, which round on their own. */
	protected boolean waitsInParts() {
		return false;
	}

	private boolean isCountedInParts(final float length) {
		return waitsInParts() && (length >= SCRIPT_TIMER_PART);
	}

	/** A game-time timer started inside another one's callback that is due by the end of the step fires in it. */
	public boolean canFireInCurrentTick() {
		return isExactTiming();
	}

	/** Start order: the earlier started of two timers due at the same time fires first; a periodic one keeps its own. */
	public long getSequence() {
		return this.sequence;
	}

	private static double now(final CSimulation simulation) {
		// Inside an exact timer's callback the game clock reads that timer's expiry time, not the step's (1.29: a
		// timer started there counts from it).
		final double firingExactTime = simulation.getTimerFiringExactTime();
		if (!Double.isNaN(firingExactTime)) {
			return firingExactTime;
		}
		return simulation.getGameTurnTick() * (double) WarsmashConstants.SIMULATION_STEP_TIME;
	}

	/** The game time now: a step's start in the unit update, a timer's expiry inside its callback. */
	public static double currentTime(final CSimulation simulation) {
		return now(simulation);
	}

	/** Time this timer is ordered by among those of its step: its exact expiry, or its step's end for a step timer. */
	public final double getQueueTime() {
		return this.dueTime;
	}

	/** One-shot expiry at the given game time, which may lie inside a step. */
	public void startAt(final CSimulation simulation, final double time) {
		startAt(simulation, time, 0);
	}

	/** As above, ordered among timers due at the same time by a start order taken earlier (0: by this start). */
	public void startAt(final CSimulation simulation, final double time, final long startSequence) {
		this.repeats = false;
		this.resumedFiresLeft = 0;
		final double now = now(simulation);
		this.sequence = (startSequence > 0) ? startSequence : simulation.nextTimerSequence();
		scheduleUntil(simulation, now, (float) Math.max(0, time - now), Math.max(now, time));
	}

	/** A timer of the engine's own turns (not one a script started) goes before script timers due at the same time. */
	protected boolean firesBeforeScriptTimersDueTogether() {
		return false;
	}

	public void start(final CSimulation simulation) {
		this.resumedFiresLeft = 0;
		this.sequence = firesBeforeScriptTimersDueTogether() ? 0 : simulation.nextTimerSequence();
		schedule(simulation, now(simulation), this.timeoutTime);
	}

	public void startRepeatingTimerWithDelay(final CSimulation simulation, final float delay) {
		this.repeats = true;
		this.resumedFiresLeft = 0;
		this.sequence = simulation.nextTimerSequence();
		schedule(simulation, now(simulation), delay);
	}

	private void schedule(final CSimulation simulation, final double startTime, final float length) {
		scheduleUntil(simulation, startTime, length, isExactTiming() ? dueAfter(startTime, length) : 0);
	}

	private void scheduleUntil(final CSimulation simulation, final double startTime, final float length,
			final double due) {
		this.generation++;
		this.running = true;
		this.paused = false;
		this.scheduleTime = startTime;
		this.segmentTime = length;
		final int currentTick = simulation.getGameTurnTick();
		if (isExactTiming()) {
			this.dueTime = due;
			this.engineFireTick = Math.max(currentTick, fireTickOf(due));
		}
		else {
			this.engineFireTick = currentTick + wholeSteps(length);
			this.dueTime = this.engineFireTick * (double) WarsmashConstants.SIMULATION_STEP_TIME;
		}
		simulation.registerTimer(this);
	}

	private static int fireTickOf(final double time) {
		return (int) Math.ceil((time / WarsmashConstants.SIMULATION_STEP_TIME) - 1e-3);
	}

	/**
	 * The game time a wait of the given length started at the given time ends at, as the original game counts it:
	 * float seconds within the current span, each addition rounded toward zero, never less than a tenth of a
	 * millisecond.
	 */
	private double dueAfter(final double startTime, final float length) {
		float remaining = Math.max(length, MIN_EXACT_LENGTH);
		double time = startTime;
		if (isCountedInParts(remaining)) {
			final int parts = ((int) remaining) / (int) SCRIPT_TIMER_PART;
			remaining = Math.max(remaining % SCRIPT_TIMER_PART, MIN_EXACT_LENGTH);
			time = timeAfterParts(time, parts);
		}
		return timeAfter(time, remaining);
	}

	/**
	 * A game time after that many whole parts of a long wait, each added by {@link #timeAfter}. No bit is dropped any
	 * more once the time is a multiple of the float step of a sum past 256 s, which takes a few parts at most, so the
	 * rest of them, millions for a timer started for good, are added at once.
	 */
	static double timeAfterParts(final double startTime, final int parts) {
		double time = startTime;
		int left = parts;
		while ((left > 0) && ((time * PART_SUM_STEPS) != Math.rint(time * PART_SUM_STEPS))) {
			time = timeAfter(time, SCRIPT_TIMER_PART);
			left--;
		}
		return time + (left * (double) SCRIPT_TIMER_PART);
	}

	/** A game time plus a float length, counted within the 300 s span the time is in (its end belongs to it). */
	public static double timeAfter(final double time, final float length) {
		final double spanStart = time > TIME_SPAN ? (Math.ceil(time / TIME_SPAN) - 1) * TIME_SPAN : 0;
		final double inSpan = time - spanStart;
		float start = (float) inSpan;
		if (start > inSpan) {
			start = Math.nextDown(start);
		}
		return spanStart + addTowardZero(start, length);
	}

	/**
	 * Float addition of two lengths or times (not negative) that drops the bits that do not fit instead of rounding
	 * them. Their exact sum fits a double, so it is the double sum rounded down to a float.
	 */
	static float addTowardZero(final float a, final float b) {
		final double sum = (double) a + (double) b;
		final float rounded = (float) sum;
		return rounded > sum ? Math.nextDown(rounded) : rounded;
	}

	/** Whole simulation steps in a length of seconds, the part of a step left over dropped. */
	public static int wholeSteps(final double seconds) {
		final double steps = seconds / WarsmashConstants.SIMULATION_STEP_TIME;
		return (int) (steps + stepSlack(steps));
	}

	/** Simulation steps needed to cover a length of seconds, a part of a step counted as a whole one. */
	public static int ceilSteps(final double seconds) {
		final double steps = seconds / WarsmashConstants.SIMULATION_STEP_TIME;
		return (int) Math.ceil(steps - stepSlack(steps));
	}

	/**
	 * A length in seconds as the decimal it was given as (0.63f is 0.6299999952); the original game ends timed
	 * effects and lands swing and cast points after exactly that.
	 */
	public static double exactLength(final double seconds) {
		if (seconds <= 0) {
			return 0;
		}
		final double tolerance = seconds * FLOAT_HALF_RELATIVE_PRECISION;
		double scale = 1;
		for (int decimals = 0; decimals <= EXACT_LENGTH_MAX_DECIMALS; decimals++) {
			final double decimal = Math.rint(seconds * scale) / scale;
			if (Math.abs(decimal - seconds) <= tolerance) {
				return decimal;
			}
			scale *= 10;
		}
		return seconds;
	}

	private static double stepSlack(final double steps) {
		return Math.min(0.5, WHOLE_STEP_SLACK + (Math.abs(steps) * WHOLE_STEP_RELATIVE_SLACK));
	}

	public void pause(final CSimulation simulation) {
		if (!this.paused) {
			this.pausedElapsed = getElapsed(simulation);
			this.pausedRemaining = getRemaining(simulation);
		}
		this.paused = true;
		this.running = false;
		this.resumedFiresLeft = 0;
		this.generation++;
		simulation.unregisterTimer(this);
	}

	public void kill(final CSimulation simulation) {
		this.pause(simulation);
		this.repeats = false;
	}

	/**
	 * Measured on 1.29: on a running timer, and on a periodic one in its own expiry, it does nothing; a one-shot timer
	 * that has expired counts as paused with nothing left, so it fires at once.
	 */
	public void resume(final CSimulation simulation) {
		if (this.running || (this.repeats && !this.paused)) {
			return;
		}
		if (!this.paused) {
			this.pausedElapsed = getElapsed(simulation);
			this.pausedRemaining = getRemaining(simulation);
		}
		// 1.29: a resumed periodic timer fires after what was left, once more after a full period, then stops and
		// reads as paused again.
		this.resumedFiresLeft = (this.repeats && firesAgainAfterResume()) ? 2 : 1;
		this.sequence = simulation.nextTimerSequence();
		schedule(simulation, now(simulation), this.pausedRemaining);
	}

	public float getElapsed(final CSimulation simulation) {
		if (this.paused) {
			return this.pausedElapsed;
		}
		final double elapsed = now(simulation) - this.scheduleTime;
		return (float) Math.max(0, Math.min(elapsed, this.segmentTime));
	}

	public float getRemaining(final CSimulation simulation) {
		if (this.paused) {
			return this.pausedRemaining;
		}
		return this.segmentTime - getElapsed(simulation);
	}

	public void setRepeats(final boolean repeats) {
		this.repeats = repeats;
	}

	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		// A timer of an earlier save is due at the step it was queued for.
		if (fieldNames.contains("dueTime")) {
			this.dueTime = this.engineFireTick * (double) WarsmashConstants.SIMULATION_STEP_TIME;
		}
	}

	public int getEngineFireTick() {
		return this.engineFireTick;
	}

	public abstract void onFire(final CSimulation simulation);

	public void fire(final CSimulation simulation) {
		// its implied that we will have "unregisterTimer" happen automatically
		// before this is called
		this.running = false;
		// the value of this.repeats is snapshotted before firing, because it is allowed
		// to change
		// while firing (we might recycle this timer object)
		final boolean repeats = this.repeats;
		final double firedAt = isExactTiming() ? this.dueTime : this.scheduleTime + this.segmentTime;
		final double outerTime = simulation.getTimerFiringExactTime();
		if (isExactTiming()) {
			// A timer that could not fire in the step of its expiry (a 0 s one) fires at the start of a later step,
			// so that what it starts does not count from a time before the steps already gone.
			final double stepEnd = simulation.getGameTurnTick() * (double) WarsmashConstants.SIMULATION_STEP_TIME;
			simulation.setTimerFiringExactTime(
					Math.min(Math.max(firedAt, stepEnd - WarsmashConstants.SIMULATION_STEP_TIME), stepEnd));
		}
		// 1.29: a long periodic timer already counts its next period when its expiry is handled (paused there it keeps the
		// whole period and waits it once resumed), a shorter one only starts it afterwards. A resumed timer reads what it
		// was paused with again in its expiry, and a pause there keeps that.
		final boolean countsNextPeriod = repeats && (this.resumedFiresLeft == 0) && isCountedInParts(this.timeoutTime);
		if (countsNextPeriod) {
			schedule(simulation, firedAt, this.timeoutTime);
		}
		else if (this.resumedFiresLeft > 0) {
			this.paused = true;
		}
		final int generation = this.generation;
		final long start = PerfStats.ENABLED ? System.nanoTime() : 0;
		try {
			onFire(simulation);
			if (PerfStats.ENABLED) {
				final long end = System.nanoTime();
				final String slow = PerfStats.slowTimerReport(end - start, end);
				if (slow != null) {
					Log.warn(slow + getClass().getName());
				}
			}
		}
		finally {
			simulation.setTimerFiringExactTime(outerTime);
		}
		if (countsNextPeriod || (generation != this.generation)) {
			return;
		}
		if (this.resumedFiresLeft > 0) {
			this.resumedFiresLeft--;
			if (this.resumedFiresLeft == 0) {
				return;
			}
		}
		if (repeats) {
			// The next period counts from this expiry and keeps the timer's place among timers due at the same time.
			if (isExactTiming() && (this.timeoutTime >= MIN_SAME_TICK_TIMEOUT)) {
				schedule(simulation, firedAt, this.timeoutTime);
			}
			else {
				schedule(simulation, now(simulation), this.timeoutTime);
			}
		}
	}
}
