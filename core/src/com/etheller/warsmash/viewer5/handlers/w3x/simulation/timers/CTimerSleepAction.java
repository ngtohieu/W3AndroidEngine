package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

public class CTimerSleepAction extends CTimer {
	/** How often a thread that is due is asked again while its computer player is paused. */
	private static final float PAUSED_RETRY_SECONDS = 1f;

	private final JassThread sleepingThread;

	public CTimerSleepAction(final JassThread sleepingThread) {
		this.sleepingThread = sleepingThread;
	}

	/** The thread waits and goes on after the given time. */
	public static void sleep(final CSimulation simulation, final JassThread thread, final float seconds) {
		thread.setSleeping(true);
		final CTimerSleepAction timer = new CTimerSleepAction(thread);
		timer.setRepeats(false);
		timer.setTimeoutTime(seconds);
		timer.start(simulation);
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
		this.sleepingThread.setSleeping(false);
	}

}
