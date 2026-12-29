package com.etheller.warsmash.input.touch;

import java.util.Locale;

/**
 * The player's settings of the Hero Arena touch scheme, each a key of the [Touch] section of warsmash.ini. A check is
 * stored On or Off, a number as a whole value; a setting the file leaves out keeps the scheme's own behaviour.
 */
public enum ArenaSetting {
	MINION_FOLLOW("ArenaMinionFollow", true, null),
	FOLLOW_SUMMONS("ArenaFollowSummons", true, MINION_FOLLOW),
	FOLLOW_CLONES("ArenaFollowClones", true, MINION_FOLLOW),
	FOLLOW_HIRED("ArenaFollowHired", true, MINION_FOLLOW),
	MINION_ATTACK("ArenaMinionAttack", true, MINION_FOLLOW),
	MINION_TOWER_AVOID("ArenaMinionTowerAvoid", true, MINION_FOLLOW),
	/** Scales how far behind the hero the minions walk and how far apart they stand. */
	FOLLOW_DISTANCE("ArenaFollowDistance", 100, 50, 200, 10, MINION_FOLLOW),
	CAMERA_FOLLOW("ArenaCameraFollow", true, null),
	/** The time constant of the camera's glide after the hero. */
	CAMERA_SMOOTH_MS("ArenaCameraSmoothMs", 150, 50, 400, 50, CAMERA_FOLLOW),
	ATTACK_RESUME("ArenaAttackResume", true, null),
	TARGET_MARKER("ArenaTargetMarker", true, null),
	DENY_BUTTON("ArenaDenyButton", true, null),
	/** A drag from a skill or item with a target aims it: the way and length of the drag are those on the ground. */
	CAST_WHEEL("ArenaCastWheel", true, null),
	/** While a skill is aimed the camera leans toward the spot, and a finger back on its button calls it off. */
	DRAG_AIM("ArenaDragAim", false, CAST_WHEEL),
	/** The button that attacks an enemy one hit kills. */
	LAST_HIT_BUTTON("ArenaLastHitButton", false, null),
	/** The button that keeps the Attack button and aimed skills to enemy heroes while it is on. */
	HEROES_ONLY_BUTTON("ArenaHeroesOnlyButton", false, null),
	/** Scales how far past its attack range the Attack button looks for a target. */
	ATTACK_REACH_PCT("ArenaAttackReachPct", 100, 50, 200, 10, null),
	/** One time for every double tap of the scheme's buttons (Attack, minions). */
	DOUBLE_TAP_MS("ArenaDoubleTapMs", 320, 200, 500, 20, null),
	/** How long a finger may rest on a button of the scheme and still tap it. */
	BUTTON_TAP_MS("ArenaButtonTapMs", 350, 150, 600, 50, null),
	/** How long a finger rests on a button of the scheme before it counts as held. */
	BUTTON_HOLD_MS("ArenaButtonHoldMs", 450, 200, 800, 50, null),
	/** How long a finger may rest on the stick ring without moving and still tap it. */
	STICK_TAP_MS("ArenaStickTapMs", 250, 100, 500, 50, null),
	STICK_DEAD_ZONE("ArenaStickDeadZone", 12, 0, 30, 1, null),
	HERO_BAR("ArenaHeroBar", true, null),
	MULTIBOARD("ArenaMultiboard", false, null),
	RESELECT_HERO("ArenaReselectHero", true, null),
	/** The round button that stands over an item on the ground and sends the hero to pick it up. */
	ITEM_PICKUP("ArenaItemPickup", true, null),
	/** The mark on the locked target shines over the picture under it. */
	BRIGHT_MARKER("ArenaBrightMarker", false, TARGET_MARKER);

	public final String key;
	public final boolean check;
	public final int fallback;
	public final int min;
	public final int max;
	public final int step;
	/** The check that has to be on for this setting to matter, or null. */
	public final ArenaSetting master;

	ArenaSetting(final String key, final boolean fallback, final ArenaSetting master) {
		this(key, true, fallback ? 1 : 0, 0, 1, 1, master);
	}

	ArenaSetting(final String key, final int fallback, final int min, final int max, final int step,
			final ArenaSetting master) {
		this(key, false, fallback, min, max, step, master);
	}

	ArenaSetting(final String key, final boolean check, final int fallback, final int min, final int max,
			final int step, final ArenaSetting master) {
		this.key = key;
		this.check = check;
		this.fallback = fallback;
		this.min = min;
		this.max = max;
		this.step = step;
		this.master = master;
	}

	/** The value in range and on a step. */
	public int clamp(final int value) {
		final int inRange = Math.max(this.min, Math.min(this.max, value));
		return this.min + (Math.round((inRange - this.min) / (float) this.step) * this.step);
	}

	/** A stored text as a value; an empty or unreadable one is the fallback. */
	public int parse(final String stored) {
		final String text = stored == null ? "" : stored.trim();
		if (this.check) {
			if ("On".equalsIgnoreCase(text) || "1".equals(text)) {
				return 1;
			}
			if ("Off".equalsIgnoreCase(text) || "0".equals(text)) {
				return 0;
			}
			return this.fallback;
		}
		try {
			return clamp(Math.round(Float.parseFloat(text)));
		}
		catch (final NumberFormatException e) {
			return this.fallback;
		}
	}

	public String format(final int value) {
		return this.check ? (value != 0 ? "On" : "Off") : Integer.toString(clamp(value));
	}

	/** The name of the setting in the launcher's strings: options_arena_ and the lower case constant name. */
	public String label() {
		return "options_arena_" + name().toLowerCase(Locale.ROOT);
	}
}
