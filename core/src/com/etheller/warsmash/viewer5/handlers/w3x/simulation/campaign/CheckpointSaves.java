package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.files.FileHandle;

/**
 * The checkpoint saves a script made, oldest first, and how many of them the game keeps (SetMaxCheckpointSaves). An older
 * save goes only once a newer one is on the disk: the writer's thread tells that.
 */
public final class CheckpointSaves {
	private int max = -1;
	private final List<FileHandle> saves = new ArrayList<>();
	/** Those asked for and not written yet. */
	private final Set<String> awaited = new HashSet<>();

	/** Deletes the saves that no longer fit; the newest one always stays. */
	public synchronized void setMax(final int max) {
		this.max = max;
		trim();
	}

	public synchronized int getMax() {
		return this.max;
	}

	/**
	 * The saves by the names a script gives them, without those that go once the one being made is written; what a
	 * loaded game trims later is never a file outside the profile.
	 */
	public synchronized String[] captureNames() {
		final List<String> names = new ArrayList<>();
		for (final FileHandle save : this.saves.subList(excess(this.saves.size()), this.saves.size())) {
			final String name = CSaveStorage.scriptNameOf(save);
			if (name != null) {
				names.add(name);
			}
		}
		return names.toArray(new String[0]);
	}

	public void restore(final int max, final String[] names) {
		final List<FileHandle> files = new ArrayList<>();
		for (final String name : names) {
			files.add(CSaveStorage.savedGame(name));
		}
		synchronized (this) {
			this.max = max;
			this.saves.clear();
			this.awaited.clear();
			this.saves.addAll(files);
		}
	}

	/** Notes a checkpoint save that was asked for. */
	public synchronized void record(final FileHandle file) {
		remove(file);
		this.saves.add(file);
		this.awaited.add(file.path());
	}

	/** A save was written, or could not be; one that is no checkpoint changes nothing. */
	public synchronized void finished(final FileHandle file, final boolean written) {
		if (!this.awaited.remove(file.path())) {
			return;
		}
		if (written) {
			trim();
		}
		else if (!file.exists()) {
			remove(file);
		}
	}

	private void remove(final FileHandle file) {
		for (int i = 0; i < this.saves.size(); i++) {
			if (this.saves.get(i).path().equals(file.path())) {
				this.saves.remove(i);
				break;
			}
		}
	}

	/** How many of the first saves are too many. */
	private int excess(final int count) {
		return this.max < 0 ? 0 : Math.max(0, count - Math.max(1, this.max));
	}

	/** Counts from the newest save that is written: the ones still awaited may fail. */
	private void trim() {
		int written = this.saves.size();
		while ((written > 0) && this.awaited.contains(this.saves.get(written - 1).path())) {
			written--;
		}
		for (int left = excess(written); left > 0; left--) {
			final FileHandle oldest = this.saves.remove(0);
			this.awaited.remove(oldest.path());
			if (oldest.exists()) {
				oldest.delete();
			}
		}
	}
}
