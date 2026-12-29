package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

public class CTimerSleepAction extends CTimer {
	/** How often a thread that is due is asked again while its computer player is paused. */
	private static final float PAUSED_RETRY_SECONDS = 1f;

	private final JassThread sleepingThread;
	// A computer player's script waits the exact time; a sleeping thread of an earlier save keeps whole steps.
	private boolean exact;

	public CTimerSleepAction(final JassThread sleepingThread) {
		this.sleepingThread = sleepingThread;
	}

	/** The thread of a computer player's script waits and goes on after the given time. */
	public static void sleep(final CSimulation simulation, final JassThread thread, final float seconds) {
		thread.setSleeping(true);
		final CTimerSleepAction timer = new CTimerSleepAction(thread);
		timer.setRepeats(false);
		timer.exact = true;
		timer.setTimeoutTime(seconds);
		final double now = CTimer.currentTime(simulation);
		final double due = thread.wakeTime;
		thread.wakeTime = 0;
		if ((due > 0) && (due <= now) && (due > (now - (2 * WarsmashConstants.SIMULATION_STEP_TIME)))) {
			// The next wait counts from the time the last one was due, so a loop does not drift.
			timer.startAt(simulation, CTimer.timeAfter(due, Math.max(seconds, 1e-4f)));
		}
		else {
			timer.start(simulation);
		}
	}

	@Override
	protected boolean isExactTiming() {
		return this.exact;
	}

	public JassThread getSleepingThread() {
		return this.sleepingThread;
	}

	@Override
	public void onFire(final CSimulation simulation) {
		if (simulation.isPausedComputerScript(this.sleepingThread.globalScope)) {
			setTimeoutTime(PAUSED_RETRY_SECONDS);
			start(simulation);
			return;
		}
		this.sleepingThread.wakeTime = this.exact ? getQueueTime() : 0;
		this.sleepingThread.setSleeping(false);
	}

}
