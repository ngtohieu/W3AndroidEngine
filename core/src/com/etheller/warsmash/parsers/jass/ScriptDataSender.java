package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** The one way data of a script leaves this player's machine: as a command of the player, which every machine gets. */
final class ScriptDataSender {
	private final War3MapViewer viewer;
	private final WarsmashUI ui;

	ScriptDataSender(final War3MapViewer viewer, final WarsmashUI ui) {
		this.viewer = viewer;
		this.ui = ui;
	}

	/** Whether there is a command stream at all; without an interface there is none. */
	boolean canSend() {
		return listener() != null;
	}

	private CPlayerUnitOrderListener listener() {
		return this.ui == null ? null : this.ui.getUnitOrderListener();
	}

	void send(final String givenPrefix, final String givenData) {
		final String prefix = asSent(givenPrefix);
		final String data = asSent(givenData);
		// Kept in a replay too: a script that waits for it asks whether there is any. A shared game is not saved, and
		// says that it is one only with its first turn, which the map's own start is ahead of.
		if (!this.viewer.playsNetworkGame() && !this.viewer.simulation.getPlatformData().isShared()) {
			this.viewer.simulation.getPlatformData().dataSent(prefix, data);
		}
		listener().syncData(prefix, data);
	}

	/** The text as its bytes come back from a command, so that it is known again when it arrives. */
	private static String asSent(final String text) {
		final byte[] bytes = JassStrings.toBytes(text);
		return JassStrings.fromBytes(bytes, 0, bytes.length);
	}
}
