package com.etheller.warsmash.launcher;

import java.util.Locale;
import java.util.regex.Pattern;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * The one name a mission of a campaign has in the match log and the progress: {@code edition:section:NN}, the edition
 * being {@code classic} or {@code reforged}, the section the combined list's name of the campaign (the chapter's id
 * in the achievements) and NN the mission's place in the catalog's list from 1, in two digits. A mission of a campaign the
 * player added keeps {@code custom:<campaign file>:<map file>}, and a game that is no mission the map's file name.
 * Logs written before the key was made name a mission by its map's path or by the campaign's number; {@link
 * #canonical} turns those into the key.
 */
public final class CampaignKeys {
	public static final String CUSTOM = "custom";

	private CampaignKeys() {
	}

	/**
	 * The key of a mission.
	 *
	 * @param mission the mission's index in the catalog's list, from 0
	 */
	public static String key(final String edition, final String section, final int mission) {
		final int number = mission + 1;
		return edition + ":" + section + ":" + (number < 10 ? "0" : "") + number;
	}

	/** Whether a key is of the form {@code edition:section:NN}. */
	public static boolean isCanonical(final String key) {
		final String[] parts = key.split(":", -1);
		if ((parts.length != 3) || !isEdition(parts[0]) || parts[1].isEmpty() || (parts[2].length() < 2)) {
			return false;
		}
		for (int i = 0; i < parts[2].length(); i++) {
			if (!Character.isDigit(parts[2].charAt(i))) {
				return false;
			}
		}
		return true;
	}

	private static boolean isEdition(final String text) {
		return AchievementRules.EDITION_CLASSIC.equals(text) || AchievementRules.EDITION_REFORGED.equals(text);
	}

	/**
	 * The key of the mission a map is, or null when no mission of the catalog has it (or several have it and the
	 * campaign does not tell which).
	 *
	 * @param campaign the number scripts know the campaign by, or a negative number when it is not known
	 * @param mapPath  the map's path in either version of the campaign maps, with or without its extension
	 */
	public static String of(final CampaignCatalog catalog, final boolean reforged, final int campaign,
			final String mapPath) {
		if ((catalog == null) || (mapPath == null) || mapPath.isEmpty()) {
			return null;
		}
		final String edition = AchievementRules.editionName(reforged);
		final String found = find(catalog, edition, campaign, normal(mapPath), false);
		return found != null ? found : find(catalog, edition, campaign, fileOf(normal(mapPath)), true);
	}

	/**
	 * The key a game of the log has now: a key that is one already, a custom or plain one are taken as they are; the
	 * older path forms ({@code edition:path} and {@code edition:cN:file}) are made into the key when the catalog has
	 * the mission, else left as they are.
	 *
	 * @param campaign the number the log keeps of the game's campaign, or a negative number
	 */
	public static String canonical(final CampaignCatalog catalog, final String stored, final int campaign) {
		if ((catalog == null) || (stored == null) || stored.isEmpty() || isCanonical(stored)) {
			return stored;
		}
		final int first = stored.indexOf(':');
		if ((first <= 0) || !isEdition(stored.substring(0, first))) {
			return stored;
		}
		final boolean reforged = AchievementRules.EDITION_REFORGED.equals(stored.substring(0, first));
		String rest = stored.substring(first + 1);
		int number = campaign;
		final int second = rest.indexOf(':');
		if ((second > 1) && (rest.charAt(0) == 'c') && isNumber(rest.substring(1, second))) {
			number = Integer.parseInt(rest.substring(1, second));
			rest = rest.substring(second + 1);
		}
		final String key = of(catalog, reforged, number, rest);
		return key != null ? key : stored;
	}

	/** The maps of the campaigns of The Frozen Throne: humanx01, orcx01_02. */
	private static final Pattern EXPANSION_MAP = Pattern.compile("(human|orc|undead|nightelf)x\\d.*");

	/**
	 * The key of a mission the older data's list of The Frozen Throne named, which has the campaigns' names of Reign of
	 * Chaos: the map tells the game. Any other key is taken as it is.
	 */
	static String ofGame(final String key, final String map) {
		if (!isCanonical(key) || !EXPANSION_MAP.matcher(fileOf(normal(map))).matches()) {
			return key;
		}
		final int number = key.lastIndexOf(':');
		return key.substring(0, number).toLowerCase(Locale.ROOT).endsWith("ex") ? key
				: key.substring(0, number) + "Ex" + key.substring(number);
	}

	/**
	 * The indices, from 0, of the missions of a campaign's section that the given maps are, in the order of the maps;
	 * null when the section is not in the catalog or a map is not one of its missions.
	 */
	public static int[] missionsOf(final CampaignCatalog catalog, final String section, final java.util.List<String> maps) {
		final CampaignCatalog.Entry entry = catalog == null ? null : catalog.entryOfProgressSection(section);
		if ((entry == null) || entry.isCustom() || maps.isEmpty()) {
			return null;
		}
		final int[] found = new int[maps.size()];
		for (int m = 0; m < found.length; m++) {
			found[m] = -1;
			final String wanted = normal(maps.get(m));
			for (int i = 0; (i < entry.getMissions(true).size()) && (found[m] < 0); i++) {
				for (final boolean reforged : new boolean[] { false, true }) {
					final String map = catalog.missionMapFilename(entry, i, reforged);
					if ((map != null) && normal(map).equals(wanted)) {
						found[m] = i;
					}
				}
			}
			if (found[m] < 0) {
				return null;
			}
		}
		return found;
	}

	/**
	 * The indices, from 0, of the missions of a campaign's section that are played: the in-engine cinematics have a place
	 * in the list too, also before a map. Null when the section is not in the catalog or has none in the edition.
	 */
	static int[] playedMissions(final CampaignCatalog catalog, final String section, final boolean reforged) {
		final CampaignCatalog.Entry entry = catalog.entryOfProgressSection(section);
		if ((entry == null) || entry.isCustom()) {
			return null;
		}
		final java.util.List<CampaignMission> missions = entry.getMissions(reforged);
		final int[] played = new int[missions.size()];
		int count = 0;
		for (int i = 0; i < played.length; i++) {
			if (!missions.get(i).isModel()) {
				played[count++] = i;
			}
		}
		return count == 0 ? null : java.util.Arrays.copyOf(played, count);
	}

	private static boolean isNumber(final String text) {
		if (text.isEmpty() || (text.length() > 6)) {
			return false;
		}
		for (int i = 0; i < text.length(); i++) {
			if (!Character.isDigit(text.charAt(i))) {
				return false;
			}
		}
		return true;
	}

	/** The one mission whose map is {@code wanted}, by its path or (when {@code byFile}) by its file name. */
	private static String find(final CampaignCatalog catalog, final String edition, final int campaign,
			final String wanted, final boolean byFile) {
		for (final boolean onlyCampaign : new boolean[] { true, false }) {
			if (onlyCampaign && (campaign < 0)) {
				continue;
			}
			final java.util.Set<String> found = new java.util.TreeSet<>();
			for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
				if (entry.isCustom() || (onlyCampaign && (entry.getNumber() != campaign))) {
					continue;
				}
				final int count = entry.getMissions(true).size();
				for (int i = 0; i < count; i++) {
					for (final boolean reforged : new boolean[] { false, true }) {
						final String map = catalog.missionMapFilename(entry, i, reforged);
						if ((map != null) && (byFile ? fileOf(normal(map)) : normal(map)).equals(wanted)) {
							found.add(key(edition, entry.getProgressSection(), i));
						}
					}
				}
			}
			// Two missions with the map are not told apart by it.
			if (found.size() == 1) {
				return found.iterator().next();
			}
		}
		return null;
	}

	/** A map's path in lower case, with forward slashes and without its extension. */
	static String normal(final String path) {
		final String lower = path.replace('\\', '/').toLowerCase(Locale.ROOT);
		final int dot = lower.lastIndexOf('.');
		return dot > lower.lastIndexOf('/') ? lower.substring(0, dot) : lower;
	}

	private static String fileOf(final String normal) {
		return normal.substring(normal.lastIndexOf('/') + 1);
	}
}
