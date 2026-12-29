package com.etheller.warsmash.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.CRC32;


import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.movie.Movie;
import com.etheller.warsmash.movie.Movies;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.Force;
import com.etheller.warsmash.parsers.w3x.w3i.Player;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.StandardObjectData;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.HiddenFiles;
import com.etheller.warsmash.util.ManyFiles;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.parsers.jass.ai.AITrace;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.BugShot;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameMarks;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.W3gReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CampaignUnlock;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayFormatException;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapListContainer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;


/**
 * What the launcher's game pages list, read from the game data and the profile's files the way the engine reads them:
 * the campaigns and the profile's progress, the custom game maps and the saved games. The game data is read on one
 * worker thread, the answers come back on the thread the platform's main poster runs them on.
 */
public class GameCatalog {
	/** How many campaign files are open at once while they are listed. */
	private static final int OPEN_CAMPAIGNS = 32;

	/** The campaigns and how far the current profile got. */
	public static final class Campaigns {
		public final CampaignCatalog catalog;
		public final CCampaignProgress.Snapshot progress;
		/** The campaign cinematics whose first movie is in the game data, in lower case. */
		public final Set<String> movies;
		/** The campaign cinematics whose movie this version of the game data cannot play, in lower case. */
		private final Set<String> oldMovies;
		/** The campaign maps the game cannot play, by file name in lower case; the others are not in it. */
		private final Map<String, MapIssue> mapIssues;
		/**
		 * The custom campaigns of the content folder, by file name, each with its own progress; those in its folders
		 * after them.
		 */
		public final List<CampaignCatalog.Entry> custom;
		/** The folders of the custom campaigns that do not lie at the top of the content folder. */
		private final Map<File, String> folders;
		/** The custom campaigns by folder, as their page lists them. */
		public final FileFolders<CampaignCatalog.Entry> customFolders;
		/** Why each mission of a custom campaign cannot be played, by entry and button. */
		private final Map<CampaignCatalog.Entry, MapIssue[]> customIssues;
		Campaigns(final CampaignCatalog catalog, final CCampaignProgress.Snapshot progress, final Set<String> movies,
				final Map<String, MapIssue> mapIssues) {
			this(catalog, progress, movies, Collections.emptySet(), mapIssues, Collections.emptyList(),
					Collections.emptyMap(), Collections.emptyMap());
		}

		Campaigns(final CampaignCatalog catalog, final CCampaignProgress.Snapshot progress, final Set<String> movies,
				final Map<String, MapIssue> mapIssues, final List<CampaignCatalog.Entry> custom,
				final Map<CampaignCatalog.Entry, MapIssue[]> customIssues, final Map<File, String> folders) {
			this(catalog, progress, movies, Collections.emptySet(), mapIssues, custom, customIssues, folders);
		}

		Campaigns(final CampaignCatalog catalog, final CCampaignProgress.Snapshot progress, final Set<String> movies,
				final Set<String> oldMovies, final Map<String, MapIssue> mapIssues,
				final List<CampaignCatalog.Entry> custom,
				final Map<CampaignCatalog.Entry, MapIssue[]> customIssues, final Map<File, String> folders) {
			this.catalog = catalog;
			this.progress = progress;
			this.movies = movies;
			this.oldMovies = oldMovies;
			this.mapIssues = mapIssues;
			this.custom = custom;
			this.customIssues = customIssues;
			this.folders = folders;
			this.customFolders = new FileFolders<>(custom, this::customFolder);
		}

		/** The folder a custom campaign lies in, "" for the top; null for none. */
		public String customFolder(final CampaignCatalog.Entry entry) {
			return entry == null ? null : this.folders.getOrDefault(entry.getCustomFile(), "");
		}

		/** Whether the launcher put a campaign where it is: imports and downloads go to the top of the folder. */
		public boolean isImported(final CampaignCatalog.Entry entry) {
			return entry.isCustom() && customFolder(entry).isEmpty();
		}

		/**
		 * The custom campaign of a file, or when that is not there the one of the same name nearest to the top, or null.
		 */
		public CampaignCatalog.Entry customCampaign(final String file) {
			for (final CampaignCatalog.Entry entry : this.custom) {
				if (entry.getCustomFile().getAbsolutePath().equals(file)) {
					return entry;
				}
			}
			final String name = MapSections.fileName(file);
			for (final CampaignCatalog.Entry entry : this.custom) {
				if (entry.getCustomFile().getName().equalsIgnoreCase(name)) {
					return entry;
				}
			}
			return null;
		}

		/** The progress a campaign's missions are opened and won in: a custom campaign keeps its own. */
		public CCampaignProgress.Snapshot progress(final CampaignCatalog.Entry entry) {
			return entry.progress(this.progress);
		}

		/** Whether the campaign maps the profile has chosen are the Reforged ones, whose mission lists it shows. */
		public boolean reforgedMaps(final String campaignMaps) {
			return LaunchRequest.CAMPAIGN_MAPS_REFORGED.equals(LaunchRequest.playedMaps(this.catalog, campaignMaps));
		}

		/** Whether a campaign's mission list is the Reforged one: a custom campaign has one list only. */
		public boolean reforgedMaps(final CampaignCatalog.Entry entry, final String campaignMaps) {
			return !entry.isCustom() && reforgedMaps(campaignMaps);
		}

		/** The request that plays a campaign's mission. */
		public LaunchRequest mission(final CampaignCatalog.Entry entry, final int mission, final String campaignMaps,
				final String difficulty) {
			return entry.isCustom() ? LaunchRequest.customMission(entry, mission, difficulty)
					: LaunchRequest.mission(this.catalog, entry, mission, campaignMaps, difficulty);
		}

		/** Why a mission cannot be played on the campaign maps the profile has chosen; NONE when it can. */
		public MapIssue issue(final CampaignCatalog.Entry entry, final int mission, final String campaignMaps) {
			if (entry.isCustom()) {
				final MapIssue[] issues = this.customIssues.get(entry);
				return (issues == null) || (mission < 0) || (mission >= issues.length) ? MapIssue.MISSING
						: issues[mission];
			}
			final String file = this.catalog.missionMapFilename(entry, mission, reforgedMaps(campaignMaps));
			final MapIssue issue = file == null ? null : this.mapIssues.get(file.toLowerCase(Locale.ROOT));
			return issue != null ? issue : MapIssue.NONE;
		}

		public boolean hasMovie(final CampaignMission cinematic) {
			return (cinematic != null) && !cinematic.getMovies().isEmpty()
					&& this.movies.contains(cinematic.getMovies().get(0).toLowerCase(Locale.ROOT));
		}

		/** Whether a cinematic of the campaign is left out because only newer game data can play its movie. */
		public boolean needsNewerMovies(final CampaignMenuData campaign) {
			for (final CampaignMission cinematic : Arrays.asList(campaign.getIntroCinematic(),
					campaign.getOpenCinematic(), campaign.getEndCinematic())) {
				if ((cinematic != null) && !cinematic.getMovies().isEmpty()
						&& this.oldMovies.contains(cinematic.getMovies().get(0).toLowerCase(Locale.ROOT))) {
					return true;
				}
			}
			return false;
		}
	}

	/** A map of the custom game list, as the engine's list shows it. */
	public static final class MapEntry {
		public final String path;
		public final int players;
		public final String name;
		public final boolean melee;
		/** Why the engine cannot play the map; {@link MapIssue#NONE} when it can. */
		public final MapIssue issue;
		/** The name in the list; maps of the same name and players also say where they lie. */
		public String label;
		/** What a search finds the map by, made by the first one. */
		String searched;

		MapEntry(final String path, final int players, final String name, final boolean melee) {
			this(path, players, name, melee, MapIssue.NONE);
		}

		MapEntry(final String path, final int players, final String name, final boolean melee,
				final MapIssue issue) {
			this.path = path;
			this.players = players;
			this.name = name;
			this.melee = melee;
			this.issue = issue;
			this.label = name;
		}
	}

	/** A player slot of a map, as its information file sets it up. */
	public static final class Slot {
		public final int id;
		/** 1 user, 2 computer, 3 neutral, 4 rescuable */
		public final int type;
		/** 0 selectable, 1 human, 2 orc, 3 undead, 4 night elf */
		public final int race;
		public final String name;
		public int force = -1;

		Slot(final int id, final int type, final int race, final String name) {
			this.id = id;
			this.type = type;
			this.race = race;
			this.name = name;
		}
	}

	public static final class MapDetails {
		public final String path;
		public String name = "";
		public String description = "";
		public String suggested = "";
		public String size = "";
		public String tileset = "";
		public boolean melee;
		public MapIssue issue = MapIssue.NONE;
		public boolean fixedSettings;
		public boolean customForces;
		public final List<Slot> slots = new ArrayList<>();
		public final List<String> forces = new ArrayList<>();
		public ArgbImage minimap;
		/** The map's file in the content folder or the storage, and what it was when it was read; null for the game data's. */
		File file;
		String stamp;

		MapDetails(final String path) {
			this.path = path;
		}

		/** What is known of the players, the size and the tileset, on one line. */
		public String facts(final CharSequence players) {
			final StringBuilder line = new StringBuilder();
			for (final CharSequence fact : new CharSequence[] { players, this.size, this.tileset }) {
				if (fact.length() > 0) {
					line.append(line.length() == 0 ? "" : " \u00b7 ").append(fact);
				}
			}
			return line.toString();
		}
	}

	public static final class SaveEntry {
		public final String name;
		public final File file;
		public final long saved;
		private final long length;
		public SavedGame.Loadability loadability = SavedGame.Loadability.DAMAGED;
		public String mapFile;
		public float gameTime;
		/** The campaign the game is a mission of, by the number scripts know it by; -1 for none or not told. */
		public int campaign = -1;
		/** Whether the save says its campaign (-1 then is a game of no campaign); older saves do not. */
		public boolean campaignKept;
		public boolean reforgedCampaignMaps;
		/** easy, normal, hard or insane; null when not told. */
		public String difficulty;
		/** The custom campaign (.w3n) the game is a mission of, its file as it was played; null for none. */
		public String customCampaign;
		/** What keeps the map of a readable save from being played: it or its custom campaign may be gone. */
		public MapIssue issue = MapIssue.NONE;
		/** The name of the player's own map or campaign file that is gone; null for none or a map of the game data. */
		public String missingFile;

		SaveEntry(final ManyFiles.Facts facts) {
			final String fileName = facts.file.getName();
			this.name = fileName.substring(0, fileName.length() - CSaveStorage.SAVE_EXTENSION.length());
			this.file = facts.file;
			this.saved = facts.modified;
			this.length = facts.length;
		}

		String stamp() {
			return this.length + ":" + this.saved;
		}

		public boolean loadable() {
			return (this.loadability == SavedGame.Loadability.LOADABLE) && (this.issue == MapIssue.NONE);
		}

		/** The launcher string that says why the save cannot be loaded; null for one that can. */
		public String reason() {
			return this.loadability == SavedGame.Loadability.LOADABLE ? this.issue.message : reason(this.loadability);
		}

		/** Why the save cannot be loaded, in the words of the launcher; null for one that can. */
		public String reasonText(final LauncherText.Source words) {
			final String reason = reason();
			return reason == null ? null
					: (this.loadability == SavedGame.Loadability.LOADABLE) && (this.missingFile != null)
							? words.get("game_save_map_missing", this.missingFile) : words.get(reason);
		}

		public static String reason(final SavedGame.Loadability loadability) {
			switch (loadability) {
			case DAMAGED:
				return "game_save_damaged";
			case OTHER_VERSION:
				return "game_save_other_version";
			case OTHER_SCRIPTS:
				return "game_save_other_scripts";
			default:
				return null;
			}
		}

		private byte[] toBytes() throws IOException {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream out = new DataOutputStream(bytes);
			out.writeUTF(this.loadability.name());
			out.writeUTF(this.mapFile);
			out.writeFloat(this.gameTime);
			out.writeInt(this.campaign);
			out.writeBoolean(this.campaignKept);
			out.writeBoolean(this.reforgedCampaignMaps);
			out.writeUTF(this.difficulty == null ? "" : this.difficulty);
			out.writeUTF(this.customCampaign == null ? "" : this.customCampaign);
			return bytes.toByteArray();
		}

		private void read(final DataInputStream in) throws IOException {
			this.loadability = SavedGame.Loadability.valueOf(in.readUTF());
			this.mapFile = in.readUTF();
			this.gameTime = in.readFloat();
			this.campaign = in.readInt();
			this.campaignKept = in.readBoolean();
			this.reforgedCampaignMaps = in.readBoolean();
			final String difficulty = in.readUTF();
			this.difficulty = difficulty.isEmpty() ? null : difficulty;
			final String customCampaign = in.readUTF();
			this.customCampaign = customCampaign.isEmpty() ? null : customCampaign;
		}
	}

	/** A player of a replay as its setup left the slot; observers are left out. */
	public static final class ReplayPlayer {
		/** Null for a computer player, which the lists name by its slot. */
		public final String name;
		public final int slot;
		public final int color;
		/** As JASS race preferences: 1 human, 2 orc, 4 night elf, 8 undead, 32 random. */
		public final int race;

		ReplayPlayer(final String name, final int slot, final int color, final int race) {
			this.name = name;
			this.slot = slot;
			this.color = color;
			this.race = race;
		}

		/** The race as the lobby counts races ({@link CustomGame#RACES}): 0 for random or a choice of several. */
		public int raceIndex() {
			switch (this.race & 0x0F) {
			case 1:
				return 1;
			case 2:
				return 2;
			case 8:
				return 3;
			case 4:
				return 4;
			default:
				return 0;
			}
		}
	}

	public static final class ReplayEntry {
		/** The file's name without its extension. */
		public final String name;
		public final File file;
		/** The folder it lies in below the replays' own, with slashes; "" for a replay at the top. */
		public final String folder;
		public final long modified;
		private final long size;
		/** A Warcraft III replay (.w3g), which this engine lists but cannot play. */
		public final boolean warcraft;
		public boolean lastReplay;
		public boolean damaged;
		/** The recording ended before the game did (a crash, a full disk); it plays up to there. */
		public boolean cutOff;
		public String mapFile;
		public float length;
		public String version;
		/** When the game was played; the file's time when the replay does not tell. */
		public long recorded;
		public final List<ReplayPlayer> players = new ArrayList<>();
		/** Why this engine cannot play it (another version, another map or game data), or null. */
		public String unplayable;
		/** Which of the problems {@link #unplayable} words; null for a replay of another game or a playable one. */
		public GameReplays.Problem problem;
		/** Recorded by another version of the engine. */
		public boolean otherVersion;
		/**
		 * Recorded by a version whose simulation plays the game differently: never played, not even tried anyway (see
		 * {@link GameReplays#isSupported}).
		 */
		public boolean unsupported;
		/** Whether the map is a melee map, or null when the map cannot be read here. */
		public Boolean melee;

		ReplayEntry(final ManyFiles.Facts facts) {
			this(facts, "");
		}

		ReplayEntry(final ManyFiles.Facts facts, final String folder) {
			final String fileName = facts.file.getName();
			this.name = fileName.substring(0, fileName.lastIndexOf('.'));
			this.file = facts.file;
			this.folder = folder;
			this.modified = facts.modified;
			this.size = facts.length;
			this.recorded = this.modified;
			this.warcraft = !fileName.toLowerCase(Locale.ROOT).endsWith(GameReplays.EXTENSION);
		}

		String stamp() {
			return this.size + ":" + this.modified;
		}

		/** The name the replay is chosen by, when its file is or were named so: the folder tells two of a name apart. */
		public String choice(final String fileName) {
			return this.folder.isEmpty() ? fileName : this.folder + "/" + fileName;
		}

		/** Whether the replay is the one of this {@link #choice}; asked of every one in each frame, so no name is made. */
		public boolean isChosen(final String choice) {
			final int name = choice == null ? -1 : this.folder.isEmpty() ? 0 : this.folder.length() + 1;
			final String path = this.file.getPath();
			final int length = name < 0 ? -1 : choice.length() - name;
			return (length > 0) && choice.startsWith(this.folder) && ((name == 0) || (choice.charAt(name - 1) == '/'))
					&& path.regionMatches(path.length() - length, choice, name, length)
					&& ((length == path.length()) || (path.charAt(path.length() - length - 1) == File.separatorChar));
		}

		public boolean playable() {
			return !this.damaged && (this.unplayable == null);
		}

		/**
		 * An incompatible replay of this engine's own kind (another version, map or game data) can be tried anyway,
		 * with the recorded checksums ignored; a Warcraft III replay cannot.
		 */
		public boolean canTryAnyway() {
			return !this.damaged && !this.warcraft && !this.unsupported && (this.unplayable != null);
		}

		/**
		 * Why it is not played as it is, in the launcher's words: the one text of the details and of the question
		 * before it is tried anyway. Null when it is playable.
		 *
		 * @param otherVersion the text for a replay of another version, which the game data may word
		 */
		public String problemText(final String otherVersion) {
			if (playable()) {
				return null;
			}
			if (this.damaged) {
				// One of a version whose files this engine cannot read, or no whole replay. Neither can be tried
				// anyway, so the game data's text, which ends in that question, is not the one to show.
				return LauncherText.get(this.otherVersion ? "replay_other_version" : "replay_damaged");
			}
			if (this.warcraft) {
				return LauncherText.get("replay_warcraft");
			}
			return ReplayProblemText.of(LauncherText::get, this.problem, this.unplayable, this.version, this.mapFile, otherVersion);
		}

		/** The map's file name without its folders and extension, or "" when the replay does not tell. */
		public String mapName() {
			return ReplayProblemText.mapName(this.mapFile);
		}
	}

	/** The formats of what is kept of the replays and saves between runs. */
	private static final int REPLAY_FACTS = 1;
	private static final int SAVE_FACTS = 1;
	/** Save, a profile, and the folders zone maps keep their saves in. */
	private static final int SAVE_FOLDER_DEPTH = 4;

	private final DataTable ini;
	private final String dataKey;
	private final File saves;
	private final Supplier<String> profile;
	private final File mapList;
	private final Consumer<Runnable> main;
	private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
		final Thread thread = new Thread(runnable, "LauncherCatalog");
		thread.setDaemon(true);
		return thread;
	});
	private DataSource data;
	/** The campaign lists read so far, by the game version whose list it is; the data lists them per edition. */
	private final Map<Integer, CampaignCatalog> campaignCatalogs = new HashMap<>();
	private final Map<CampaignCatalog, Set<String>> campaignMovies = new HashMap<>();
	private final Map<CampaignCatalog, Set<String>> oldCampaignMovies = new HashMap<>();
	private volatile String edition;
	private volatile List<MapEntry> maps;
	private volatile String mapsHeader;
	/** The campaigns as they were answered last, and the files they were read from. */
	private Campaigns lastCampaigns;
	private String lastCampaignsStamp;
	/**
	 * The file the last start was refused for because it had changed. Its list is read again then, once: the game is
	 * started after that even when the file goes on changing.
	 */
	private File changedLaunch;
	/** The campaign files of the content folder read so far, by file, size and time. */
	private Map<String, CustomCampaign> customCampaigns = Collections.emptyMap();
	private volatile List<MapListCache.Skipped> skipped = Collections.emptyList();
	private volatile MapFolders.Folder mapTree = MapFolders.build(Collections.emptyList(), null);
	/** The facts of the replays and their maps, and of the saves; both used by the worker only. */
	private final FactsCache replayFacts;
	private final FactsCache saveFacts;
	/** The build that found out which saves it can load; one that does not know itself asks again at every start. */
	private final String build;
	private Element tilesets;
	private DataTable worldEditData;
	/** Read by the LAN threads that extract maps through {@link #virtualMaps()} too. */
	private volatile boolean closed;

	/**
	 * @param saves   the engine's Save folder
	 * @param profile the name of the engine's current profile, asked whenever the profile's files are read
	 * @param mapList where the custom game list is kept between runs for the same game data
	 * @param main    runs the answers on the thread that asked
	 */
	public GameCatalog(final DataTable ini, final String dataKey, final File saves, final Supplier<String> profile,
			final File mapList, final Consumer<Runnable> main) {
		this.ini = ini;
		// The maps the catalog opens give their titles in the language of the configuration.
		GameLanguage.useInGame(ini);
		this.dataKey = dataKey;
		this.saves = saves;
		this.profile = profile;
		this.mapList = mapList;
		this.replayFacts = new FactsCache(factsFile(mapList, "replays"), (REPLAY_FACTS << 16) | CReplay.FORMAT_VERSION);
		this.saveFacts = new FactsCache(factsFile(mapList, "saves"), SAVE_FACTS);
		final BuildInfo known = BuildInfo.current();
		this.build = BuildInfo.UNKNOWN_COMMIT.equals(known.getBuildId()) ? UUID.randomUUID().toString()
				: known.getVersionName() + "|" + known.getBuildId();
		this.main = main;
		this.worker.execute(this::sweepLeftovers);
	}

	private static File factsFile(final File mapList, final String name) {
		return mapList == null ? null : new File(mapList.getAbsoluteFile().getParentFile(), "launcher-" + name + ".dat");
	}

	/** A start of the launcher clears the player's folders of the files a stopped process never finished. */
	private void sweepLeftovers() {
		sweepSaves(this.saves, SAVE_FOLDER_DEPTH);
		AtomicFileWrite.sweepFolder(replayFolder());
		final File custom = CustomContent.folder(this.ini);
		if (custom != null) {
			AtomicFileWrite.sweepFolder(new File(custom, CustomContent.IMPORT_FOLDER));
			AtomicFileWrite.sweepFolder(new File(custom, CustomContent.DOWNLOAD_FOLDER));
			AtomicFileWrite.sweepFolder(new File(custom, CustomCampaigns.FOLDER));
			MapDownloads.sweepLeftovers(new File(custom, CustomContent.IMPORT_FOLDER));
			MapDownloads.sweepLeftovers(new File(custom, CustomContent.DOWNLOAD_FOLDER));
		}
	}

	private static void sweepSaves(final File folder, final int depth) {
		AtomicFileWrite.sweepFolder(folder);
		// Thousands of saves need not be asked whether they are folders.
		final File[] inside = depth == 0 ? null : folder.listFiles(
				(in, name) -> !name.toLowerCase(Locale.ROOT).endsWith(CSaveStorage.SAVE_EXTENSION));
		if (inside != null) {
			for (final ManyFiles.Facts file : ManyFiles.look(Arrays.asList(inside))) {
				if (file.isDirectory) {
					sweepSaves(file.file, depth - 1);
				}
			}
		}
	}

	/**
	 * A catalog reading the game data the caller already opened, rather than opening it a second time; the data is
	 * closed with the catalog, after its last read.
	 */
	public GameCatalog(final DataTable ini, final String dataKey, final File saves, final Supplier<String> profile,
			final File mapList, final Consumer<Runnable> main, final DataSource data) {
		this(ini, dataKey, saves, profile, mapList, main);
		this.data = data;
	}

	/** What the kept map list was read from: the data sources of the engine configuration. */
	public static String dataKey(final DataTable ini) {
		final Element sources = ini.get("DataSources");
		final StringBuilder key = new StringBuilder();
		final int count = sources == null ? 0 : CustomContent.sourceCount(sources);
		for (int i = 0; i < count; i++) {
			final String id = String.format(Locale.ROOT, "%02d", i);
			key.append('|').append(sources.getField("Type" + id)).append(':').append(sources.getField("Path" + id));
		}
		// The key once went over as many numbers as the section has fields; the lists kept under it stay valid.
		for (int i = count; (sources != null) && (i < sources.size()); i++) {
			key.append("|:");
		}
		return key.toString();
	}

	/** The engine's current player profile in its preferences, as its folder below Save is named. */
	public static String currentProfile(final LauncherStore engine) {
		final String safe = CSaveStorage.safeName(Profiles.current(engine));
		return safe.isEmpty() ? "Player" : safe;
	}

	/** Save/&lt;profile&gt;, where the engine keeps the current profile's saves and progress. */
	private File profileFolder() {
		return Profiles.folder(this.saves, this.profile.get());
	}

	public void close() {
		this.closed = true;
		this.worker.execute(() -> {
			if (this.data != null) {
				MapScriptCalls.forget(this.data);
				try {
					this.data.close();
				}
				catch (final IOException e) {
					LauncherLog.w("Unable to close the game data", e);
				}
				this.data = null;
			}
		});
		this.worker.shutdown();
	}

	private <T> void run(final Work<T> work, final Consumer<T> done) {
		run(work, done, null);
	}

	/** @param closed runs instead of done when the catalog is closed before the answer; may be null */
	private <T> void run(final Work<T> work, final Consumer<T> done, final Runnable closed) {
		if (this.closed) {
			if (closed != null) {
				closed.run();
			}
			return;
		}
		this.worker.execute(() -> {
			T value;
			try {
				value = work.run();
			}
			catch (final Exception | LinkageError e) {
				LauncherLog.e("Launcher catalog failed", e);
				value = null;
			}
			final T answer = value;
			this.main.accept(() -> {
				if (!this.closed) {
					done.accept(answer);
				}
				else if (closed != null) {
					closed.run();
				}
			});
		});
	}

	private interface Work<T> {
		T run() throws Exception;
	}

	private DataSource data() {
		if (this.data == null) {
			WarsmashConstants.loadDataConstants(this.ini.get("Emulator"), this.ini);
			this.data = WarsmashGdxMapScreen.parseDataSources(this.ini);
		}
		return this.data;
	}

	/** The melee races' command cards for the hotkey editor; null when the game data cannot be read. */
	public void hotkeys(final Map<String, String> words, final Consumer<HotkeyCatalog> done) {
		run(() -> HotkeyCatalog.read(data(), words), done);
	}

	/** The pictures of the game data at the given paths (without extension); a path it has none for is left out. */
	public void icons(final java.util.Collection<String> paths, final Consumer<Map<String, ArgbImage>> done) {
		final List<String> wanted = new ArrayList<>(paths);
		run(() -> {
			final Map<String, ArgbImage> found = new HashMap<>();
			final DataSource data = data();
			for (final String path : wanted) {
				try {
					final ArgbImage image = LauncherImages.decode(data, path);
					if (image != null) {
						found.put(path, image);
					}
				}
				catch (final IOException | RuntimeException e) {
					LauncherLog.w("Unable to read " + path, e);
				}
			}
			return found;
		}, done);
	}

	/**
	 * The edition the campaign list follows, {@link LauncherKeys#EDITION_ROC} or EDITION_TFT: game data that list
	 * their campaigns per edition give the Reign of Chaos or the Frozen Throne ones, as the game started in that
	 * edition does. Not told (null), or for data with one list, it is the engine's game version. Asked answers that
	 * follow the edition are to be asked again.
	 */
	public void setEdition(final String edition) {
		this.edition = edition;
	}

	/** null when the game data cannot be read */
	public void campaigns(final Consumer<Campaigns> done) {
		final String asked = this.edition;
		run(() -> {
			final CampaignCatalog catalog = campaignCatalog(asked);
			CSaveStorage.finishSmallWrites();
			final File profile = profileFolder();
			final List<ManyFiles.Facts> files = new ArrayList<>();
			final Map<File, String> folders = new HashMap<>();
			for (final FileFolders.Found found : CustomCampaigns.search(CustomContent.folder(this.ini))) {
				files.add(found.facts);
				if (!found.folder.isEmpty()) {
					folders.put(found.facts.file, found.folder);
				}
			}
			final String customProgress = contentOf(new File(profile, CCampaignProgress.CUSTOM_STORE_FILE));
			final StringBuilder facts = new StringBuilder(profile.getPath()).append('|')
					.append(contentOf(new File(profile, CCampaignProgress.STORE_FILE))).append('|').append(customProgress)
					.append('|').append(contentOf(new File(profile, CampaignUnlock.FILE))).append('|')
					.append(GameLanguage.effective(this.ini));
			for (final ManyFiles.Facts file : files) {
				facts.append('\n').append(stampOf(file));
			}
			final String stamp = facts.toString();
			if ((this.lastCampaigns != null) && (this.lastCampaigns.catalog == catalog)
					&& stamp.equals(this.lastCampaignsStamp)) {
				return this.lastCampaigns;
			}
			Set<String> movies = this.campaignMovies.get(catalog);
			if (movies == null) {
				movies = findMovies(data(), catalog);
				this.campaignMovies.put(catalog, movies);
			}
			Set<String> oldMovies = this.oldCampaignMovies.get(catalog);
			if (oldMovies == null) {
				oldMovies = findOldMovies(data(), catalog, movies);
				this.oldCampaignMovies.put(catalog, oldMovies);
			}
			// The campaigns opened by hand are laid over what the profile reached; its progress file is left as it is.
			final CCampaignProgress.Snapshot progress = readProgress(catalog.getList(), profile)
					.unlocking(catalog.numbersOf(CampaignUnlock.read(profile)));
			final List<CampaignCatalog.Entry> custom = new ArrayList<>();
			final Map<CampaignCatalog.Entry, MapIssue[]> issues = new HashMap<>();
			readCustomCampaigns(catalog, files, customProgress + '|' + GameLanguage.effective(this.ini), custom, issues);
			this.lastCampaigns = new Campaigns(catalog, progress, movies, oldMovies, findMapIssues(data(), catalog), custom, issues,
					folders);
			this.lastCampaignsStamp = stamp;
			return this.lastCampaigns;
		}, done);
	}

	/** A small file of the profile as text to compare: its times are too coarse to tell two writes in a row apart. */
	private static String contentOf(final File file) throws IOException {
		if (!file.isFile()) {
			return "";
		}
		final byte[] content = Files.readAllBytes(file.toPath());
		final CRC32 crc = new CRC32();
		crc.update(content);
		return content.length + ":" + Long.toHexString(crc.getValue());
	}

	private static String stampOf(final ManyFiles.Facts file) {
		return file.file.getPath() + "|" + file.length + ":" + file.modified;
	}

	/**
	 * The custom campaigns of the content folder, with the missions that cannot be played; a file that cannot be read
	 * as a campaign is left out. A file that is as it was the last time is not opened again.
	 *
	 * @param madeFor what else the entries tell of: the progress of the custom campaigns and the language
	 */
	private void readCustomCampaigns(final CampaignCatalog catalog, final List<ManyFiles.Facts> facts,
			final String madeFor, final List<CampaignCatalog.Entry> custom,
			final Map<CampaignCatalog.Entry, MapIssue[]> issues) {
		final Map<String, CustomCampaign> kept = new LinkedHashMap<>();
		final List<File> files = new ArrayList<>();
		for (final ManyFiles.Facts file : facts) {
			CustomCampaign known = this.customCampaigns.get(stampOf(file));
			if ((known == null) || (known.catalog != catalog) || !known.madeFor.equals(madeFor)) {
				known = new CustomCampaign(file.file, catalog, madeFor);
				files.add(file.file);
			}
			kept.put(stampOf(file), known);
		}
		this.customCampaigns = kept;
		if (!files.isEmpty()) {
			openCustomCampaigns(catalog, files);
		}
		for (final CustomCampaign campaign : kept.values()) {
			if (campaign.entry != null) {
				custom.add(campaign.entry);
				issues.put(campaign.entry, campaign.issues);
			}
		}
	}

	/** What a campaign file of the content folder was read to; no entry for a file that is no campaign. */
	private static final class CustomCampaign {
		private final File file;
		private final CampaignCatalog catalog;
		private final String madeFor;
		private CampaignCatalog.Entry entry;
		private MapIssue[] issues;

		CustomCampaign(final File file, final CampaignCatalog catalog, final String madeFor) {
			this.file = file;
			this.catalog = catalog;
			this.madeFor = madeFor;
		}
	}

	private void openCustomCampaigns(final CampaignCatalog catalog, final List<File> files) {
		final Map<File, CustomCampaign> asked = new HashMap<>();
		for (final CustomCampaign campaign : this.customCampaigns.values()) {
			asked.put(campaign.file, campaign);
		}
		GameLanguage.useInGame(this.ini);
		final Map<String, CCampaignProgress.Snapshot> progress = CCampaignProgress
				.readCustomSnapshots(profileFolder());
		for (int from = 0; from < files.size(); from += OPEN_CAMPAIGNS) {
			final List<War3Campaign> opened = ManyFiles.read(
					files.subList(from, Math.min(files.size(), from + OPEN_CAMPAIGNS)), GameCatalog::openCampaign);
			try {
				for (final War3Campaign campaign : opened) {
					if (campaign != null) {
						addCustomCampaign(catalog, campaign, progress.get(campaign.getKey()),
								asked.get(campaign.getFile()));
					}
				}
			}
			finally {
				for (final War3Campaign campaign : opened) {
					if (campaign != null) {
						closeQuietly(campaign);
					}
				}
			}
		}
	}

	private static War3Campaign openCampaign(final File file) {
		try {
			return War3Campaign.open(file);
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Not a campaign: " + file.getName(), e);
			return null;
		}
	}

	private static void closeQuietly(final War3Campaign campaign) {
		try {
			campaign.close();
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to close " + campaign.getFile().getName(), e);
		}
	}

	private void addCustomCampaign(final CampaignCatalog catalog, final War3Campaign campaign,
			final CCampaignProgress.Snapshot saved, final CustomCampaign read) {
		final String name = campaign.getFile().getName();
		if (campaign.getInfo().getButtons().isEmpty()) {
			// Importing it is refused for the same reason.
			LauncherLog.w("A campaign without missions: " + name, null);
			return;
		}
		try {
			final CampaignCatalog.Entry entry = catalog.customEntry(campaign,
					saved != null ? saved : CCampaignProgress.emptySnapshot());
			if (entry.isForsakenKingdom() && !catalog.hasForsakenKingdom()) {
				return;
			}
			final List<CampaignMission> missions = entry.getMissions(false);
			final MapIssue[] missionIssues = new MapIssue[missions.size()];
			for (int i = 0; i < missionIssues.length; i++) {
				final String map = missions.get(i).getMapFilename();
				missionIssues[i] = campaign.hasMap(map) ? MapIssue.ofName(map) : MapIssue.ofData(data(), map);
			}
			read.entry = entry;
			read.issues = missionIssues;
		}
		catch (final RuntimeException e) {
			LauncherLog.w("Not a campaign: " + name, e);
		}
	}

	/**
	 * The achievements the game data lists (the Reforged data do), else the list the engine carries; without those of
	 * The Frozen Throne in the first game's edition. Waits for the data, so it is not for the interface thread.
	 */
	public AchievementDefs achievementDefs() {
		try {
			return this.worker.submit(() -> {
				final DataSource data = data();
				AchievementDefs defs = AchievementDefs.load(data);
				if (defs == null) {
					defs = AchievementDefs.load(GraphicsSettings.gameData(data, this.ini, GraphicsSet.REFORGED));
				}
				if (defs == null) {
					defs = AchievementDefs.classic();
				}
				return defs != null && LauncherKeys.EDITION_ROC.equals(this.edition) ? defs.withoutExpansion() : defs;
			}).get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
		catch (final java.util.concurrent.ExecutionException | java.util.concurrent.RejectedExecutionException e) {
			LauncherLog.w("Unable to read the achievements of the game data", e);
			return null;
		}
	}

	private CampaignCatalog campaignCatalog(final String edition) throws IOException {
		final DataSource data = data();
		final int version = LauncherKeys.editionGameVersion(edition, WarsmashConstants.GAME_VERSION);
		CampaignCatalog catalog = this.campaignCatalogs.get(version);
		if (catalog == null) {
			final Element skin = GameUI.loadSkin(data, WarsmashConstants.GAME_VERSION).getSkin();
			catalog = CampaignCatalog.load(data, CampaignCatalog.campaignFile(data,
					v -> GameUI.trySkinField(skin, "CampaignFile", v), version));
			this.campaignCatalogs.put(version, catalog);
		}
		return catalog;
	}

	/**
	 * What the game data lacks of the scripts, the campaign maps and the melee maps; empty for complete data, null
	 * when the data cannot be read.
	 */
	public void dataContent(final Consumer<List<DataContentCheck.Problem>> done) {
		final String asked = this.edition;
		run(() -> {
			CampaignCatalog catalog = null;
			try {
				catalog = campaignCatalog(asked);
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("No campaign list in the game data", e);
			}
			return DataContentCheck.check(data(), catalog);
		}, done);
	}

	/** The missions' maps that the game data lacks or keeps encrypted, for both versions of the campaign maps. */
	private static Map<String, MapIssue> findMapIssues(final DataSource data, final CampaignCatalog catalog) {
		final Map<String, MapIssue> found = new HashMap<>();
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			final int count = entry.getMissions(true).size();
			for (int mission = 0; mission < count; mission++) {
				for (final boolean reforged : new boolean[] { false, true }) {
					final String file = catalog.missionMapFilename(entry, mission, reforged);
					final MapIssue issue = MapIssue.ofData(data, file);
					if ((issue != MapIssue.NONE) && (file != null)) {
						found.put(file.toLowerCase(Locale.ROOT), issue);
					}
				}
			}
		}
		return found;
	}

	private static Set<String> findOldMovies(final DataSource data, final CampaignCatalog catalog,
			final Set<String> playable) {
		final Set<String> found = new HashSet<>();
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			for (final CampaignMission cinematic : Arrays.asList(entry.getData().getIntroCinematic(),
					entry.getData().getOpenCinematic(), entry.getData().getEndCinematic())) {
				if ((cinematic != null) && !cinematic.getMovies().isEmpty()) {
					final String name = cinematic.getMovies().get(0);
					final String key = name.toLowerCase(Locale.ROOT);
					if (!playable.contains(key) && Movies.needsNewerData(data, name)) {
						found.add(key);
					}
				}
			}
		}
		return found;
	}

	private static Set<String> findMovies(final DataSource data, final CampaignCatalog catalog) {
		final Set<String> found = new HashSet<>();
		final List<CampaignMenuData> campaigns = new ArrayList<>(catalog.getForsakenKingdomData());
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			campaigns.add(entry.getData());
		}
		for (final CampaignMenuData campaign : campaigns) {
			for (final CampaignMission cinematic : Arrays.asList(campaign.getIntroCinematic(),
					campaign.getOpenCinematic(), campaign.getEndCinematic())) {
				if ((cinematic != null) && !cinematic.getMovies().isEmpty()) {
					final String name = cinematic.getMovies().get(0);
					if (Movies.find(data, name, 0) != null) {
						found.add(name.toLowerCase(Locale.ROOT));
					}
				}
			}
		}
		return found;
	}

	/** The movies of these names that are in the game data, for a screen this wide; null when unreadable. */
	public void movies(final List<String> names, final int screenWidth, final Consumer<List<Movie>> done) {
		run(() -> Movies.find(data(), names, screenWidth), done);
	}

	/** The campaigns and the progress of each profile folder given, in their order; null when unreadable. */
	public void progress(final List<File> folders, final Consumer<List<CCampaignProgress.Snapshot>> done) {
		final String asked = this.edition;
		run(() -> {
			final CampaignCatalog catalog = this.campaignCatalogs
					.get(LauncherKeys.editionGameVersion(asked, WarsmashConstants.GAME_VERSION));
			if (catalog == null) {
				return null;
			}
			final List<CCampaignProgress.Snapshot> snapshots = new ArrayList<>();
			for (final File folder : folders) {
				snapshots.add(readProgress(catalog.getList(), folder));
			}
			return snapshots;
		}, done);
	}

	/** A campaign of the list that the player can open by hand, and whether it is. */
	public static final class UnlockEntry {
		public final String section;
		public final String header;
		public final String name;
		public final boolean unlocked;

		UnlockEntry(final String section, final String header, final String name, final boolean unlocked) {
			this.section = section;
			this.header = header;
			this.name = name;
			this.unlocked = unlocked;
		}
	}

	/** Every campaign of the game data's list, with whether the current profile has opened it by hand; null when unreadable. */
	public void unlockEntries(final Consumer<List<UnlockEntry>> done) {
		final String asked = this.edition;
		run(() -> {
			final Set<String> unlocked = CampaignUnlock.read(profileFolder());
			final List<UnlockEntry> found = new ArrayList<>();
			for (final CampaignCatalog.Entry entry : campaignCatalog(asked).getEntries()) {
				found.add(new UnlockEntry(entry.getSection(), entry.getData().getHeader(), entry.getData().getName(),
						unlocked.contains(entry.getSection())));
			}
			return found;
		}, done);
	}

	/**
	 * Opens a campaign by hand for the current profile, or takes it back; the profile's progress is not changed.
	 * Answers whether the choice was kept.
	 */
	public void setCampaignUnlocked(final String section, final boolean unlocked, final Consumer<Boolean> done) {
		run(() -> CampaignUnlock.set(profileFolder(), section, unlocked), done);
	}

	private CCampaignProgress.Snapshot readProgress(final CCampaignProgress.CampaignList list) {
		return readProgress(list, profileFolder());
	}

	private CCampaignProgress.Snapshot readProgress(final CCampaignProgress.CampaignList list, final File folder) {
		return CCampaignProgress.readSnapshot(folder, list);
	}

	/**
	 * The maps of the custom game list, ordered as the engine orders them; kept on disk for the same game data. A map
	 * added, replaced or removed since the last answer makes the list again.
	 */
	public void maps(final Consumer<List<MapEntry>> done) {
		run(() -> {
			final String header = MapListCache.header(this.dataKey, this.ini);
			GameLanguage.useInGame(this.ini);
			if ((this.maps == null) || !header.equals(this.mapsHeader)) {
				MapListCache.Listing listing = MapListCache.read(this.mapList, header);
				if ((this.data != null) && ((listing == null) || !hasAll(this.data, listing.maps))) {
					lookAtMapsAnew(listing != null);
				}
				if (listing == null) {
					listing = MapListCache.refresh(this.mapList, header, this.dataKey, this.ini, data());
				}
				this.mapsHeader = listing.settled ? header : null;
				this.maps = listing.maps;
				this.skipped = listing.skipped;
				labelNamesakes(this.maps);
				// Made here, off the launcher's thread, so a list of thousands of maps does not hold a page up.
				this.mapTree = MapFolders.build(this.maps, this.skipped);
			}
			return this.maps;
		}, done);
	}

	/** The open data has looked at its folders before the maps in them changed, and remembers misses too. */
	private void lookAtMapsAnew(final boolean list) {
		final File custom = CustomContent.folder(this.ini);
		CustomContent.attach(this.data, (custom != null) && custom.isDirectory() ? custom : null);
		if (list) {
			this.data.getListfile(MapListContainer.LISTED_MAPS);
		}
	}

	private static boolean hasAll(final DataSource data, final List<MapEntry> maps) {
		for (final MapEntry map : maps) {
			if (!War3Map.hasMap(data, map.path)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Why a map about to be started cannot be played by the engine; {@link MapIssue#NONE} when it can, null when the
	 * catalog was closed before the answer.
	 */
	public void mapIssue(final String path, final Consumer<MapIssue> done) {
		run(() -> MapIssue.ofFile(data(), path), issue -> done.accept(issue == null ? MapIssue.NONE : issue),
				() -> done.accept(null));
	}

	/** What a file is told apart by from the one a list was read with; null when it is not there. */
	static String stampOf(final File file) {
		// The lists read their files this way too, and File tells another time on some versions of Android.
		final ManyFiles.Facts facts = ManyFiles.Facts.of(file);
		return facts.isFile || facts.isDirectory ? facts.length + ":" + facts.modified : null;
	}

	/** Whether two readings of the saves found the same files. */
	public static boolean sameSaves(final List<SaveEntry> one, final List<SaveEntry> other) {
		return filesOf(one, entry -> entry.file + "|" + entry.stamp())
				.equals(filesOf(other, entry -> entry.file + "|" + entry.stamp()));
	}

	/** Whether two readings of the replays found the same files. */
	public static boolean sameReplays(final List<ReplayEntry> one, final List<ReplayEntry> other) {
		return filesOf(one, entry -> entry.file + "|" + entry.stamp())
				.equals(filesOf(other, entry -> entry.file + "|" + entry.stamp()));
	}

	private static <T> List<String> filesOf(final List<T> entries, final Function<T, String> file) {
		final List<String> files = new ArrayList<>(entries.size());
		for (final T entry : entries) {
			files.add(file.apply(entry));
		}
		return files;
	}

	/** Whether the map is still the file these details were read from. */
	public void holds(final MapDetails details, final Consumer<Boolean> done) {
		run(() -> Objects.equals(details.stamp, details.file == null ? null : stampOf(details.file)), done);
	}

	/** The save of a list by its name, or null. */
	public static SaveEntry saveNamed(final List<SaveEntry> saves, final String name) {
		if (saves != null) {
			for (final SaveEntry entry : saves) {
				if (entry.name.equals(name)) {
					return entry;
				}
			}
		}
		return null;
	}

	/** The replay of a list by its file, or null. */
	public static ReplayEntry replayOf(final List<ReplayEntry> replays, final String file) {
		if (replays != null) {
			for (final ReplayEntry entry : replays) {
				if (entry.file.getAbsolutePath().equals(file)) {
					return entry;
				}
			}
		}
		return null;
	}

	/** What became of a game about to be started since the list it was chosen in was read. */
	public static final class LaunchCheck {
		/** Its save, replay, campaign or map is no longer there. */
		public final boolean gone;
		/** Its file is another one now: what the list says of it no longer holds. */
		public final boolean changed;
		/** Why the engine cannot play its map; {@link MapIssue#NONE} when it can. */
		public final MapIssue issue;

		LaunchCheck(final boolean gone, final boolean changed, final MapIssue issue) {
			this.gone = gone;
			this.changed = changed;
			this.issue = issue;
		}

		public boolean ready() {
			return !this.gone && !this.changed && (this.issue == MapIssue.NONE);
		}
	}

	/**
	 * Looks at a game about to be started as it is on the disk now; null when the catalog was closed before the answer.
	 */
	public void launchCheck(final LaunchRequest request, final Consumer<LaunchCheck> done) {
		run(() -> check(request),
				check -> done.accept(check == null ? new LaunchCheck(false, false, MapIssue.NONE) : check),
				() -> done.accept(null));
	}

	private LaunchCheck check(final LaunchRequest request) {
		if (request.chosen != null) {
			final String stamp = stampOf(request.chosen);
			final boolean readAnew = request.chosen.equals(this.changedLaunch);
			this.changedLaunch = null;
			if (stamp == null) {
				return new LaunchCheck(true, false, MapIssue.MISSING);
			}
			if (!readAnew && (request.chosenStamp != null) && !stamp.equals(request.chosenStamp)) {
				this.changedLaunch = request.chosen;
				return new LaunchCheck(false, true, MapIssue.NONE);
			}
		}
		if (request.customCampaign != null) {
			// The campaign list tells which missions a campaign has, not of which file it read them.
			final File campaign = CustomCampaigns.find(this.ini, request.customCampaign);
			if (campaign == null) {
				return new LaunchCheck(request.saveFile == null, false, MapIssue.MISSING);
			}
			return new LaunchCheck(false, (request.saveFile == null) && !hasMission(campaign, request.mapFile),
					MapIssue.NONE);
		}
		return new LaunchCheck(false, false,
				request.mapChecked ? MapIssue.NONE : MapIssue.ofFile(data(), request.mapFile));
	}

	/** Whether the campaign still brings the mission's map, or leaves it to the game data as it may. */
	private boolean hasMission(final File file, final String map) {
		try (War3Campaign campaign = War3Campaign.open(file)) {
			return campaign.hasMap(map) || (MapIssue.ofData(data(), map) == MapIssue.NONE);
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Not a campaign any more: " + file.getName(), e);
			return false;
		}
	}

	/** The file of a map of the content folder or of the storage, null for a map of the game data. */
	private File fileOf(final String map) {
		if (MapFiles.isAbsolute(map)) {
			return MapFiles.find(map);
		}
		final File folder = CustomContent.folder(this.ini);
		final File file = folder == null ? null : new File(folder, map.replace('\\', '/'));
		return (file != null) && file.exists() ? file : null;
	}

	/** What the map says of the seats of its lobby; null when it cannot be read. */
	public void mapSeats(final String path, final Consumer<net.warsmash.lan.maps.MapSeats> done) {
		run(() -> {
			final War3Map map = War3MapViewer.beginLoadingMap(data(), path);
			try {
				return com.etheller.warsmash.lan.LanGameStart.seats(map.readMapInformation());
			}
			finally {
				map.close();
			}
		}, done, () -> done.accept(null));
	}

	/** A map of the list prepared for a LAN game it hosts. */
	public static final class LanMap {
		public final File file;
		public final net.warsmash.lan.protocol.LanData.MapInfo info;
		public final int playerSlots;
		/** The slots that are the map's players, bit by bit; 0 offers every slot. */
		public final int playerMask;
		/** What the map says of its seats: their teams, races and computers. */
		public final net.warsmash.lan.maps.MapSeats seats;
		public final boolean usesSync;
		/** Why the engine cannot play the map; the map is then not offered, only told. */
		public final MapIssue issue;
		/** Why the map cannot be hosted, in the launcher's language; null when it can. */
		private final String notShared;

		LanMap(final File file, final net.warsmash.lan.protocol.LanData.MapInfo info, final int playerSlots,
				final int playerMask, final net.warsmash.lan.maps.MapSeats seats, final boolean usesSync,
				final MapIssue issue) {
			this.file = file;
			this.info = info;
			this.playerSlots = playerSlots;
			this.playerMask = playerMask;
			this.seats = seats;
			this.usesSync = usesSync;
			this.issue = issue;
			this.notShared = null;
		}

		private LanMap(final String notShared) {
			this.file = null;
			this.info = null;
			this.playerSlots = 0;
			this.playerMask = 0;
			this.seats = null;
			this.usesSync = false;
			this.issue = MapIssue.NONE;
			this.notShared = notShared;
		}

		/** What a lobby needs of the map; null when it cannot be hosted. */
		public static com.etheller.warsmash.launcher.lan.LanLauncherModel.CreateSettings settings(final LanMap shared) {
			if (notShared(shared) != null) {
				return null;
			}
			final com.etheller.warsmash.launcher.lan.LanLauncherModel.CreateSettings settings = new com.etheller.warsmash.launcher.lan.LanLauncherModel.CreateSettings();
			settings.mapFile = shared.file;
			settings.map = shared.info;
			settings.maxSlots = shared.playerSlots;
			settings.playerMask = shared.playerMask;
			settings.seats = shared.seats;
			settings.syncWarning = shared.usesSync;
			settings.issue = shared.issue;
			return settings;
		}

		/** What to tell when the map of {@link GameCatalog#lanMap} cannot be hosted; null when it can. */
		public static String notShared(final LanMap shared) {
			return shared == null ? LauncherText.get("lan_map_cannot_be_shared") : shared.notShared;
		}
	}

	/**
	 * The map of the list as the host of a LAN game announces it: its file, size and hashes, how many play, and
	 * whether its script calls natives a LAN game cannot yet run alike. Null when the map is not a file that can be
	 * shared; {@link LanMap#notShared} tells why.
	 */
	public void lanMap(final String path, final net.warsmash.lan.maps.LanMapIndex index,
			final Consumer<LanMap> done) {
		run(() -> {
			final MapIssue named = MapIssue.ofName(path);
			if (named != MapIssue.NONE) {
				return new LanMap(null, null, 0, 0, null, false, named);
			}
			if (War3Map.isKeptUnpacked(data(), path)) {
				// A map kept as separate files has no archive to send; the LAN transfer is of one file.
				LauncherLog.w("The map cannot be shared in a LAN game: it is kept as separate files");
				return null;
			}
			final File file = !data().has(path) && new File(path).isAbsolute() ? new File(path)
					: data().getFile(path);
			if (file.length() > net.warsmash.lan.maps.MapRules.MAX_SIZE) {
				LauncherLog.w("The map cannot be shared in a LAN game: " + file.length() + " bytes");
				final long mb = 1024 * 1024;
				return new LanMap(LauncherText.get("lan_map_too_large", Long.toString((file.length() + mb - 1) / mb),
						Long.toString(net.warsmash.lan.maps.MapRules.MAX_SIZE / mb)));
			}
			final net.warsmash.lan.protocol.LanData.MapInfo info = index.describe(file);
			final String problem = net.warsmash.lan.maps.MapRules.checkInfo(info);
			if (problem != null) {
				LauncherLog.w("The map cannot be shared in a LAN game: " + problem);
				return null;
			}
			final War3Map map = War3MapViewer.beginLoadingMap(data(), path);
			try {
				final War3MapW3i w3i = map.readMapInformation();
				final int[] layout = com.etheller.warsmash.lan.LanGameStart.playerLayout(w3i);
				final int players = layout[0] > 0 ? layout[0] : w3i.getPlayers().size();
				info.title = MapNames.nameOf(w3i, Warcraft3MapObjectData.loadWTS(map), path);
				final int[] playable = w3i.getPlayableSize();
				info.playableWidth = Math.max(0, Math.min(65535, playable[0]));
				info.playableHeight = Math.max(0, Math.min(65535, playable[1]));
				boolean sync = false;
				for (final String script : new String[] { "war3map.j", "Scripts\\war3map.j", "war3map.lua" }) {
					if (map.has(script)) {
						sync = com.etheller.warsmash.launcher.lan.LanMapScan
								.usesSync(java.nio.charset.StandardCharsets.ISO_8859_1.decode(map.read(script)).toString());
						break;
					}
				}
				return new LanMap(file, info, Math.max(1, Math.min(players, 24)), layout[1],
						com.etheller.warsmash.lan.LanGameStart.seats(w3i), sync, MapIssue.of(map, data()));
			}
			finally {
				map.close();
			}
		}, done);
	}

	/**
	 * The maps of the game data as the LAN search can look into them: a map that is only in the game's archives is
	 * found there by its name and told from another of that name by its content. Reads happen on the catalog's thread.
	 */
	public net.warsmash.lan.maps.LanMapIndex.VirtualMaps virtualMaps() {
		return new net.warsmash.lan.maps.LanMapIndex.VirtualMaps() {
			@Override
			public List<String> pathsNamed(final String fileName) {
				final List<String> paths = new ArrayList<>();
				for (final String path : listedMaps()) {
					if (fileName(path).equalsIgnoreCase(fileName)) {
						paths.add(path);
					}
				}
				return paths;
			}

			@Override
			public List<String> pathsOfSize(final long size) {
				final List<String> paths = new ArrayList<>();
				for (final String path : listedMaps()) {
					if (MapListCache.isOwnMap(path) && ownSize(path) == size) {
						paths.add(path);
					}
				}
				return paths;
			}

			@Override
			public File extract(final String path) throws IOException {
				if (GameCatalog.this.closed) {
					return null;
				}
				try {
					return GameCatalog.this.worker.submit(() -> data().getFile(path)).get();
				}
				catch (final InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IOException(e);
				}
				catch (final java.util.concurrent.ExecutionException | java.util.concurrent.RejectedExecutionException e) {
					throw new IOException(e);
				}
			}

			@Override
			public long stamp() {
				final String header = GameCatalog.this.mapsHeader;
				return (header == null ? GameCatalog.this.dataKey : header).hashCode();
			}
		};
	}

	/**
	 * Every map file of the game data, straight from the data sources: a LAN search must not depend on the custom
	 * list having been opened (or on the map being readable enough to be listed). Maps kept as folders are not
	 * files to compare, so they are left out.
	 */
	private List<String> listedMaps() {
		if (this.closed) {
			return Collections.emptyList();
		}
		try {
			return this.worker.submit(() -> {
				final List<String> paths = new ArrayList<>();
				final Set<String> seen = new HashSet<>();
				for (final String path : data().getListfile(MapListContainer.LISTED_MAPS)) {
					if (seen.add(path.replace((char) 92, '/').toLowerCase(java.util.Locale.ROOT))) {
						paths.add(path);
					}
				}
				return paths;
			}).get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			return Collections.emptyList();
		}
		catch (final java.util.concurrent.ExecutionException | java.util.concurrent.RejectedExecutionException e) {
			return Collections.emptyList();
		}
	}

	private long ownSize(final String path) {
		try {
			return this.worker.submit(() -> data().getFile(path).length()).get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			return -1;
		}
		catch (final java.util.concurrent.ExecutionException | java.util.concurrent.RejectedExecutionException e) {
			return -1;
		}
	}

	/** The checksum of the game data, which the players of a LAN game compare. */
	public void dataChecksum(final Consumer<Long> done) {
		run(() -> com.etheller.warsmash.lan.LanGameStart.dataChecksum(data()), done);
	}

	/** The maps of the player's own folders left out of the list by the last answer of maps(), with the reason. */
	public List<MapListCache.Skipped> skippedMaps() {
		return this.skipped;
	}

	/** The folders of the maps of the last answer of maps(), with the files that are not maps. */
	public MapFolders.Folder mapFolders() {
		return this.mapTree;
	}

	static String mapFingerprint(final DataTable ini) {
		return MapListCache.fingerprint(ini);
	}

	/**
	 * Ladder seasons and the Reign of Chaos copies keep the names of the maps they change, so maps of the same name
	 * and players are told apart by their folder, or by their file when the folders are the same, too.
	 */
	private static void labelNamesakes(final List<MapEntry> entries) {
		final Map<String, List<MapEntry>> byName = new HashMap<>();
		for (final MapEntry entry : entries) {
			entry.label = entry.name;
			byName.computeIfAbsent(entry.players + "|" + entry.name, key -> new ArrayList<>()).add(entry);
		}
		for (final List<MapEntry> namesakes : byName.values()) {
			if (namesakes.size() < 2) {
				continue;
			}
			final Set<String> folders = new HashSet<>();
			for (final MapEntry entry : namesakes) {
				folders.add(folderLabel(entry.path));
			}
			final boolean byFolder = folders.size() == namesakes.size();
			for (final MapEntry entry : namesakes) {
				entry.label = entry.name + " (" + (byFolder ? folderLabel(entry.path) : fileName(entry.path)) + ")";
			}
		}
	}

	private static String fileName(final String path) {
		final String normal = path.replace('\\', '/');
		return normal.substring(normal.lastIndexOf('/') + 1);
	}

	/** The map's folder as words: frozenthrone is Frozen Throne, 2023season2 is 2023 Season 2. */
	private static String folderLabel(final String path) {
		if (path.toLowerCase(Locale.ROOT).endsWith(".w3m")) {
			return LauncherText.get("map_folder_reign");
		}
		final String normal = path.replace('\\', '/');
		final int end = normal.lastIndexOf('/');
		final String folder = normal.substring(normal.lastIndexOf('/', end - 1) + 1, Math.max(end, 0));
		if ("frozenthrone".equalsIgnoreCase(folder)) {
			return LauncherText.get("map_folder_frozen");
		}
		final StringBuilder words = new StringBuilder();
		for (int i = 0; i < folder.length(); i++) {
			final char c = folder.charAt(i);
			if ((i > 0) && (Character.isDigit(c) != Character.isDigit(folder.charAt(i - 1)))) {
				words.append(' ');
			}
			words.append((i == 0) || (words.charAt(words.length() - 1) == ' ') ? Character.toUpperCase(c) : c);
		}
		return words.toString();
	}

	public static String trigStr(final WTS wts, final String value) {
		if ((value != null) && value.startsWith("TRIGSTR_")) {
			try {
				final String found = wts.get(Integer.parseInt(value.substring(8).trim()));
				return found != null ? found : value;
			}
			catch (final NumberFormatException e) {
				return value;
			}
		}
		return value != null ? value : "";
	}

	/** A map's information pane and player slots; null when the map cannot be read. */
	public void mapDetails(final String path, final Consumer<MapDetails> done) {
		run(() -> {
			final DataSource data = data();
			final File file = fileOf(path);
			final String stamp = file == null ? null : stampOf(file);
			// A replay's map can be one outside the game data, named by its file.
			final War3Map map = War3MapViewer.beginLoadingMap(data, path);
			try {
				final War3MapW3i info = map.readMapInformation();
				final WTS wts = Warcraft3MapObjectData.loadWTS(map);
				final MapDetails details = new MapDetails(path);
				details.file = file;
				details.stamp = stamp;
				details.name = MapNames.nameOf(info, wts, path);
				details.description = trigStr(wts, info.getDescription());
				details.suggested = trigStr(wts, info.getRecommendedPlayers());
				final int[] size = info.getPlayableSize();
				details.size = sizeText(size[0], size[1]);
				details.tileset = tilesetName(info.getTileset());
				details.melee = info.hasFlag(War3MapW3iFlags.MELEE_MAP);
				details.issue = MapIssue.of(map, data);
				details.fixedSettings = info.hasFlag(War3MapW3iFlags.FIXED_PLAYER_SETTINGS_FOR_CUSTOM_FORCES);
				details.customForces = info.hasFlag(War3MapW3iFlags.USE_CUSTOM_FORCES);
				for (final Force force : info.getForces()) {
					details.forces.add(trigStr(wts, force.getName()));
				}
				for (final Player player : info.getPlayers()) {
					final Slot slot = new Slot(player.getId(), player.getType(), player.getRace(),
							trigStr(wts, player.getName()));
					for (int f = 0; f < info.getForces().size(); f++) {
						if ((info.getForces().get(f).getPlayerMasks() & (1L << player.getId())) != 0) {
							slot.force = f;
							break;
						}
					}
					details.slots.add(slot);
				}
				Collections.sort(details.slots, (a, b) -> Integer.compare(a.id, b.id));
				if (!info.hasFlag(War3MapW3iFlags.HIDE_MINIMAP_IN_PREVIEW_SCREENS)) {
					details.minimap = LauncherImages.minimap(map);
				}
				return details;
			}
			finally {
				map.close();
			}
		}, done);
	}

	/** A map's size, or nothing for one whose information does not say it (a protected map's can be cleared). */
	static String sizeText(final int width, final int height) {
		return (width > 0) && (height > 0) ? width + " x " + height : "";
	}

	private String tilesetName(final char tileset) {
		try {
			if (this.tilesets == null) {
				this.worldEditData = new StandardObjectData(data()).getWorldEditData();
				this.tilesets = this.worldEditData.get("TileSets");
			}
			final String key = this.tilesets.getField(Character.toString(tileset), 0);
			final String name = this.worldEditData.getLocalizedString(key);
			return name != null ? name : key;
		}
		catch (final RuntimeException e) {
			return "?";
		}
	}

	/**
	 * The profile's saved games, newest first, each with whether this engine can load it; games of test maps are left
	 * out.
	 */
	public void saves(final Consumer<List<SaveEntry>> done) {
		run(() -> {
			final File[] files = profileFolder().listFiles((folder, name) -> !HiddenFiles.isHidden(name)
					&& name.toLowerCase(Locale.ROOT).endsWith(CSaveStorage.SAVE_EXTENSION));
			final List<SaveEntry> saves = new ArrayList<>();
			final List<SaveEntry> unread = new ArrayList<>();
			if (files != null) {
				for (final ManyFiles.Facts facts : ManyFiles.look(Arrays.asList(files))) {
					if (!facts.isFile) {
						continue;
					}
					final SaveEntry entry = new SaveEntry(facts);
					saves.add(entry);
					if (!readKeptSave(entry)) {
						unread.add(entry);
					}
				}
			}
			final List<Boolean> there = ManyFiles.read(unread, GameCatalog::readSave);
			for (int i = 0; i < unread.size(); i++) {
				if (there.get(i)) {
					keepSave(unread.get(i));
				}
				else {
					// Deleted since the folder was listed.
					saves.remove(unread.get(i));
				}
			}
			saves.removeIf(entry -> (entry.mapFile != null) && MapListContainer.isTestMap(entry.mapFile));
			this.saveFacts.keep(profileFolder().getPath() + File.separator);
			Collections.sort(saves, (a, b) -> Long.compare(b.saved, a.saved));
			findSaveIssues(saves);
			return saves;
		}, done);
	}

	private String stampOf(final SaveEntry entry) {
		return entry.length + ":" + entry.saved + "|" + this.build;
	}

	/** Fills in the save from what was kept of its file; false when nothing was. */
	private boolean readKeptSave(final SaveEntry entry) {
		final DataInputStream kept = this.saveFacts.get(entry.file.getPath(), stampOf(entry));
		if (kept == null) {
			return false;
		}
		try {
			entry.read(kept);
		}
		catch (final IOException | RuntimeException e) {
			return false;
		}
		final SavedGame.Loadability failed = SavedGame.failedLoad(new FileHandle(entry.file));
		entry.loadability = failed != null ? failed : entry.loadability;
		return true;
	}

	/** Fills in the save from its file, whose header may be a megabyte and is not held on to; false when it is gone. */
	private static boolean readSave(final SaveEntry entry) {
		final SavedGame.Described read = SavedGame.describe(new FileHandle(entry.file), entry.length);
		if (read == null) {
			return false;
		}
		entry.loadability = read.loadability;
		final SavedGame.Header header = read.header;
		if (header == null) {
			return true;
		}
		entry.mapFile = header.mapFile;
		entry.gameTime = header.gameTime;
		entry.campaign = header.campaign;
		entry.campaignKept = header.formatVersion >= SavedGame.CAMPAIGN_FORMAT_VERSION;
		entry.customCampaign = header.customCampaign;
		entry.reforgedCampaignMaps = header.reforgedCampaignMaps;
		entry.difficulty = header.difficulty == null ? null : header.difficulty.name().toLowerCase(Locale.ROOT);
		return true;
	}

	private void keepSave(final SaveEntry entry) throws IOException {
		final SavedGame.Loadability failed = SavedGame.failedLoad(new FileHandle(entry.file));
		if ((failed == null) && (entry.mapFile != null) && (entry.loadability != SavedGame.Loadability.DAMAGED)) {
			this.saveFacts.put(entry.file.getPath(), stampOf(entry), entry.toBytes());
		}
		else if ((failed != null) && (entry.loadability == SavedGame.Loadability.LOADABLE)) {
			entry.loadability = failed;
		}
	}

	/** Looks for the map each save goes on in where the start of the save looks for it. */
	private void findSaveIssues(final List<SaveEntry> saves) {
		lookForMaps(saves);
		for (final SaveEntry entry : saves) {
			if (entry.issue == MapIssue.MISSING) {
				// It may have been put back since the data was opened.
				lookAtMapsAnew(true);
				lookForMaps(saves);
				return;
			}
		}
	}

	private void lookForMaps(final List<SaveEntry> saves) {
		try (SavedMaps maps = new SavedMaps(data(), this.ini)) {
			for (final SaveEntry entry : saves) {
				if (entry.loadability == SavedGame.Loadability.LOADABLE) {
					entry.issue = maps.issue(entry.customCampaign, entry.mapFile);
					entry.missingFile = maps.missingFile(entry.customCampaign, entry.mapFile);
				}
			}
		}
	}

	/** Replay/, where the engine keeps the replays of every profile (as the original does). */
	public File replayFolder() {
		return new File(this.saves.getAbsoluteFile().getParentFile(), GameReplays.FOLDER);
	}

	/**
	 * The replays, LastReplay first and then the newest first, each with its map, players, length and whether this
	 * engine plays it; those in the folders below too, each with its folder. Warcraft III replays put in the folder are listed too, as replays of another game.
	 */
	public void replays(final Consumer<List<ReplayEntry>> done) {
		run(() -> {
			final List<ReplayEntry> replays = new ArrayList<>();
			final Map<ReplayEntry, DataInputStream> facts = new HashMap<>();
			final List<ReplayEntry> unread = new ArrayList<>();
			for (final FileFolders.Found file : FileFolders.search(replayFolder(),
					name -> isReplayName(name.toLowerCase(Locale.ROOT)))) {
				final ReplayEntry entry = new ReplayEntry(file.facts, file.folder);
				entry.lastReplay = file.folder.isEmpty() && entry.name.equalsIgnoreCase(GameReplays.LAST_REPLAY);
				replays.add(entry);
				final DataInputStream kept = this.replayFacts.get(keyOf(entry), stampOf(entry));
				if (kept != null) {
					facts.put(entry, kept);
				}
				else {
					unread.add(entry);
				}
			}
			final List<byte[]> read = ManyFiles.read(unread, GameCatalog::readReplay);
			for (int i = 0; i < read.size(); i++) {
				final ReplayEntry entry = unread.get(i);
				if (read.get(i) != null) {
					this.replayFacts.put(keyOf(entry), stampOf(entry), read.get(i));
					facts.put(entry, new DataInputStream(new ByteArrayInputStream(read.get(i))));
				}
				else if (!entry.damaged) {
					// Deleted since the folder was listed.
					replays.remove(entry);
				}
			}
			final ReplayChecks checks = new ReplayChecks();
			for (final ReplayEntry entry : replays) {
				if (entry.damaged) {
					continue;
				}
				try {
					if (entry.warcraft) {
						describe(entry, W3gReplay.ofBytes(facts.get(entry)));
						continue;
					}
					final CReplay replay = CReplay.ofSummaryBytes(facts.get(entry));
					final CReplayHeader header = replay.getHeader();
					describe(entry, header);
					entry.length = replay.getLastTick() * WarsmashConstants.SIMULATION_STEP_TIME;
					entry.cutOff = !replay.isComplete();
					if (entry.unsupported) {
						// Neither the map nor the game data can make it playable, so neither is read.
						entry.unplayable = GameReplays.unsupportedReason(header);
						entry.problem = GameReplays.Problem.OTHER_SIMULATION;
					}
					else {
						final GameReplays.Unplayable unplayable = checks.unplayable(header);
						if (unplayable != null) {
							entry.unplayable = unplayable.reason;
							entry.problem = unplayable.problem;
						}
					}
					entry.melee = checks.map(checks.mapOf(header)).melee;
				}
				catch (final IOException | RuntimeException e) {
					entry.damaged = true;
					entry.otherVersion = false;
				}
			}
			this.replayFacts.keep("");
			Collections.sort(replays, (a, b) -> a.lastReplay != b.lastReplay ? (a.lastReplay ? -1 : 1)
					: Long.compare(b.modified, a.modified));
			return replays;
		}, done);
	}

	/**
	 * Completes a problem report the platform began (its facts and logs) with the replay of the latest game, its
	 * marked moments and their screenshot, the map and the newest save (of that game's map when the game was chosen or
	 * marked), and writes it into the folder. Answers null when it could not be written.
	 *
	 * @param request its replay is null for the latest game
	 */
	public void problemReport(final ProblemReport.Request request, final File folder,
			final java.time.ZoneId zone, final Consumer<ProblemReport.Result> done) {
		run(() -> {
			final boolean latest = request.replay == null;
			File[] marks = null;
			if (latest) {
				request.replay = latestReplay();
				marks = latestMarks(request.replay);
				if (marks[1] != null) {
					// The newest game was not recorded: the replay is of an earlier one.
					request.replay = null;
				}
			}
			request.facts.put("Language", GameLanguage.effective(this.ini));
			final Element touch = this.ini == null ? null : this.ini.get("Touch");
			if (touch != null) {
				request.facts.put("Control scheme", touch.getField("ControlScheme").isEmpty() ? "default"
						: touch.getField("ControlScheme"));
				request.facts.put("Touch layout", TouchLayout
						.parse(touch.getField("TouchLayout"), TouchLayout.DEFAULT,
								"On".equalsIgnoreCase(touch.getField("ExperimentalControls")))
						.iniValue);
			}
			String mapPath = null;
			if (request.replay != null) {
				mapPath = describeReplay(request);
			}
			else if ((marks != null) && (marks[1] != null)) {
				mapPath = describeUnrecordedGame(request, marks[1]);
			}
			if (marks == null) {
				marks = latestMarks(request.replay);
			}
			request.marks = marks[0];
			request.unrecordedMarks = marks[1];
			final boolean marked = (GameMarks.count(marks[0]) + GameMarks.count(marks[1])) > 0;
			final File shot = new File(replayFolder(), BugShot.FILE);
			if (shot.isFile() && marked) {
				request.screenshot = shot;
				final File trace = new File(replayFolder(), AITrace.FILE_NAME);
				if (trace.isFile()) {
					request.aiTrace = trace;
				}
			}
			// A game chosen by its replay or by a moment marked in it is the one the report is about, so a save of another
			// map would mislead. The latest game with nothing marked may not be: a campaign's mission leaves no replay.
			request.save = newestSave(profileFolder(), 4, !latest || marked ? mapPath : null);
			return ProblemReport.write(request, folder, zone);
		}, done);
	}

	/** How many moments the player marked in the latest game (and a later one without a replay). */
	public void markedMoments(final Consumer<Integer> done) {
		run(() -> {
			final File[] marks = latestMarks(latestReplay());
			return GameMarks.count(marks[0]) + GameMarks.count(marks[1]);
		}, done);
	}

	/** The marks of the replay's game and those of a later game without a replay; either may be null. */
	private File[] latestMarks(final File replay) {
		final File[] marks = new File[2];
		if (replay != null) {
			final String stem = replay.getName().substring(0, replay.getName().lastIndexOf('.'));
			marks[0] = new File(replay.getParentFile(), stem + GameMarks.EXTENSION);
		}
		final File unrecorded = new File(replayFolder(), GameMarks.UNRECORDED + GameMarks.EXTENSION);
		if (unrecorded.isFile() && ((replay == null) || (unrecorded.lastModified() > replay.lastModified()))) {
			marks[1] = unrecorded;
		}
		return marks;
	}

	/** The replay of the latest game: LastReplay, or the replay of a game cut off since (a crash). */
	private File latestReplay() {
		final File last = new File(replayFolder(), GameReplays.LAST_REPLAY + GameReplays.EXTENSION);
		File latest = last.isFile() ? last : null;
		final File[] cutOff = replayFolder().listFiles((folder, name) -> GameReplays.isTemporary(name));
		for (final File file : cutOff == null ? new File[0] : cutOff) {
			if (file.isFile() && ((latest == null) || (file.lastModified() > latest.lastModified()))) {
				latest = file;
			}
		}
		return latest;
	}

	/** @return the map of the replay's game, or null when the replay cannot be read */
	private String describeReplay(final ProblemReport.Request request) {
		final Map<String, String> facts = request.facts;
		facts.put("Replay", request.replay.getName());
		final CReplay replay;
		try (InputStream in = new BufferedInputStream(new FileInputStream(request.replay))) {
			replay = CReplay.readSummary(in);
		}
		catch (final IOException | RuntimeException e) {
			facts.put("Replay state", "cannot be read: " + e.getMessage());
			return null;
		}
		final CReplayHeader header = replay.getHeader();
		facts.put("Replay engine", header.getEngineVersion() + ", commit " + header.getBuildCommit()
				+ (header.isOfficialBuild() ? ", official build" : ""));
		facts.put("Replay state", (replay.isComplete() ? "complete" : "cut off") + ", "
				+ (GameReplays.isThisEngine(header) ? "recorded by this build" : "recorded by another build"));
		describeMap(request, header.getMapPath(), header.getMapChecksum(), header.getMapSize());
		if (request.map != null) {
			// The file on the device now, which the player may have replaced since the game.
			try {
				final long[] now = GameReplays.mapChecksum(data(), GameReplays.mapOf(header, data()));
				final String note = ReportNotes.mapNote(header.getMapChecksum(), header.getMapSize(), (int) now[0], now[1]);
				if (note != null) {
					facts.put("Map file", note);
				}
			}
			catch (final IOException | RuntimeException e) {
				facts.put("Map file", "cannot be read here: " + e.getMessage());
			}
		}
		facts.put("Game data hash", String.format(Locale.ROOT, "%08x", header.getDataChecksum()));
		facts.put("Campaign game", header.isCampaignGame() ? "yes" : "no");
		final int seconds = (int) (replay.getLastTick() * WarsmashConstants.SIMULATION_STEP_TIME);
		facts.put("Game length", String.format(Locale.ROOT, "%d:%02d:%02d (%d steps)", seconds / 3600,
				(seconds / 60) % 60, seconds % 60, replay.getLastTick()));
		return header.getMapPath();
	}

	/**
	 * A game that was not recorded is described by its marks file: the map it names, and no replay.
	 *
	 * @return that map, or null when the marks name none
	 */
	private String describeUnrecordedGame(final ProblemReport.Request request, final File marks) {
		request.facts.put("Replay", "not recorded (the marked game was not recorded)");
		String mapPath = null;
		try (java.io.BufferedReader in = java.nio.file.Files.newBufferedReader(marks.toPath(),
				java.nio.charset.StandardCharsets.UTF_8)) {
			String line;
			while ((line = in.readLine()) != null) {
				if (line.startsWith("map=")) {
					mapPath = MapFiles.dataName(line.substring(4).trim());
					break;
				}
			}
		}
		catch (final IOException | RuntimeException e) {
			request.facts.put("Replay state", "the marks cannot be read: " + e.getMessage());
		}
		if ((mapPath == null) || mapPath.isEmpty()) {
			return null;
		}
		long crc = -1;
		long size = -1;
		try {
			final long[] checksum = GameReplays.mapChecksum(data(), mapPath);
			crc = checksum[0];
			size = checksum[1];
		}
		catch (final IOException | RuntimeException e) {
			// the map is not readable here: the report names it without a hash
		}
		describeMap(request, mapPath, (int) crc, size);
		if (crc < 0) {
			request.facts.put("Map hash", "unknown");
		}
		return mapPath;
	}

	private void describeMap(final ProblemReport.Request request, final String mapPath, final int checksum,
			final long size) {
		final Map<String, String> facts = request.facts;
		final String mapName = mapPath.replace('\\', '/').substring(mapPath.replace('\\', '/').lastIndexOf('/') + 1);
		facts.put("Map", mapName);
		// A map of the player's own is named by its file alone: its folder may name the player.
		facts.put("Map path", new File(mapPath).isAbsolute() || mapPath.startsWith("/") ? mapName : mapPath);
		facts.put("Map hash", String.format(Locale.ROOT, "CRC32 %08x, %d bytes", checksum, size));
		request.map = mapFile(mapPath);
		// The player's own map kept as a folder is no part of the game data, though it is not one file to send either.
		final File custom = CustomContent.folder(this.ini);
		final boolean ownFolder = (custom != null)
				&& new File(custom, mapPath.replace('\\', File.separatorChar)).isDirectory();
		if ((request.map == null) && !ownFolder && !new File(mapPath).isAbsolute() && !mapPath.startsWith("/")) {
			request.dataMap = mapName;
		}
	}

	/** The map as a file of its own (the player's own map), or null for a map of the game data. */
	private File mapFile(final String mapPath) {
		final File direct = new File(mapPath);
		if (direct.isAbsolute() && direct.isFile()) {
			return direct;
		}
		final File custom = CustomContent.folder(this.ini);
		if (custom != null) {
			final File inCustom = new File(custom, mapPath.replace('\\', File.separatorChar));
			if (inCustom.isFile()) {
				return inCustom;
			}
		}
		return null;
	}

	/**
	 * The newest saved game in the profile's folder or its folders of saves (zone maps keep some there).
	 *
	 * @param mapPath the map the game has to be of, or null for any
	 */
	private static File newestSave(final File folder, final int depth, final String mapPath) {
		final File[] files = folder.listFiles();
		File newest = null;
		if (files == null) {
			return null;
		}
		for (final File file : files) {
			File found = null;
			if (file.isDirectory()) {
				if (depth > 0) {
					found = newestSave(file, depth - 1, mapPath);
				}
			}
			else if (file.getName().toLowerCase(Locale.ROOT).endsWith(CSaveStorage.SAVE_EXTENSION)) {
				found = file;
			}
			// The map is asked last: it is read from the file, which only a newer save is worth.
			if ((found != null) && ((newest == null) || (found.lastModified() > newest.lastModified()))
					&& ((mapPath == null) || file.isDirectory() || isSaveOf(found, mapPath))) {
				newest = found;
			}
		}
		return newest;
	}

	/** Whether a saved game says it is of the map; one that cannot be read does not. */
	private static boolean isSaveOf(final File save, final String mapPath) {
		try {
			final String saved = SavedGame.readHeader(new FileHandle(save)).mapFile;
			return saved.replace('/', '\\').equalsIgnoreCase(MapFiles.dataName(mapPath).replace('/', '\\'));
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Not the save of a known map: " + save.getName(), e);
			return false;
		}
	}

	private static boolean isReplayName(final String lower) {
		return (lower.endsWith(GameReplays.EXTENSION) || lower.endsWith(W3gReplay.EXTENSION))
				&& !HiddenFiles.isHidden(lower);
	}

	private static String keyOf(final ReplayEntry entry) {
		return "replay|" + entry.file.getPath();
	}

	private static String stampOf(final ReplayEntry entry) {
		return entry.size + ":" + entry.modified;
	}

	/** What the list shows of a replay's file; null when it cannot be read, and then it is damaged or gone. */
	private static byte[] readReplay(final ReplayEntry entry) {
		try (InputStream in = new BufferedInputStream(new FileInputStream(entry.file))) {
			return entry.warcraft ? W3gReplay.read(in).toBytes() : CReplay.readSummary(in).toSummaryBytes();
		}
		catch (final IOException | RuntimeException e) {
			entry.damaged = entry.file.exists();
			entry.otherVersion = e instanceof CReplayFormatException;
			return null;
		}
	}

	/** What a listing's replays are held against; each map and the game data are read once, and kept as the replays are. */
	private final class ReplayChecks {
		private final String archives = GameCatalog.this.dataKey + "|" + MapListCache.archiveStamp(GameCatalog.this.ini);
		private final Map<String, MapFacts> maps = new HashMap<>();
		private final Map<String, long[]> mapChecksums = new HashMap<>();
		private final Map<String, String> mapPaths = new HashMap<>();
		private final Map<GraphicsSet, DataSource> gameData = new HashMap<>();
		private final Map<GraphicsSet, Integer> dataChecksums = new HashMap<>();

		GameReplays.Unplayable unplayable(final CReplayHeader header) {
			final GraphicsSet graphics = GraphicsSettings.gameGraphics(GameCatalog.this.ini, header.isCampaignGame(),
					false, map(mapOf(header)).graphics);
			if (!this.gameData.containsKey(graphics)) {
				this.gameData.put(graphics, GraphicsSettings.gameData(data(), GameCatalog.this.ini, graphics));
			}
			final DataSource replayData = this.gameData.get(graphics);
			return GameReplays.unplayable(header, new GameReplays.Checksums() {
				@Override
				public String mapOf(final CReplayHeader of) {
					return ReplayChecks.this.mapOf(of);
				}

				@Override
				public boolean hasMap(final String mapFile) {
					return GameReplays.hasMap(replayData, mapFile);
				}

				@Override
				public long[] map(final String mapFile) throws IOException {
					return mapChecksum(replayData, graphics, mapFile);
				}

				@Override
				public int data() throws IOException {
					return dataChecksum(replayData, graphics);
				}
			});
		}

		/** As {@link GameReplays#mapOf}; replays of one map that is gone look for it once. */
		String mapOf(final CReplayHeader header) {
			return this.mapPaths.computeIfAbsent(
					header.getMapPath() + "|" + header.getMapChecksum() + "|" + header.getMapSize(),
					key -> GameReplays.mapOf(header, data()));
		}

		MapFacts map(final String path) {
			MapFacts facts = this.maps.get(path);
			if (facts == null) {
				facts = readMap(path);
				this.maps.put(path, facts);
			}
			return facts;
		}

		private MapFacts readMap(final String path) {
			try {
				final String key = "map|" + path;
				final String stamp = MapListCache.fileStamp(data(), path, this.archives);
				final DataInputStream kept = stamp == null ? null : GameCatalog.this.replayFacts.get(key, stamp);
				if (kept != null) {
					final String graphics = kept.readUTF();
					return new MapFacts(graphics.isEmpty() ? null : GraphicsSet.valueOf(graphics), kept.readBoolean());
				}
				final War3Map map = War3MapViewer.beginLoadingMap(data(), path);
				try {
					final War3MapW3i info = map.readMapInformation();
					final MapFacts facts = new MapFacts(War3MapViewer.mapGraphics(info),
							info.hasFlag(War3MapW3iFlags.MELEE_MAP));
					if (stamp != null) {
						final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
						final DataOutputStream out = new DataOutputStream(bytes);
						out.writeUTF(facts.graphics == null ? "" : facts.graphics.name());
						out.writeBoolean(facts.melee);
						GameCatalog.this.replayFacts.put(key, stamp, bytes.toByteArray());
					}
					return facts;
				}
				finally {
					map.close();
				}
			}
			catch (final IOException | RuntimeException e) {
				// The check of the checksum names a map that cannot be read.
				return new MapFacts(null, null);
			}
		}

		private long[] mapChecksum(final DataSource replayData, final GraphicsSet graphics, final String path)
				throws IOException {
			final String key = "sum|" + graphics + "|" + path;
			long[] sum = this.mapChecksums.get(key);
			if (sum == null) {
				final String stamp = MapListCache.fileStamp(replayData, path, this.archives);
				final DataInputStream kept = stamp == null ? null : GameCatalog.this.replayFacts.get(key, stamp);
				if (kept != null) {
					sum = new long[] { kept.readLong(), kept.readLong() };
				}
				else {
					sum = GameReplays.mapChecksum(replayData, path);
					if (stamp != null) {
						GameCatalog.this.replayFacts.put(key, stamp, longs(sum));
					}
				}
				this.mapChecksums.put(key, sum);
			}
			return sum;
		}

		private int dataChecksum(final DataSource replayData, final GraphicsSet graphics) throws IOException {
			Integer sum = this.dataChecksums.get(graphics);
			if (sum == null) {
				final String key = "data|" + graphics;
				final String stamp = this.archives + "|" + GameReplays.dataStamp(replayData);
				final DataInputStream kept = GameCatalog.this.replayFacts.get(key, stamp);
				if (kept != null) {
					sum = (int) kept.readLong();
				}
				else {
					sum = GameReplays.dataChecksum(replayData);
					GameCatalog.this.replayFacts.put(key, stamp, longs(sum));
				}
				this.dataChecksums.put(graphics, sum);
			}
			return sum;
		}

		private byte[] longs(final long... values) throws IOException {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream out = new DataOutputStream(bytes);
			for (final long value : values) {
				out.writeLong(value);
			}
			return bytes.toByteArray();
		}
	}

	/** What the list of replays shows of a map, null for a map that cannot be read. */
	private static final class MapFacts {
		final GraphicsSet graphics;
		final Boolean melee;

		MapFacts(final GraphicsSet graphics, final Boolean melee) {
			this.graphics = graphics;
			this.melee = melee;
		}
	}

	private static void describe(final ReplayEntry entry, final CReplayHeader header) {
		entry.mapFile = header.getMapPath();
		entry.version = header.getEngineVersion();
		entry.recorded = header.getRecordedAt();
		entry.otherVersion = !GameReplays.isThisEngine(header);
		entry.unsupported = !GameReplays.isSupported(header);
		for (final CReplayHeader.Slot slot : header.getSlots()) {
			final boolean person = slot.getController() == CMapControl.USER;
			if ((slot.getSlotState() != CPlayerSlotState.PLAYING)
					|| (!person && (slot.getController() != CMapControl.COMPUTER))) {
				continue;
			}
			entry.players.add(new ReplayPlayer(person ? slot.getName() : null, slot.getId(), slot.getColor(),
					slot.getRacePreferences()));
		}
	}

	private static void describe(final ReplayEntry entry, final W3gReplay replay) {
		entry.mapFile = replay.mapPath;
		entry.version = replay.version;
		entry.length = replay.lengthMillis / 1000f;
		entry.unplayable = "a Warcraft III replay";
		entry.otherVersion = true;
		for (final W3gReplay.Player player : replay.players) {
			if (!player.observer) {
				entry.players.add(new ReplayPlayer(player.name, player.color, player.color, player.race));
			}
		}
	}

	/** The file the replay would be under with this name, to ask before another one is written over. */
	public static File replayFile(final ReplayEntry entry, final String name) {
		final String fileName = entry.file.getName();
		return new File(entry.file.getParentFile(),
				CSaveStorage.safeName(name) + fileName.substring(fileName.lastIndexOf('.')));
	}

	/** Whether another replay has this name; on a disk that ignores case the replay's own file has it too. */
	public static boolean replacesReplay(final ReplayEntry entry, final String name) {
		final File target = replayFile(entry, name);
		try {
			return target.exists() && !Files.isSameFile(target.toPath(), entry.file.toPath());
		}
		catch (final IOException e) {
			return true;
		}
	}

	/**
	 * Gives the replay a new name in the same folder. LastReplay is copied instead, so that the next game writes it
	 * again (the original's Save Replay).
	 *
	 * @return the replay's new file, or null when the name is empty or the file cannot be written
	 */
	public static File renameReplay(final ReplayEntry entry, final String name) {
		if (CSaveStorage.safeName(name).isEmpty()) {
			return null;
		}
		final File target = replayFile(entry, name);
		// not as files, which on Windows are the same when only their case differs
		if (target.getPath().equals(entry.file.getPath())) {
			return target;
		}
		try {
			if (entry.lastReplay) {
				AtomicFileWrite.copy(entry.file, target);
			}
			else {
				// Files.move leaves a name as it was when only its case changes on a disk that ignores case.
				AtomicFileWrite.replace(entry.file, target);
			}
			return target;
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to rename " + entry.file, e);
			return null;
		}
	}
}
