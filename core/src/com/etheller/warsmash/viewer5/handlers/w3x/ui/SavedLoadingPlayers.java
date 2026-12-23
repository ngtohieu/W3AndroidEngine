package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManagerEntry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreference;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The players a saved game's loading screen lists before the game is set up, from the player slots of its header: the
 * same ones the start then puts on the map's configuration.
 */
final class SavedLoadingPlayers {
	private SavedLoadingPlayers() {
	}

	/**
	 * @param localPlayerIndex the local player of the save; one that is no playing user marks no row
	 * @return the playing users and computers by slot; empty when the header has none (a save from before they were kept)
	 */
	static List<Row> rows(final List<SavedGame.PlayerSlot> slots, final int localPlayerIndex, final int maxPlayers,
			final CRaceManager races) {
		final SavedGame.PlayerSlot[] bySlot = new SavedGame.PlayerSlot[maxPlayers];
		for (final SavedGame.PlayerSlot slot : slots) {
			if ((slot.index >= 0) && (slot.index < maxPlayers)) {
				bySlot[slot.index] = slot;
			}
		}
		final List<Row> rows = new ArrayList<>();
		for (final SavedGame.PlayerSlot slot : bySlot) {
			if ((slot == null) || (slot.slotState != CPlayerSlotState.PLAYING)
					|| ((slot.controller != CMapControl.USER) && (slot.controller != CMapControl.COMPUTER))) {
				continue;
			}
			final boolean computer = slot.controller == CMapControl.COMPUTER;
			rows.add(new Row(slot, computer, !computer && (slot.index == localPlayerIndex),
					raceKey(slot.racePreferences, races)));
		}
		return rows;
	}

	/** The local player's row, or null. */
	static Row local(final List<Row> rows) {
		for (final Row row : rows) {
			if (row.local) {
				return row;
			}
		}
		return null;
	}

	private static String raceKey(final int racePreferences, final CRaceManager races) {
		for (int i = 0; i < races.getEntryCount(); i++) {
			final CRaceManagerEntry entry = races.get(i);
			final CRacePreference preference = races.getRacePreferenceById(entry.getRacePrefId());
			if ((racePreferences & preference.getBitMaskValue()) != 0) {
				return entry.getKey();
			}
		}
		return null;
	}

	static final class Row {
		final int slot;
		final String name;
		final int color;
		final int team;
		final boolean computer;
		/** Null for a player without an AI difficulty. */
		final AIDifficulty aiDifficulty;
		final boolean local;
		/** The race as the race manager names it; null for random. */
		final String raceKey;

		private Row(final SavedGame.PlayerSlot slot, final boolean computer, final boolean local,
				final String raceKey) {
			this.slot = slot.index;
			this.name = slot.name;
			this.color = slot.color;
			this.team = slot.team;
			this.computer = computer;
			this.aiDifficulty = slot.aiDifficulty;
			this.local = local;
			this.raceKey = raceKey;
		}
	}
}
