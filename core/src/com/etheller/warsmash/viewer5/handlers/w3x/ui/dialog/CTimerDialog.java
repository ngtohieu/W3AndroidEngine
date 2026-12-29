package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import java.util.Locale;
import java.util.function.Consumer;

import com.badlogic.gdx.graphics.Color;
import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * A script's timer window. What the script gives it (title, colors, whether it is shown, the time it counts) is kept here
 * at once, on the simulation thread when there is one; the frames that show it are changed through the runner the setters
 * take, which hands the change to the render thread.
 */
public class CTimerDialog extends AllocatedHandle {
	private GameUI rootFrame;
	private final CTimer timer;
	private UIFrame timerDialogFrame;
	private StringFrame valueFrame;
	private StringFrame titleFrame;
	private String title;
	private boolean visible;
	private Integer titleColor;
	private Integer timeColor;
	/** Set by TimerDialogSetRealTimeRemaining: the dialog counts this down itself, also one that has a timer. */
	private boolean realTime;
	private float realTimeBase;
	private double realTimeStart;
	private float speed = 1f;
	/** The whole seconds the value frame shows, so that the text is made only when they change. */
	@SavedTransient
	private int shownSeconds = Integer.MIN_VALUE;
	/** The script destroyed the window; the interface lets go of it when the frame is played. */
	@SavedTransient
	private boolean destroyed;

	public CTimerDialog(final GameUI rootFrame, final CTimer timer, final UIFrame timerDialogFrame,
			final StringFrame valueFrame, final StringFrame titleFrame) {
		this.rootFrame = rootFrame;
		this.timer = timer;
		this.timerDialogFrame = timerDialogFrame;
		this.valueFrame = valueFrame;
		this.titleFrame = titleFrame;
	}

	/** A saved game keeps what the dialog shows; the loaded game gives it new frames to show it in. */
	public void attachFrames(final GameUI rootFrame, final UIFrame timerDialogFrame, final StringFrame valueFrame,
			final StringFrame titleFrame) {
		this.rootFrame = rootFrame;
		this.timerDialogFrame = timerDialogFrame;
		this.valueFrame = valueFrame;
		this.titleFrame = titleFrame;
		this.shownSeconds = Integer.MIN_VALUE;
		if (this.title != null) {
			setTitle(this.title, Runnable::run);
		}
		if (this.titleColor != null) {
			setTitleColor(this.titleColor, Runnable::run);
		}
		if (this.timeColor != null) {
			setTimeColor(this.timeColor, Runnable::run);
		}
		setVisible(this.visible, Runnable::run);
	}

	public UIFrame getFrame() {
		return this.timerDialogFrame;
	}

	public CTimer getTimer() {
		return this.timer;
	}

	public void setTitleColor(final int rgba, final Consumer<Runnable> frames) {
		this.titleColor = rgba;
		frames.accept(() -> {
			if (this.titleFrame != null) {
				this.titleFrame.setColor(new Color(rgba));
			}
		});
	}

	public void setTimeColor(final int rgba, final Consumer<Runnable> frames) {
		this.timeColor = rgba;
		frames.accept(() -> {
			if (this.valueFrame != null) {
				this.valueFrame.setColor(new Color(rgba));
			}
		});
	}

	public void setTitle(final String title, final Consumer<Runnable> frames) {
		this.title = title;
		final String shown = withoutTrailingSpaces(title);
		frames.accept(() -> this.rootFrame.setText(this.titleFrame, shown));
	}

	/**
	 * A title is one line unless its words wrap; the spaces a map pads it with would wrap into a second, empty line
	 * that lifts the text off the middle of the dialog.
	 */
	public static String withoutTrailingSpaces(final String text) {
		int end = text.length();
		boolean reset = false;
		if ((end >= 2) && (text.charAt(end - 2) == '|') && ((text.charAt(end - 1) == 'r') || (text.charAt(end - 1) == 'R'))) {
			reset = true;
			end -= 2;
		}
		final int keep = end;
		while ((end > 0) && (text.charAt(end - 1) == ' ')) {
			end--;
		}
		if (end == keep) {
			return text;
		}
		return reset ? text.substring(0, end) + text.substring(keep) : text.substring(0, end);
	}

	public String getTitle() {
		return this.title;
	}

	/** The seconds the dialog counts down now, or -1 when it counts nothing. */
	public float getRemainingSeconds(final CSimulation simulation) {
		if (this.realTime) {
			return getRealTimeRemaining(simulation);
		}
		return this.timer != null ? this.timer.getRemaining(simulation) : -1;
	}

	public void setValue(final GameUI rootFrame, final String value) {
		this.shownSeconds = Integer.MIN_VALUE;
		rootFrame.setText(this.valueFrame, value);
	}

	public void setVisible(final boolean visible, final Consumer<Runnable> frames) {
		this.visible = visible;
		frames.accept(() -> this.timerDialogFrame.setVisible(visible));
	}

	/** Whether the script shows the window; the same on every computer, whatever this one's interface does with it. */
	public boolean isDisplayed() {
		return this.visible;
	}

	public void markDestroyed() {
		this.destroyed = true;
	}

	public boolean isDestroyed() {
		return this.destroyed;
	}

	/** Render thread: whether its frame is shown now. */
	public boolean isVisible() {
		return this.timerDialogFrame.isVisible();
	}

	/** Sets the time the dialog shows and counts down from now, at the speed set for it. */
	public void setRealTimeRemaining(final CSimulation simulation, final float seconds) {
		this.realTime = true;
		this.realTimeBase = seconds;
		this.realTimeStart = CTimer.currentTime(simulation);
	}

	/** Scales how fast the shown time runs down; the time shown right now is kept. */
	public void setSpeed(final CSimulation simulation, final float speed) {
		if (this.realTime) {
			this.realTimeBase = getRealTimeRemaining(simulation);
			this.realTimeStart = CTimer.currentTime(simulation);
		}
		this.speed = speed;
	}

	private float getRealTimeRemaining(final CSimulation simulation) {
		final double elapsed = CTimer.currentTime(simulation) - this.realTimeStart;
		return (float) Math.max(0, this.realTimeBase - (elapsed * this.speed));
	}

	/** Shows the whole seconds the frame says the dialog counts down now; a negative number is no countdown. */
	public void update(final GameUI rootFrame, final int secondsRemaining) {
		if (this.timerDialogFrame.isVisible()) {
			if (secondsRemaining < 0) {
				return;
			}
			if (secondsRemaining == this.shownSeconds) {
				return;
			}
			this.shownSeconds = secondsRemaining;
			rootFrame.setText(this.valueFrame, String.format(Locale.ROOT, "%02d:%02d:%02d",
					secondsRemaining / 3600,
					(secondsRemaining / 60) % 60, secondsRemaining % 60));
		}
	}

}
