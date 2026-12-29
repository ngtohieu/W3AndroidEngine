package com.etheller.warsmash.input.touch;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.SafeParse;
import com.etheller.warsmash.util.StringBundle;

/**
 * Gesture thresholds from the [Touch] section of warsmash.ini. Distances are kept in pixels, converted once from dp
 * with the screen density, so the recognizer itself never deals with units.
 */
public final class TouchSettings {
	/** How long a finger must rest before moving it draws a selection box instead of dragging the camera. */
	public static final long DEFAULT_BOX_HOLD_MS = 250;
	/** How far from a unit a tap still takes it; 0 turns the tap magnet off. */
	public static final float DEFAULT_MAGNET_TAP_DP = 20;
	/** The game interface's size as a fraction of its usual size; it only grows, and only as far as the screen is wide. */
	public static final float MAX_HUD_SCALE = 1.5f;
	public static final int MIN_HUD_PERCENT = 100;
	public static final int HUD_STEP_PERCENT = 5;
	/** The size of the control group buttons as a fraction of their usual size; they only grow. */
	public static final float MAX_GROUP_BUTTON_SCALE = 2;
	public static final int GROUP_BUTTON_STEP_PERCENT = 5;
	/** The widest reach of the tap magnet Options offers, in dp. */
	public static final int MAX_MAGNET_TAP_DP = 48;

	public float tapSlopPx;
	public float penSlopPx;
	public final long tapMaxMs;
	public final long longPressMs;
	public final long twoFingerWindowMs;
	public final long twoFingerTapMs;
	public final float pinchStartRatio;
	public final float pinchStepRatio;
	public float buildAimOffsetPx;
	public float ghostTapRadiusPx;
	public float palmTouchMajorPx;
	public final PalmFilter.PenFingerPolicy penFingerPolicy;
	public final PalmFilter.SizeRejection palmRejection;
	public final ControlScheme controlScheme;
	public final long doubleTapMs;
	public float doubleTapSlopPx;
	public final TouchLayout touchLayout;
	public final long boxHoldMs;
	/** How deep from the screen edge a drag in progress scrolls the camera, and how fast it goes at the very edge. */
	public float edgeScrollZonePx;
	public final float edgeScrollSpeed;
	public float magnetTapPx;
	public final float hudScale;
	public final float groupButtonScale;
	public final TouchHudLayout hudLayout;
	public final ArenaSettings arena;

	public TouchSettings(final float tapSlopPx, final float penSlopPx, final long tapMaxMs, final long longPressMs,
			final long twoFingerWindowMs, final long twoFingerTapMs, final float pinchStartRatio,
			final float pinchStepRatio, final float buildAimOffsetPx, final float ghostTapRadiusPx,
			final float palmTouchMajorPx, final PalmFilter.PenFingerPolicy penFingerPolicy,
			final PalmFilter.SizeRejection palmRejection, final ControlScheme controlScheme,
			final long doubleTapMs, final float doubleTapSlopPx) {
		this(tapSlopPx, penSlopPx, tapMaxMs, longPressMs, twoFingerWindowMs, twoFingerTapMs, pinchStartRatio,
				pinchStepRatio, buildAimOffsetPx, ghostTapRadiusPx, palmTouchMajorPx, penFingerPolicy, palmRejection,
				controlScheme, doubleTapMs, doubleTapSlopPx, TouchLayout.CLASSIC,
				DEFAULT_BOX_HOLD_MS);
	}

	public TouchSettings(final float tapSlopPx, final float penSlopPx, final long tapMaxMs, final long longPressMs,
			final long twoFingerWindowMs, final long twoFingerTapMs, final float pinchStartRatio,
			final float pinchStepRatio, final float buildAimOffsetPx, final float ghostTapRadiusPx,
			final float palmTouchMajorPx, final PalmFilter.PenFingerPolicy penFingerPolicy,
			final PalmFilter.SizeRejection palmRejection, final ControlScheme controlScheme,
			final long doubleTapMs, final float doubleTapSlopPx, final TouchLayout touchLayout, final long boxHoldMs) {
		this(tapSlopPx, penSlopPx, tapMaxMs, longPressMs, twoFingerWindowMs, twoFingerTapMs, pinchStartRatio,
				pinchStepRatio, buildAimOffsetPx, ghostTapRadiusPx, palmTouchMajorPx, penFingerPolicy, palmRejection,
				controlScheme, doubleTapMs, doubleTapSlopPx, touchLayout, boxHoldMs,
				EdgeScroll.DEFAULT_ZONE_DP, EdgeScroll.DEFAULT_SPEED, 0, 1);
	}

	public TouchSettings(final float tapSlopPx, final float penSlopPx, final long tapMaxMs, final long longPressMs,
			final long twoFingerWindowMs, final long twoFingerTapMs, final float pinchStartRatio,
			final float pinchStepRatio, final float buildAimOffsetPx, final float ghostTapRadiusPx,
			final float palmTouchMajorPx, final PalmFilter.PenFingerPolicy penFingerPolicy,
			final PalmFilter.SizeRejection palmRejection, final ControlScheme controlScheme,
			final long doubleTapMs, final float doubleTapSlopPx, final TouchLayout touchLayout, final long boxHoldMs,
			final float edgeScrollZonePx, final float edgeScrollSpeed, final float magnetTapPx,
			final float hudScale) {
		this(tapSlopPx, penSlopPx, tapMaxMs, longPressMs, twoFingerWindowMs, twoFingerTapMs, pinchStartRatio,
				pinchStepRatio, buildAimOffsetPx, ghostTapRadiusPx, palmTouchMajorPx, penFingerPolicy, palmRejection,
				controlScheme, doubleTapMs, doubleTapSlopPx, touchLayout, boxHoldMs, edgeScrollZonePx, edgeScrollSpeed,
				magnetTapPx, hudScale, new TouchHudLayout());
	}

	public TouchSettings(final float tapSlopPx, final float penSlopPx, final long tapMaxMs, final long longPressMs,
			final long twoFingerWindowMs, final long twoFingerTapMs, final float pinchStartRatio,
			final float pinchStepRatio, final float buildAimOffsetPx, final float ghostTapRadiusPx,
			final float palmTouchMajorPx, final PalmFilter.PenFingerPolicy penFingerPolicy,
			final PalmFilter.SizeRejection palmRejection, final ControlScheme controlScheme,
			final long doubleTapMs, final float doubleTapSlopPx, final TouchLayout touchLayout, final long boxHoldMs,
			final float edgeScrollZonePx, final float edgeScrollSpeed, final float magnetTapPx,
			final float hudScale, final TouchHudLayout hudLayout) {
		this(tapSlopPx, penSlopPx, tapMaxMs, longPressMs, twoFingerWindowMs, twoFingerTapMs, pinchStartRatio,
				pinchStepRatio, buildAimOffsetPx, ghostTapRadiusPx, palmTouchMajorPx, penFingerPolicy, palmRejection,
				controlScheme, doubleTapMs, doubleTapSlopPx, touchLayout, boxHoldMs, edgeScrollZonePx, edgeScrollSpeed,
				magnetTapPx, hudScale, hudLayout, ArenaSettings.DEFAULTS);
	}

	public TouchSettings(final float tapSlopPx, final float penSlopPx, final long tapMaxMs, final long longPressMs,
			final long twoFingerWindowMs, final long twoFingerTapMs, final float pinchStartRatio,
			final float pinchStepRatio, final float buildAimOffsetPx, final float ghostTapRadiusPx,
			final float palmTouchMajorPx, final PalmFilter.PenFingerPolicy penFingerPolicy,
			final PalmFilter.SizeRejection palmRejection, final ControlScheme controlScheme,
			final long doubleTapMs, final float doubleTapSlopPx, final TouchLayout touchLayout, final long boxHoldMs,
			final float edgeScrollZonePx, final float edgeScrollSpeed, final float magnetTapPx,
			final float hudScale, final TouchHudLayout hudLayout, final ArenaSettings arena) {
		this(tapSlopPx, penSlopPx, tapMaxMs, longPressMs, twoFingerWindowMs, twoFingerTapMs, pinchStartRatio,
				pinchStepRatio, buildAimOffsetPx, ghostTapRadiusPx, palmTouchMajorPx, penFingerPolicy, palmRejection,
				controlScheme, doubleTapMs, doubleTapSlopPx, touchLayout, boxHoldMs, edgeScrollZonePx, edgeScrollSpeed,
				magnetTapPx, hudScale, hudLayout, arena, 1);
	}

	public TouchSettings(final float tapSlopPx, final float penSlopPx, final long tapMaxMs, final long longPressMs,
			final long twoFingerWindowMs, final long twoFingerTapMs, final float pinchStartRatio,
			final float pinchStepRatio, final float buildAimOffsetPx, final float ghostTapRadiusPx,
			final float palmTouchMajorPx, final PalmFilter.PenFingerPolicy penFingerPolicy,
			final PalmFilter.SizeRejection palmRejection, final ControlScheme controlScheme,
			final long doubleTapMs, final float doubleTapSlopPx, final TouchLayout touchLayout, final long boxHoldMs,
			final float edgeScrollZonePx, final float edgeScrollSpeed, final float magnetTapPx,
			final float hudScale, final TouchHudLayout hudLayout, final ArenaSettings arena,
			final float groupButtonScale) {
		this.tapSlopPx = tapSlopPx;
		this.penSlopPx = penSlopPx;
		this.tapMaxMs = tapMaxMs;
		this.longPressMs = longPressMs;
		this.twoFingerWindowMs = twoFingerWindowMs;
		this.twoFingerTapMs = twoFingerTapMs;
		this.pinchStartRatio = pinchStartRatio;
		this.pinchStepRatio = pinchStepRatio;
		this.buildAimOffsetPx = buildAimOffsetPx;
		this.ghostTapRadiusPx = ghostTapRadiusPx;
		this.palmTouchMajorPx = palmTouchMajorPx;
		this.penFingerPolicy = penFingerPolicy;
		this.palmRejection = palmRejection;
		this.controlScheme = controlScheme;
		this.doubleTapMs = doubleTapMs;
		this.doubleTapSlopPx = doubleTapSlopPx;
		this.touchLayout = touchLayout;
		this.boxHoldMs = boxHoldMs;
		this.edgeScrollZonePx = edgeScrollZonePx;
		this.edgeScrollSpeed = edgeScrollSpeed;
		this.magnetTapPx = magnetTapPx;
		this.hudScale = Math.max(1, Math.min(MAX_HUD_SCALE, hudScale));
		this.hudLayout = hudLayout;
		this.arena = arena;
		this.groupButtonScale = Math.max(1, Math.min(MAX_GROUP_BUTTON_SCALE, groupButtonScale));
	}

	/**
	 * The display shows a dp in another number of pixels now: every distance grows or shrinks with it. Only the render
	 * thread, which reads them, may call it.
	 */
	void scaleDistances(final float factor) {
		this.tapSlopPx *= factor;
		this.penSlopPx *= factor;
		this.buildAimOffsetPx *= factor;
		this.ghostTapRadiusPx *= factor;
		this.palmTouchMajorPx *= factor;
		this.doubleTapSlopPx *= factor;
		this.edgeScrollZonePx *= factor;
		this.magnetTapPx *= factor;
	}

	/** @param platformScheme the scheme used when the configuration names none: touch on a phone, mouse on a PC */
	public static TouchSettings defaults(final float density, final ControlScheme platformScheme) {
		return new TouchSettings(10 * density, 4 * density, 300, 300, 150, 250, 1.3f, 1.4f, 56 * density,
				48 * density, 96 * density, PalmFilter.PenFingerPolicy.IGNORE, PalmFilter.SizeRejection.AUTO,
				platformScheme, 250, 32 * density, TouchLayout.CLASSIC,
				DEFAULT_BOX_HOLD_MS, EdgeScroll.DEFAULT_ZONE_DP * density, EdgeScroll.DEFAULT_SPEED,
				DEFAULT_MAGNET_TAP_DP * density, 1);
	}

	/** @param section the [Touch] section, or null for a file without one, which is played as an empty one is */
	public static TouchSettings fromIni(final Element section, final float density,
			final ControlScheme platformScheme) {
		final TouchSettings defaults = defaults(density, platformScheme);
		final Element touch = section != null ? section : new Element("Touch", new DataTable(StringBundle.EMPTY));
		return new TouchSettings(dp(touch, "TapSlopDp", defaults.tapSlopPx, density),
				dp(touch, "PenSlopDp", defaults.penSlopPx, density), ms(touch, "TapMaxMs", defaults.tapMaxMs),
				ms(touch, "LongPressMs", defaults.longPressMs),
				ms(touch, "TwoFingerWindowMs", defaults.twoFingerWindowMs),
				ms(touch, "TwoFingerTapMs", defaults.twoFingerTapMs),
				ratio(touch, "PinchStartRatio", defaults.pinchStartRatio),
				ratio(touch, "PinchStepRatio", defaults.pinchStepRatio),
				dp(touch, "BuildAimOffsetDp", defaults.buildAimOffsetPx, density),
				dp(touch, "GhostTapRadiusDp", defaults.ghostTapRadiusPx, density),
				dp(touch, "PalmTouchMajorDp", defaults.palmTouchMajorPx, density),
				"Allow".equalsIgnoreCase(touch.getField("PenFingerPolicy")) ? PalmFilter.PenFingerPolicy.ALLOW
						: PalmFilter.PenFingerPolicy.IGNORE,
				sizeRejection(touch.getField("PalmRejection"), defaults.palmRejection),
				controlScheme(touch, defaults.controlScheme),
				ms(touch, "DoubleTapMs", defaults.doubleTapMs),
				dp(touch, "DoubleTapSlopDp", defaults.doubleTapSlopPx, density),
				TouchLayout.parse(touch.getField("TouchLayout"), TouchLayout.DEFAULT,
					"On".equalsIgnoreCase(touch.getField("ExperimentalControls"))),
				ms(touch, "BoxHoldMs", defaults.boxHoldMs),
				dp(touch, "EdgeScrollZoneDp", defaults.edgeScrollZonePx, density),
				ratio(touch, "EdgeScrollSpeed", defaults.edgeScrollSpeed),
				Math.min(MAX_MAGNET_TAP_DP * density, dp(touch, "MagnetTapDp", defaults.magnetTapPx, density)),
				ratio(touch, "HudScale", defaults.hudScale), TouchHudLayout.parse(touch.getField("HudLayout")),
				ArenaSettings.fromIni(touch), groupButtonPercent(touch.getField("GroupButtonScale")) / 100f);
	}

	/** The older switch TouchControls=Off stays a way to ask for the mouse scheme. */
	static ControlScheme controlScheme(final Element touch, final ControlScheme fallback) {
		final String value = touch.getField("ControlScheme");
		if (value.isEmpty() && "Off".equalsIgnoreCase(touch.getField("TouchControls"))) {
			return ControlScheme.MOUSE_KEYBOARD;
		}
		return ControlScheme.parse(value, fallback);
	}

	static PalmFilter.SizeRejection sizeRejection(final String value, final PalmFilter.SizeRejection fallback) {
		if ("Off".equalsIgnoreCase(value)) {
			return PalmFilter.SizeRejection.OFF;
		}
		if ("On".equalsIgnoreCase(value)) {
			return PalmFilter.SizeRejection.ON;
		}
		if ("Auto".equalsIgnoreCase(value)) {
			return PalmFilter.SizeRejection.AUTO;
		}
		return fallback;
	}

	private static float dp(final Element touch, final String key, final float fallbackPx, final float density) {
		final float dp = number(touch.getField(key), Float.NaN);
		return Float.isNaN(dp) ? fallbackPx : Math.max(0, dp) * density;
	}

	private static long ms(final Element touch, final String key, final long fallback) {
		return milliseconds(touch.getField(key), fallback);
	}

	/** The saved size of the control group buttons in percent, on the nearest of the steps the slider has. */
	public static int groupButtonPercent(final String saved) {
		final int step = GROUP_BUTTON_STEP_PERCENT;
		final int percent = Math.round((number(saved, 1) * 100) / step) * step;
		return Math.max(100, Math.min(Math.round(MAX_GROUP_BUTTON_SCALE * 100), percent));
	}

	private static float ratio(final Element touch, final String key, final float fallback) {
		return number(touch.getField(key), fallback);
	}

	/** A number of the configuration, or the fallback for one left out or unreadable: a slip must not keep the game shut. */
	public static float number(final String value, final float fallback) {
		final float number = SafeParse.parseFloat(value, fallback);
		return SafeParse.isInRange(number) ? number : fallback;
	}

	/** A time of the configuration in milliseconds, read like {@link #number}. */
	public static long milliseconds(final String value, final long fallback) {
		return Math.max(0, Math.round(number(value, fallback)));
	}
}
