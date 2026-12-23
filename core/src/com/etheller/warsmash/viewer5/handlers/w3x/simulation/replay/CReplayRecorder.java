package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

import java.io.IOException;
import java.util.List;
import java.util.function.ToIntFunction;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;

/**
 * Records a game into a replay: after every step the commands the game's command log got since the last step, every
 * {@link CReplayHeader#getChecksumInterval()} steps the game's checksum (see {@link ChecksumSteps}), the game cache files the game reads and
 * the local values its scripts read.
 * A replay that cannot be written or checksummed any more stops recording, with the failure logged as an error; the
 * game goes on.
 */
public final class CReplayRecorder {
	private final CSimulation game;
	private final CReplayWriter writer;
	private final ChecksumSteps checksum;
	private int writtenCommands;
	private int lastRecordedStep;
	private boolean endPending;
	private boolean stopped;
	private boolean ended;
	private boolean stepped;

	/** A recorder that makes the game's checksum all at once at every {@code checksumInterval} steps. */
	public CReplayRecorder(final CSimulation game, final CReplayWriter writer, final int checksumInterval,
			final ToIntFunction<CSimulation> checksum) {
		this(game, writer, ChecksumSteps.whole(checksumInterval, checksum));
	}

	public CReplayRecorder(final CSimulation game, final CReplayWriter writer, final ChecksumSteps checksum) {
		this.game = game;
		this.writer = writer;
		this.checksum = checksum;
		this.writtenCommands = game.getPlayerCommandLog().size();
		this.lastRecordedStep = game.getGameTurnTick();
	}

	/** Called after each step, before the commands that wait for the end of the step are applied. */
	public void afterStep() {
		if (this.stopped) {
			return;
		}
		try {
			writeNewCommands();
			final int tick = this.game.getGameTurnTick();
			if (this.checksum.afterStep(this.game)) {
				// Named by the step it was finished at, which is where a playback has it too.
				this.writer.checksum(tick, this.checksum.value());
			}
			this.lastRecordedStep = tick;
			this.stepped = true;
		}
		catch (final IOException | RuntimeException e) {
			fail(e);
			return;
		}
		if (this.endPending) {
			finishAfterStep();
		}
	}

	private void finishAfterStep() {
		if (!writeFinalChecksum()) {
			return;
		}
		finish();
	}

	/**
	 * The whole checksum of the state the game ended in is the replay's last. A playback has the state right after the
	 * last step, so a game ended after commands were made since that step (a quit from the menu) has none: its state
	 * may differ from the one a playback ends in. A game ended before its first step has no state played to check.
	 *
	 * @return false when the recording failed
	 */
	private boolean writeFinalChecksum() {
		SimThreadGuard.assertSim();
		if (!this.stepped || !this.checksum.canFinish()
				|| (this.game.getPlayerCommandLog().size() != this.writtenCommands)) {
			return true;
		}
		try {
			this.writer.finalChecksum(this.game.getGameTurnTick(), this.checksum.finalValue(this.game));
			return true;
		}
		catch (final IOException | RuntimeException e) {
			fail(e);
			return false;
		}
	}

	/**
	 * The game ended at its current step (EndGame, a quit): the replay ends there. Ended by a script in the middle of
	 * a step, it ends after the step, which a playback makes too.
	 */
	public void gameEnded() {
		if (this.stopped) {
			return;
		}
		if (this.game.getGameTurnTick() == this.lastRecordedStep) {
			finishAfterStep();
		}
		else {
			this.endPending = true;
		}
	}

	/** The game cache files as the game read them from the disk; a playback reads these instead. */
	public CGameCache.Disk recordingDisk(final CGameCache.Disk disk) {
		return new CGameCache.Disk() {
			@Override
			public byte[] read() {
				final byte[] bytes = disk.read();
				if (!CReplayRecorder.this.stopped) {
					try {
						CReplayRecorder.this.writer.cacheRead(CReplayRecorder.this.game.getGameTurnTick(), bytes);
					}
					catch (final IOException | RuntimeException e) {
						fail(e);
					}
				}
				return bytes;
			}

			@Override
			public boolean write(final byte[] bytes) {
				return disk.write(bytes);
			}
		};
	}

	/**
	 * A value a script read that only this player's program has, such as the camera: a playback gives the script the
	 * recorded one instead.
	 */
	public float localValue(final float value) {
		if (!this.stopped) {
			try {
				this.writer.localValue(this.game.getGameTurnTick(), value);
			}
			catch (final IOException | RuntimeException e) {
				fail(e);
			}
		}
		return value;
	}

	/** As {@link #localValue}, a whole number or a flag. */
	public int localInt(final int value) {
		if (!this.stopped) {
			try {
				this.writer.localInt(this.game.getGameTurnTick(), value);
			}
			catch (final IOException | RuntimeException e) {
				fail(e);
			}
		}
		return value;
	}

	/** As {@link #localValue}, a text; none reads as an empty one. */
	public String localText(final String text) {
		if (!this.stopped) {
			try {
				this.writer.localText(this.game.getGameTurnTick(), text == null ? "" : text);
			}
			catch (final IOException | RuntimeException e) {
				fail(e);
			}
		}
		return text;
	}

	/** As {@link #localValue}, a file of the player's, null when there is none. */
	public byte[] localFile(final byte[] bytes) {
		if (!this.stopped) {
			try {
				this.writer.localFile(this.game.getGameTurnTick(), bytes);
			}
			catch (final IOException | RuntimeException e) {
				fail(e);
			}
		}
		return bytes;
	}

	public boolean isStopped() {
		return this.stopped;
	}

	/** Whether the recording was given up before the game's end, as on a full disk. */
	public boolean isFailed() {
		return this.stopped && !this.ended;
	}

	/** Whether the replay was written to the game's end. */
	public boolean isEnded() {
		return this.ended && this.writer.isWritten();
	}

	/** Ends the replay at the game's current step and closes the file. */
	public void finish() {
		if (this.stopped) {
			return;
		}
		try {
			writeNewCommands();
			this.writer.end(this.game.getGameTurnTick());
			this.writer.close();
			this.stopped = true;
			this.ended = true;
		}
		catch (final IOException | RuntimeException e) {
			fail(e);
		}
	}

	private void writeNewCommands() throws IOException {
		final CPlayerCommandLog log = this.game.getPlayerCommandLog();
		final List<CPlayerCommandLog.Entry> entries = log.getEntries();
		for (int i = this.writtenCommands; i < entries.size(); i++) {
			final CPlayerCommandLog.Entry entry = entries.get(i);
			this.writer.command(entry.getGameTurnTick(), entry.getPlayerIndex(), entry.getCommand());
		}
		this.writtenCommands = entries.size();
	}

	private void fail(final Exception e) {
		if (e instanceof RuntimeException) {
			Log.error("Replay recording stopped by a failure in the recorder, the game goes on", e);
		}
		else {
			Log.warn("Replay recording stopped: " + e);
		}
		this.stopped = true;
		try {
			this.writer.close();
		}
		catch (final IOException | RuntimeException closeFailure) {
			// The recording is given up either way.
		}
	}
}
