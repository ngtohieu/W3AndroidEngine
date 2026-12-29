package com.etheller.warsmash.launcher;

import static com.etheller.warsmash.input.touch.ArenaSetting.ATTACK_REACH_PCT;
import static com.etheller.warsmash.input.touch.ArenaSetting.ATTACK_RESUME;
import static com.etheller.warsmash.input.touch.ArenaSetting.BRIGHT_MARKER;
import static com.etheller.warsmash.input.touch.ArenaSetting.BUTTON_HOLD_MS;
import static com.etheller.warsmash.input.touch.ArenaSetting.BUTTON_TAP_MS;
import static com.etheller.warsmash.input.touch.ArenaSetting.CAMERA_FOLLOW;
import static com.etheller.warsmash.input.touch.ArenaSetting.CAMERA_SMOOTH_MS;
import static com.etheller.warsmash.input.touch.ArenaSetting.CAST_WHEEL;
import static com.etheller.warsmash.input.touch.ArenaSetting.DENY_BUTTON;
import static com.etheller.warsmash.input.touch.ArenaSetting.DOUBLE_TAP_MS;
import static com.etheller.warsmash.input.touch.ArenaSetting.DRAG_AIM;
import static com.etheller.warsmash.input.touch.ArenaSetting.FOLLOW_CLONES;
import static com.etheller.warsmash.input.touch.ArenaSetting.FOLLOW_DISTANCE;
import static com.etheller.warsmash.input.touch.ArenaSetting.FOLLOW_HIRED;
import static com.etheller.warsmash.input.touch.ArenaSetting.FOLLOW_SUMMONS;
import static com.etheller.warsmash.input.touch.ArenaSetting.HEROES_ONLY_BUTTON;
import static com.etheller.warsmash.input.touch.ArenaSetting.HERO_BAR;
import static com.etheller.warsmash.input.touch.ArenaSetting.ITEM_PICKUP;
import static com.etheller.warsmash.input.touch.ArenaSetting.LAST_HIT_BUTTON;
import static com.etheller.warsmash.input.touch.ArenaSetting.MINION_ATTACK;
import static com.etheller.warsmash.input.touch.ArenaSetting.MINION_FOLLOW;
import static com.etheller.warsmash.input.touch.ArenaSetting.MINION_TOWER_AVOID;
import static com.etheller.warsmash.input.touch.ArenaSetting.MULTIBOARD;
import static com.etheller.warsmash.input.touch.ArenaSetting.RESELECT_HERO;
import static com.etheller.warsmash.input.touch.ArenaSetting.STICK_DEAD_ZONE;
import static com.etheller.warsmash.input.touch.ArenaSetting.STICK_TAP_MS;
import static com.etheller.warsmash.input.touch.ArenaSetting.TARGET_MARKER;

import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;

/**
 * The Hero Arena settings as the launcher's Controls tab and the game's Options show them: rows of cells, each row
 * with its gold label and its tip. The launcher and the game read the same table, so the two cannot drift apart.
 */
public enum ArenaOptions {
	MINIONS("options_arena_minions", MINION_FOLLOW, FOLLOW_SUMMONS, FOLLOW_CLONES, FOLLOW_HIRED, MINION_ATTACK,
			MINION_TOWER_AVOID, FOLLOW_DISTANCE),
	CAMERA("options_arena_camera", CAMERA_FOLLOW, CAMERA_SMOOTH_MS),
	ATTACK("options_arena_attack", ATTACK_RESUME, TARGET_MARKER, BRIGHT_MARKER, DENY_BUTTON, CAST_WHEEL,
			DRAG_AIM, ATTACK_REACH_PCT),
	EXTRA("options_arena_extra", LAST_HIT_BUTTON, HEROES_ONLY_BUTTON),
	STICK("options_arena_stick", DOUBLE_TAP_MS, BUTTON_TAP_MS, BUTTON_HOLD_MS, STICK_TAP_MS, STICK_DEAD_ZONE),
	/** Ends with the button that opens the editor of the stick and the ability buttons. */
	SCREEN("options_arena_screen", HERO_BAR, MULTIBOARD, RESELECT_HERO, ITEM_PICKUP);

	/** The row's label; its tip is the same name with _tip. */
	public final String label;
	private final ArenaSetting[] cells;

	ArenaOptions(final String label, final ArenaSetting... cells) {
		this.label = label;
		this.cells = cells;
	}

	public String tip() {
		return this.label + "_tip";
	}

	public int size() {
		return this.cells.length;
	}

	public ArenaSetting cell(final int index) {
		return this.cells[index];
	}

	/** A cell whose master check is off is not shown. */
	public static boolean shown(final ArenaSetting setting, final ArenaSettings settings) {
		return (setting.master == null) || settings.on(setting.master);
	}

	/** The string that shows a number setting's value: a time in ms or a share in percent. */
	public static String unit(final ArenaSetting setting) {
		return setting.name().endsWith("_MS") ? "options_ms" : "options_percent";
	}

	/** Whether changing the setting shows or hides other cells, so the page is laid out anew. */
	public static boolean governs(final ArenaSetting setting) {
		for (final ArenaSetting other : ArenaSetting.values()) {
			if (other.master == setting) {
				return true;
			}
		}
		return false;
	}
}
