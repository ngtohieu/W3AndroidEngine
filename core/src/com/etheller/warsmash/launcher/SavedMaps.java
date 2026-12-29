package com.etheller.warsmash.launcher;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.CampaignMaps;

/**
 * Looks for the maps the saves of a list go on in, where the start of a save looks for its map. Each map and campaign is
 * looked for once and the campaigns stay open until the list is through.
 */
public final class SavedMaps implements Closeable {
	private final DataSource data;
	private final DataTable ini;
	private final Map<String, War3Campaign> campaigns = new HashMap<>();
	private final Map<String, MapIssue> known = new HashMap<>();

	/** @param ini the configuration, which names the folder a campaign that was moved is looked for in */
	public SavedMaps(final DataSource data, final DataTable ini) {
		this.data = data;
		this.ini = ini;
	}

	/** @param customCampaign the custom campaign the game is a mission of, null for none */
	public MapIssue issue(final String customCampaign, final String mapFile) {
		final String place = customCampaign + "|" + mapFile;
		MapIssue issue = this.known.get(place);
		if (issue == null) {
			issue = find(customCampaign, mapFile);
			this.known.put(place, issue);
		}
		return issue;
	}

	/**
	 * The name of the player's own file that is gone, when it is one that keeps the game from being played on: the map,
	 * or the custom campaign it is in. Null for a map of the game itself.
	 */
	public String missingFile(final String customCampaign, final String mapFile) {
		if (issue(customCampaign, mapFile) != MapIssue.MISSING) {
			return null;
		}
		if (customCampaign != null) {
			return CustomCampaigns.find(this.ini, customCampaign) == null ? fileName(customCampaign) : null;
		}
		return isMapOfTheGame(mapFile) ? null : fileName(mapFile);
	}

	/**
	 * Whether a map that is gone was one of the game's own, by its path alone: the player's maps folders are read as part
	 * of the game data, so their maps have a path of the data too. The game's are the campaigns' missions and the maps
	 * whose names begin with the number of players, outside the folders only the player fills.
	 */
	private static boolean isMapOfTheGame(final String mapFile) {
		if (MapFiles.isPlaceOnADevice(mapFile) || MapListCache.isOwnMap(mapFile)
				|| mapFile.replace('/', '\\').toLowerCase(Locale.ROOT).startsWith("maps\\download\\")) {
			return false;
		}
		return CampaignMaps.isCampaignMap(mapFile) || fileName(mapFile).matches("\\(\\d+\\).*");
	}

	private static String fileName(final String path) {
		return path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
	}

	private MapIssue find(final String customCampaign, final String mapFile) {
		if (customCampaign != null) {
			if (!this.campaigns.containsKey(customCampaign)) {
				this.campaigns.put(customCampaign, open(customCampaign));
			}
			final War3Campaign campaign = this.campaigns.get(customCampaign);
			if (campaign == null) {
				return MapIssue.MISSING;
			}
			if (campaign.hasMap(mapFile)) {
				return MapIssue.ofName(mapFile);
			}
		}
		return MapIssue.ofRecordedName(this.data, mapFile);
	}

	/** The custom campaign a save names, or null when it is gone or cannot be read. */
	private War3Campaign open(final String path) {
		final File file = CustomCampaigns.find(this.ini, path);
		if (file == null) {
			return null;
		}
		try {
			return War3Campaign.open(file);
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to read the campaign " + file, e);
			return null;
		}
	}

	@Override
	public void close() {
		for (final War3Campaign campaign : this.campaigns.values()) {
			if (campaign != null) {
				try {
					campaign.close();
				}
				catch (final IOException e) {
					LauncherLog.w("Unable to close " + campaign.getFile(), e);
				}
			}
		}
		this.campaigns.clear();
	}
}
