package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** What scripts written for a game platform gave it to keep: values of an account, and who hears of synced data. */
public final class CPlatformData {
	private final Map<String, Object> accounts = new HashMap<>();
	private final Map<String, List<Trigger>> syncTriggers = new HashMap<>();
	/**
	 * What scripts of a game alone sent and no step brought back yet, the prefix and the data of each, oldest first: it
	 * is on its way outside the game, so a loaded game sends it again. Null when there never was any.
	 */
	private List<String> sentData;
	/** Whether several machines play the game, and the players (a bit each) whose machine is away from it. */
	private boolean shared;
	private int awayPlayers;
	/** The threads that wait in TriggerSyncReady, the oldest first; null when there never was any. */
	private List<SyncWait> syncWaits;
	private long lastWait;

	/** A thread that sleeps until the machines of all these players have said that they came to the same wait. */
	private static final class SyncWait {
		private final long number;
		private final JassThread thread;
		private int players;

		private SyncWait(final long number, final JassThread thread, final int players) {
			this.number = number;
			this.thread = thread;
			this.players = players;
		}
	}

	public Map<String, Object> getAccounts() {
		return this.accounts;
	}

	public void addSyncTrigger(final String prefix, final Trigger trigger) {
		this.syncTriggers.computeIfAbsent(prefix, key -> new ArrayList<>()).add(trigger);
	}

	public void dataSent(final String prefix, final String data) {
		if (this.sentData == null) {
			this.sentData = new ArrayList<>();
		}
		this.sentData.add(prefix);
		this.sentData.add(data);
	}

	public void dataArrived(final String prefix, final String data) {
		if (this.sentData == null) {
			return;
		}
		for (int i = 0; i < this.sentData.size(); i += 2) {
			if (this.sentData.get(i).equals(prefix) && this.sentData.get(i + 1).equals(data)) {
				this.sentData.subList(i, i + 2).clear();
				return;
			}
		}
	}

	/** A game was loaded: what was on its way when it was saved goes the same way again, before anything new. */
	public void sendAgain(final CPlayerUnitOrderListener listener) {
		if (this.sentData != null) {
			for (int i = 0; i < this.sentData.size(); i += 2) {
				listener.syncData(this.sentData.get(i), this.sentData.get(i + 1));
			}
		}
	}

	public boolean isShared() {
		return this.shared;
	}

	public boolean isAnythingUnderWay() {
		return (this.sentData != null) && !this.sentData.isEmpty();
	}

	public boolean isAway(final int playerIndex) {
		return (this.awayPlayers & (1 << playerIndex)) != 0;
	}

	/**
	 * Puts the thread to sleep until every one of the players was heard to be this far. The number names the step, so a
	 * wait that only one machine came to does not shift the ones all of them come to later.
	 *
	 * @param players a bit for each player waited for
	 * @return what this machine's player has to send
	 */
	public String waitForPlayers(final JassThread thread, final int gameTurnTick, final int players) {
		this.lastWait = Math.max(this.lastWait + 1, (long) gameTurnTick << 16);
		if (this.syncWaits == null) {
			this.syncWaits = new ArrayList<>();
		}
		this.syncWaits.add(new SyncWait(this.lastWait, thread, players));
		thread.setSleeping(true);
		return CGameCacheSync.READY + this.lastWait;
	}

	/** What a machine, or the turns about it, said besides a value; false for data that is a part of a value. */
	public boolean noteArrived(final int playerIndex, final String note) {
		if (note.startsWith(CGameCacheSync.READY)) {
			try {
				playerArrived(playerIndex, Long.parseLong(note.substring(CGameCacheSync.READY.length())));
			}
			catch (final NumberFormatException e) {
				Log.warn("A player's machine is ready for no known wait: " + note);
			}
			return true;
		}
		switch (note) {
		case CGameCacheSync.SHARED:
			this.shared = true;
			return true;
		case CGameCacheSync.AWAY:
			playerAway(playerIndex);
			return true;
		case CGameCacheSync.BACK:
			this.awayPlayers &= ~(1 << playerIndex);
			return true;
		default:
			return false;
		}
	}

	/** Nobody waits for the player's machine any more. */
	public void playerAway(final int playerIndex) {
		this.awayPlayers |= 1 << playerIndex;
		playerArrived(playerIndex, Long.MAX_VALUE);
	}

	private void playerArrived(final int playerIndex, final long number) {
		if (this.syncWaits == null) {
			return;
		}
		for (final Iterator<SyncWait> waits = this.syncWaits.iterator(); waits.hasNext();) {
			final SyncWait wait = waits.next();
			if (wait.number <= number) {
				wait.players &= ~(1 << playerIndex);
				if (wait.players == 0) {
					waits.remove();
					wait.thread.setSleeping(false);
				}
			}
		}
	}

	/** Null when there are none. */
	public List<Trigger> getSyncTriggers(final String prefix) {
		return this.syncTriggers.get(prefix);
	}
}
