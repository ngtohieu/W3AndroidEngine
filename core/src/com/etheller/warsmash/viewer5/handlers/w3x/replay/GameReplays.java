package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.CRC32;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.launcher.MapFiles;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.CampaignMaps;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayException;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;

import net.warsmash.util.FileClaim;

/**
 * Where replays are kept and which games are recorded. As measured on 1.29: every custom game and every game of a
 * map started directly is recorded to Replay/LastReplay, written while the game goes as TempReplay and renamed when
 * it ends; campaign missions and loaded saves are not recorded.
 */
public final class GameReplays {
	public static final String FOLDER = "Replay";
	public static final String EXTENSION = ".wsr";
	public static final String LAST_REPLAY = "LastReplay";
	/** More recordings than this are not under way at once; the names are held by something else. */
	private static final int MOST_AT_ONCE = 100;
	/**
	 * The replay of the game going on, or of one that was cut off (a crash). Another program that records at the same
	 * time has a number behind the name.
	 */
	public static final String TEMP_REPLAY = "TempReplay";
	/**
	 * -Dwarsmash.replay.record=&lt;file&gt;: every game that is not a loaded save is recorded straight into that file,
	 * campaign missions too; a test reads it even when its process was ended in the middle of the game.
	 */
	public static final String RECORD_PROPERTY = "warsmash.replay.record";
	/** -Dwarsmash.replay.report=&lt;file&gt;: a playback writes its result line there when it ends. */
	public static final String REPORT_PROPERTY = "warsmash.replay.report";
	/**
	 * -Dwarsmash.replay.skipto=&lt;step&gt;: a playback plays on to that step without drawing, then as usual, and logs
	 * how fast it got there.
	 */
	public static final String SKIP_TO_PROPERTY = "warsmash.replay.skipto";
	/**
	 * -Dwarsmash.replay.force=true: a replay is played although this engine would refuse it (another version, map or
	 * game data), as the player's "try anyway" does; a replay of another simulation version is still refused.
	 */
	public static final String FORCE_PROPERTY = "warsmash.replay.force";
	/**
	 * -Dwarsmash.replay.look=&lt;x&gt;,&lt;y&gt;: once a playback reached its skipto step, the camera looks there (a
	 * problem report's marked moment).
	 */
	public static final String LOOK_PROPERTY = "warsmash.replay.look";
	/** -Dwarsmash.replay.select=&lt;handle&gt;,...: the units selected once the skipto step is reached. */
	public static final String SELECT_PROPERTY = "warsmash.replay.select";
	/** -Dwarsmash.replay.pause=true: the playback pauses once the skipto step is reached. */
	public static final String PAUSE_PROPERTY = "warsmash.replay.pause";
	/** -Dwarsmash.replay.exit=true: the program ends with the playback. */
	public static final String EXIT_PROPERTY = "warsmash.replay.exit";
	/** -Dwarsmash.version=&lt;version&gt;: stands for the engine's own version; a replay of another one is refused. */
	public static final String VERSION_PROPERTY = "warsmash.version";
	/**
	 * The game data files the game's rules come from, read from the data without graphics packages (the simulation
	 * reads those alone). Text that only names and describes things (the *Strings files) is left out, so a replay plays
	 * in every language. The sound tables are in because the length of a sound is something scripts wait by.
	 */
	private static final String[] DATA_FILES = { "Scripts\\common.j", "Scripts\\Blizzard.j", "Scripts\\common.ai",
			"Units\\UnitAbilities.slk", "Units\\UnitBalance.slk", "Units\\UnitData.slk", "Units\\UnitUI.slk",
			"Units\\UnitWeapons.slk", "Units\\ItemData.slk", "Units\\DestructableData.slk", "Doodads\\Doodads.slk",
			"Units\\AbilityData.slk", "Units\\AbilityBuffData.slk", "Units\\UpgradeData.slk",
			"Units\\CampaignUnitFunc.txt", "Units\\HumanUnitFunc.txt", "Units\\NeutralUnitFunc.txt",
			"Units\\NightElfUnitFunc.txt", "Units\\OrcUnitFunc.txt", "Units\\UndeadUnitFunc.txt",
			"Units\\UnitWeaponsFunc.txt", "Units\\UnitSkin.txt", "Units\\UnitWeaponsSkin.txt", "Units\\ItemFunc.txt",
			"Units\\ItemSkin.txt", "Units\\DestructableSkin.txt", "Doodads\\DoodadSkins.txt",
			"Units\\CampaignAbilityFunc.txt", "Units\\CommonAbilityFunc.txt", "Units\\HumanAbilityFunc.txt",
			"Units\\NeutralAbilityFunc.txt", "Units\\NightElfAbilityFunc.txt", "Units\\OrcAbilityFunc.txt",
			"Units\\UndeadAbilityFunc.txt", "Units\\ItemAbilityFunc.txt", "Units\\AbilitySkin.txt",
			"Units\\AbilityBuffSkin.txt", "Units\\CampaignUpgradeFunc.txt", "Units\\HumanUpgradeFunc.txt",
			"Units\\NeutralUpgradeFunc.txt", "Units\\NightElfUpgradeFunc.txt", "Units\\OrcUpgradeFunc.txt",
			"Units\\UndeadUpgradeFunc.txt", "Units\\UpgradeSkin.txt", "Units\\MiscData.txt", "Units\\MiscGame.txt",
			"TerrainArt\\Terrain.slk", "TerrainArt\\CliffTypes.slk", "TerrainArt\\Water.slk", "UI\\MiscData.txt",
			"UI\\SoundInfo\\MiscData.txt", "UI\\SoundInfo\\UISounds.slk", "UI\\SoundInfo\\AbilitySounds.slk",
			"UI\\SoundInfo\\AmbienceSounds.slk", "UI\\SoundInfo\\AmbientMusic.slk",
			"UI\\SoundInfo\\UnitCombatSounds.slk", "UI\\SoundInfo\\AnimSounds.slk" };
	/** Every three game seconds. */
	public static final int CHECKSUM_INTERVAL = 60;

	private GameReplays() {
	}

	/** Whether the path is that of a file the game's rules come from, also in a folder of the data such as Melee_V1. */
	public static boolean isRulesFile(final String path) {
		for (final String file : DATA_FILES) {
			final int start = path.length() - file.length();
			if ((start >= 0) && path.regionMatches(true, start, file, 0, file.length())
					&& ((start == 0) || (path.charAt(start - 1) == '\\'))) {
				return true;
			}
		}
		return false;
	}

	/** Where {@link #LOOK_PROPERTY} points the camera, or null. */
	public static float[] lookAt() {
		final String value = System.getProperty(LOOK_PROPERTY);
		if ((value == null) || value.isEmpty()) {
			return null;
		}
		final String[] parts = value.split(",");
		if (parts.length != 2) {
			return null;
		}
		try {
			return new float[] { Float.parseFloat(parts[0].trim()), Float.parseFloat(parts[1].trim()) };
		}
		catch (final NumberFormatException e) {
			return null;
		}
	}

	/** The unit handles {@link #SELECT_PROPERTY} names, or null. */
	public static int[] selectAtMoment() {
		final String value = System.getProperty(SELECT_PROPERTY);
		if ((value == null) || value.trim().isEmpty()) {
			return null;
		}
		final String[] parts = value.split(",");
		final int[] handles = new int[parts.length];
		try {
			for (int i = 0; i < parts.length; i++) {
				handles[i] = Integer.parseInt(parts[i].trim());
			}
		}
		catch (final NumberFormatException e) {
			return null;
		}
		return handles;
	}

	public static boolean pauseAtMoment() {
		return Boolean.getBoolean(PAUSE_PROPERTY);
	}

	public static String engineVersion() {
		final String version = System.getProperty(VERSION_PROPERTY);
		if ((version != null) && !version.isEmpty()) {
			return version;
		}
		return BuildInfo.current().getVersionName();
	}

	public static FileHandle folder() {
		return StorageRoot.local(FOLDER);
	}

	public static FileHandle lastReplay() {
		return folder().child(LAST_REPLAY + EXTENSION);
	}

	private static String forcedRecordFile() {
		final String file = System.getProperty(RECORD_PROPERTY);
		return (file == null) || file.isEmpty() ? null : file;
	}

	/**
	 * @param networkGame the old UDP network game, which has no replay; a LAN game is recorded like any other
	 */
	public static boolean isRecorded(final boolean campaignGame, final boolean networkGame) {
		if (networkGame) {
			return false;
		}
		if (forcedRecordFile() != null) {
			return true;
		}
		return !campaignGame;
	}

	/** The header of a game about to be loaded: the viewer has its seed, the config the game setup's slots. */
	public static CReplayHeader header(final DataSource dataSource, final String mapFile, final War3MapViewer viewer,
			final War3MapConfig config, final int localPlayerIndex) throws IOException {
		return header(dataSource, mapFile, viewer, config, localPlayerIndex, System.currentTimeMillis());
	}

	/** @param recordedAt the time the game started, which every player of a shared game records the same */
	public static CReplayHeader header(final DataSource dataSource, final String mapFile, final War3MapViewer viewer,
			final War3MapConfig config, final int localPlayerIndex, final long recordedAt) throws IOException {
		final long[] map = mapChecksum(dataSource, mapFile);
		return CReplayHeader.of(engineVersion(), BuildInfo.current().getBuildId(),
				BuildInfo.current().isOfficial(), mapFile, (int) map[0], map[1], dataChecksum(dataSource),
				recordedAt, viewer.getGameSeed(), localPlayerIndex, viewer.getTimeScale(), config,
				CHECKSUM_INTERVAL, CGameCache.snapshot(), viewer.isCampaignGame())
				.withStartTime(viewer.getGameStartTime());
	}

	/** The same, with the players that play with a keyboard and mouse marked (bit i: player slot i). */
	public static CReplayHeader header(final DataSource dataSource, final String mapFile, final War3MapViewer viewer,
			final War3MapConfig config, final int localPlayerIndex, final long recordedAt,
			final int keyboardAndMouseSlots) throws IOException {
		return header(dataSource, mapFile, viewer, config, localPlayerIndex, recordedAt)
				.withKeyboardAndMouseSlots(keyboardAndMouseSlots);
	}

	public static ReplayRecording startRecording(final War3MapViewer viewer, final CReplayHeader header)
			throws IOException {
		return startRecording(viewer, header, null);
	}

	/**
	 * @param checksum how the game's checksum is made, for a caller that needs the same value for itself; null for a
	 *                 checksum of its own
	 */
	public static ReplayRecording startRecording(final War3MapViewer viewer, final CReplayHeader header,
			final ChecksumSteps checksum) throws IOException {
		final String forced = forcedRecordFile();
		final FileHandle target = forced != null ? Gdx.files.absolute(new File(forced).getAbsolutePath())
				: lastReplay();
		final ReplayRecording recording = record(viewer.simulation, header, forced != null ? target : null, target,
				checksum != null ? checksum : SimulationChecksum.sliced(header.getChecksumInterval()));
		viewer.setReplaySession(recording);
		return recording;
	}

	/** @param written the file to record into, null for a temporary one that no other program records into */
	static ReplayRecording record(final CSimulation simulation, final CReplayHeader header, final FileHandle written,
			final FileHandle target, final ChecksumSteps checksum) throws IOException {
		if (written != null) {
			return new ReplayRecording(simulation, header, written, target, checksum, null);
		}
		folder().mkdirs();
		for (int number = 1; number <= MOST_AT_ONCE; number++) {
			final FileHandle temporary = folder().child(temporaryName(number));
			final FileClaim claim = FileClaim.take(temporary.file());
			if (claim == null) {
				continue;
			}
			try {
				return new ReplayRecording(simulation, header, temporary, target, checksum, claim);
			}
			catch (final IOException | RuntimeException e) {
				claim.close();
				throw e;
			}
		}
		throw new IOException("no name is free for a recording in " + folder());
	}

	private static String temporaryName(final int number) {
		return TEMP_REPLAY + (number > 1 ? " " + number : "") + EXTENSION;
	}

	/** Whether a replay has the name of one that is being written, or that a cut off game left. */
	public static boolean isTemporary(final String fileName) {
		return fileName.matches(TEMP_REPLAY + "( [0-9]+)?\\" + EXTENSION);
	}

	public static CReplay load(final FileHandle file) throws IOException {
		if (!file.exists()) {
			throw new CReplayException("no such file");
		}
		try (InputStream in = file.read()) {
			return CReplay.read(in);
		}
		catch (final GdxRuntimeException e) {
			throw new IOException("the replay cannot be read: " + e.getMessage(), e);
		}
	}

	/**
	 * The graphics a replay of this map is played with: the ones a game of it is recorded with, which is where its data
	 * checksum comes from. A replay is never of a campaign version, so only the map's own Reforged mark and the
	 * options count.
	 */
	public static GraphicsSet playbackGraphics(final DataSource base, final DataTable ini, final String mapFile) {
		return playbackGraphics(base, ini, mapFile, CampaignMaps.isCampaignMap(mapFile));
	}

	/** @param campaignGame whether the replay is of a campaign's game, as its header says */
	public static GraphicsSet playbackGraphics(final DataSource base, final DataTable ini, final String mapFile,
			final boolean campaignGame) {
		GraphicsSet mapGraphics = null;
		try {
			final War3Map map = War3MapViewer.beginLoadingMap(base, mapFile);
			try {
				mapGraphics = War3MapViewer.mapGraphics(map.readMapInformation());
			}
			finally {
				map.close();
			}
		}
		catch (final IOException | RuntimeException e) {
			// the map check names a map that cannot be read
		}
		return GraphicsSettings.gameGraphics(ini, campaignGame, false, mapGraphics);
	}

	/** Why this engine cannot play the replay on the game data as the options set the graphics, or null. */
	public static String unplayableReason(final CReplay replay, final DataSource base, final DataTable ini) {
		final Unplayable unplayable = unplayable(replay, base, ini);
		return unplayable == null ? null : unplayable.reason;
	}

	/** As {@link #unplayableReason(CReplay, DataSource, DataTable)}, with which problem it is. */
	public static Unplayable unplayable(final CReplay replay, final DataSource base, final DataTable ini) {
		final DataSource data = GraphicsSettings.gameData(base, ini,
				playbackGraphics(base, ini, mapOf(replay.getHeader(), base), replay.getHeader().isCampaignGame()));
		return unplayable(replay.getHeader(), data, null);
	}

	/** Why this engine cannot play the replay, or null. */
	public static String unplayableReason(final CReplay replay, final DataSource dataSource) {
		return unplayableReason(replay.getHeader(), dataSource, null);
	}

	/** What keeps a replay from being played here. */
	public enum Problem {
		OTHER_SIMULATION, OTHER_VERSION, MAP_MISSING, MAP_UNREADABLE, MAP_CHANGED, DATA_UNREADABLE, OTHER_DATA
	}

	/** Why a replay cannot be played: which problem, and the engine's English words for it. */
	public static final class Unplayable {
		public final Problem problem;
		public final String reason;

		private Unplayable(final Problem problem, final String reason) {
			this.problem = problem;
			this.reason = reason;
		}
	}

	/** See {@link #unplayable}: the reason alone. */
	public static String unplayableReason(final CReplayHeader header, final DataSource dataSource,
			final Integer dataChecksum) {
		final Unplayable unplayable = unplayable(header, dataSource, dataChecksum);
		return unplayable == null ? null : unplayable.reason;
	}

	/**
	 * Why this engine cannot play the replay, or null.
	 *
	 * @param dataChecksum the game data's checksum when the caller already knows it (a list checks many replays
	 *                     against the same data), else null
	 */
	public static Unplayable unplayable(final CReplayHeader header, final DataSource dataSource,
			final Integer dataChecksum) {
		return unplayable(header, new Checksums() {
			@Override
			public boolean hasMap(final String mapFile) {
				return GameReplays.hasMap(dataSource, mapFile);
			}

			@Override
			public long[] map(final String mapFile) throws IOException {
				return mapChecksum(dataSource, mapFile);
			}

			@Override
			public String mapOf(final CReplayHeader header) {
				return GameReplays.mapOf(header, dataSource);
			}

			@Override
			public int data() throws IOException {
				return dataChecksum != null ? dataChecksum : dataChecksum(dataSource);
			}
		});
	}

	/** The checksums a replay is held against, from whoever has them already. */
	public interface Checksums {
		/** As {@link GameReplays#mapOf}. */
		String mapOf(CReplayHeader header);

		/** Whether the map is there at all, without reading it. */
		boolean hasMap(String mapFile);

		/** As {@link GameReplays#mapChecksum}. */
		long[] map(String mapFile) throws IOException;

		/** As {@link GameReplays#dataChecksum}. */
		int data() throws IOException;
	}

	/** Why this engine cannot play the replay, or null. */
	public static Unplayable unplayable(final CReplayHeader header, final Checksums checksums) {
		final String unsupported = unsupportedReason(header);
		if (unsupported != null) {
			return new Unplayable(Problem.OTHER_SIMULATION, unsupported);
		}
		final String mapPath = checksums.mapOf(header);
		if (!checksums.hasMap(mapPath)) {
			// Before the version: tried anyway, a replay of another version may play, one without its map cannot.
			return new Unplayable(Problem.MAP_MISSING, "the map " + header.getMapPath() + " cannot be read: no such map");
		}
		if (!header.getEngineVersion().equals(engineVersion())) {
			return new Unplayable(Problem.OTHER_VERSION,
					"recorded with engine version " + header.getEngineVersion() + ", this is " + engineVersion());
		}
		if (!isThisCommit(header)) {
			return new Unplayable(Problem.OTHER_VERSION, "recorded with build " + header.getBuildCommit()
					+ ", this is " + BuildInfo.current().getBuildId());
		}
		final long[] map;
		try {
			map = checksums.map(mapPath);
		}
		catch (final IOException | RuntimeException e) {
			return new Unplayable(e instanceof FileNotFoundException ? Problem.MAP_MISSING : Problem.MAP_UNREADABLE,
					"the map " + header.getMapPath() + " cannot be read: " + e.getMessage());
		}
		if (((int) map[0] != header.getMapChecksum()) || (map[1] != header.getMapSize())) {
			return new Unplayable(Problem.MAP_CHANGED,
					"the map " + header.getMapPath() + " is not the one the game was played on");
		}
		final int data;
		try {
			data = checksums.data();
		}
		catch (final IOException | RuntimeException e) {
			return new Unplayable(Problem.DATA_UNREADABLE, "the game data cannot be read: " + e.getMessage());
		}
		if (data != header.getDataChecksum()) {
			return new Unplayable(Problem.OTHER_DATA, "recorded on other game data");
		}
		return null;
	}

	/**
	 * A playback's result line: to the log, to the report file and, when the program only plays the replay, the
	 * program ends.
	 */
	public static void report(final String line) {
		Log.warn("Replay: " + line);
		final String reportFile = System.getProperty(REPORT_PROPERTY);
		if ((reportFile != null) && !reportFile.isEmpty()) {
			try {
				Files.write(new File(reportFile).toPath(), (line + "\n").getBytes(StandardCharsets.UTF_8));
			}
			catch (final IOException e) {
				Log.error(e);
			}
		}
		if (Boolean.getBoolean(EXIT_PROPERTY)) {
			Gdx.app.exit();
		}
	}

	/**
	 * Whether this engine's simulation plays the replay's commands as the recording one did. A replay that is not is
	 * never played, not even when the player or a property asks to try anyway: it would desync at once.
	 */
	public static boolean isSupported(final CReplayHeader header) {
		return header.getSimulationVersion() == CReplay.SIMULATION_VERSION;
	}

	/** Why the replay is not supported (see {@link #isSupported}), in English; null when it is. */
	public static String unsupportedReason(final CReplayHeader header) {
		if (isSupported(header)) {
			return null;
		}
		return "recorded with v" + header.getEngineVersion() + ", not supported in this version";
	}

	public static boolean isThisEngine(final CReplayHeader header) {
		return header.getEngineVersion().equals(engineVersion()) && isThisCommit(header);
	}

	/**
	 * Builds of one version but other commits play the rules differently. A commit that is not known on either side
	 * cannot be told apart, so it is let through.
	 */
	private static boolean isThisCommit(final CReplayHeader header) {
		final String mine = BuildInfo.current().getBuildId();
		final String recorded = header.getBuildCommit();
		return BuildInfo.UNKNOWN_COMMIT.equals(mine) || BuildInfo.UNKNOWN_COMMIT.equals(recorded)
				|| mine.equals(recorded);
	}

	/**
	 * A playable replay that is not exactly this kind of build: the same commit, but one side is an official build and
	 * the other is not. Null when there is nothing to warn about.
	 */
	public static String buildWarning(final CReplayHeader header) {
		if (header.isOfficialBuild() == BuildInfo.current().isOfficial()) {
			return null;
		}
		return "recorded with " + (header.isOfficialBuild() ? "an official" : "an unofficial") + " build, this is "
				+ (BuildInfo.current().isOfficial() ? "an official" : "an unofficial") + " one";
	}

	/**
	 * The CRC-32 of the game data files, each with its name and size; a missing file counts as missing. It is the
	 * same for the data of any graphics set: the simulation does not read the graphics packages.
	 */
	public static int dataChecksum(final DataSource gameData) throws IOException {
		final DataSource dataSource = gameData.graphicsIndependent();
		final CRC32 crc = new CRC32();
		final byte[] buffer = new byte[1 << 16];
		for (final String file : DATA_FILES) {
			crc.update(file.getBytes(StandardCharsets.UTF_8));
			long size = -1;
			if (dataSource.has(file)) {
				try (InputStream in = dataSource.getResourceAsStream(file)) {
					if (in != null) {
						size = 0;
						int read;
						while ((read = in.read(buffer)) != -1) {
							crc.update(buffer, 0, read);
							size += read;
						}
					}
				}
			}
			for (int shift = 0; shift < 64; shift += 8) {
				crc.update((int) (size >>> shift));
			}
		}
		return (int) crc.getValue();
	}

	/** Tells when {@link #dataChecksum} has to be made again: the files it reads that are files of their own. */
	public static String dataStamp(final DataSource gameData) {
		final DataSource dataSource = gameData.graphicsIndependent();
		final CRC32 crc = new CRC32();
		int found = 0;
		for (final String name : DATA_FILES) {
			final File file = dataSource.fileOnDisk(name);
			if ((file != null) && file.isFile()) {
				found++;
				crc.update((name + "|" + file.getPath() + "|" + file.length() + "|" + file.lastModified() + "\n")
						.getBytes(StandardCharsets.UTF_8));
			}
		}
		return found + "-" + crc.getValue();
	}

	/** The CRC-32 and the size of the map file. */
	public static long[] mapChecksum(final DataSource dataSource, final String mapFile) throws IOException {
		final CRC32 crc = new CRC32();
		final long size = readMap(dataSource, mapFile, (buffer, length) -> crc.update(buffer, 0, length));
		return new long[] { crc.getValue(), size };
	}

	/** The first eight bytes of the map file's SHA-1 in hex; empty when the map cannot be read. */
	public static String mapHash(final DataSource dataSource, final String mapFile) {
		try {
			final MessageDigest digest = MessageDigest.getInstance("SHA-1");
			readMap(dataSource, mapFile, (buffer, length) -> digest.update(buffer, 0, length));
			final StringBuilder hex = new StringBuilder();
			final byte[] bytes = digest.digest();
			for (int i = 0; i < 8; i++) {
				hex.append(String.format(Locale.ROOT, "%02x", bytes[i] & 0xFF));
			}
			return hex.toString();
		}
		catch (final IOException | GeneralSecurityException | RuntimeException e) {
			return "";
		}
	}

	public static boolean hasMap(final DataSource dataSource, final String mapFile) {
		return (!MapFiles.isAbsolute(mapFile) && War3Map.hasMap(dataSource, mapFile))
				|| (MapFiles.find(mapFile) != null);
	}

	/**
	 * The path the replay's map is read from here. A map that was no part of the game data is named by its place on the
	 * device it was played on; when it is not there, a map of the game data with its file name is it if it has the
	 * same content.
	 */
	public static String mapOf(final CReplayHeader header, final DataSource dataSource) {
		final String recorded = header.getMapPath();
		if (!MapFiles.isPlaceOnADevice(recorded) || hasMap(dataSource, recorded)) {
			return recorded;
		}
		for (final String path : MapFiles.sameNamed(dataSource, recorded)) {
			try {
				final long[] map = mapChecksum(dataSource, path);
				if (((int) map[0] == header.getMapChecksum()) && (map[1] == header.getMapSize())) {
					return path;
				}
			}
			catch (final IOException | RuntimeException e) {
				Log.warn("Replay: " + path + " cannot be read, it is not taken for " + recorded + ": " + e.getMessage());
			}
		}
		return recorded;
	}

	private interface MapBytes {
		void read(byte[] buffer, int length);
	}

	private static long readMap(final DataSource dataSource, final String mapFile, final MapBytes sink)
			throws IOException {
		long size = 0;
		final boolean absolute = MapFiles.isAbsolute(mapFile);
		final boolean unpackedInData = !absolute && War3Map.isKeptUnpacked(dataSource, mapFile);
		final boolean inData = !absolute && !unpackedInData && dataSource.has(mapFile);
		final File file = inData || unpackedInData ? null : MapFiles.find(mapFile);
		if (!inData && !unpackedInData && (file == null)) {
			throw new FileNotFoundException("no such map");
		}
		// A map kept as separate files is read as the bytes its files stand for.
		final War3Map separateFiles = unpackedInData ? new War3Map(dataSource, mapFile)
				: ((file != null) && file.isDirectory() ? new War3Map(dataSource, file) : null);
		try (InputStream in = separateFiles != null ? separateFiles.openContents()
				: file != null ? new FileInputStream(file) : dataSource.getResourceAsStream(mapFile)) {
			if (in == null) {
				throw new FileNotFoundException("no such map");
			}
			final byte[] buffer = new byte[1 << 16];
			int read;
			while ((read = in.read(buffer)) != -1) {
				sink.read(buffer, read);
				size += read;
			}
		}
		finally {
			if (separateFiles != null) {
				separateFiles.close();
			}
		}
		return size;
	}
}
