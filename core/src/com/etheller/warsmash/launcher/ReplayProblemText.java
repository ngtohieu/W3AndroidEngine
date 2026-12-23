package com.etheller.warsmash.launcher;

import java.io.IOException;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayFormatException;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;

/** Why a replay is not played as it is, in the launcher's words: for the launcher and for the game's own menu. */
public final class ReplayProblemText {
	private ReplayProblemText() {
	}

	/**
	 * @param reason       the engine's English words for the problem
	 * @param version      the version the replay was recorded with
	 * @param otherVersion the text for a replay of another version, which the game data may word
	 */
	static String of(final GameReplays.Problem problem, final String reason, final String version, final String mapPath,
			final String otherVersion) {
		switch (problem) {
		case OTHER_SIMULATION:
			return LauncherText.get("replay_not_supported", version);
		case OTHER_VERSION:
			return otherVersion;
		case MAP_MISSING:
			return LauncherText.get("replay_unplayable", mapName(mapPath) + " – " + LauncherText.get("map_issue_missing"));
		case OTHER_DATA:
			return LauncherText.get("replay_unplayable", LauncherText.get("lan_reject_data"));
		default:
			return LauncherText.get("replay_unplayable", reason);
		}
	}

	/** The text for a replay file, or null when it can be played. */
	public static String ofFile(final FileHandle file, final DataSource base, final DataTable ini,
			final String otherVersion) {
		final CReplay replay;
		try {
			replay = GameReplays.load(file);
		}
		catch (final CReplayFormatException e) {
			return otherVersion;
		}
		catch (final IOException | RuntimeException e) {
			return LauncherText.get("replay_damaged");
		}
		final GameReplays.Unplayable why = GameReplays.unplayable(replay, base, ini);
		final CReplayHeader header = replay.getHeader();
		return why == null ? null
				: of(why.problem, why.reason, header.getEngineVersion(), header.getMapPath(), otherVersion);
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
