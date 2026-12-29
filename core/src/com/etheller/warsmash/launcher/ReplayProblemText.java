package com.etheller.warsmash.launcher;

import java.io.IOException;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayFormatException;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;

/** Why a replay is not played as it is, in the engine's words: for the launcher and for the game's own menu. */
public final class ReplayProblemText {
	private ReplayProblemText() {
	}

	/**
	 * @param words        {@link LauncherText#get} for a launcher or {@link LauncherText#inGame} for the game's menu
	 * @param reason       the engine's English words for the problem
	 * @param version      the version the replay was recorded with
	 * @param otherVersion the text for a replay of another version, which the game data may word
	 */
	static String of(final LauncherText.Source words, final GameReplays.Problem problem, final String reason, final String version, final String mapPath,
			final String otherVersion) {
		switch (problem) {
		case OTHER_SIMULATION:
			return words.get("replay_not_supported", version);
		case OTHER_VERSION:
			return otherVersion;
		case MAP_MISSING:
			return words.get("replay_unplayable", mapName(mapPath) + " – " + words.get("map_issue_missing"));
		case OTHER_DATA:
			return words.get("replay_unplayable", words.get("lan_reject_data"));
		default:
			return words.get("replay_unplayable", reason);
		}
	}

	/** The text for a replay file, or null when it can be played. */
	public static String ofFile(final LauncherText.Source words, final FileHandle file, final DataSource base,
			final DataTable ini, final String otherVersion) {
		final CReplay replay;
		try {
			replay = GameReplays.load(file);
		}
		catch (final CReplayFormatException e) {
			return words.get("replay_other_version");
		}
		catch (final IOException | RuntimeException e) {
			return words.get("replay_damaged");
		}
		final GameReplays.Unplayable why = GameReplays.unplayable(replay, base, ini);
		final CReplayHeader header = replay.getHeader();
		return why == null ? null
				: of(words, why.problem, why.reason, header.getEngineVersion(), header.getMapPath(), otherVersion);
	}

	/** The map's file name without its folders and extension, or "" when the replay does not tell. */
	static String mapName(final String mapPath) {
		if (mapPath == null) {
			return "";
		}
		final String path = mapPath.replace('\\', '/');
		final String file = path.substring(path.lastIndexOf('/') + 1);
		final int dot = file.lastIndexOf('.');
		return dot > 0 ? file.substring(0, dot) : file;
	}
}
