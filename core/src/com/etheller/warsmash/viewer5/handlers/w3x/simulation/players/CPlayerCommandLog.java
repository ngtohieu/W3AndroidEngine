package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The player commands a game applied, in order, each with the step it came after. Applying them again in the same
 * steps of the same game gives the same game.
 */
public final class CPlayerCommandLog {
	private final List<Entry> entries = new ArrayList<>();

	public void add(final int gameTurnTick, final int playerIndex, final byte[] command) {
		this.entries.add(new Entry(gameTurnTick, playerIndex, command));
	}

	public List<Entry> getEntries() {
		return Collections.unmodifiableList(this.entries);
	}

	public int size() {
		return this.entries.size();
	}

	/**
	 * The commands a player gave that are actions in the sense of an actions-per-minute count: orders, selections,
	 * dialog clicks, alliance and resource changes and minimap signals; chat, cheats, pauses, saves and the events a
	 * map's scripts read from the mouse, keyboard and frames are not.
	 */
	public int countActions(final int playerIndex) {
		int actions = 0;
		for (final Entry entry : this.entries) {
			if ((entry.playerIndex == playerIndex) && entry.isAction()) {
				actions++;
			}
		}
		return actions;
	}

	public void clear() {
		this.entries.clear();
	}

	public static final class Entry {
		private final int gameTurnTick;
		private final int playerIndex;
		private final byte[] command;

		public Entry(final int gameTurnTick, final int playerIndex, final byte[] command) {
			this.gameTurnTick = gameTurnTick;
			this.playerIndex = playerIndex;
			this.command = command;
		}

		/** The number of steps the game had made when the command was applied. */
		public int getGameTurnTick() {
			return this.gameTurnTick;
		}

		public int getPlayerIndex() {
			return this.playerIndex;
		}

		public byte[] getCommand() {
			return this.command.clone();
		}

		/** Whether the command, by the type of its first call, counts as an action; see {@link #countActions(int)}. */
		boolean isAction() {
			if (this.command.length == 0) {
				return false;
			}
			switch (this.command[0]) {
			case CPlayerCommandCodec.TARGET_ORDER:
			case CPlayerCommandCodec.POINT_ORDER:
			case CPlayerCommandCodec.GROUP_POINT_ORDER:
			case CPlayerCommandCodec.DROP_ITEM_AT_POINT_ORDER:
			case CPlayerCommandCodec.DROP_ITEM_AT_TARGET_ORDER:
			case CPlayerCommandCodec.IMMEDIATE_ORDER:
			case CPlayerCommandCodec.CANCEL_TRAINING:
			case CPlayerCommandCodec.GUI_PLAYER_EVENT:
			case CPlayerCommandCodec.SELECT_UNITS:
			case CPlayerCommandCodec.CLICK_DIALOG_BUTTON:
			case CPlayerCommandCodec.SET_ALLIANCE:
			case CPlayerCommandCodec.SET_ALLIED_VICTORY:
			case CPlayerCommandCodec.TRANSFER_RESOURCES:
			case CPlayerCommandCodec.MINIMAP_SIGNAL:
				return true;
			default:
				return false;
			}
		}

		public void applyTo(final CPlayerUnitOrderListener listener) {
			CPlayerCommandCodec.decode(this.command, listener);
		}
	}
}
