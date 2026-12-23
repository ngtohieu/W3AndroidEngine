package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/**
 * The end of a timed effect at its exact game time. Checked once a step; when the end falls inside the coming step,
 * it is left to a timer at that time, so script timers in that step still see the effect before it and no longer
 * after it (the original game ends a 0.63 s buff after 0.63 s, not at a step boundary).
 */
public final class CExactExpiry {
	private static final double TIME_EPSILON = 1e-9;

	public interface Action {
		void expire(CSimulation simulation);
	}

	/** An action of the object that has the effect, so that a check each step needs no object that holds both. */
	public interface OwnersAction<T> {
		void expire(T owner, CSimulation simulation);
	}

	private double expireTime = Double.POSITIVE_INFINITY;
	private CTimer pendingTimer;
	/** The timer of an earlier end, not queued any more, for the next one. */
	@SavedTransient
	private CTimer idleTimer;
	/** The start order of the effect, taken when it began: it comes before a script timer started after it. */
	private long startSequence;
	/**
	 * Given again by every check, never kept by the timer: a lambda is not saved, and after a load the first check
	 * of the step gives it back before the timer fires. Without a check in that step the end is left to the next one.
	 */
	@SavedTransient
	private Action action;
	/** The same for an action of the owner; without an owner the action above counts. */
	@SavedTransient
	private OwnersAction<Object> ownersAction;
	@SavedTransient
	private Object owner;

	/** Ends after the given length from now, counted like a game-time timer started now. */
	public void start(final CSimulation simulation, final double length) {
		cancel(simulation);
		final double now = CTimer.currentTime(simulation);
		this.startSequence = simulation.nextTimerSequence();
		this.expireTime = length > 0 ? CTimer.timeAfter(now, (float) length) : now;
	}

	/** Ends after exactly the given time from now. */
	public void startRemaining(final CSimulation simulation, final double remaining) {
		cancel(simulation);
		this.startSequence = simulation.nextTimerSequence();
		this.expireTime = CTimer.currentTime(simulation) + remaining;
	}

	public void never(final CSimulation simulation) {
		cancel(simulation);
		this.expireTime = Double.POSITIVE_INFINITY;
	}

	public void postpone(final CSimulation simulation, final double time) {
		cancel(simulation);
		this.expireTime += time;
	}

	public double getRemaining(final CSimulation simulation) {
		return Math.max(0, this.expireTime - CTimer.currentTime(simulation));
	}

	/** Whether {@link #check} has something to do in this step; until then the caller need not make it an action. */
	public boolean isDue(final CSimulation simulation) {
		return (this.pendingTimer != null) || ((CTimer.currentTime(simulation)
				+ WarsmashConstants.SIMULATION_STEP_TIME) > (this.expireTime + TIME_EPSILON));
	}

	/**
	 * The step's check: true when the end is already reached, so the caller ends the effect now; an end inside the
	 * coming step is handed to the action at its time.
	 */
	public boolean check(final CSimulation simulation, final Action action) {
		this.action = action;
		this.ownersAction = null;
		this.owner = null;
		return check(simulation);
	}

	@SuppressWarnings("unchecked")
	public <T> boolean check(final CSimulation simulation, final OwnersAction<T> action, final T owner) {
		this.action = null;
		this.ownersAction = (OwnersAction<Object>) action;
		this.owner = owner;
		return check(simulation);
	}

	private boolean check(final CSimulation simulation) {
		final double now = CTimer.currentTime(simulation);
		if (now >= (this.expireTime - TIME_EPSILON)) {
			cancel(simulation);
			return true;
		}
		if ((this.pendingTimer == null)
				&& ((now + WarsmashConstants.SIMULATION_STEP_TIME) > (this.expireTime + TIME_EPSILON))) {
			CTimer timer = this.idleTimer;
			this.idleTimer = null;
			if (timer == null) {
				timer = newTimer();
			}
			this.pendingTimer = timer;
			timer.startAt(simulation, this.expireTime, this.startSequence);
		}
		return false;
	}

	private CTimer newTimer() {
		return new CTimer() {
			@Override
			protected boolean isExactTiming() {
				return true;
			}

			@Override
			public void onFire(final CSimulation simulation) {
				if (CExactExpiry.this.pendingTimer == this) {
					CExactExpiry.this.pendingTimer = null;
					CExactExpiry.this.idleTimer = this;
					if (CExactExpiry.this.owner != null) {
						CExactExpiry.this.ownersAction.expire(CExactExpiry.this.owner, simulation);
					}
					else if (CExactExpiry.this.action != null) {
						CExactExpiry.this.action.expire(simulation);
					}
				}
			}
		};
	}

	public void cancel(final CSimulation simulation) {
		if (this.pendingTimer != null) {
			final CTimer timer = this.pendingTimer;
			this.pendingTimer = null;
			timer.kill(simulation);
			this.idleTimer = timer;
		}
	}
}
