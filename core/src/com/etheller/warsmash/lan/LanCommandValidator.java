package com.etheller.warsmash.lan;

import java.util.HashMap;
import java.util.Map;

import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCacheSync;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCheck;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;

import net.warsmash.lan.Allowance;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanProtocol;

/**
 * The host's check of a player's command before it is put in a turn: it must be one whole command as the interface
 * makes them, and none of those a shared game does not take from a player (cheats, saving). Ownership of the units is
 * the executor's check, on every machine alike.
 */
public final class LanCommandValidator implements LanHost.CommandValidator {
	/** BlzSendSyncData takes no longer prefix or data; a command carrying more came from no engine. */
	private static final int MAX_SYNC_BYTES = 255;

	private final int maxPlayers = GameDataConstants.current().getMaxPlayers();
	/** The lines a player may still say, by seat, as many as the lobby lets one say. */
	private final Map<Integer, Allowance> chat = new HashMap<Integer, Allowance>();
	/** The signals a player may still give on its allies' minimaps, each a picture and a sound there, by seat. */
	private final Map<Integer, Allowance> signals = new HashMap<Integer, Allowance>();

	static Allowance chatAllowance() {
		return new Allowance(10, 2);
	}

	@Override
	public boolean accept(final int slot, final byte[] command) {
		return new Check(this.maxPlayers, slot >= LanProtocol.WATCHER_SLOT_BASE).accepts(command);
	}

	@Override
	public boolean pass(final int slot, final byte[] command) {
		switch (command[0]) {
		case CPlayerCommandCodec.CHAT_MESSAGE:
			return this.chat.computeIfAbsent(slot, seat -> chatAllowance()).take();
		case CPlayerCommandCodec.MINIMAP_SIGNAL:
			return this.signals.computeIfAbsent(slot, seat -> new Allowance(20, 5)).take();
		default:
			return true;
		}
	}

	private static final class Check extends CPlayerCommandCheck {
		/** A referee gives the pause and nothing else: it plays nothing. */
		private final boolean referee;

		Check(final int maxPlayers, final boolean referee) {
			super(maxPlayers);
			this.referee = referee;
		}

		@Override
		protected void played() {
			if (this.referee) {
				refuse();
			}
		}

		@Override
		public void chatMessage(final int recipient, final int recipientPlayerIndex, final String message) {
			super.chatMessage(recipient, recipientPlayerIndex, message);
			if (message.length() > LanProtocol.MAX_CHAT) {
				refuse();
			}
		}

		@Override
		public void saveGame(final String saveName) {
			refuse();
		}

		@Override
		public void leaveGame() {
			// Leaving travels as the client's own message, so the host knows who left.
			refuse();
		}

		@Override
		public void cheat(final String cheat) {
			refuse();
		}

		@Override
		public void syncData(final String prefix, final String data) {
			super.syncData(prefix, data);
			final int maxData = CGameCacheSync.isCacheSync(prefix) ? CGameCacheSync.MAX_DATA_BYTES : MAX_SYNC_BYTES;
			if ((utf8Length(prefix) > MAX_SYNC_BYTES) || (utf8Length(data) > maxData)) {
				refuse();
			}
		}
	}

	private static int utf8Length(final String text) {
		return text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
	}
}
