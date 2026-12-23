package com.etheller.warsmash.lan;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

import net.warsmash.lan.Allowance;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.transport.LanLoop;

/**
 * What the local player's interface gives a LAN game: nothing reaches the game from here. Each input becomes a
 * numbered command for the host, and comes back, with everyone else's, in a turn. The interface calls it on the render
 * thread, the scripts that send data on the simulation's.
 */
public final class LanCommandSender implements CPlayerUnitOrderListener {
	private final Consumer<byte[]> output;
	private final LanClient client;
	private final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
	private final boolean watcher;
	private final boolean referee;
	private final BooleanSupplier playingAgain;
	/**
	 * What the scripts of a game played again from its start sent and no turn of the past has carried, oldest first;
	 * null while everything goes out at once.
	 */
	private ArrayDeque<byte[]> heldData;

	/** What the player said and nobody has got yet, oldest first: it waits for the game to be caught up, and its turn. */
	private final ArrayDeque<byte[]> lines = new ArrayDeque<>();
	/** Of those, the ones that went out and came back; they go first. */
	private final ArrayDeque<byte[]> linesAgain = new ArrayDeque<>();
	private final Allowance linesNow = LanCommandValidator.chatAllowance();
	private long linesWaitUntil;

	/**
	 * @param watcher the player has no slot: the host takes no commands from it, but the pause of a referee
	 */
	public LanCommandSender(final LanClient client, final boolean watcher, final boolean referee) {
		this.client = client;
		this.output = client::sendCommand;
		client.setUnsentListener(this::cameBack);
		this.playingAgain = client::isPlayingAgain;
		this.watcher = watcher;
		this.referee = referee;
	}

	/** A sender whose commands go to the given output, for a test. */
	public LanCommandSender(final Consumer<byte[]> output) {
		this(output, () -> false);
	}

	/** The same for a player who came back. */
	public LanCommandSender(final Consumer<byte[]> output, final BooleanSupplier playingAgain) {
		this.playingAgain = playingAgain;
		this.client = null;
		this.output = output;
		this.watcher = false;
		this.referee = false;
	}

	private void send() {
		send(false);
	}

	private void send(final boolean pause) {
		final byte[] command = this.encoder.take();
		// What the player does while the game is still being played through to the present is about a past view.
		if ((!this.watcher || (pause && this.referee)) && (this.client == null || !this.client.isCatchingUp())) {
			this.output.accept(command);
		}
	}

	@Override
	public synchronized void issueTargetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId, final boolean queue) {
		this.encoder.issueTargetOrder(unitHandleId, abilityHandleId, orderId, targetHandleId, queue);
		send();
	}

	@Override
	public synchronized void issuePointOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final float x, final float y, final boolean queue) {
		this.encoder.issuePointOrder(unitHandleId, abilityHandleId, orderId, x, y, queue);
		send();
	}

	@Override
	public synchronized void issueGroupPointOrder(final int[] unitHandleIds, final int[] abilityHandleIds,
			final int orderId, final float[] xs, final float[] ys, final boolean queue) {
		this.encoder.issueGroupPointOrder(unitHandleIds, abilityHandleIds, orderId, xs, ys, queue);
		send();
	}

	@Override
	public synchronized void issueDropItemAtPointOrder(final int unitHandleId, final int abilityHandleId,
			final int orderId, final int targetHandleId, final float x, final float y, final boolean queue) {
		this.encoder.issueDropItemAtPointOrder(unitHandleId, abilityHandleId, orderId, targetHandleId, x, y, queue);
		send();
	}

	@Override
	public synchronized void issueDropItemAtTargetOrder(final int unitHandleId, final int abilityHandleId,
			final int orderId, final int targetItemHandleId, final int targetHeroHandleId, final boolean queue) {
		this.encoder.issueDropItemAtTargetOrder(unitHandleId, abilityHandleId, orderId, targetItemHandleId,
				targetHeroHandleId, queue);
		send();
	}

	@Override
	public synchronized void issueImmediateOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final boolean queue) {
		this.encoder.issueImmediateOrder(unitHandleId, abilityHandleId, orderId, queue);
		send();
	}

	@Override
	public synchronized void unitCancelTrainingItem(final int unitHandleId, final int cancelIndex) {
		this.encoder.unitCancelTrainingItem(unitHandleId, cancelIndex);
		send();
	}

	@Override
	public synchronized void issueGuiPlayerEvent(final int eventId) {
		this.encoder.issueGuiPlayerEvent(eventId);
		send();
	}

	@Override
	public synchronized void selectUnits(final int[] deselectedUnitHandleIds, final int[] selectedUnitHandleIds) {
		this.encoder.selectUnits(deselectedUnitHandleIds, selectedUnitHandleIds);
		send();
	}

	@Override
	public synchronized void chatMessage(final int recipient, final int recipientPlayerIndex, final String message) {
		// The host refuses a longer line, and counts it against the player as an invalid command.
		final String line = clip(message, LanProtocol.MAX_CHAT);
		if (this.watcher) {
			// A watcher has no slot to put a command under: its line goes to the host as chat, which routes it.
			if (this.client != null) {
				this.client.chat(recipient == 0 && this.referee ? LanProtocol.CHAT_ALL : LanProtocol.CHAT_OBSERVERS,
						line);
			}
			return;
		}
		this.encoder.chatMessage(recipient, recipientPlayerIndex, line);
		this.lines.add(this.encoder.take());
		sayLines();
	}

	private void sayLines() {
		while (!(this.linesAgain.isEmpty() && this.lines.isEmpty())
				&& ((this.client == null) || !this.client.isCatchingUp())
				&& (LanLoop.nowMs() >= this.linesWaitUntil) && this.linesNow.take()) {
			this.output.accept((this.linesAgain.isEmpty() ? this.lines : this.linesAgain).poll());
		}
	}

	/** A command no turn will have. An order was about a view of then; a line is said again in a moment. */
	private synchronized void cameBack(final byte[] command) {
		if (command[0] == CPlayerCommandCodec.CHAT_MESSAGE) {
			this.linesAgain.add(command);
			this.linesWaitUntil = LanLoop.nowMs() + 1000;
		}
	}

	static String clip(final String text, final int maxChars) {
		if ((text == null) || (text.length() <= maxChars)) {
			return text;
		}
		final int end = Character.isHighSurrogate(text.charAt(maxChars - 1)) ? maxChars - 1 : maxChars;
		return text.substring(0, end);
	}

	@Override
	public synchronized void clickDialogButton(final int dialogHandleId, final int buttonHandleId) {
		this.encoder.clickDialogButton(dialogHandleId, buttonHandleId);
		send();
	}

	@Override
	public synchronized void setAlliance(final int otherPlayerIndex, final int allianceType, final boolean value) {
		this.encoder.setAlliance(otherPlayerIndex, allianceType, value);
		send();
	}

	@Override
	public synchronized void setAlliedVictory(final boolean value) {
		this.encoder.setAlliedVictory(value);
		send();
	}

	@Override
	public synchronized void transferResources(final int otherPlayerIndex, final int gold, final int lumber) {
		this.encoder.transferResources(otherPlayerIndex, gold, lumber);
		send();
	}

	@Override
	public synchronized void fireGameEvent(final int eventId) {
		this.encoder.fireGameEvent(eventId);
		send();
	}

	/** A shared game has no save of one player's making. */
	@Override
	public synchronized void saveGame(final String saveName) {
	}

	/** Leaving is the client's own message to the host, which puts it in a turn. */
	@Override
	public synchronized void leaveGame() {
		if (this.client != null) {
			this.client.leave(net.warsmash.lan.protocol.LanProtocol.LEAVE_QUIT);
		}
	}

	@Override
	public synchronized void cheat(final String cheat) {
	}

	/** The pause travels as a command; the host then sends turns without steps until a command ends it. */
	@Override
	public synchronized void setGamePaused(final boolean paused) {
		this.encoder.setGamePaused(paused);
		send(true);
	}

	@Override
	public synchronized void minimapSignal(final float x, final float y) {
		this.encoder.minimapSignal(x, y);
		send();
	}

	@Override
	public synchronized void trackableEvent(final int trackableHandleId, final boolean hit) {
		this.encoder.trackableEvent(trackableHandleId, hit);
		send();
	}

	@Override
	public synchronized void mouseEvent(final int eventId, final float x, final float y, final int button) {
		this.encoder.mouseEvent(eventId, x, y, button);
		send();
	}

	/**
	 * Data of a script is about no view: after a short cut the game goes on where it was, and what its scripts send
	 * while it makes up for the time is new. A game played from its start again sends what it sent before: that is held
	 * back, as {@link #applied} finds out what of it the others never got.
	 */
	@Override
	public synchronized void syncData(final String prefix, final String data) {
		this.encoder.syncData(prefix, data);
		final byte[] command = this.encoder.take();
		if (this.watcher) {
			return;
		}
		if ((this.heldData == null) && this.playingAgain.getAsBoolean()) {
			this.heldData = new ArrayDeque<>();
		}
		if (this.heldData != null) {
			this.heldData.add(command);
		}
		else {
			this.output.accept(command);
		}
	}

	/**
	 * A turn was applied. The commands of one player keep their order all the way, so data of theirs that it carries is
	 * the oldest held, and what was sent before that was refused. The turn that counts the player in again comes after
	 * all the host had of them from before: what is still held then reached nobody, and goes out.
	 */
	public synchronized void applied(final TurnData turn, final int slot, final int participant) {
		sayLines();
		if (turn.n == 0) {
			// no script ran yet: held is only what a game sent that was dropped for this one
			this.heldData = null;
		}
		if (this.heldData == null) {
			return;
		}
		for (final CmdEntry command : turn.cmds) {
			if ((command.slot == slot) && (command.bytes.length > 0)
					&& (command.bytes[0] == CPlayerCommandCodec.SYNC_DATA)) {
				dropSent(command.bytes);
			}
		}
		for (final PresenceEntry change : turn.presence) {
			if ((change.participant == participant) && (change.state == LanProtocol.PRESENCE_PLAYING)
					&& !this.playingAgain.getAsBoolean()) {
				for (final byte[] command : this.heldData) {
					this.output.accept(command);
				}
				this.heldData = null;
				return;
			}
		}
	}

	private void dropSent(final byte[] command) {
		int older = 0;
		for (final byte[] held : this.heldData) {
			if (Arrays.equals(held, command)) {
				break;
			}
			older++;
		}
		// Data that is another now (a place of the mouse) has taken the place of what the script sent then.
		final int sent = older == this.heldData.size() ? Math.min(1, older) : older + 1;
		for (int i = 0; i < sent; i++) {
			this.heldData.remove();
		}
	}

	@Override
	public synchronized void keyEvent(final int key, final int metaKey, final boolean down) {
		this.encoder.keyEvent(key, metaKey, down);
		send();
	}

	@Override
	public synchronized void frameEvent(final int frameId, final int eventType, final float value, final String text) {
		this.encoder.frameEvent(frameId, eventType, value, text);
		send();
	}
}
