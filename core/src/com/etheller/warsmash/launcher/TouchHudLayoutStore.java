package com.etheller.warsmash.launcher;

import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchLayout;

/**
 * Where the platform keeps the layout of the touch buttons, for the editor the game's Options menu opens. The platform
 * installs one at start; without one the menu offers no editor.
 */
public interface TouchHudLayoutStore {
	/** Keeps the layout for this and the next games. */
	void save(TouchHudLayout layout);

	/** Keeps the touch scheme (how a finger works on the world) the player chose in the game's Options. */
	default void saveTouchLayout(final TouchLayout layout) {
	}

	/** Keeps the size of the control group buttons, in percent of the usual one. */
	default void saveGroupButtons(final int percent) {
	}

	/** Keeps whether the captured mouse's pointer goes against the mouse, across and up and down. */
	default void saveMouseInverted(final boolean x, final boolean y) {
	}

	/** Whether the Hero Arena scheme shows the multiboards; they are hidden there until the player turns them on. */
	default boolean arenaMultiboard() {
		return false;
	}

	/** Keeps the player's choice of showing the multiboards in the Hero Arena scheme. */
	default void saveArenaMultiboard(final boolean shown) {
	}

	/** The Hero Arena scheme's settings as the platform keeps them. */
	default ArenaSettings arenaSettings() {
		return ArenaSettings.DEFAULTS.with(ArenaSetting.MULTIBOARD, arenaMultiboard() ? 1 : 0);
	}

	/** Keeps one of the Hero Arena scheme's settings. */
	default void saveArena(final ArenaSetting setting, final int value) {
		if (setting == ArenaSetting.MULTIBOARD) {
			saveArenaMultiboard(value != 0);
		}
	}

	/** Whether the touch schemes still in testing are offered in the game's Options. */
	default boolean experimentalControls() {
		return false;
	}

	final class Holder {
		private static volatile TouchHudLayoutStore installed;

		private Holder() {
		}

		public static void install(final TouchHudLayoutStore store) {
			installed = store;
		}

		/** The platform's store, or null. */
		public static TouchHudLayoutStore get() {
			return installed;
		}
	}
}
