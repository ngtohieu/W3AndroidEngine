package com.etheller.warsmash.launcher;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * The launcher's campaign choices: which campaign and mission it offers, and the scene and pictures shown with them.
 */
public final class CampaignChoice {
	private CampaignChoice() {
	}

	public static final int SECTION_REIGN = 0;
	public static final int SECTION_FROZEN = 1;
	public static final int SECTION_FORSAKEN = 2;
	/** The campaigns of Forsaken Kingdom (Reforged 3.0), which the engine cannot play yet. */
	public static final int FORSAKEN_CAMPAIGNS = 2;
	/** The custom campaigns (.w3n) of the content folder, listed on a page of their own. */
	public static final int SECTION_CUSTOM = 3;

	/** A line of the campaign list: a gap, a section's header, an open campaign or a campaign still to come. */
	public static final class ListLine {
		public static final int GAP = 0;
		public static final int SECTION = 1;
		public static final int CAMPAIGN = 2;
		public static final int COMING = 3;
		/** A row of the folders the custom campaigns lie in. */
		public static final int FOLDER = 4;

		public final int kind;
		/** The section of a header; the place among {@link #FORSAKEN_CAMPAIGNS} of a campaign to come. */
		public final int index;
		public final CampaignCatalog.Entry entry;
		public final MapFolders.Row folder;

		private ListLine(final int kind, final int index, final CampaignCatalog.Entry entry) {
			this(kind, index, entry, null);
		}

		private ListLine(final int kind, final int index, final CampaignCatalog.Entry entry,
				final MapFolders.Row folder) {
			this.kind = kind;
			this.index = index;
			this.entry = entry;
			this.folder = folder;
		}
	}

	/** The section of a campaign: the expansion's own list, or the combined list's "Ex" names, are its campaigns. */
	public static int section(final CampaignCatalog.Entry entry) {
		return entry.isExpansion() ? SECTION_FROZEN : SECTION_REIGN;
	}

	/**
	 * The custom campaigns' list: their header, then the rows of the open folder and each campaign in it; empty without
	 * any.
	 */
	public static List<ListLine> customCampaignList(final FileFolders<CampaignCatalog.Entry> custom,
			final String open) {
		final List<ListLine> lines = new ArrayList<>();
		for (final FileFolders.Row<CampaignCatalog.Entry> row : custom.view(open)) {
			if (lines.isEmpty()) {
				lines.add(new ListLine(ListLine.SECTION, SECTION_CUSTOM, null));
			}
			lines.add(row.folder != null ? new ListLine(ListLine.FOLDER, 0, null, row.folder)
					: new ListLine(ListLine.CAMPAIGN, 0, row.item));
		}
		return lines;
	}

	/**
	 * The campaign list in sections, each under its header: Reign of Chaos, The Frozen Throne, the gaps of the data's
	 * list kept within them; then, when the data has its campaigns, Forsaken Kingdom still to come.
	 */
	public static List<ListLine> campaignList(final CampaignCatalog catalog,
			final CCampaignProgress.Snapshot progress) {
		final List<ListLine> lines = new ArrayList<>();
		boolean gap = true;
		int section = -1;
		int number = 0;
		for (final Object data : catalog.getDatas()) {
			if (data == null) {
				if (!gap) {
					lines.add(new ListLine(ListLine.GAP, 0, null));
					gap = true;
				}
				continue;
			}
			final CampaignCatalog.Entry entry = catalog.getEntry(number++);
			if (!CampaignCatalog.isOpen(entry, progress)) {
				continue;
			}
			if (section(entry) != section) {
				section = section(entry);
				if (!gap) {
					lines.add(new ListLine(ListLine.GAP, 0, null));
				}
				lines.add(new ListLine(ListLine.SECTION, section, null));
			}
			lines.add(new ListLine(ListLine.CAMPAIGN, 0, entry));
			gap = false;
		}
		if (lines.isEmpty()) {
			return lines;
		}
		if (catalog.hasForsakenKingdom()) {
			if (!gap) {
				lines.add(new ListLine(ListLine.GAP, 0, null));
			}
			lines.add(new ListLine(ListLine.SECTION, SECTION_FORSAKEN, null));
			for (int i = 0; i < FORSAKEN_CAMPAIGNS; i++) {
				lines.add(new ListLine(ListLine.COMING, i, null));
			}
		}
		else if (gap) {
			lines.remove(lines.size() - 1);
		}
		return lines;
	}

	/**
	 * The campaign the progress last chose; else the last one a mission opened or got into; else the first open one.
	 */
	public static CampaignCatalog.Entry playedCampaign(final CampaignCatalog catalog,
			final CCampaignProgress.Snapshot progress) {
		final CampaignCatalog.Entry chosen = catalog.getEntry(catalog.menuCampaignNumber(progress));
		if ((chosen != null) && CampaignCatalog.isOpen(chosen, progress)) {
			return chosen;
		}
		CampaignCatalog.Entry played = null;
		CampaignCatalog.Entry first = null;
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			if (!CampaignCatalog.isOpen(entry, progress)) {
				continue;
			}
			if (first == null) {
				first = entry;
			}
			if (started(entry, progress)) {
				played = entry;
			}
		}
		return played != null ? played : first;
	}

	/** A campaign a script opened, or one whose second mission is open. */
	public static boolean started(final CampaignCatalog.Entry entry, final CCampaignProgress.Snapshot progress) {
		return CampaignCatalog.isOpen(entry, progress)
				&& (!entry.getData().isDefaultOpen() || CampaignCatalog.isMissionOpen(entry, 1, progress));
	}

	/** The furthest open mission of a campaign in a version of the campaign maps, -1 for none. */
	public static int furthestMission(final CampaignCatalog.Entry entry, final CCampaignProgress.Snapshot progress,
			final boolean reforged) {
		final List<CampaignMission> missions = entry.getMissions(reforged);
		int furthest = -1;
		for (int i = 0; i < missions.size(); i++) {
			if (CampaignCatalog.isMissionOpen(entry, i, progress)) {
				furthest = i;
			}
		}
		return furthest;
	}

	/**
	 * The campaign the Missions page shows: the one chosen last, a custom one while its file is there, else the
	 * campaign page's.
	 */
	public static CampaignCatalog.Entry chosenCampaign(final GameCatalog.Campaigns campaigns, final Integer stored,
			final String storedCustom) {
		if ((stored != null) && (stored == CampaignCatalog.CUSTOM_CAMPAIGN)) {
			final CampaignCatalog.Entry custom = chosenCustomCampaign(campaigns, storedCustom);
			if (custom != null) {
				return custom;
			}
		}
		return chosenGameCampaign(campaigns, stored);
	}

	/** The game's campaign the campaign page shows chosen: the one chosen last while it is open, else the progress's. */
	public static CampaignCatalog.Entry chosenGameCampaign(final GameCatalog.Campaigns campaigns,
			final Integer stored) {
		return chosenCampaign(campaigns.catalog, campaigns.progress,
				(stored != null) && (stored == CampaignCatalog.CUSTOM_CAMPAIGN) ? null : stored);
	}

	/** The custom campaign the custom campaigns page shows chosen: the one chosen last while it is there, else null. */
	public static CampaignCatalog.Entry chosenCustomCampaign(final GameCatalog.Campaigns campaigns,
			final String storedCustom) {
		return storedCustom == null ? null : campaigns.customCampaign(storedCustom);
	}

	/**
	 * The file name of the custom campaign a mission's result is of, when it is not among the campaigns any more: it has
	 * no page to show the result on or to go on from. Null for any other result.
	 */
	public static String goneCampaign(final GameCatalog.Campaigns campaigns, final GameResult result) {
		final String custom = CampaignResult.returnsToCampaign(result) ? result.customCampaign : null;
		return (custom == null) || (campaigns.customCampaign(custom) != null) ? null : MapSections.fileName(custom);
	}

	/**
	 * What a custom campaign is chosen by in the launcher's settings, and in a result or a request: its file, as two of
	 * a name may lie in different folders. Null for a game's campaign.
	 */
	public static String customChoice(final CampaignCatalog.Entry entry) {
		return entry.isCustom() ? entry.getCustomFile().getAbsolutePath() : null;
	}

	/** Whether another campaign than the one the settings name is chosen with this one. */
	public static boolean choosesAnother(final GameCatalog.Campaigns campaigns, final CampaignCatalog.Entry entry,
			final int stored, final String storedCustom) {
		return (stored != entry.getNumber())
				|| (entry.isCustom() && (chosenCustomCampaign(campaigns, storedCustom) != entry));
	}

	public static CampaignCatalog.Entry chosenCampaign(final CampaignCatalog catalog,
			final CCampaignProgress.Snapshot progress, final Integer stored) {
		final int menu = catalog.menuCampaignNumber(progress);
		for (final int number : new int[] { stored != null ? stored : menu, menu }) {
			final CampaignCatalog.Entry entry = catalog.getEntry(number);
			if ((entry != null) && CampaignCatalog.isOpen(entry, progress)) {
				return entry;
			}
		}
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			if (CampaignCatalog.isOpen(entry, progress)) {
				return entry;
			}
		}
		return null;
	}

	/**
	 * The skin field of a campaign's background model for an edition: game data with a campaign list per edition keep a
	 * model per edition under the same Background name (HumanBackdrop_V0 is the Reign of Chaos one, _V1 the Frozen Throne
	 * one), and the engine's own game version would pick the wrong one for the other edition's list. The plain name is
	 * to be given as the fallback, for data that name it without a version.
	 */
	public static String backdropField(final String background, final String edition) {
		final int version = LauncherKeys.editionGameVersion(edition, -1);
		return version < 0 ? background : background + "_V" + version;
	}

	/** The scene behind a campaign's pages: the recording of its look, or the live model of a campaign's own background. */
	public static String campaignScene(final CampaignCatalog.Entry look) {
		if (!look.hasOwnBackground()) {
			return campaignScene(look.getSection());
		}
		// The parts of Forsaken Kingdom have recordings of their own; data without them shows the live model.
		final String section = look.getSection();
		return "HumanRE".equalsIgnoreCase(section) ? FORSAKEN_SCENES[0]
				: "UndeadRE".equalsIgnoreCase(section) ? FORSAKEN_SCENES[1] : OWN_BACKGROUND_SCENE;
	}

	/** Where the shade of a part's mission page changes across the screen, and how black it is there, as the game's. */
	public static float[] partShadeStops() {
		return new float[] { 0, 0.25f, 0.5f, 0.7f, 0.85f, 0.93f, 0.975f, 1 };
	}

	public static int[] partShadeColours() {
		return new int[] { 0x00000000, 0x1C000000, 0x45000000, 0x5E000000, 0x73000000, 0xBD000000, 0xE8000000,
				0xFF000000 };
	}

	/** The frame of the first window of a campaign of parts, its pieces as parts of the screen's height. */
	public static final float SIDE_CHAIN_WIDTH = 0.045f;
	public static final float SIDE_CORNER = 0.2f;
	/** The cog's size and the place of its middle from the screen's corner, as parts of the corner piece. */
	public static final float SIDE_COG_SIZE = 0.62f;
	public static final float SIDE_COG_INSET = 0.18f;

	/** The recordings behind the two campaigns of Forsaken Kingdom. */
	public static final String[] FORSAKEN_SCENES = { "fk_human", "fk_undead" };

	/** A scene no recording exists of: the model of the campaign's own background is shown live. */
	public static final String OWN_BACKGROUND_SCENE = "campaign_model";

	/** The entry whose look a mission's page stands in front of: its chapter's look in a custom campaign, else its own. */
	public static CampaignCatalog.Entry lookOfMission(final CampaignCatalog.Entry entry, final int mission) {
		if (!entry.isCustom()) {
			return entry;
		}
		final CampaignCatalog.Part part = entry.partOfButton(mission);
		if (part != null) {
			return part.getLook();
		}
		final List<CampaignMission> missions = entry.getMissions(false);
		return (mission >= 0) && (mission < missions.size()) ? entry.lookOfChapter(missions.get(mission).getHeader())
				: entry;
	}

	/** What stands behind a campaign as a whole: its own look, or that of the first part of a campaign of parts. */
	public static CampaignCatalog.Entry lookOfCampaign(final CampaignCatalog.Entry entry) {
		return (entry == null) || entry.getParts().isEmpty() ? entry : entry.getParts().get(0).getLook();
	}

	/** The part whose missions are shown; null for a campaign without parts and for the choice between them. */
	public static CampaignCatalog.Part shownPart(final CampaignCatalog.Entry entry, final int stored) {
		return (entry != null) && (stored >= 0) && (stored < entry.getParts().size()) ? entry.getParts().get(stored)
				: null;
	}

	/**
	 * The number of the part whose missions are shown after a game: that of the mission played, which a save loaded
	 * meanwhile may have changed; the stored one after a map of no part.
	 *
	 * @param played the button of the mission played, -1 for none
	 */
	public static int partPlayed(final CampaignCatalog.Entry entry, final int played, final int stored) {
		final int part = entry.getParts().indexOf(entry.partOfButton(played));
		return part < 0 ? stored : part;
	}

	/**
	 * The listed mission of a part to mark: that of the mission last played, else the first open one not yet won, else
	 * the first.
	 *
	 * @param played the button last played, -1 for none
	 */
	public static int chosenOfPart(final CampaignCatalog.Entry entry, final CampaignCatalog.Part part,
			final int played, final CCampaignProgress.Snapshot progress) {
		final int last = part.listedOf(played);
		if (last >= 0) {
			return last;
		}
		for (int i = 0; i < part.getMissions().size(); i++) {
			if (CampaignCatalog.isMissionOpen(entry, part.getButton(i), progress)
					&& (part.wonButton(entry, i, progress) < 0)) {
				return i;
			}
		}
		return 0;
	}

	/**
	 * Whether a mission opens a group of the custom campaign's list, headed by its chapter: the first mission, and each
	 * one whose chapter differs from the one before it. Game campaigns head every row with its chapter instead.
	 */
	public static boolean startsChapter(final CampaignCatalog.Entry entry, final CampaignMission previous,
			final CampaignMission mission) {
		return entry.isCustom() && !mission.getHeader().trim().isEmpty()
				&& ((previous == null) || !previous.getHeader().trim().equals(mission.getHeader().trim()));
	}

	/** The scene behind a campaign's pages: the recorded model its Background names. */
	public static String campaignScene(final String section) {
		switch (section.toLowerCase(Locale.ROOT)) {
		case "human":
			return "roc_human";
		case "undead":
			return "roc_undead";
		case "orc":
			return "roc_orc";
		case "nightelf":
			return "roc_nightelf";
		case "nightelfex":
			return "tft_nightelf";
		case "humanex":
			return "tft_human";
		case "undeadex":
			return "tft_undead";
		case "orcex":
			return "tft_orc";
		default:
			return "roc_prologue";
		}
	}

	/** The classic recordings are 1920 x 810 pixels with a 3:4 pixel shape, so they play at 16:9 (like their posters). */
	public static final float RECORDING_ASPECT = 16f / 9f;

	/** A Reforged mission picture of the game data: a jpg in a campaign's own folder (lower case path). */
	public static boolean missionPicture(final String lowerPath) {
		// The credits and crests lie right in the campaign folder.
		return lowerPath.startsWith(SkinArt.MISSION_FOLDER) && lowerPath.endsWith(".jpg")
				&& (lowerPath.indexOf('\\', SkinArt.MISSION_FOLDER.length()) >= 0);
	}

	/**
	 * The Reforged picture of each mission, by the words of its name: the campaign's folder is the one most names
	 * point to, then each mission takes the best match in it. The pictures are keyed by their path below the mission
	 * folder; the values come back as given.
	 */
	public static <T> List<T> missionPictures(final List<String> missionNames, final Map<String, T> pictures) {
		final List<T> found = new ArrayList<>();
		for (int i = 0; i < missionNames.size(); i++) {
			found.add(null);
		}
		if (pictures.isEmpty()) {
			return found;
		}
		final List<List<String>> names = new ArrayList<>();
		for (final String mission : missionNames) {
			names.add(words(mission));
		}
		final Map<String, Integer> votes = new HashMap<>();
		for (final List<String> name : names) {
			final String best = bestPicture(name, pictures.keySet(), null);
			if (best != null) {
				votes.merge(best.substring(0, best.lastIndexOf('\\') + 1), 1, Integer::sum);
			}
		}
		String folder = null;
		for (final Map.Entry<String, Integer> vote : votes.entrySet()) {
			if ((folder == null) || (vote.getValue() > votes.get(folder))) {
				folder = vote.getKey();
			}
		}
		if (folder == null) {
			return found;
		}
		for (int i = 0; i < found.size(); i++) {
			final String best = bestPicture(names.get(i), pictures.keySet(), folder);
			found.set(i, best == null ? null : pictures.get(best));
		}
		return found;
	}

	/** The Reforged picture of a mission by its name alone, or null; keyed as {@link #missionPictures}. */
	public static <T> T missionPicture(final String missionName, final Map<String, T> pictures) {
		final String best = bestPicture(words(missionName), pictures.keySet(), null);
		return best == null ? null : pictures.get(best);
	}

	private static String bestPicture(final List<String> name, final Collection<String> paths, final String folder) {
		String best = null;
		int bestScore = 0;
		for (final String path : paths) {
			if ((folder != null) && !(path.startsWith(folder) && (path.indexOf('\\', folder.length()) < 0))) {
				continue;
			}
			final List<String> file = words(path.substring(path.lastIndexOf('\\') + 1));
			int score = 0;
			for (final String word : name) {
				if (file.contains(word)) {
					score++;
				}
			}
			if (score > bestScore) {
				best = path;
				bestScore = score;
			}
		}
		return best;
	}

	private static List<String> words(final String text) {
		final List<String> words = new ArrayList<>();
		for (final String word : text.toLowerCase(Locale.ROOT).replace(".jpg", "").split("[^a-z]+")) {
			if ((word.length() >= 3) && !"the".equals(word) && !"and".equals(word)) {
				words.add(word);
			}
		}
		return words;
	}

	/** The folder of a map of the list, below Maps, with forward slashes; "" for the top. */
	public static String mapFolder(final String path) {
		String folder = path.replace('\\', '/');
		final int slash = folder.lastIndexOf('/');
		folder = slash < 0 ? "" : folder.substring(0, slash);
		if (folder.regionMatches(true, 0, "maps", 0, 4) && ((folder.length() == 4) || (folder.charAt(4) == '/'))) {
			folder = folder.substring(Math.min(folder.length(), 5));
		}
		return folder;
	}

	/** The game's own folders as the original list names them; a lower-cased one of the data gets a capital. */
	public static String folderName(final String name) {
		switch (name) {
		case "frozenthrone":
			return "FrozenThrone";
		case "scenario":
			return "Scenario";
		case "download":
			return "Download";
		default:
			return "..".equals(name) || !name.equals(name.toLowerCase(Locale.ROOT)) ? name
					: Character.toUpperCase(name.charAt(0)) + name.substring(1);
		}
	}

	/** How many players a map has: its user and computer slots. */
	public static int players(final GameCatalog.MapDetails details) {
		int players = 0;
		for (final GameCatalog.Slot slot : details.slots) {
			if ((slot.type == 1) || (slot.type == 2)) {
				players++;
			}
		}
		return players;
	}

	/** The chosen map while the list has it, else the first that can be played; null when there is none. */
	public static String chosenMap(final String stored, final List<GameCatalog.MapEntry> maps) {
		for (final GameCatalog.MapEntry entry : maps) {
			if (entry.path.equals(stored)) {
				return stored;
			}
		}
		for (final GameCatalog.MapEntry entry : maps) {
			if (entry.issue == MapIssue.NONE) {
				return entry.path;
			}
		}
		return null;
	}

	/** A game time as the load page shows it. */
	public static String elapsed(final float seconds) {
		final int total = Math.max(0, (int) seconds);
		return String.format(Locale.ROOT, "%02d:%02d:%02d", total / 3600, (total / 60) % 60, total % 60);
	}

	/** A campaign header without its " Campaign" ending, as the profile page lists it. */
	public static String shortCampaign(final CharSequence header) {
		final String text = header.toString();
		return text.endsWith(" Campaign") ? text.substring(0, text.length() - " Campaign".length()) : text;
	}
}
