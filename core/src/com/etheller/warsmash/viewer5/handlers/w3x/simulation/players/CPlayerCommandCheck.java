package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * Whether the bytes of a player command are such as this engine's own interface makes, whatever the state of the game:
 * one whole command, its numbers within what they count. A unit that is not there, is another player's or has just
 * died is no matter of this check; the executor does nothing with it, on every machine alike.
 */
public class CPlayerCommandCheck implements CPlayerUnitOrderListener {
	/** Orders for more units than a selection can hold are no player's. */
	private static final int MAX_UNITS = WarsmashConstants.MAX_SELECTION_SIZE;
	/** Far more than the side of any map, whose largest is 480 tiles of 128, wherever its middle is. */
	private static final float MAX_COORDINATE = 1_000_000f;
	/** The chat goes to all, to allies, to observers or to one player. */
	private static final int LAST_CHAT_RECIPIENT = 3;
	/** No button (a move), left, middle, right. */
	private static final int LAST_MOUSE_BUTTON = 3;

	private final int maxPlayers;
	private boolean valid = true;
	private int commands;

	/** @param maxPlayers the number of players the game's data has */
	public CPlayerCommandCheck(final int maxPlayers) {
		this.maxPlayers = maxPlayers;
	}

	/** Whether the bytes are one command and nothing in it is refused. */
	public final boolean accepts(final byte[] command) {
		this.valid = true;
		this.commands = 0;
		try {
			CPlayerCommandCodec.decode(command, this);
		}
		catch (final IllegalArgumentException e) {
			return false;
		}
		return this.valid && (this.commands == 1);
	}

	protected final void refuse() {
		this.valid = false;
	}

	/** Each command comes through here once. */
	private void command() {
		this.commands++;
		played();
	}

	/** Told of each command that plays the game, which is every one but the pause. */
	protected void played() {
	}

	private void require(final boolean condition) {
		if (!condition) {
			refuse();
		}
	}

	private void point(final float x, final float y) {
		// false for NaN too
		require((Math.abs(x) <= MAX_COORDINATE) && (Math.abs(y) <= MAX_COORDINATE));
	}

	private void player(final int playerIndex) {
		require((playerIndex >= 0) && (playerIndex < this.maxPlayers));
	}

	@Override
	public void issueTargetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId, final boolean queue) {
		command();
	}

	@Override
	public void issuePointOrder(final int unitHandleId, final int abilityHandleId, final int orderId, final float x,
			final float y, final boolean queue) {
		command();
		point(x, y);
	}

	@Override
	public void issueGroupPointOrder(final int[] unitHandleIds, final int[] abilityHandleIds, final int orderId,
			final float[] xs, final float[] ys, final boolean queue) {
		command();
		require(unitHandleIds.length <= MAX_UNITS);
		for (int i = 0; i < xs.length; i++) {
			point(xs[i], ys[i]);
		}
	}

	@Override
	public void issueDropItemAtPointOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId, final float x, final float y, final boolean queue) {
		command();
		point(x, y);
	}

	@Override
	public void issueDropItemAtTargetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetItemHandleId, final int targetHeroHandleId, final boolean queue) {
		command();
	}

	@Override
	public void issueImmediateOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final boolean queue) {
		command();
	}

	@Override
	public void unitCancelTrainingItem(final int unitHandleId, final int cancelIndex) {
		command();
		require((cancelIndex >= 0) && (cancelIndex < WarsmashConstants.BUILD_QUEUE_SIZE));
	}

	@Override
	public void issueGuiPlayerEvent(final int eventId) {
		command();
		require(isGuiPlayerEvent(JassGameEventsWar3.getByEventId(eventId)));
	}

	@Override
	public void selectUnits(final int[] deselectedUnitHandleIds, final int[] selectedUnitHandleIds) {
		command();
		require((deselectedUnitHandleIds.length <= MAX_UNITS) && (selectedUnitHandleIds.length <= MAX_UNITS));
	}

	@Override
	public void chatMessage(final int recipient, final int recipientPlayerIndex, final String message) {
		command();
		require((recipient >= 0) && (recipient <= LAST_CHAT_RECIPIENT));
		// -1 for a line that is not to one player
		require((recipientPlayerIndex >= -1) && (recipientPlayerIndex < this.maxPlayers));
	}

	@Override
	public void clickDialogButton(final int dialogHandleId, final int buttonHandleId) {
		command();
	}

	@Override
	public void setAlliance(final int otherPlayerIndex, final int allianceType, final boolean value) {
		command();
		player(otherPlayerIndex);
		require((allianceType >= 0) && (allianceType <= CAllianceType.SHARED_ADVANCED_CONTROL.ordinal()));
	}

	@Override
	public void setAlliedVictory(final boolean value) {
		command();
	}

	@Override
	public void transferResources(final int otherPlayerIndex, final int gold, final int lumber) {
		command();
		player(otherPlayerIndex);
		require((gold >= 0) && (lumber >= 0));
	}

	@Override
	public void fireGameEvent(final int eventId) {
		command();
		require(isMenuGameEvent(JassGameEventsWar3.getByEventId(eventId)));
	}

	@Override
	public void saveGame(final String saveName) {
		command();
	}

	@Override
	public void leaveGame() {
		command();
	}

	@Override
	public void cheat(final String cheat) {
		command();
	}

	@Override
	public void setGamePaused(final boolean paused) {
		this.commands++;
	}

	@Override
	public void minimapSignal(final float x, final float y) {
		command();
		point(x, y);
	}

	@Override
	public void trackableEvent(final int trackableHandleId, final boolean hit) {
		command();
	}

	@Override
	public void mouseEvent(final int eventId, final float x, final float y, final int button) {
		command();
		require(isMouseEvent(JassGameEventsWar3.getByEventId(eventId)));
		point(x, y);
		require((button >= 0) && (button <= LAST_MOUSE_BUTTON));
	}

	@Override
	public void syncData(final String prefix, final String data) {
		command();
		require(!prefix.isEmpty());
	}

	@Override
	public void keyEvent(final int key, final int metaKey, final boolean down) {
		command();
		require((key >= 0) && (metaKey >= 0));
	}

	@Override
	public void frameEvent(final int frameId, final int eventType, final float value, final String text) {
		command();
		require((frameId >= 0) && (eventType >= 0) && !Float.isNaN(value) && !Float.isInfinite(value));
	}

	/** The player events a player's own input is: Escape and the arrow keys. */
	static boolean isGuiPlayerEvent(final JassGameEventsWar3 event) {
		if (event == null) {
			return false;
		}
		switch (event) {
		case EVENT_PLAYER_END_CINEMATIC:
		case EVENT_PLAYER_ARROW_LEFT_DOWN:
		case EVENT_PLAYER_ARROW_LEFT_UP:
		case EVENT_PLAYER_ARROW_RIGHT_DOWN:
		case EVENT_PLAYER_ARROW_RIGHT_UP:
		case EVENT_PLAYER_ARROW_DOWN_DOWN:
		case EVENT_PLAYER_ARROW_DOWN_UP:
		case EVENT_PLAYER_ARROW_UP_DOWN:
		case EVENT_PLAYER_ARROW_UP_UP:
			return true;
		default:
			return false;
		}
	}

	/** The game events the command card's menus fire. */
	static boolean isMenuGameEvent(final JassGameEventsWar3 event) {
		return (event == JassGameEventsWar3.EVENT_GAME_SHOW_SKILL)
				|| (event == JassGameEventsWar3.EVENT_GAME_BUILD_SUBMENU);
	}

	static boolean isMouseEvent(final JassGameEventsWar3 event) {
		return (event == JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN)
				|| (event == JassGameEventsWar3.EVENT_PLAYER_MOUSE_UP)
				|| (event == JassGameEventsWar3.EVENT_PLAYER_MOUSE_MOVE);
	}
}
