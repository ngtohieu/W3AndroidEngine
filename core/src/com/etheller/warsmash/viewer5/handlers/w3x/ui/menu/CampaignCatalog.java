package com.etheller.warsmash.viewer5.handlers.w3x.ui.menu;

import java.io.File;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.MapNames;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.w3f.War3CampaignW3f;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/**
 * The campaigns of the game data as the campaign screen lists them, read from the skin's campaign file or, when the
 * data has none, from the combined list of later versions.
 */
public final class CampaignCatalog {
	private static final String COMBINED_FILE = "UI\\CampaignInfoClassic.txt";
	/**
	 * Since 1.32 the campaigns also come as the remade maps of Reforged, listed apart with the same campaigns and
	 * missions; the game's campaign screen chooses between the two versions.
	 */
	private static final String REFORGED_FILE = "UI\\CampaignInfoReforged.txt";
	/**
	 * The first maps of the two Forsaken Kingdom campaigns, which only Reforged 3.0 brought; no campaign file of the
	 * data lists them, the game's web menu does.
	 */
	private static final String[] FORSAKEN_KINGDOM_MAPS = { "Campaign\\ForsakenKingdom\\HumanRe01.w3xd",
		"Campaign\\ForsakenKingdom\\UndeadRe01.w3xd", "Campaign\\ForsakenKingdom\\HumanRe01.w3x",
		"Campaign\\ForsakenKingdom\\UndeadRe01.w3x" };
	/** Forsaken Kingdom's own campaign list, apart from the lists of the older campaigns. */
	private static final String FORSAKEN_KINGDOM_FILE = "UI\\CampaignInfoDLC01.txt";
	private static final String[] FORSAKEN_KINGDOM_SECTIONS = { "HumanRE", "UndeadRE" };
	/** Where the missions of a campaign file made of Forsaken Kingdom's maps lie, in lower case. */
	private static final String FORSAKEN_KINGDOM_FOLDER = "campaign\\forsakenkingdom\\";

	/**
	 * The number every custom campaign is known by: scripts of a custom campaign keep their progress in the
	 * campaign's own, so no number of the game's list is taken.
	 */
	public static final int CUSTOM_CAMPAIGN = 1000;

	/**
	 * One of the two campaigns of Forsaken Kingdom within a campaign file of its missions: named, listed and shown as
	 * the game's own list of them has it, played from the file's buttons.
	 */
	public static final class Part {
		private final Entry look;
		private final String section;
		private final List<CampaignMission> missions;
		private final int[] buttons;
		/** The maps of all the file's buttons, by file name in lower case. */
		private final List<String> maps;

		private Part(final Entry look, final String section, final List<CampaignMission> missions, final int[] buttons,
				final List<String> maps) {
			this.look = look;
			this.section = section;
			this.missions = Collections.unmodifiableList(missions);
			this.buttons = buttons;
			this.maps = maps;
		}

		/** The names, cinematics and background of the part. */
		public CampaignMenuData getData() {
			return this.look.data;
		}

		/** What the part's pages stand in front of. */
		public Entry getLook() {
			return this.look;
		}

		/** The missions the game's list names, in its order; a mission played over several maps is one. */
		public List<CampaignMission> getMissions() {
			return this.missions;
		}

		/** The campaign file's button that starts a listed mission. */
		public int getButton(final int listed) {
			return this.buttons[listed];
		}

		/** The game campaign whose result banner the part's victories show. */
		public String getBannerSection() {
			return this.section.equalsIgnoreCase(FORSAKEN_KINGDOM_SECTIONS[0]) ? "Human" : "Undead";
		}

		private boolean holds(final int button) {
			return (button >= 0) && (button < this.maps.size())
					&& this.maps.get(button).startsWith(this.section.toLowerCase(Locale.ROOT));
		}

		/** The listed mission a button's map belongs to, -1 when it is not of this part. */
		public int listedOf(final int button) {
			int found = -1;
			if (holds(button)) {
				for (int i = 0; i < this.buttons.length; i++) {
					if ((this.buttons[i] <= button) && ((found < 0) || (this.buttons[i] > this.buttons[found]))) {
						found = i;
					}
				}
			}
			return found;
		}

		/**
		 * Whether a button's mission has been reached: the part's first, one a map made available (the maps number the
		 * two campaigns by their places in the game's list), one already won, or the one after a mission whose last map
		 * has been won.
		 */
		private boolean isReached(final Entry entry, final int button) {
			final int listed = listedOf(button);
			if (listed <= 0) {
				return listed == 0;
			}
			final int campaign = this.section.equalsIgnoreCase(FORSAKEN_KINGDOM_SECTIONS[0]) ? 0 : 1;
			if (entry.customProgress.isMissionAvailable(campaign, listed) || (wonButton(entry, listed, null) >= 0)) {
				return true;
			}
			return isMissionWon(entry, lastButton(listed - 1), null);
		}

		/** The button of the last of a listed mission's maps. */
		private int lastButton(final int listed) {
			int last = this.buttons[listed];
			for (int i = last + 1; i < this.maps.size(); i++) {
				if (listedOf(i) == listed) {
					last = i;
				}
			}
			return last;
		}

		/** Whether the last map of the part's last mission has been won. */
		public boolean isCompleted(final Entry entry) {
			return isMissionWon(entry, lastButton(this.buttons.length - 1), null);
		}

		/** The button among a listed mission's maps that has been won, -1 when none. */
		public int wonButton(final Entry entry, final int listed, final CCampaignProgress.Snapshot progress) {
			for (int button = this.buttons[listed]; button < this.maps.size(); button++) {
				if ((listedOf(button) == listed) && isMissionWon(entry, button, progress)) {
					return button;
				}
			}
			return -1;
		}
	}

	/** A campaign with the number scripts know it by. */
	public static final class Entry {
		private final CampaignMenuData data;
		private final int number;
		private final String section;
		/** Whether the campaign belongs to The Frozen Throne. */
		private boolean expansion;
		private List<CampaignMission> reforgedMissions;
		/** A custom campaign's file; null for a campaign of the game's list. */
		private File customFile;
		/** A custom campaign's buttons shown from the start. */
		private boolean[] visibleFromStart;
		/** A custom campaign's own progress, which its missions are opened and won in. */
		private CCampaignProgress.Snapshot customProgress;
		/** Whether a custom campaign is played on the difficulty chosen; else it has the one it was made for. */
		private boolean variableDifficulty = true;
		/** Whether the campaign names a background model of its own instead of the look of a game campaign. */
		private boolean ownBackground;
		/** The look of the chapters the campaign gives a background of their own, by the chapter's lower-case title. */
		private Map<String, Entry> chapterLooks = Collections.emptyMap();
		/** Whether the campaign file's missions are Forsaken Kingdom's. */
		private boolean forsakenKingdom;
		private List<Part> parts = Collections.emptyList();

		private Entry(final CampaignMenuData data, final int number, final String section) {
			this.data = data;
			this.number = number;
			this.section = section;
			this.reforgedMissions = data.getMissions();
		}

		public boolean isCustom() {
			return this.customFile != null;
		}

		/** Whether the custom campaign is made of Forsaken Kingdom's missions, which need that game data. */
		public boolean isForsakenKingdom() {
			return this.forsakenKingdom;
		}

		/** The campaigns a Forsaken Kingdom campaign file is shown as; empty for every other campaign. */
		public List<Part> getParts() {
			return this.parts;
		}

		/** The part a button's mission belongs to; null for none. */
		public Part partOfButton(final int button) {
			for (final Part part : this.parts) {
				if (part.listedOf(button) >= 0) {
					return part;
				}
			}
			return null;
		}

		/** The custom campaign's file; null for a campaign of the game's list. */
		public File getCustomFile() {
			return this.customFile;
		}

		/** Whether the campaign's scene is its own background model; no recording of a game campaign then fits. */
		public boolean hasOwnBackground() {
			return this.ownBackground;
		}

		/**
		 * The entry whose look (background, fog and scene) the missions of a chapter are shown in: the one the campaign
		 * names for the chapter, else the campaign itself.
		 */
		public Entry lookOfChapter(final String chapter) {
			final Entry look = chapter == null ? null : this.chapterLooks.get(chapter.trim().toLowerCase(Locale.ROOT));
			return look != null ? look : this;
		}

		/** Whether the difficulty chosen is played; a custom campaign may be made for one difficulty only. */
		public boolean isVariableDifficulty() {
			return this.variableDifficulty;
		}

		/** The progress the entry's missions are opened and won in: a custom campaign's own, else the one given. */
		public CCampaignProgress.Snapshot progress(final CCampaignProgress.Snapshot listProgress) {
			return this.customProgress != null ? this.customProgress : listProgress;
		}

		/**
		 * The missions of a version of the campaign maps. The Reforged list may go on past the classic one (its
		 * prologue has three chapters more); the missions both lists have are the same, so the classic missions are
		 * always the first ones of the Reforged list.
		 */
		public List<CampaignMission> getMissions(final boolean reforged) {
			return reforged ? this.reforgedMissions : this.data.getMissions();
		}

		public CampaignMenuData getData() {
			return this.data;
		}

		public int getNumber() {
			return this.number;
		}

		public String getSection() {
			return this.section;
		}

		/**
		 * The campaign's name in a profile's progress: its section in the combined list, whatever list the data have. The
		 * lists of the older data name the campaigns of both games alike.
		 */
		public String getProgressSection() {
			return this.expansion && !this.section.toLowerCase(Locale.ROOT).endsWith("ex") ? this.section + "Ex"
					: this.section;
		}

		/** Whether the campaign is one of The Frozen Throne's. */
		public boolean isExpansion() {
			return this.expansion;
		}
	}

	private final DataTable strings;
	private final CCampaignProgress.CampaignList list;
	private final boolean classicList;
	private final boolean unified;
	private final String[] campaignList;
	private final CampaignMenuData[] datas;
	private final List<Entry> entries;
	private DataSource dataSource;
	/** The models of the screens asked for, null for one that has none. */
	private final Map<Integer, String> screenModels = new HashMap<>();
	private DataTable reforgedStrings;
	private boolean forsakenKingdom;
	private final List<CampaignMenuData> forsakenKingdomData = new ArrayList<>();

	private CampaignCatalog(final DataTable strings, final CCampaignProgress.CampaignList list,
			final boolean classicList, final boolean unified) {
		this.strings = strings;
		this.list = list;
		this.classicList = classicList;
		this.unified = unified;
		final Element index = strings.get("Index");
		if (index == null) {
			this.campaignList = new String[0];
			this.datas = new CampaignMenuData[0];
			this.entries = Collections.emptyList();
			return;
		}
		// Read entry by entry: the joined field string drops the blank entries at the start of the list.
		this.campaignList = index.getFieldAsList("CampaignList").toArray(new String[0]);
		this.datas = new CampaignMenuData[this.campaignList.length];
		final List<Entry> named = new ArrayList<>();
		for (int i = 0; i < this.campaignList.length; i++) {
			final Element element = strings.get(this.campaignList[i]);
			if (element != null) {
				this.datas[i] = new CampaignMenuData(element);
				// Scripts number the campaigns by their place among the list's named entries (SetMissionAvailable,
				// SetCampaignAvailable); a blank entry is a gap between groups of campaigns on the screen.
				final Entry entry = new Entry(this.datas[i], named.size(), this.campaignList[i]);
				// The expansion's own list names its campaigns without the "Ex" the combined list gives them.
				entry.expansion = unified ? this.campaignList[i].toLowerCase(Locale.ROOT).endsWith("ex")
						: list == CCampaignProgress.CampaignList.FROZEN_THRONE;
				named.add(entry);
			}
		}
		this.entries = Collections.unmodifiableList(named);
	}

	/**
	 * The campaign file the skin names for a game version (0 Reign of Chaos, 1 The Frozen Throne): the data of these
	 * versions list their campaigns apart. When the data lacks that version's file the other version's is taken, and
	 * data with neither (the combined list of later versions) keeps the field as it is.
	 *
	 * @param skinField the skin's CampaignFile field for a game version
	 */
	public static String campaignFile(final DataSource dataSource, final IntFunction<String> skinField,
			final int version) {
		final String file = skinField.apply(version);
		if (dataSource.has(file)) {
			return file;
		}
		final String other = skinField.apply(1 - version);
		return dataSource.has(other) ? other : file;
	}

	/**
	 * @param campaignFile the skin's CampaignFile field
	 */
	public static CampaignCatalog load(final DataSource dataSource, final String campaignFile) throws IOException {
		final DataTable strings = new DataTable(StringBundle.EMPTY);
		if (dataSource.has(campaignFile)) {
			try (InputStream stream = dataSource.getResourceAsStream(campaignFile)) {
				strings.readTXT(stream, true);
			}
			final boolean classicList = !campaignFile.toLowerCase(Locale.ROOT).contains("_exp");
			return new CampaignCatalog(strings, classicList ? CCampaignProgress.CampaignList.REIGN_OF_CHAOS
					: CCampaignProgress.CampaignList.FROZEN_THRONE, classicList, false).withReforged(dataSource);
		}
		try (InputStream stream = dataSource.getResourceAsStream(COMBINED_FILE)) {
			strings.readTXT(stream, true);
		}
		return new CampaignCatalog(strings, CCampaignProgress.CampaignList.COMBINED, false, true)
				.withReforged(dataSource);
	}

	private CampaignCatalog withReforged(final DataSource dataSource) throws IOException {
		this.dataSource = dataSource;
		this.forsakenKingdom = hasForsakenKingdom(dataSource);
		readForsakenKingdom(dataSource);
		if (dataSource.has(REFORGED_FILE)) {
			this.reforgedStrings = new DataTable(StringBundle.EMPTY);
			try (InputStream stream = dataSource.getResourceAsStream(REFORGED_FILE)) {
				this.reforgedStrings.readTXT(stream, true);
			}
			for (final Entry entry : this.entries) {
				final Element element = this.reforgedStrings.get(entry.section);
				if (element == null) {
					continue;
				}
				final List<CampaignMission> classic = entry.data.getMissions();
				final List<CampaignMission> remade = new CampaignMenuData(element).getMissions();
				if (remade.size() > classic.size()) {
					final List<CampaignMission> missions = new ArrayList<>(classic);
					missions.addAll(remade.subList(classic.size(), remade.size()));
					entry.reforgedMissions = Collections.unmodifiableList(missions);
				}
			}
		}
		return this;
	}

	/**
	 * A custom campaign as the campaign pages list it.
	 *
	 * @param section          the game's campaign that lends its look and result banner
	 * @param visibleFromStart the buttons shown without a script showing them
	 * @param progress         the campaign's own progress
	 */
	public static Entry customEntry(final CampaignMenuData data, final String section, final File file,
			final boolean[] visibleFromStart, final CCampaignProgress.Snapshot progress) {
		final Entry entry = new Entry(data, CUSTOM_CAMPAIGN, section);
		entry.customFile = file;
		entry.visibleFromStart = visibleFromStart.clone();
		final List<String> maps = new ArrayList<>();
		for (final CampaignMission mission : data.getMissions()) {
			maps.add(mission.getMapFilename());
		}
		entry.customProgress = progress.ofMaps(maps);
		return entry;
	}

	/** The game's campaign section of an interface race a custom campaign names; null for another number. */
	private static String raceSection(final int race) {
		switch (race) {
		case 0:
			return "Human";
		case 1:
			return "Orc";
		case 2:
			return "Undead";
		case 3:
			return "NightElf";
		default:
			return null;
		}
	}

	/** The number of the main menu's screen in the editor's campaign screen list. */
	private static final int MAIN_MENU_BACKGROUND = 5;
	/** The file with the editor's campaign screen list. */
	private static final String SCREENS_FILE = "UI\\WorldEditData.txt";

	/**
	 * What stands behind a campaign that names a screen of the menus or of the Rebirth campaigns: the model the
	 * editor's list gives it or, without one that can be shown, the main menu's own; null for a screen of a campaign of
	 * the game, whose look it has.
	 */
	private String screenBackground(final int index) {
		if (((index < 5) || (index > 7)) && (index != 12) && (index != 13)) {
			return null;
		}
		if (!this.screenModels.containsKey(index)) {
			this.screenModels.put(index, screenModel(index));
		}
		final String model = this.screenModels.get(index);
		return (model == null) && (index == MAIN_MENU_BACKGROUND) ? "GlueSpriteLayerBackground" : model;
	}

	/** The model of a screen of the editor's list, or null when it has none with a camera to show it by. */
	private String screenModel(final int index) {
		if (!this.dataSource.has(SCREENS_FILE)) {
			return null;
		}
		try {
			final DataTable table = new DataTable(StringBundle.EMPTY);
			table.readTXT(this.dataSource.getResourceAsStream(SCREENS_FILE), true);
			final Element screens = table.get("CampaignScreens");
			// expansion, name, number, model
			final List<String> screen = screens == null ? Collections.emptyList()
					: screens.getFieldAsList(String.format(Locale.ROOT, "%02d", index));
			if ((screen.size() < 4) || screen.get(3).isEmpty()) {
				return null;
			}
			final String base = AssetPathFallback.withoutModelExtension(screen.get(3));
			final String file = this.dataSource.has(base + ".mdx") ? base + ".mdx" : base + ".mdl";
			return this.dataSource.has(file) && !new MdlxModel(this.dataSource.read(file)).getCameras().isEmpty() ? file
					: null;
		}
		catch (final IOException | RuntimeException e) {
			Log.error("The campaign screen " + index + " does not read", e);
			return null;
		}
	}

	/**
	 * The game's campaign section whose background screen a campaign's information names (the editor's campaign screen
	 * list); null for its own model (-1), the menu screens and any number the list does not have.
	 */
	private static String backgroundSection(final int index) {
		switch (index) {
		case 0:
			return "Tutorial";
		case 1:
		case 12:
			return "Human";
		case 2:
			return "Orc";
		case 3:
		case 13:
			return "Undead";
		case 4:
			return "NightElf";
		case 8:
			return "NightElfEx";
		case 9:
			return "HumanEx";
		case 10:
			return "UndeadEx";
		case 11:
			return "OrcEx";
		default:
			return null;
		}
	}

	/** Blood Elves, as a campaign's name or description calls them. */
	private static final Pattern BLOOD_ELVES = Pattern.compile(
			"blood[\\s-]*el(f|ves|ven)|sin['\u2019]?\\s*dorei|quel['\u2019]?\\s*thalas|silvermoon",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	/** Whether a campaign's text tells of the Blood Elves, who have the Human interface and their own campaign. */
	public static boolean tellsOfBloodElves(final String text) {
		return (text != null) && BLOOD_ELVES.matcher(text).find();
	}

	/**
	 * A custom campaign's entry, read from its open file: its mission buttons, in the look of the game's campaign of
	 * the campaign screen its information names or, when it names none the list has, the race whose interface it asks
	 * for (the expansion's when the campaign is made for it and the list has it). A
	 * Human campaign of the Blood Elves, told by its name or description, has the look of the expansion's Blood Elf
	 * campaign.
	 *
	 * @param progress the campaign's own progress
	 */
	public Entry customEntry(final War3Campaign campaign, final CCampaignProgress.Snapshot progress) {
		final War3CampaignW3f info = campaign.getInfo();
		final String race = raceSection(info.getInterfaceRace());
		final String screen = backgroundSection(info.getBackgroundIndex());
		Entry look = screen != null ? entryOfSection(screen) : null;
		if ((look == null) && "Human".equals(race)
				&& tellsOfBloodElves(campaign.getName() + "\n" + campaign.text(info.getDescription()))) {
			look = entryOfSection("HumanEx");
		}
		if ((race != null) && (look == null)) {
			if (info.isExpansion()) {
				look = entryOfSection(race + "Ex");
			}
			if (look == null) {
				look = entryOfSection(race);
			}
		}
		final List<War3CampaignW3f.Button> buttons = info.getButtons();
		final List<CampaignMission> missions = new ArrayList<>();
		final boolean[] visible = new boolean[buttons.size()];
		for (int i = 0; i < buttons.size(); i++) {
			final War3CampaignW3f.Button button = buttons.get(i);
			missions.add(new CampaignMission(campaign.text(button.getChapter()), campaign.text(button.getTitle()),
					button.getMapPath()));
			visible[i] = button.isVisibleFromStart();
		}
		final String author = campaign.text(info.getAuthor());
		final String model = info.getBackgroundModel();
		final boolean ownModel = (model != null) && !model.trim().isEmpty();
		final String background = ownModel ? model.trim()
				: screenBackground(info.getBackgroundIndex());
		final CampaignMenuData data = new CampaignMenuData(author.isEmpty() ? campaign.text(info.getDifficulty()) : author,
				MapNames.readable(campaign.getName(), campaign.getFile().getName()), look != null ? look.data : null, background, missions);
		final Entry entry = customEntry(data, look != null ? look.section : "", campaign.getFile(), visible, progress);
		entry.variableDifficulty = info.isVariableDifficulty();
		entry.ownBackground = background != null;
		entry.forsakenKingdom = isForsakenKingdomFile(missions);
		entry.parts = entry.forsakenKingdom ? parts(entry) : Collections.emptyList();
		entry.chapterLooks = chapterLooks(campaign, entry);
		return entry;
	}

	private static String normalMap(final String map) {
		return map.replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	/** A map's file name without its extension, in lower case. */
	private static String mapName(final String map) {
		final String path = normalMap(map);
		final String file = path.substring(path.lastIndexOf('\\') + 1);
		final int dot = file.lastIndexOf('.');
		return dot > 0 ? file.substring(0, dot) : file;
	}

	private static boolean isForsakenKingdomFile(final List<CampaignMission> missions) {
		for (final CampaignMission mission : missions) {
			if (!normalMap(mission.getMapFilename()).startsWith(FORSAKEN_KINGDOM_FOLDER)) {
				return false;
			}
		}
		return !missions.isEmpty();
	}

	/** The two campaigns of the game's Forsaken Kingdom list that the file holds missions of. */
	private List<Part> parts(final Entry own) {
		final List<CampaignMission> buttons = own.data.getMissions();
		final List<String> maps = new ArrayList<>();
		for (final CampaignMission button : buttons) {
			maps.add(mapName(button.getMapFilename()));
		}
		final List<Part> parts = new ArrayList<>();
		for (int p = 0; p < this.forsakenKingdomData.size(); p++) {
			final CampaignMenuData data = this.forsakenKingdomData.get(p);
			final List<CampaignMission> listed = new ArrayList<>();
			final List<Integer> numbers = new ArrayList<>();
			for (final CampaignMission mission : data.getMissions()) {
				final int button = maps.indexOf(mapName(mission.getMapFilename()));
				if (button >= 0) {
					listed.add(new CampaignMission(mission.getHeader(), mission.getMissionName(),
							buttons.get(button).getMapFilename()));
					numbers.add(button);
				}
			}
			if (listed.isEmpty()) {
				continue;
			}
			final Entry look = new Entry(data, CUSTOM_CAMPAIGN, FORSAKEN_KINGDOM_SECTIONS[p]);
			look.ownBackground = true;
			parts.add(new Part(look, FORSAKEN_KINGDOM_SECTIONS[p], listed,
					numbers.stream().mapToInt(Integer::intValue).toArray(), maps));
		}
		return Collections.unmodifiableList(parts);
	}

	/** The names, cinematics and backgrounds of the two Forsaken Kingdom campaigns; empty without them. */
	public List<CampaignMenuData> getForsakenKingdomData() {
		return Collections.unmodifiableList(this.forsakenKingdomData);
	}

	private void readForsakenKingdom(final DataSource dataSource) throws IOException {
		if (!this.forsakenKingdom || !dataSource.has(FORSAKEN_KINGDOM_FILE)) {
			return;
		}
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try (InputStream stream = dataSource.getResourceAsStream(FORSAKEN_KINGDOM_FILE)) {
			table.readTXT(stream, true);
		}
		for (final String section : FORSAKEN_KINGDOM_SECTIONS) {
			final Element element = table.get(section);
			if (element == null) {
				this.forsakenKingdomData.clear();
				return;
			}
			this.forsakenKingdomData.add(new CampaignMenuData(element));
		}
	}

	/** The optional member of a custom campaign that gives chapters a look of their own. */
	public static final String CHAPTER_LOOKS_FILE = "campaignbackdrops.txt";

	/**
	 * The chapters a custom campaign gives the look of a game campaign, of a Forsaken Kingdom one (or a background
	 * model of the game's skin) in
	 * {@link #CHAPTER_LOOKS_FILE}: one "chapter title = campaign section or background field" line each; the other
	 * chapters keep the campaign's look.
	 */
	private Map<String, Entry> chapterLooks(final War3Campaign campaign, final Entry own) {
		if (!campaign.getContents().has(CHAPTER_LOOKS_FILE)) {
			return Collections.emptyMap();
		}
		final Map<String, Entry> looks = new HashMap<>();
		try (BufferedReader in = new BufferedReader(new InputStreamReader(
				campaign.getContents().requireStream(CHAPTER_LOOKS_FILE), StandardCharsets.UTF_8))) {
			String line;
			while ((line = in.readLine()) != null) {
				line = line.trim();
				final int equals = line.indexOf('=');
				if (line.isEmpty() || line.startsWith("//") || line.startsWith("[") || (equals <= 0)) {
					continue;
				}
				final String chapter = campaign.text(line.substring(0, equals).trim()).trim().toLowerCase(Locale.ROOT);
				final String value = line.substring(equals + 1).trim();
				Entry game = entryOfSection(value);
				for (int p = 0; (game == null) && (p < this.forsakenKingdomData.size()); p++) {
					if (FORSAKEN_KINGDOM_SECTIONS[p].equalsIgnoreCase(value)) {
						game = new Entry(this.forsakenKingdomData.get(p), CUSTOM_CAMPAIGN, value);
						game.ownBackground = true;
					}
				}
				if (game != null) {
					looks.put(chapter, game);
				}
				else if (!value.isEmpty()) {
					final Entry field = new Entry(new CampaignMenuData(own.data.getHeader(), own.data.getName(), own.data,
							value, own.data.getMissions()), CUSTOM_CAMPAIGN, "");
					field.ownBackground = true;
					looks.put(chapter, field);
				}
			}
		}
		catch (final IOException | RuntimeException e) {
			return Collections.emptyMap();
		}
		return looks;
	}

	/** The game's campaign of a section, or null; a custom campaign borrows its look. */
	public Entry entryOfSection(final String section) {
		for (final Entry entry : this.entries) {
			if (entry.section.equalsIgnoreCase(section)) {
				return entry;
			}
		}
		return null;
	}

	/** The game's campaign of a {@link Entry#getProgressSection() section of the progress}, or null. */
	public Entry entryOfProgressSection(final String section) {
		for (final Entry entry : this.entries) {
			if (entry.getProgressSection().equalsIgnoreCase(section)) {
				return entry;
			}
		}
		return null;
	}

	/** Whether the game data has the Forsaken Kingdom campaigns. */
	public static boolean hasForsakenKingdom(final DataSource dataSource) {
		for (final String map : FORSAKEN_KINGDOM_MAPS) {
			if (dataSource.has(map)) {
				return true;
			}
		}
		return false;
	}

	public boolean hasForsakenKingdom() {
		return this.forsakenKingdom;
	}

	/** Whether the data has the Reforged version of the campaign maps. */
	public boolean hasReforgedMaps() {
		return this.reforgedStrings != null;
	}

	/**
	 * The map a mission is played on: with reforged, the Reforged version of the mission when the data has its map,
	 * else the one the campaign list names; null for no such mission in that version.
	 */
	public String missionMapFilename(final Entry entry, final int mission, final boolean reforged) {
		final List<CampaignMission> missions = entry.getMissions(reforged);
		if ((mission < 0) || (mission >= missions.size())) {
			return null;
		}
		if (reforged && (this.reforgedStrings != null) && !entry.isCustom()) {
			final Element element = this.reforgedStrings.get(entry.section);
			if (element != null) {
				final String remade = element.getField("Mission" + mission, 2);
				if (!remade.isEmpty() && this.dataSource.has(remade)) {
					return remade;
				}
			}
		}
		return missions.get(mission).getMapFilename();
	}

	public DataTable getStrings() {
		return this.strings;
	}

	public CCampaignProgress.CampaignList getList() {
		return this.list;
	}

	/** Reign of Chaos alone: its missions pick the campaign the menu shows by race (SetCampaignMenuRace). */
	public boolean isClassicList() {
		return this.classicList;
	}

	public boolean isUnified() {
		return this.unified;
	}

	/** The list as the file gives it, blank entries included. */
	public String[] getCampaignList() {
		return this.campaignList;
	}

	/** One per entry of {@link #getCampaignList()}, null for the blank ones. */
	public CampaignMenuData[] getDatas() {
		return this.datas;
	}

	public List<Entry> getEntries() {
		return this.entries;
	}

	/** The numbers scripts know these campaigns by, for the campaigns of this list among the section names given. */
	public Set<Integer> numbersOf(final Set<String> sections) {
		final Set<Integer> numbers = new HashSet<>();
		for (final Entry entry : this.entries) {
			if (sections.contains(entry.section)) {
				numbers.add(entry.number);
			}
		}
		return numbers;
	}

	public Entry getEntry(final int number) {
		return (number >= 0) && (number < this.entries.size()) ? this.entries.get(number) : null;
	}

	/** The campaign screens list a campaign that is open by default or made available by a script. */
	public static boolean isOpen(final Entry entry, final CCampaignProgress.Snapshot progress) {
		return entry.isCustom() || entry.data.isDefaultOpen() || progress.isCampaignAvailable(entry.number);
	}

	/**
	 * In an open campaign the first mission and those a script made available; in a custom campaign the buttons shown
	 * from the start, those its scripts showed and the missions won, however the player came to them.
	 */
	public static boolean isMissionOpen(final Entry entry, final int mission, final CCampaignProgress.Snapshot progress) {
		if (entry.isCustom()) {
			for (final Part part : entry.parts) {
				// The file shows every button from the start; the campaigns it is made of open mission by mission.
				if (part.holds(mission)) {
					return part.isReached(entry, mission);
				}
			}
			return (mission >= 0) && (mission < entry.visibleFromStart.length)
					&& (entry.visibleFromStart[mission] || entry.customProgress.isCustomCampaignButtonVisible(mission)
							|| isMissionWon(entry, mission, progress));
		}
		return isOpen(entry, progress) && ((mission == 0) || progress.isMissionAvailable(entry.number, mission));
	}

	/**
	 * Whether the campaign screen lists a mission of a version of the campaign maps: it is among that version's
	 * missions and its campaign is open, the first mission and those a script made available show.
	 *
	 * @param opened the player opened the campaign by hand, which lists every mission of it
	 */
	public static boolean isMissionListed(final Entry entry, final int mission, final boolean reforged,
			final boolean opened, final CCampaignProgress.Snapshot progress) {
		return (mission >= 0) && (mission < entry.getMissions(reforged).size())
				&& (opened || isMissionOpen(entry, mission, progress));
	}

	/**
	 * A mission the player has won: recorded at its victory, else known from what the victory opened, the next mission
	 * or, after the last one, the campaign's ending cinematic or the campaign after it in the list.
	 */
	public static boolean isMissionWon(final Entry entry, final int mission, final CCampaignProgress.Snapshot shown) {
		return isMissionWon(entry, mission, shown, false);
	}

	/** Whether a mission is won, in the mission list of a version of the campaign maps. */
	public static boolean isMissionWon(final Entry entry, final int mission, final CCampaignProgress.Snapshot shown,
			final boolean reforged) {
		if (entry.isCustom()) {
			// A custom campaign's buttons do not open in the order of its missions: only its victories tell.
			return entry.customProgress.isMissionWon(entry.number, mission);
		}
		// A campaign opened by hand is not a campaign won.
		final CCampaignProgress.Snapshot progress = shown.real();
		if (progress.isMissionWon(entry.number, mission)) {
			return true;
		}
		final int last = entry.getMissions(reforged).size() - 1;
		if (mission < last) {
			return isMissionOpen(entry, mission + 1, progress);
		}
		// Victories were not always recorded (older profiles, missions started from the engine's own menu). A last
		// mission without an ending cinematic tells its victory only by opening the next campaign, which a script
		// records even when that campaign is open by default; the mission itself must have been reached in this
		// version, as the other version's list may end earlier.
		return (mission == last) && (progress.isEndingCinematicAvailable(entry.number)
				|| (progress.isCampaignAvailable(entry.number + 1) && isMissionOpen(entry, mission, progress)));
	}

	/** Whether the player has won the campaign's last mission. */
	public static boolean isCompleted(final Entry entry, final CCampaignProgress.Snapshot progress) {
		return isCompleted(entry, progress, false);
	}

	/** Whether the player has won the last mission of a version of the campaign maps. */
	public static boolean isCompleted(final Entry entry, final CCampaignProgress.Snapshot progress,
			final boolean reforged) {
		if (!entry.getParts().isEmpty()) {
			// One file holds two campaigns: the end of its last button is the end of only one of them.
			return entry.getParts().stream().allMatch(part -> part.isCompleted(entry));
		}
		return isMissionWon(entry, entry.getMissions(reforged).size() - 1, progress, reforged);
	}

	/**
	 * The campaign the menu opens on: the one the last mission chose, else none (the caller keeps its own). Reign of
	 * Chaos missions choose by race and the expansion's by number; a combined list holds both kinds of campaigns, so
	 * the choice of the mission played last counts, whichever campaign it was.
	 */
	public int menuCampaignNumber(final CCampaignProgress.Snapshot progress) {
		if (this.unified) {
			return progress.getCombinedMenuCampaignIndex();
		}
		return this.classicList ? progress.getClassicMenuCampaignIndex() : progress.getMenuCampaignIndex();
	}
}
