package com.etheller.warsmash.desktop.launcher;

import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.launcher.GameCatalog;

/** The menu of who plays a slot of the Custom Game page, for the slots that are not the player's own. */
final class SlotTypeMenu {
	private SlotTypeMenu() {
	}

	/** A user slot also offers the player's own name: choosing it moves the player to this slot (and its team). */
	static String[] items(final CustomGame lobby, final GameCatalog.MapDetails details, final int index,
			final String[] types, final String player) {
		if (!lobby.canTake(details, index)) {
			return types;
		}
		final String[] items = java.util.Arrays.copyOf(types, types.length + 1);
		items[types.length] = player;
		return items;
	}

	static void choose(final CustomGame lobby, final GameCatalog.MapDetails details, final int index,
			final int choice) {
		if (choice >= CustomGame.SLOT_TYPES.length) {
			lobby.take(details, index);
		}
		else {
			lobby.setType(details, index, choice);
		}
	}
}
