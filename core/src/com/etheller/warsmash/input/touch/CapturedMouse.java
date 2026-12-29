package com.etheller.warsmash.input.touch;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;

/**
 * A mouse whose pointer the platform has captured: it reports only how far it moved, so the pointer is kept here, at
 * the screen edges like a desktop cursor, and never reaches the system's edge areas that pull in its own bars. Samples
 * arrive on the platform's thread and are replayed on the render thread, where they drive whichever screen owns libGDX
 * input as the mouse would.
 */
public final class CapturedMouse {
	private static final int BUTTON_PRIMARY = 1;
	private static final int BUTTON_SECONDARY = 2;
	private static final int BUTTON_TERTIARY = 4;

	private static final class Sample {
		final float dx;
		final float dy;
		final int buttons;
		final float scrollX;
		final float scrollY;

		Sample(final float dx, final float dy, final int buttons, final float scrollX, final float scrollY) {
			this.dx = dx;
			this.dy = dy;
			this.buttons = buttons;
			this.scrollX = scrollX;
			this.scrollY = scrollY;
		}
	}

	/** Pointer speed steps like a mouse's DPI stages: the pixels the pointer moves per pixel the mouse reports. */
	private static final float[] SENSITIVITY_FACTORS = { 0.5f, 0.75f, 1.0f, 2.0f, 4.0f, 6.0f, 8.0f, 10.0f, 13.0f,
			16.0f };
	public static final int SENSITIVITY_STEPS = SENSITIVITY_FACTORS.length;
	public static final int DEFAULT_SENSITIVITY_STEP = 3;

	private static final Queue<Sample> samples = new ConcurrentLinkedQueue<>();
	private static volatile boolean active;
	private static volatile boolean activeChanged;
	private static volatile float sensitivity = SENSITIVITY_FACTORS[DEFAULT_SENSITIVITY_STEP - 1];
	private static volatile boolean invertX;
	private static volatile boolean invertY;
	private static float x;
	private static float y;
	private static int buttons;
	/** Those that went down while a finger had the press; they do nothing until they are up again. */
	private static int ignored;
	private static final WheelSteps wheelX = new WheelSteps();
	private static final WheelSteps wheelY = new WheelSteps();

	private CapturedMouse() {
	}

	/** The platform started or stopped delivering the mouse as relative motion. */
	public static void setActive(final boolean captured) {
		if (active != captured) {
			active = captured;
			activeChanged = true;
			VirtualCursor.setMouseCaptured(captured);
		}
	}

	/** @param step 1 to {@link #SENSITIVITY_STEPS}; anything else is clamped to the range */
	public static void setSensitivityStep(final int step) {
		sensitivity = sensitivityFactor(step);
	}

	static float sensitivityFactor(final int step) {
		return SENSITIVITY_FACTORS[Math.max(1, Math.min(SENSITIVITY_STEPS, step)) - 1];
	}

	/** Whether the pointer goes against the mouse across and up and down the screen; not the wheel. */
	public static void setInverted(final boolean horizontal, final boolean vertical) {
		invertX = horizontal;
		invertY = vertical;
	}

	public static boolean isInvertedX() {
		return invertX;
	}

	public static boolean isInvertedY() {
		return invertY;
	}

	/** @return the step the text names, or the default for a missing or unreadable value */
	public static int parseSensitivityStep(final String value) {
		try {
			return Math.max(1, Math.min(SENSITIVITY_STEPS, Integer.parseInt(value.trim())));
		}
		catch (final RuntimeException e) {
			return DEFAULT_SENSITIVITY_STEP;
		}
	}

	public static boolean isActive() {
		return active;
	}

	/** Whether a button is down that the screen knows of; render thread only. */
	static boolean isPressed() {
		return buttons != 0;
	}

	/**
	 * @param dx      relative motion in screen pixels
	 * @param buttons the buttons held, as the platform's primary (1), secondary (2) and tertiary (4) bits
	 * @param scrollX wheel steps, positive to the right
	 * @param scrollY wheel steps, positive upwards
	 */
	public static void post(final float dx, final float dy, final int buttons, final float scrollX,
			final float scrollY) {
		samples.add(new Sample(dx, dy, buttons, scrollX, scrollY));
	}

	/** Replays what arrived since the last frame; render thread only. */
	public static void drain() {
		if (activeChanged) {
			activeChanged = false;
			if (active) {
				x = VirtualCursor.isMouseOver() ? VirtualCursor.getMouseX() : (Gdx.graphics.getWidth() / 2f);
				y = VirtualCursor.isMouseOver() ? VirtualCursor.getMouseY() : (Gdx.graphics.getHeight() / 2f);
			}
			else {
				samples.clear();
				releaseAll();
				return;
			}
		}
		Sample sample;
		while ((sample = samples.poll()) != null) {
			replay(sample);
		}
	}

	private static void replay(final Sample sample) {
		final InputProcessor processor = Gdx.input.getInputProcessor();
		final int maxX = Math.max(0, Gdx.graphics.getWidth() - 1);
		final int maxY = Math.max(0, Gdx.graphics.getHeight() - 1);
		final boolean moved = (sample.dx != 0) || (sample.dy != 0);
		final MouseDirection direction = TouchInputRouter.mouseDirection();
		final float across = direction.x(sample.dx, sample.dy) * (invertX ? -sensitivity : sensitivity);
		final float down = direction.y(sample.dx, sample.dy) * (invertY ? -sensitivity : sensitivity);
		x = Math.max(0, Math.min(maxX, x + across));
		y = Math.max(0, Math.min(maxY, y + down));
		if (TouchInputRouter.isScreenTouched()) {
			ignored |= sample.buttons;
			return;
		}
		ignored &= sample.buttons;
		final int held = sample.buttons & ~ignored;
		VirtualCursor.setFingerInput(false);
		final int screenX = Math.round(x);
		final int screenY = Math.round(y);
		VirtualCursor.moveTo(screenX, screenY);
		VirtualCursor.mouseAt(screenX, screenY);
		if (processor == null) {
			buttons = held;
			return;
		}
		if (moved) {
			if (buttons != 0) {
				processor.touchDragged(screenX, screenY, 0);
			}
			else {
				processor.mouseMoved(screenX, screenY);
			}
		}
		final int changed = buttons ^ held;
		for (int bit = 1; bit <= BUTTON_TERTIARY; bit <<= 1) {
			if ((changed & bit) != 0) {
				if ((held & bit) != 0) {
					processor.touchDown(screenX, screenY, 0, libGdxButton(bit));
				}
				else {
					processor.touchUp(screenX, screenY, 0, libGdxButton(bit));
				}
			}
		}
		buttons = held;
		if ((sample.scrollX != 0) || (sample.scrollY != 0)) {
			final int stepX = wheelX.turned(sample.scrollX);
			final int stepY = wheelY.turned(sample.scrollY);
			if ((stepX != 0) || (stepY != 0)) {
				processor.scrolled(-stepX, -stepY);
			}
		}
	}

	private static void releaseAll() {
		final InputProcessor processor = Gdx.input.getInputProcessor();
		if ((processor != null) && (buttons != 0)) {
			final int screenX = Math.round(x);
			final int screenY = Math.round(y);
			for (int bit = 1; bit <= BUTTON_TERTIARY; bit <<= 1) {
				if ((buttons & bit) != 0) {
					processor.touchUp(screenX, screenY, 0, libGdxButton(bit));
				}
			}
		}
		buttons = 0;
		ignored = 0;
	}

	private static int libGdxButton(final int bit) {
		switch (bit) {
		case BUTTON_SECONDARY:
			return Input.Buttons.RIGHT;
		case BUTTON_TERTIARY:
			return Input.Buttons.MIDDLE;
		case BUTTON_PRIMARY:
		default:
			return Input.Buttons.LEFT;
		}
	}
}
