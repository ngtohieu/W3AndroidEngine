package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;

import net.warsmash.util.FileClaim;

/**
 * A game being recorded: written as it goes, moved to its place when the game ends, unless the map's script asked
 * for no replay.
 */
public final class ReplayRecording implements ReplaySession {
	private final CReplayRecorder recorder;
	private final FileHandle written;
	private final FileHandle target;
	/** Keeps the written file from other programs until it has its place; null for a file that is not shared. */
	private final FileClaim claim;
	private boolean closed;
	private boolean notSaved;
	private boolean lost;

	ReplayRecording(final CSimulation simulation, final CReplayHeader header, final FileHandle written,
			final FileHandle target, final ChecksumSteps checksum, final FileClaim claim) throws IOException {
		this.claim = claim;
		this.written = written;
		this.target = target;
		written.parent().mkdirs();
		// Marks left by a game that was cut off belong to that game, not to this one.
		GameMarks.of(written).delete();
		final CReplayWriter writer = CReplayWriter.inBackground(new BufferedOutputStream(written.write(false)),
				header);
		this.recorder = new CReplayRecorder(simulation, writer, checksum);
		CGameCache.setDisk(this.recorder.recordingDisk(CGameCache.profileDisk()));
	}

	@Override
	public float localValue(final float value) {
		return this.recorder.localValue(value);
	}

	@Override
	public int localInt(final int value) {
		return this.recorder.localInt(value);
	}

	@Override
	public String localText(final String text) {
		return this.recorder.localText(text);
	}

	@Override
	public byte[] localFile(final byte[] bytes) {
		return this.recorder.localFile(bytes);
	}

	/**
	 * DoNotSaveReplay: the game leaves no replay and the score screen offers none. A file a test asked to record
	 * into is still written.
	 */
	public void doNotSave() {
		this.notSaved = true;
	}

	/** Where Capture a Bug keeps the moments of this game: beside the replay as it is written. */
	public FileHandle marksFile() {
		return GameMarks.of(this.written);
	}

	/** The file the game's replay is kept in once the game has ended, a path; null when it is not kept. */
	public String keptFile() {
		final boolean cut = this.recorder.isStopped() && !this.recorder.isEnded();
		return isSaved() && !cut ? this.target.path() : null;
	}

	public boolean isSaved() {
		return !this.lost && !this.recorder.isFailed() && (!this.notSaved || this.written.equals(this.target));
	}

	/** After each step, before the commands that wait for the step's end are applied. */
	public synchronized void afterStep() {
		this.recorder.afterStep();
	}

	@Override
	public synchronized void gameEnded() {
		this.recorder.gameEnded();
	}

	@Override
	public synchronized void close() {
		if (this.closed) {
			return;
		}
		this.closed = true;
		CGameCache.setDisk(null);
		try {
			finish();
		}
		finally {
			giveBack();
		}
	}

	private void giveBack() {
		if (this.claim != null) {
			try {
				this.claim.close();
			}
			catch (final IOException e) {
				Log.error("The file of the recorded game stays claimed: " + e.getMessage());
			}
		}
	}

	private void finish() {
		this.recorder.finish();
		final boolean complete = this.recorder.isEnded();
		if (!complete) {
			// What was written stays as the replay of a game that was cut off, and the replay in the place is another
			// game's: this one has none to offer.
			this.lost = true;
		}
		if (this.written.equals(this.target)) {
			return;
		}
		final FileHandle marks = GameMarks.of(this.written);
		if (this.notSaved) {
			this.written.delete();
			marks.delete();
		}
		else if (!this.lost) {
			// The replay only records the game: one that cannot be put in its place (the file written during the game
			// is gone, or the folder refuses it) is lost, and the game still ends and leaves.
			try {
				if (!this.written.exists()) {
					throw new GdxRuntimeException("The replay written during the game is gone: " + this.written);
				}
				moveOver(this.written, this.target);
				final FileHandle targetMarks = GameMarks.of(this.target);
				if (marks.exists()) {
					moveOver(marks, targetMarks);
				}
				else {
					targetMarks.delete();
				}
			}
			catch (final IOException | GdxRuntimeException e) {
				Log.error("The replay could not be kept: " + e.getMessage());
				this.lost = true;
				this.written.delete();
				marks.delete();
			}
		}
	}

	/** The replay before it stays until the new one has its place; libGDX writes over it where it cannot rename. */
	private static void moveOver(final FileHandle from, final FileHandle to) throws IOException {
		to.parent().mkdirs();
		// Renamed before its bytes are on the disk, a power loss would leave zeros in the place of the replay before.
		try (FileChannel written = FileChannel.open(from.file().toPath(), StandardOpenOption.WRITE)) {
			written.force(true);
		}
		try {
			AtomicFileWrite.replace(from.file(), to.file());
		}
		catch (final IOException refused) {
			from.moveTo(to);
		}
	}

	/**
	 * Save Replay on the score screen: the game is over, its replay ends here and a copy is kept under the given name.
	 *
	 * @return the saved file, or null when the replay could not be written
	 */
	public FileHandle saveAs(final String name) {
		close();
		if (!isSaved() || !this.target.exists()) {
			return null;
		}
		final FileHandle copy = GameReplays.folder().child(name + GameReplays.EXTENSION);
		try {
			AtomicFileWrite.copy(this.target.file(), copy.file());
			final FileHandle marks = GameMarks.of(this.target);
			if (marks.exists()) {
				AtomicFileWrite.copy(marks.file(), GameMarks.of(copy).file());
			}
		}
		catch (final IOException e) {
			Log.error("The replay could not be saved as " + name + ": " + e.getMessage());
			return null;
		}
		return copy;
	}
}
