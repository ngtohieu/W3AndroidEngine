package com.etheller.warsmash.parsers.w3x;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;

/**
 * The files of a map (and its campaign) that did not read, so that the game goes on without them or with the game's
 * own. A game that has to run the same on several machines does not start without one that the simulation is made
 * from: a read error on one machine alone would make another game of it there.
 */
public final class LeftOutFiles {
	/** What the simulation reads of a map besides the rules' tables. The skin tables hold only looks. */
	private static final String[] MAP_FILES = { "war3map.w3u", "war3map.w3t", "war3map.w3a", "war3map.w3q",
			"war3map.w3b", "war3campaign.w3u", "war3campaign.w3t", "war3campaign.w3a", "war3campaign.w3q",
			"war3campaign.w3b", "war3mod.w3u", "war3mapUnits.doo", "war3map.doo", "war3map.wpm", "war3mapMisc.txt",
			"war3campaignMisc.txt" };

	private final Set<String> files = new LinkedHashSet<>();
	/** The files, in lower case, that the simulation is made from although their names do not tell. */
	private final Set<String> named = new HashSet<>();
	private boolean sameGameNeeded;

	/** From now on a file the simulation is made from is not left out: its failure stops the start of the game. */
	public synchronized void requireSameGame() {
		this.sameGameNeeded = true;
	}

	/** Tells that the simulation is made from this file, which the map may call anything. */
	public synchronized void addSimulationFile(final String file) {
		this.named.add(file.replace('/', '\\').toLowerCase(Locale.ROOT));
	}

	/**
	 * Notes a file that does not read.
	 *
	 * @param without what is done without it, for the log
	 * @throws IOException the failure itself, when the game may not start without the file
	 */
	public synchronized void leaveOut(final String file, final String without, final IOException failure)
			throws IOException {
		if (this.sameGameNeeded && changesSimulation(file)) {
			final String message = String.valueOf(failure.getMessage());
			throw message.contains(file) ? failure : new IOException(file + ": " + message, failure);
		}
		if (this.files.add(file)) {
			Log.warn(file + " does not read, " + without + ": " + failure.getMessage());
		}
	}

	/** The files left out so far, in the order they were found. */
	public synchronized List<String> getFiles() {
		return new ArrayList<>(this.files);
	}

	/** Whether the simulation would run differently without the file. */
	private boolean changesSimulation(final String path) {
		final String name = path.replace('/', '\\').toLowerCase(Locale.ROOT);
		for (final String file : MAP_FILES) {
			if (name.equalsIgnoreCase(file)) {
				return true;
			}
		}
		return this.named.contains(name) || GameReplays.isRulesFile(name);
	}
}
