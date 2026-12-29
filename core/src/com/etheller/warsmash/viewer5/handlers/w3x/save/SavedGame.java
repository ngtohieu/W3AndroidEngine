package com.etheller.warsmash.viewer5.handlers.w3x.save;

import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.warsmash.parsers.jass.triggers.BoolExprCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWeatherEffect;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.GlobalScopeAssignable;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.scope.variableevent.VariableEvent;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.UnknownEnumHandle;
import com.etheller.warsmash.launcher.MapFiles;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.ProjectInfo;
import com.etheller.warsmash.launcher.SavedMaps;
import com.etheller.warsmash.parsers.jass.FrameNatives;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.lua.LuaContinuation;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.CampaignMaps;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderLightningEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUbersplat;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CheckpointSaves;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreference;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * A saved game file: a short header the Load dialog can read alone, then the game's object graph. The map's data and
 * script are not in the file: loading starts the map again, leaves out its main function and replaces the state with
 * the saved one.
 */
public final class SavedGame {
	private static final int MAGIC = 0x57534D53;
	/**
	 * Raised only when the file layout itself changes. Classes gaining or losing fields need no new version: the class
	 * table lets older saves load (see SavedObjectGraph). 3 added the table of script functions to the header, 4 the
	 * types of the saved globals, 5 the game's random seed, 6 came with the handle table (the map's destructables,
	 * which are found again by id, are numbered differently), 7 the campaign and difficulty the game is played in, 8 the
	 * authorship line closing the header, 10 the custom campaign file, 11 the players' lobby setup, 12 the frames of a
	 * map's script; 2 is still read, its script positions then need the very same scripts.
	 */
	private static final int FORMAT_VERSION = 12;
	/** The first format whose header says the campaign and difficulty of the game. */
	public static final int CAMPAIGN_FORMAT_VERSION = 7;
	/** The first format whose header closes with the authorship line. */
	private static final int AUTHORSHIP_FORMAT_VERSION = 8;
	/** The first format whose header says whether the game is a campaign's, before the authorship line. */
	public static final int CAMPAIGN_GAME_FORMAT_VERSION = 9;
	/** The first format whose header names the custom campaign the game is a mission of. */
	public static final int CUSTOM_CAMPAIGN_FORMAT_VERSION = 10;
	/** The first format whose header keeps the players' names, controllers, colors and teams, before the authorship line. */
	public static final int PLAYER_SLOTS_FORMAT_VERSION = 11;
	/** Since then a save ends with the frames a map's script made and the checksum of its header. */
	static final int FRAMES_FORMAT_VERSION = 12;
	/** Every game used this seed before the seed was saved. */
	public static final int SEED_BEFORE_FORMAT_5 = 1337;
	private static final int OLDEST_FORMAT_VERSION = 2;

	private SavedGame() {
	}

	public static final class Header {
		public String mapFile;
		public int localPlayerIndex;
		public float gameTime;
		/** The seed the game started from; its random numbers themselves are in the saved simulation. */
		public int gameSeed = SEED_BEFORE_FORMAT_5;
		/**
		 * The campaign the game is a mission of, by the number scripts know it by; -1 for none, or a save before format
		 * 7, which did not say.
		 */
		public int campaign = -1;
		/** Whether that campaign is played in its Reforged version, its maps and graphics. */
		public boolean reforgedCampaignMaps;
		/**
		 * Whether the game is a campaign's, as it was started; a save before format 9 is told by where its map is
		 * kept.
		 */
		public boolean campaignGame;
		/**
		 * The custom campaign (.w3n) the game is a mission of, its file as it was played; null for none, or a save
		 * before format 10.
		 */
		public String customCampaign;
		/**
		 * The players as the game was set up, for the menu to start the loaded game with: its loading screen and the
		 * interface built before the save is read show them; empty in a save before format 11.
		 */
		public List<PlayerSlot> playerSlots = new ArrayList<>();
		/** The game's difficulty; null in a save before format 7. */
		public CMapDifficulty difficulty;
		public int formatVersion = FORMAT_VERSION;
		public List<AiEntry> aiScripts = new ArrayList<>();
		/** Script positions are stored by index, so they only mean something on the same scripts and game data. */
		public List<Integer> scopeSizes = new ArrayList<>();
		/** Scripts the game loaded while running, in that order: instructions are found by index, and AI programs start from what the map's program had by then. */
		public List<AiEntry> loadedScripts = new ArrayList<>();
		public List<War3MapViewer.CreatedDestructable> createdDestructables = new ArrayList<>();
		/** The functions saved script positions are in; null in format 2. */
		SavedScriptPositions.Table positions;

		void write(final DataOutputStream out) throws IOException {
			out.writeInt(MAGIC);
			out.writeInt(FORMAT_VERSION);
			out.writeUTF(this.mapFile);
			out.writeInt(this.localPlayerIndex);
			out.writeFloat(this.gameTime);
			out.writeInt(this.gameSeed);
			out.writeInt(this.campaign);
			out.writeBoolean(this.reforgedCampaignMaps);
			out.writeInt(this.difficulty == null ? -1 : this.difficulty.ordinal());
			out.writeInt(this.scopeSizes.size());
			for (final int size : this.scopeSizes) {
				out.writeInt(size);
			}
			out.writeInt(this.loadedScripts.size());
			for (final AiEntry entry : this.loadedScripts) {
				out.writeInt(entry.playerIndex);
				out.writeUTF(entry.scriptFile);
				out.writeUTF(entry.mainFunction);
			}
			out.writeInt(this.aiScripts.size());
			for (final AiEntry entry : this.aiScripts) {
				out.writeInt(entry.playerIndex);
				out.writeUTF(entry.scriptFile);
				out.writeUTF(entry.mainFunction);
			}
			out.writeInt(this.createdDestructables.size());
			for (final War3MapViewer.CreatedDestructable created : this.createdDestructables) {
				created.write(out);
			}
			this.positions.write(out);
			out.writeBoolean(this.campaignGame);
			out.writeUTF(this.customCampaign == null ? "" : this.customCampaign);
			out.writeInt(this.playerSlots.size());
			for (final PlayerSlot slot : this.playerSlots) {
				slot.write(out);
			}
			out.writeUTF(ProjectInfo.AUTHORSHIP);
		}

		static Header read(final DataInputStream in) throws IOException {
			if (in.readInt() != MAGIC) {
				throw new IOException("Not a saved game of this engine");
			}
			final int version = in.readInt();
			if ((version < OLDEST_FORMAT_VERSION) || (version > FORMAT_VERSION)) {
				throw new IOException("Saved game format " + version + ", this engine reads " + FORMAT_VERSION);
			}
			final Header header = new Header();
			header.formatVersion = version;
			header.mapFile = MapFiles.dataName(in.readUTF());
			header.localPlayerIndex = in.readInt();
			header.gameTime = in.readFloat();
			if (version >= 5) {
				header.gameSeed = in.readInt();
			}
			if (version >= CAMPAIGN_FORMAT_VERSION) {
				header.campaign = in.readInt();
				header.reforgedCampaignMaps = in.readBoolean();
				final int difficulty = in.readInt();
				header.difficulty = (difficulty >= 0) && (difficulty < CMapDifficulty.VALUES.length)
						? CMapDifficulty.VALUES[difficulty]
						: null;
			}
			final int scopeCount = in.readInt();
			for (int i = 0; i < scopeCount; i++) {
				header.scopeSizes.add(in.readInt());
			}
			final int scriptCount = in.readInt();
			for (int i = 0; i < scriptCount; i++) {
				final int playerIndex = in.readInt();
				final String scriptFile = in.readUTF();
				header.loadedScripts.add(new AiEntry(playerIndex, scriptFile, in.readUTF()));
			}
			final int aiCount = in.readInt();
			for (int i = 0; i < aiCount; i++) {
				final int playerIndex = in.readInt();
				final String scriptFile = in.readUTF();
				header.aiScripts.add(new AiEntry(playerIndex, scriptFile, in.readUTF()));
			}
			final int createdCount = in.readInt();
			for (int i = 0; i < createdCount; i++) {
				header.createdDestructables.add(War3MapViewer.CreatedDestructable.read(in));
			}
			if (version >= 3) {
				header.positions = SavedScriptPositions.Table.read(in, version >= 4);
			}
			header.campaignGame = version >= CAMPAIGN_GAME_FORMAT_VERSION ? in.readBoolean()
					: CampaignMaps.isCampaignMap(header.mapFile);
			if (version >= CUSTOM_CAMPAIGN_FORMAT_VERSION) {
				final String customCampaign = in.readUTF();
				header.customCampaign = customCampaign.isEmpty() ? null : customCampaign;
			}
			if (version >= PLAYER_SLOTS_FORMAT_VERSION) {
				final int slotCount = in.readInt();
				if ((slotCount < 0) || (slotCount > MAX_SAVED_PLAYER_SLOTS)) {
					throw new IOException("Damaged save: " + slotCount + " player slots");
				}
				for (int i = 0; i < slotCount; i++) {
					header.playerSlots.add(PlayerSlot.read(in));
				}
			}
			if (version >= AUTHORSHIP_FORMAT_VERSION) {
				// Who made the build; kept for people reading the file, loading never needs it.
				in.readUTF();
			}
			return header;
		}
	}

	private static final int MAX_SAVED_PLAYER_SLOTS = 256;

	/**
	 * One player's lobby setup. Names and enums are stored by name, so that a later reordering of the enums keeps old
	 * saves right.
	 */
	public static final class PlayerSlot {
		public final int index;
		public final String name;
		public final CPlayerSlotState slotState;
		public final CMapControl controller;
		/** Null for a player without an AI difficulty. */
		public final AIDifficulty aiDifficulty;
		public final int color;
		public final int team;
		public final int racePreferences;
		public final float handicap;

		PlayerSlot(final int index, final String name, final CPlayerSlotState slotState, final CMapControl controller,
				final AIDifficulty aiDifficulty, final int color, final int team, final int racePreferences,
				final float handicap) {
			this.index = index;
			this.name = name;
			this.slotState = slotState;
			this.controller = controller;
			this.aiDifficulty = aiDifficulty;
			this.color = color;
			this.team = team;
			this.racePreferences = racePreferences;
			this.handicap = handicap;
		}

		public static PlayerSlot of(final CBasePlayer player) {
			return new PlayerSlot(player.getId(), player.getName(), player.getSlotState(), player.getController(),
					player.getAIDifficulty(), player.getColor(), player.getTeam(),
					player.getRacePreferences().getBitFlags(), player.getHandicap());
		}

		/** Puts the setup on a player of the menu's map configuration, over what the map's own configuration gave. */
		public void applyTo(final CBasePlayer player) {
			player.setName(this.name);
			player.setSlotState(this.slotState);
			player.setController(this.controller);
			player.setAIDifficulty(this.aiDifficulty);
			player.setColor(this.color);
			player.setTeam(this.team);
			player.getRacePreferences().setBitFlags(this.racePreferences);
			player.setHandicap(this.handicap);
		}

		void write(final DataOutputStream out) throws IOException {
			out.writeInt(this.index);
			out.writeUTF(this.name);
			out.writeUTF(this.slotState.name());
			out.writeUTF(this.controller.name());
			out.writeUTF(this.aiDifficulty == null ? "" : this.aiDifficulty.name());
			out.writeInt(this.color);
			out.writeInt(this.team);
			out.writeInt(this.racePreferences);
			out.writeFloat(this.handicap);
		}

		static PlayerSlot read(final DataInputStream in) throws IOException {
			final int index = in.readInt();
			final String name = in.readUTF();
			final CPlayerSlotState slotState = enumNamed(CPlayerSlotState.values(), in.readUTF(),
					CPlayerSlotState.EMPTY);
			final CMapControl controller = enumNamed(CMapControl.values(), in.readUTF(), CMapControl.NONE);
			final String difficulty = in.readUTF();
			final AIDifficulty aiDifficulty = difficulty.isEmpty() ? null
					: enumNamed(AIDifficulty.values(), difficulty, AIDifficulty.NORMAL);
			final int color = in.readInt();
			final int team = in.readInt();
			final int racePreferences = in.readInt();
			return new PlayerSlot(index, name, slotState, controller, aiDifficulty, color, team, racePreferences,
					in.readFloat());
		}

		private static <E extends Enum<E>> E enumNamed(final E[] values, final String name, final E fallback) {
			for (final E value : values) {
				if (value.name().equals(name)) {
					return value;
				}
			}
			return fallback;
		}
	}

	public static final class AiEntry {
		public final int playerIndex;
		public final String scriptFile;
		public final String mainFunction;

		public AiEntry(final int playerIndex, final String scriptFile, final String mainFunction) {
			this.playerIndex = playerIndex;
			this.scriptFile = scriptFile;
			this.mainFunction = mainFunction;
		}
	}

	/** The environment of the map's Lua script, or null for a map of JASS. */
	static LuaEnvironment luaEnvironmentOf(final War3MapViewer viewer) {
		final Object environment = viewer.getScriptEnvironment();
		return environment instanceof Jass2.CommonEnvironment ? ((Jass2.CommonEnvironment) environment).getLuaEnvironment()
				: null;
	}

	/** What the graph starts from. */
	private static final class Root {
		private CSimulation simulation;
		private List<ScopeThreads> scopes;
		private List<JassAIEnvironment> aiEnvironments;
		private byte[] gameCaches;
		private SavedInterfaceState interfaceState;
		private boolean scriptPaused;
		private boolean playerPaused;
		private LuaEnvironment.Snapshot luaState;
		private List<SavedEffect> effects;
		private List<SavedLightning> lightnings;
		private List<SavedWeather> weathers;
		private List<SavedUbersplat> ubersplats;
		/**
		 * The frame event registrations: a registration is held by its trigger, and nothing else saved may hold that,
		 * as when a script kept the trigger in a local. Null in a save made before they were kept here.
		 */
		private List<Object> frameRegistrations;
	}

	/** The registrations of a loaded game; an older save has only those whose triggers something else held. */
	static List<Object> frameRegistrationsOf(final Object kept, final SavedObjectGraph.Reader reader) {
		return kept != null ? new ArrayList<Object>((List<?>) kept)
				: new ArrayList<Object>(reader.objectsOf(FrameNatives.Registration.class));
	}

	static final class ScopeThreads {
		private List<GlobalScopeAssignable> globals;
		private List<JassThread> threads;
		private List<JassThread> newThreads;
		private ArrayDeque<?> triggerQueue;
		private ArrayDeque<?> runningTriggerQueue;
		/** Kept here for the ones nothing else holds, as a filter only group scans use; see {@link #restoreHandleIds}. */
		private List<TriggerBooleanExpression> functionBoolExprs;
		/** Null in a save made before they were kept. */
		private Map<String, List<VariableEvent>> scriptVariableEvents;

		static ScopeThreads of(final GlobalScope scope) {
			final ScopeThreads state = new ScopeThreads();
			state.globals = scope.getIndexedGlobals();
			state.threads = scope.getThreads();
			state.newThreads = scope.getNewThreads();
			state.triggerQueue = scope.getTriggerQueue();
			state.runningTriggerQueue = scope.getRunningTriggerQueue();
			state.functionBoolExprs = new ArrayList<>(scope.getFunctionBoolExprs());
			state.scriptVariableEvents = scope.getScriptVariableEvents();
			return state;
		}

		void restore(final GlobalScope scope) {
			scope.restoreThreads(this.threads, this.newThreads, this.triggerQueue, this.runningTriggerQueue);
			if (this.scriptVariableEvents != null) {
				scope.restoreScriptVariableEvents(this.scriptVariableEvents);
			}
		}
	}

	public static Header readHeader(final FileHandle file) throws IOException {
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(file.read()))) {
			return Header.read(in);
		}
	}

	public enum Loadability {
		LOADABLE,
		/** Not a save of this engine, or cut short. */
		DAMAGED,
		/** A save this engine cannot read: another file format, a class it no longer has, or a field of another type. */
		OTHER_VERSION,
		/** Saved inside a script function that is no longer there or no longer the same. */
		OTHER_SCRIPTS
	}

	/** A load turned down before anything of the running game was changed. */
	public static final class LoadRefused extends IOException {
		private static final long serialVersionUID = 1L;
		public final Loadability reason;

		LoadRefused(final Loadability reason, final String message) {
			super(message);
			this.reason = reason;
		}
	}

	private static final Map<String, Loadability> FAILED_LOADS = new HashMap<>();
	private static Loadability unreportedFailure;

	/**
	 * A save another map's scripts turned down can only be known as such once loading started; the list then shows
	 * it as it is, and the menu tells why.
	 */
	public static void loadFailed(final FileHandle file, final IOException failure) {
		final Loadability reason = failure instanceof LoadRefused ? ((LoadRefused) failure).reason
				: Loadability.DAMAGED;
		FAILED_LOADS.put(failureKey(file), reason);
		unreportedFailure = reason;
	}

	/** Why loading this very file was turned down since the program started, or null. */
	public static Loadability failedLoad(final FileHandle file) {
		// A list of thousands of saves does not ask the disk for the time of each of them when none was turned down.
		return FAILED_LOADS.isEmpty() ? null : FAILED_LOADS.get(failureKey(file));
	}

	/** A map's own LoadGame turned down before leaving the game: the menu tells why, as for a player's load. */
	public static void scriptLoadRefused(final FileHandle file, final Loadability reason) {
		Log.error("Saved game " + file.name() + " cannot be loaded: " + reason);
		loadFailed(file, new LoadRefused(reason, reason.name()));
	}

	public static Loadability consumeLoadFailure() {
		final Loadability reason = unreportedFailure;
		unreportedFailure = null;
		return reason;
	}

	private static String failureKey(final FileHandle file) {
		return file.path() + "|" + file.lastModified();
	}

	/** Reads only the header and class table, so a list can ask without reading the whole save. */
	public static boolean isLoadable(final FileHandle file) {
		return loadability(file) == Loadability.LOADABLE;
	}

	public static Loadability loadability(final FileHandle file) {
		return loadability(file, null);
	}

	/**
	 * What reading a save's header and class table showed; it stays true for as long as the file is unchanged. The header
	 * itself is not kept: with the script positions of a big map it is close to a megabyte for every save in the folder.
	 */
	private static final class Checked {
		final Loadability reason;
		final String mapFile;
		final String customCampaign;
		String state;
		File file;

		Checked(final Loadability reason) {
			this(reason, null, null);
		}

		Checked(final Loadability reason, final String mapFile, final String customCampaign) {
			this.reason = reason;
			this.mapFile = mapFile;
			this.customCampaign = customCampaign;
		}
	}

	/** Each time the answers reach another multiple of this many, those of files that are gone are dropped. */
	private static final int CHECKED_SWEEP = 512;
	private static final Map<String, Checked> CHECKED = new HashMap<>();

	static void clearCheckedCache() {
		synchronized (CHECKED) {
			CHECKED.clear();
		}
	}

	/** A save as a list shows it: whether this engine can load it, and its header, null when it cannot be read. */
	public static final class Described {
		public final Loadability loadability;
		public final Header header;

		Described(final Loadability loadability, final Header header) {
			this.loadability = loadability;
			this.header = header;
		}
	}

	/**
	 * Checks a save as {@link #loadability(FileHandle)} does and gives its header with it, opening the file once; null
	 * for a file that is not there. Nothing is kept of it.
	 *
	 * @param length the size of the file
	 */
	public static Described describe(final FileHandle file, final long length) {
		final Header[] header = new Header[1];
		final Checked checked = checkFile(file, length, header);
		return (checked.reason == Loadability.DAMAGED) && (header[0] == null) && !file.exists() ? null
				: new Described(checked.reason, header[0]);
	}

	/** @param read takes the header as soon as it is read, also of a save that is then found damaged; may be null */
	private static Checked checkFile(final FileHandle file, final long length, final Header[] read) {
		final Header header;
		final byte[] tableBytes;
		try (BufferedInputStream opened = new BufferedInputStream(file.read())) {
			final DataInputStream in = new DataInputStream(opened);
			opened.mark(8);
			if (in.readInt() != MAGIC) {
				return new Checked(Loadability.DAMAGED);
			}
			final int version = in.readInt();
			if ((version < OLDEST_FORMAT_VERSION) || (version > FORMAT_VERSION)) {
				return new Checked(Loadability.OTHER_VERSION);
			}
			opened.reset();
			final CRC32 headerSum = new CRC32();
			header = Header.read(new DataInputStream(new CheckedInputStream(in, headerSum)));
			if (read != null) {
				read[0] = header;
			}
			tableBytes = readBlock(in, length);
			checkIntact(tableBytes);
			checkObjectsNotCut(in);
			if (header.formatVersion >= FRAMES_FORMAT_VERSION) {
				checkIntact(readBlock(in, length));
				checkHeader(in, headerSum);
			}
		}
		catch (final IOException | RuntimeException e) {
			return new Checked(Loadability.DAMAGED);
		}
		// Unpacked a piece at a time: a running game may have no room for the whole table.
		try (DataInputStream table = gunzip(tableBytes)) {
			SavedObjectGraph.checkClassesMatch(table, header.formatVersion);
		}
		catch (final IOException | RuntimeException e) {
			return new Checked(Loadability.OTHER_VERSION);
		}
		return new Checked(Loadability.LOADABLE, header.mapFile, header.customCampaign);
	}

	/** What {@link #checkFile} says, read again only after the file changed. */
	private static Checked checked(final FileHandle file) {
		// By path alone, so that a save written over another takes its place.
		final String cacheKey = file.path();
		final long length = file.length();
		final String state = file.lastModified() + "|" + length;
		Checked checked;
		synchronized (CHECKED) {
			checked = CHECKED.get(cacheKey);
		}
		if ((checked == null) || !state.equals(checked.state)) {
			checked = checkFile(file, length, null);
			checked.state = state;
			if (checked.reason != Loadability.DAMAGED) {
				synchronized (CHECKED) {
					checked.file = file.file();
					if ((CHECKED.put(cacheKey, checked) == null) && ((CHECKED.size() % CHECKED_SWEEP) == 0)) {
						CHECKED.values().removeIf(kept -> !kept.file.exists());
					}
				}
			}
		}
		return checked;
	}

	/**
	 * Checks the files of the saves on a thread of its own, so that a list opened later does not read them all at once.
	 */
	public static void checkAhead(final Supplier<List<FileHandle>> saves) {
		final Thread thread = new Thread(() -> {
			for (final FileHandle file : saves.get()) {
				checked(file);
			}
		}, "saved-game-check");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		thread.start();
	}

	/**
	 * For a save a running game is about to be left for, which cannot be taken back: the whole file is read, objects
	 * and all, where a list of saves goes by what {@link #loadability(FileHandle, War3MapViewer)} tells.
	 */
	public static Loadability wholeLoadability(final FileHandle file, final War3MapViewer running) {
		final Loadability state = loadability(file, running);
		if (state != Loadability.LOADABLE) {
			return state;
		}
		final Header header;
		final byte[] tableBytes;
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(file.read(), 1 << 16))) {
			header = Header.read(in);
			tableBytes = readBlock(in, file.length());
			checkIntact(readBlock(in, file.length()));
		}
		catch (final IOException | RuntimeException e) {
			Log.error("Saved game " + file.name() + " is damaged: " + e.getMessage());
			return Loadability.DAMAGED;
		}
		try (DataInputStream table = gunzip(tableBytes)) {
			SavedObjectGraph.checkObjectsKnown(table, header.formatVersion);
		}
		catch (final IOException | RuntimeException e) {
			Log.error("Saved game " + file.name() + " cannot be loaded: " + e.getMessage());
			return Loadability.OTHER_VERSION;
		}
		return Loadability.LOADABLE;
	}

	/**
	 * With a running game, a save of its map is also held against its scripts, as loading would. A save of another
	 * map can only be checked that far once loading started.
	 */
	public static Loadability loadability(final FileHandle file, final War3MapViewer running) {
		final Checked checked = checked(file);
		if (checked.reason != Loadability.LOADABLE) {
			return checked.reason;
		}
		final Loadability failed = failedLoad(file);
		if (failed != null) {
			return failed;
		}
		if ((running != null) && (running.simulation != null) && sameMap(checked.mapFile, running.getMapFileName())) {
			try {
				final String mismatch = scriptsMismatch(readHeader(file), running);
				if (mismatch != null) {
					Log.error("Saved game " + file.name() + " cannot be loaded: " + mismatch);
					return Loadability.OTHER_SCRIPTS;
				}
			}
			catch (final IOException | RuntimeException e) {
				Log.error(e);
				return Loadability.DAMAGED;
			}
		}
		return Loadability.LOADABLE;
	}

	/** What keeps the map of a save this engine can load from being played: it or its custom campaign may be gone. */
	public static MapIssue mapIssue(final FileHandle file, final SavedMaps maps) {
		final Checked checked = checked(file);
		return maps.issue(checked.customCampaign, checked.mapFile);
	}

	private static boolean sameMap(final String saved, final String running) {
		return (saved != null) && (running != null)
				&& saved.replace('/', '\\').equalsIgnoreCase(running.replace('/', '\\'));
	}

	private static boolean sameScripts(final List<AiEntry> a, final List<AiEntry> b) {
		if (a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			if ((a.get(i).playerIndex != b.get(i).playerIndex) || !a.get(i).scriptFile.equals(b.get(i).scriptFile)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The running game's programs stand in for the ones loading would build; what they cannot tell (scripts loaded
	 * during the game, AI the running game does not have) is passed over.
	 */
	private static String scriptsMismatch(final Header header, final War3MapViewer running) {
		final CSimulation simulation = running.simulation;
		final GlobalScope mapScope = simulation.getGlobalScope();
		final boolean sameLoadedScripts = sameScripts(header.loadedScripts, running.getLoadedScripts());
		if (header.positions == null) {
			if (sameLoadedScripts && !header.scopeSizes.isEmpty()
					&& (header.scopeSizes.get(0) != mapScope.getInstructions().size())) {
				return "Saved with other scripts or game data (" + header.scopeSizes.get(0) + " instructions, now "
						+ mapScope.getInstructions().size() + ")";
			}
			return null;
		}
		final List<SavedScriptPositions.Program> programs = new ArrayList<>();
		programs.add(new SavedScriptPositions.Program(mapScope));
		for (final AiEntry entry : header.aiScripts) {
			programs.add(runningAiProgram(simulation, entry));
		}
		return SavedScriptPositions.mismatch(header.positions, programs, !sameLoadedScripts);
	}

	private static SavedScriptPositions.Program runningAiProgram(final CSimulation simulation, final AiEntry entry) {
		JassAIEnvironment match = null;
		for (int i = 0; i < simulation.getGameData().getMaxPlayers(); i++) {
			final JassAIEnvironment ai = simulation.getPlayer(i).getAiScript();
			if ((ai != null) && entry.scriptFile.equals(ai.getScriptFile())) {
				if ((match == null) || (i == entry.playerIndex)) {
					match = ai;
				}
			}
		}
		return match == null ? null : new SavedScriptPositions.Program(match.getGlobalScope());
	}

	private static List<GlobalScope> scopesOf(final CSimulation simulation, final List<JassAIEnvironment> aiEnvironments) {
		final List<GlobalScope> scopes = new ArrayList<>();
		scopes.add(simulation.getGlobalScope());
		for (final JassAIEnvironment environment : aiEnvironments) {
			scopes.add(environment.getGlobalScope());
		}
		return scopes;
	}

	public static boolean save(final War3MapViewer viewer, final FileHandle file) {
		final CSimulation simulation = viewer.simulation;
		final CheckpointSaves checkpoints = viewer.scriptUiState.getCheckpointSaves();
		final List<JassAIEnvironment> aiEnvironments = new ArrayList<>();
		final Header header = new Header();
		header.mapFile = viewer.getMapFileName();
		header.localPlayerIndex = viewer.getLocalPlayerIndex();
		header.gameTime = simulation.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME;
		header.gameSeed = viewer.getGameSeed();
		header.campaign = viewer.getCampaign();
		header.reforgedCampaignMaps = viewer.isReforgedCampaignMaps();
		header.campaignGame = viewer.isCampaignGame();
		final War3Campaign customCampaign = War3Campaign.playing();
		header.customCampaign = (customCampaign != null) && (viewer.getCampaign() == CampaignCatalog.CUSTOM_CAMPAIGN)
				? customCampaign.getFile().getAbsolutePath()
				: null;
		header.difficulty = viewer.getMapConfig() == null ? null : viewer.getMapConfig().getGameDifficulty();
		for (int i = 0; i < simulation.getGameData().getMaxPlayers(); i++) {
			header.playerSlots.add(PlayerSlot.of(simulation.getPlayer(i)));
		}
		for (int i = 0; i < simulation.getGameData().getMaxPlayers(); i++) {
			final CPlayer player = simulation.getPlayer(i);
			final JassAIEnvironment aiScript = player.getAiScript();
			if (aiScript != null) {
				aiEnvironments.add(aiScript);
				header.aiScripts.add(new AiEntry(i, aiScript.getScriptFile(), aiScript.getMainFunction()));
			}
		}
		header.loadedScripts.addAll(viewer.getLoadedScripts());
		header.createdDestructables.addAll(viewer.getCreatedDestructables());
		final List<GlobalScope> scopes = scopesOf(simulation, aiEnvironments);
		for (final GlobalScope scope : scopes) {
			header.scopeSizes.add(scope.getInstructions().size());
		}
		final SavedGameRules rules = new SavedGameRules(viewer, scopes, aiEnvironments);
		rules.nameDestructables(simulation.getDestructables());
		try {
			final Root root = new Root();
			root.simulation = simulation;
			root.aiEnvironments = aiEnvironments;
			root.scopes = new ArrayList<>();
			for (final GlobalScope scope : scopes) {
				root.scopes.add(ScopeThreads.of(scope));
			}
			final LuaEnvironment luaEnvironment = luaEnvironmentOf(viewer);
			root.luaState = luaEnvironment == null ? null : luaEnvironment.capture();
			root.gameCaches = bytesOf(CGameCache::writeAll);
			root.interfaceState = viewer.captureInterfaceState();
			root.frameRegistrations = viewer.scriptUiState.captureFrameRegistrations();
			root.scriptPaused = viewer.isGamePaused(War3MapViewer.PauseSource.SCRIPT);
			root.playerPaused = viewer.isGamePaused(War3MapViewer.PauseSource.PLAYER);
			root.effects = new ArrayList<>();
			for (final RenderEffect effect : viewer.projectiles) {
				if ((effect instanceof RenderSpellEffect) && ((RenderSpellEffect) effect).isLasting()) {
					root.effects.add(SavedEffect.of((RenderSpellEffect) effect));
				}
			}
			root.lightnings = new ArrayList<>();
			for (final RenderLightningEffect lightning : viewer.getLightnings()) {
				if (!lightning.isRemoved()) {
					root.lightnings.add(SavedLightning.of(lightning));
				}
			}
			root.weathers = new ArrayList<>();
			for (final RenderWeatherEffect weather : viewer.getWeatherEffects()) {
				if (!weather.isRemoved()) {
					root.weathers.add(SavedWeather.of(weather));
				}
			}
			root.ubersplats = new ArrayList<>();
			for (final RenderUbersplat splat : viewer.getScriptUbersplats()) {
				if (!splat.isGone()) {
					root.ubersplats.add(SavedUbersplat.of(splat));
				}
			}

			final byte[] frames = viewer.scriptUiState.getFrameSaver() == null ? null
					: viewer.scriptUiState.getFrameSaver().capture();
			// Only taking the state apart has to happen between two steps; the rest is left to the save writer.
			// The bodies are most of the save and are compressed as they are written, by a thread beside this one:
			// kept whole until the background write they were a second copy of the state, tens of megabytes at once.
			final SavedObjectGraph.Bytes bodyBytes = new SavedObjectGraph.Bytes(1 << 20);
			final SavedObjectGraph.GzipPipe bodyPipe = new SavedObjectGraph.GzipPipe();
			final SavedObjectGraph.Writer writer;
			boolean bodiesWritten = false;
			simulation.beginSave();
			simulation.getHandleIdAllocator().beginSave();
			try {
				for (final JassAIEnvironment ai : aiEnvironments) {
					ai.getController().beginSave();
				}
				bodyBytes.streamTo(bodyPipe);
				try (SavedObjectGraph.BytesData bodies = new SavedObjectGraph.BytesData(bodyBytes)) {
					writer = new SavedObjectGraph.Writer(rules, bodies);
					writer.writeRoot(root);
				}
				bodyBytes.finishStream();
				bodiesWritten = true;
			}
			finally {
				simulation.endSave();
				simulation.getHandleIdAllocator().endSave();
				for (final JassAIEnvironment ai : aiEnvironments) {
					ai.getController().endSave();
				}
				if (!bodiesWritten) {
					bodyPipe.abort();
				}
			}
			header.positions = rules.getPositions();
			header.positions.recordGlobals(scopes);
			final SavedObjectGraph.Bytes table = writer.finishTableBytes();
			final int tableSize = table.size();
			final int bodySize = bodyBytes.size();
			final ByteArrayOutputStream headerBytes = new ByteArrayOutputStream(1 << 16);
			try (DataOutputStream out = new DataOutputStream(headerBytes)) {
				header.write(out);
			}
			writeFile(file, headerBytes.toByteArray(), table::writeToAndRelease,
					out -> bodyPipe.finish().writeToAndRelease(out), frames == null ? new byte[0] : frames, checkpoints);
			final StringBuilder report = new StringBuilder("Saved game ").append(file.name()).append(": ")
					.append(writer.objectCount()).append(" objects, ")
					.append(bodySize + tableSize).append(" bytes before compression, ")
					.append(root.effects.size()).append(" effects, ").append(root.lightnings.size()).append(" lightnings");
			for (final Map.Entry<String, Integer> dropped : rules.getDroppedReport().entrySet()) {
				report.append("\n  left out ").append(dropped.getKey()).append(" x").append(dropped.getValue());
			}
			Log.warn(report);
			return true;
		}
		catch (final Exception exc) {
			Log.error(exc);
			checkpoints.finished(file, false);
			return false;
		}
	}

	/** Writes the parts of a save beside the game and tells the checkpoint saves how that ended. */
	static void writeFile(final FileHandle file, final byte[] header, final Content table, final Content packedBodies,
			final byte[] frames, final CheckpointSaves checkpoints) {
		// The lengths come before the data they count, so they are filled in once the data is written.
		final long[] lengthAt = new long[3];
		final int[] length = new int[3];
		CSaveStorage.writeInBackground(file, out -> {
			out.write(header);
			lengthAt[0] = out.size();
			out.writeInt(0);
			length[0] = gzip(table, out);
			lengthAt[1] = out.size();
			out.writeInt(0);
			packedBodies.writeTo(out);
			length[1] = (int) (out.size() - lengthAt[1]) - 4;
			lengthAt[2] = out.size();
			out.writeInt(0);
			length[2] = gzip(bytes -> bytes.write(frames), out);
			final CRC32 headerSum = new CRC32();
			headerSum.update(header);
			out.writeInt((int) headerSum.getValue());
		}, patched -> {
			for (int i = 0; i < 3; i++) {
				patched.seek(lengthAt[i]);
				patched.writeInt(length[i]);
			}
		}, written -> checkpoints.finished(file, written));
	}

	interface Content {
		void writeTo(OutputStream out) throws IOException;
	}

	/** Compressed straight into the file; returns the compressed length. */
	private static int gzip(final Content content, final DataOutputStream target) throws IOException {
		final int before = target.size();
		final OutputStream open = new FilterOutputStream(target) {
			@Override
			public void write(final byte[] b, final int off, final int len) throws IOException {
				this.out.write(b, off, len);
			}

			@Override
			public void close() throws IOException {
				flush();
			}
		};
		try (GZIPOutputStream out = new GZIPOutputStream(open, 1 << 16)) {
			content.writeTo(out);
		}
		return target.size() - before;
	}

	/**
	 * The gzip trailer holds the length of the content, so the result is read into an array of its exact size; going
	 * through a growing buffer held two to three copies of a table that runs to megabytes at once.
	 */
	static byte[] gunzipFully(final byte[] compressed) throws IOException {
		try (DataInputStream in = gunzip(compressed)) {
			final int n = compressed.length;
			final long size = unpackedSize(compressed);
			// Deflate cannot pack more than about 1000 to 1, so a trailer saying more is damaged.
			if ((size >= 0) && (size < Integer.MAX_VALUE - 8) && (size <= (n * 1100L) + 1024)) {
				final byte[] result = new byte[(int) size];
				in.readFully(result);
				if (in.read() == -1) {
					return result;
				}
			}
			throw new IOException("Damaged save: content length differs from its trailer");
		}
	}

	/** What the end of gzip data says of its content, -1 for data too short to say it. */
	private static long unpackedSize(final byte[] compressed) {
		final int n = compressed.length;
		return (n < 4) ? -1
				: ((compressed[n - 4] & 0xFFL) | ((compressed[n - 3] & 0xFFL) << 8) | ((compressed[n - 2] & 0xFFL) << 16)
						| ((compressed[n - 1] & 0xFFL) << 24));
	}

	/**
	 * Replaces the state of a map just started, whose main function has not run, with the saved one.
	 *
	 * @param aiStarter sets up the AI script of a player, without running it
	 */
	public static void load(final War3MapViewer viewer, final FileHandle file, final AiScriptStarter aiStarter)
			throws IOException {
		final Loading loading = new Loading(viewer, file, aiStarter);
		while (!loading.next()) {
		}
	}

	/**
	 * {@link #load} in slices, so that a loading screen can draw between them: reading and checking the file, the
	 * AI scripts and the checks that can still refuse the save, the objects' read, the scripts' and game's
	 * restore, and what is shown again. Every slice does what the one call did at that point, in the same order.
	 */
	public static final class Loading {
		private static final int SLICE_READ_FILE = 0;
		private static final int SLICE_START_SCRIPTS = 1;
		private static final int SLICE_CHECK_SCRIPTS = 2;
		private static final int SLICE_BEGIN_OBJECTS = 3;
		private static final int SLICE_READ_OBJECTS = 4;
		private static final int SLICE_FINISH_OBJECTS = 5;
		private static final int SLICE_RESTORE = 6;
		private static final int SLICE_SHOW = 7;
		/** What the read of the objects takes of a frame, before the next one is let in. */
		private static final long READ_SLICE_NANOS = 8_000_000L;
		/** The unpacked objects are held when they are not more than this part of the free memory. */
		private static final int UNPACKED_SHARE = 16;
		private final War3MapViewer viewer;
		private final FileHandle file;
		private final AiScriptStarter aiStarter;
		private int slice;
		private Header header;
		/** The packed objects, or null when there was room to unpack them while the file was checked. */
		private byte[] bodyBytes;
		private byte[] unpackedBodies;
		private long bodySize;
		private SavedObjectGraph.Table table;
		private byte[] frames;
		private List<JassAIEnvironment> aiEnvironments;
		private Map<Integer, CDestructable> placedDestructables;
		/** Those the loaded game may not have, whose peers go then. */
		private List<CDestructable> preparedDestructables;
		private List<GlobalScope> loadedScopes;
		private List<SavedScriptPositions.Program> programs;
		private SavedScriptPositions.Mapping mapping;
		private Root root;
		private InputStream bodies;
		private SavedObjectGraph.Reader reader;
		private List<LuaContinuation> luaContinuations = Collections.emptyList();
		private List<Object> frameRegistrations = Collections.emptyList();
		private List<CSound> sounds = Collections.emptyList();
		private List<SimSound> restoredSounds = Collections.emptyList();

		public Loading(final War3MapViewer viewer, final FileHandle file, final AiScriptStarter aiStarter) {
			this.viewer = viewer;
			this.file = file;
			this.aiStarter = aiStarter;
		}

		/** @return whether the save is loaded */
		public boolean next() throws IOException {
			switch (this.slice) {
			case SLICE_READ_FILE:
				readFile();
				break;
			case SLICE_START_SCRIPTS:
				startScripts();
				break;
			case SLICE_CHECK_SCRIPTS:
				checkScripts();
				break;
			case SLICE_BEGIN_OBJECTS:
				beginObjects();
				break;
			case SLICE_READ_OBJECTS:
				if (!readObjects()) {
					return false;
				}
				break;
			case SLICE_FINISH_OBJECTS:
				finishObjects();
				break;
			case SLICE_RESTORE:
				restoreScriptsAndGame();
				break;
			default:
				showAgain();
				break;
			}
			return ++this.slice > SLICE_SHOW;
		}

		private void readFile() throws IOException {
			try (DataInputStream in = new DataInputStream(new BufferedInputStream(this.file.read(), 1 << 16))) {
				final CRC32 headerSum = new CRC32();
				this.header = Header.read(new DataInputStream(new CheckedInputStream(in, headerSum)));
				final long fileLength = this.file.length();
				final byte[] tableBytes = readBlock(in, fileLength);
				this.bodyBytes = readBlock(in, fileLength);
				this.bodySize = unpackedSize(this.bodyBytes);
				// Checking them is unpacking them, which is done once where a second copy is no matter.
				final Runtime memory = Runtime.getRuntime();
				final long free = memory.maxMemory() - (memory.totalMemory() - memory.freeMemory());
				if ((this.bodySize * UNPACKED_SHARE) <= free) {
					this.unpackedBodies = gunzipFully(this.bodyBytes);
					this.bodyBytes = null;
				}
				else {
					checkIntact(this.bodyBytes);
				}
				if (this.header.formatVersion >= FRAMES_FORMAT_VERSION) {
					final byte[] frameBytes = readBlock(in, fileLength);
					checkIntact(frameBytes);
					this.frames = gunzipFully(frameBytes);
					checkHeader(in, headerSum);
				}
				// First, as unpacking takes the length from the end of the data.
				checkIntact(tableBytes);
				final byte[] table = gunzipFully(tableBytes);
				// A save from another engine build must be refused here, while the map can still start normally.
				try {
					this.table = new SavedObjectGraph.Table(table, this.header.formatVersion);
					this.table.checkClassesMatch();
				}
				catch (final IOException e) {
					throw new LoadRefused(Loadability.OTHER_VERSION, e.getMessage());
				}
			}
			catch (final RuntimeException e) {
				throw new IOException("Damaged save", e);
			}
		}

		private void startScripts() throws IOException {
			for (final AiEntry entry : this.header.loadedScripts) {
				this.aiStarter.start(entry);
			}
			final CSimulation simulation = this.viewer.simulation;
			this.aiEnvironments = new ArrayList<>();
			for (final AiEntry entry : this.header.aiScripts) {
				final JassAIEnvironment ai = (entry.playerIndex >= 0)
						&& (entry.playerIndex < simulation.getGameData().getMaxPlayers())
								? simulation.getPlayer(entry.playerIndex).getAiScript()
								: null;
				if (ai == null) {
					throw new LoadRefused(Loadability.OTHER_SCRIPTS,
							"The AI script " + entry.scriptFile + " of player " + entry.playerIndex + " did not start");
				}
				this.aiEnvironments.add(ai);
			}
		}

		private void checkScripts() throws IOException {
			final CSimulation simulation = this.viewer.simulation;
			this.placedDestructables = new HashMap<>();
			int legacyHandleId = HandleIdAllocator.LEGACY_FIRST_ID;
			for (final CDestructable destructable : simulation.getDestructables()) {
				// Before format 6 one counter numbered everything, and the map's destructables came first.
				this.placedDestructables.put(
						this.header.formatVersion < 6 ? legacyHandleId++ : destructable.getHandleId(), destructable);
			}
			for (final War3MapViewer.CreatedDestructable created : this.header.createdDestructables) {
				this.placedDestructables.put(created.savedHandleId, this.viewer.createDestructableForSavedGame(created));
			}
			// An older save names a removed one beside the later one that got its id: both were made here.
			this.preparedDestructables = new ArrayList<>(simulation.getDestructables());
			this.loadedScopes = scopesOf(simulation, this.aiEnvironments);
			this.programs = new ArrayList<>();
			for (final GlobalScope scope : this.loadedScopes) {
				this.programs.add(new SavedScriptPositions.Program(scope));
			}
			if (this.header.positions != null) {
				final String mismatch = SavedScriptPositions.mismatch(this.header.positions, this.programs, false);
				if (mismatch != null) {
					throw new LoadRefused(Loadability.OTHER_SCRIPTS, mismatch);
				}
				this.mapping = new SavedScriptPositions.Mapping(this.header.positions, this.programs);
			}
			else {
				this.mapping = null;
				for (int i = 0; i < this.loadedScopes.size(); i++) {
					if ((i >= this.header.scopeSizes.size())
							|| (this.loadedScopes.get(i).getInstructions().size() != this.header.scopeSizes.get(i))) {
						throw new LoadRefused(Loadability.OTHER_SCRIPTS, "Saved with other scripts or game data");
					}
				}
			}
		}

		private void beginObjects() {
			// From here on the map's own state is gone, so everything that can refuse the save comes before this.
			this.viewer.clearRenderPeersForSavedGame();
			this.viewer.setGameSeedForSavedGame(this.header.gameSeed);
			final SavedGameRules rules = new SavedGameRules(this.viewer, this.loadedScopes, this.aiEnvironments);
			for (final Map.Entry<Integer, CDestructable> destructable : this.placedDestructables.entrySet()) {
				rules.nameDestructable(destructable.getValue(), destructable.getKey());
			}
			try {
				if ((this.frames != null) && (this.frames.length > 0)) {
					this.viewer.scriptUiState.getFrameSaver().restore(this.frames);
				}
				this.frames = null;
				this.bodies = this.unpackedBodies != null ? new ByteArrayInputStream(this.unpackedBodies)
						: gunzip(this.bodyBytes);
				this.unpackedBodies = null;
				this.reader = SavedObjectGraph.Reader.incremental(rules, this.table, this.bodies, this.bodySize);
			}
			catch (final IOException e) {
				throw new IllegalStateException("Could not read the saved game " + this.file.name(), e);
			}
		}

		/** @return whether every object is read */
		private boolean readObjects() {
			try {
				return this.reader.advance(READ_SLICE_NANOS);
			}
			catch (final IOException e) {
				// The simulation is read in place, so past this point starting the map normally is no longer
				// possible.
				throw new IllegalStateException("Could not read the saved game " + this.file.name(), e);
			}
		}

		private void finishObjects() {
			try (InputStream bodies = this.bodies) {
				this.root = (Root) this.reader.root();
				for (final JassAIEnvironment ai : this.aiEnvironments) {
					ai.getController().finishLoad();
				}
				restoreConstants(this.reader, this.viewer);
				restoreHandleIds(this.reader, this.viewer.simulation, this.header.formatVersion);
				this.viewer.simulation.renewSightHeights();
				this.viewer.simulation.keepLoadedSettingsIn(this.viewer.getMapConfig());
				this.viewer.simulation.giveSightBonusesEffect(this.reader.objectsOf(CUnit.class));
				this.sounds = this.reader.objectsOf(CSound.class);
				this.restoredSounds = this.reader.objectsOf(SimSound.class);
				this.luaContinuations = this.reader.objectsOf(LuaContinuation.class);
				this.frameRegistrations = frameRegistrationsOf(this.root.frameRegistrations, this.reader);
				if (this.mapping != null) {
					this.mapping.apply(this.reader.objectsOf(JassThread.class),
							this.reader.objectsOf(CodeJassValue.class), this.programs, this.header.scopeSizes);
				}
			}
			catch (final IOException e) {
				throw new IllegalStateException("Could not read the saved game " + this.file.name(), e);
			}
			this.reader = null;
			this.bodies = null;
			this.bodyBytes = null;
			this.table = null;
		}

		private void restoreScriptsAndGame() throws IOException {
			final CSimulation simulation = this.viewer.simulation;
			final List<GlobalScope> scopes = scopesOf(simulation, this.aiEnvironments);
			for (int i = 0; i < scopes.size(); i++) {
				this.root.scopes.get(i).restore(scopes.get(i));
			}
			for (int i = 0; i < this.aiEnvironments.size(); i++) {
				simulation.getPlayer(this.header.aiScripts.get(i).playerIndex)
						.setAiScript(this.aiEnvironments.get(i));
			}
			final LuaEnvironment luaEnvironment = luaEnvironmentOf(this.viewer);
			if ((luaEnvironment != null) && (this.root.luaState != null)) {
				luaEnvironment.restore(this.root.luaState, this.luaContinuations);
			}
			try (DataInputStream caches = new DataInputStream(new ByteArrayInputStream(this.root.gameCaches))) {
				CGameCache.restoreAll(caches);
			}
			this.viewer.scriptUiState.restoreFrameRegistrations(this.frameRegistrations);
			this.frameRegistrations = Collections.emptyList();
			this.viewer.finishLoadingSavedGame(this.preparedDestructables);
			this.viewer.restoreSoundVoices(this.restoredSounds);
			this.restoredSounds = Collections.emptyList();
		}

		private void showAgain() {
			final CSimulation simulation = this.viewer.simulation;
			for (final SavedEffect effect : this.root.effects) {
				effect.show(this.viewer);
			}
			for (final SavedLightning lightning : this.root.lightnings) {
				lightning.show(this.viewer);
			}
			showWeathers(this.viewer, this.root.weathers);
			for (final SavedUbersplat splat : this.root.ubersplats) {
				splat.show(this.viewer);
			}
			for (final CImage image : simulation.getScriptImages()) {
				this.viewer.updateImage(image, image.copy());
			}
			for (final TextTag textTag : simulation.getScriptTextTags()) {
				if (textTag instanceof SavedTextTag) {
					((SavedTextTag) textTag).show(simulation);
				}
			}
			for (final CTrackable trackable : simulation.getTrackables()) {
				this.viewer.showTrackable(trackable);
			}
			// A save from before the simulation knew the ground type of blight has none; the map's terrain tables name it.
			if (simulation.getTerrainData().getBlightGroundTile() == 0) {
				simulation.getTerrainData().setBlightGroundTile(this.viewer.terrain.getBlightGroundTile());
			}
			simulation.getTerrainDeformations().restore(simulation);
			simulation.getTerrainTypeChanges().restore(simulation);
			this.viewer.setGamePaused(War3MapViewer.PauseSource.SCRIPT, this.root.scriptPaused);
			this.viewer.setGamePaused(War3MapViewer.PauseSource.PLAYER, this.root.playerPaused);
			this.viewer.restoreInterfaceState(this.root.interfaceState);
			for (final CSound sound : this.sounds) {
				sound.resumeAfterLoad(simulation.getGameTurnTick());
			}
			this.sounds = Collections.emptyList();
			announceLoad(this.viewer, this.file);
		}
	}

	/** The map's own weather, made as every map starts, is one of the saved ones; a script may have changed it since. */
	static void showWeathers(final War3MapViewer viewer, final List<SavedWeather> weathers) {
		for (final RenderWeatherEffect weather : new ArrayList<>(viewer.getWeatherEffects())) {
			weather.remove();
		}
		for (final SavedWeather weather : weathers) {
			weather.show(viewer);
		}
	}

	/**
	 * Tells the map's scripts and the profile's record of a load. The same game going on after the graphics were lost is
	 * none to them: zone maps would drop their zone saves for those of a player's save that was never made.
	 */
	static void announceLoad(final War3MapViewer viewer, final FileHandle file) {
		if (CSaveStorage.isContinuation(file)) {
			return;
		}
		if (!viewer.isSavedGameLoadedByScript()) {
			viewer.simulation.markSaveLoaded();
		}
		viewer.simulation.setSaveBasicFilename(file.nameWithoutExtension());
		// A zone transition saves in the step that removed the summoned units and the heroes it carries over; arrival
		// scripts count units to decide what to summon again, so those must be gone first.
		viewer.simulation.finishRemovals();
		// Zone maps restore their saves from the player's own save folder only on a player's load; a load by the map's
		// LoadGame (zone travel) is told apart by this flag.
		viewer.getMapConfig().setMapFlag(CMapFlag.MAP_RELOADED, viewer.isSavedGameLoadedByScript());
		viewer.simulation.fireGameEvent(JassGameEventsWar3.EVENT_GAME_LOADED);
	}

	/** Races and enum values the engine has no constant for exist once per game, because scripts compare identity. */
	static void restoreConstants(final SavedObjectGraph.Reader reader, final War3MapViewer viewer) {
		// The simulation holds a loaded copy of the race table as well.
		final CRaceManager races = viewer.getGameData().getRaceManager();
		final CSimulation simulation = viewer.simulation;
		for (final HandleJassValue handle : reader.objectsOf(HandleJassValue.class)) {
			final Object value = handle.getJavaValue();
			Object original = null;
			if (value instanceof CRace) {
				original = races.getRace(((CRace) value).getId());
			}
			else if (value instanceof CRacePreference) {
				original = races.getRacePreference(((CRacePreference) value).getBitMaskValue());
			}
			else if (value instanceof UnknownEnumHandle) {
				original = handle.getType().getUnknownEnumValue(((UnknownEnumHandle) value).getHandleId()).getJavaValue();
			}
			else if (value instanceof ConvertedConstant) {
				original = handle.getType().getConvertedConstant(((ConvertedConstant) value).getValue()).getJavaValue();
			}
			if (original != null) {
				handle.replaceCopy(original);
			}
		}
		for (int i = 0; i < simulation.getGameData().getMaxPlayers(); i++) {
			final CPlayer player = simulation.getPlayer(i);
			final CRace race = player.getRace() == null ? null : races.getRace(player.getRace().getId());
			if (race != null) {
				player.replaceCopiedRace(race);
			}
		}
		restoreBuffIds(reader, simulation);
		// Scripts, timers and buffs may still hold them, and nothing shows them that would give them a listener.
		for (final CUnit unit : reader.objectsOf(CUnit.class)) {
			unit.forgetUnsavedStateListeners();
			if (unit.isRemovedFromGame()) {
				unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			}
		}
	}

	/**
	 * A buff renews one that is there when both have the very same id object of the ability data. The saved buffs and
	 * abilities have copies of those, and one of an ability the unit got later would stand beside them.
	 */
	private static void restoreBuffIds(final SavedObjectGraph.Reader reader, final CSimulation simulation) {
		final Map<War3ID, War3ID> originals = new IdentityHashMap<>();
		final List<AbilityBuilderAbility> abilities = reader.objectsOf(AbilityBuilderAbility.class);
		for (final AbilityBuilderAbility ability : abilities) {
			final CAbilityType<?> type = simulation.getAbilityData().getAbilityType(ability.getAlias());
			if (type instanceof CAbilityTypeAbilityBuilder) {
				((CAbilityTypeAbilityBuilder) type).replaceCopiedIds(ability, originals);
			}
		}
		// A spell can pick its buff when it is learned and keep the id for later.
		for (final AbilityBuilderAbility ability : abilities) {
			ability.getLocalStore().replaceAll((key, value) -> value instanceof War3ID
					? originals.getOrDefault(value, (War3ID) value)
					: value);
		}
		for (final ABBuff buff : reader.objectsOf(ABBuff.class)) {
			buff.replaceCopiedAlias(originals);
		}
	}

	/**
	 * Handles from a save made before they had ids get them now, in the order the save holds them; Condition and
	 * Filter find their saved handles again. In a newer save an id of 0 is a handle the script never saw, which gets
	 * its id only when asked, as it would have in the saved game.
	 */
	static void restoreHandleIds(final SavedObjectGraph.Reader reader, final CSimulation simulation,
			final int formatVersion) {
		final HandleIdAllocator handleIds = simulation.getHandleIdAllocator();
		for (final CAllocatedHandle handle : reader.objectsOf(CAllocatedHandle.class)) {
			if ((formatVersion < 6) && (handle.getHandleId() == 0)) {
				handle.setHandleId(handle instanceof SavedLightning ? handleIds.createLightningId()
						: handleIds.createHandleId());
			}
		}
		for (final BoolExprCondition condition : reader.objectsOf(BoolExprCondition.class)) {
			final GlobalScope scope = condition.getScope();
			final CodeJassValue function = condition.getFunction();
			if ((scope != null) && (function != null)
					&& (scope.getFunctionBoolExpr(function.getBoolExprKey()) == null)) {
				scope.putFunctionBoolExpr(function.getBoolExprKey(), condition);
			}
		}
	}

	/** Loads a script again without running it: for a player's AI, or for the map's own program at index -1. */
	public interface AiScriptStarter {
		void start(AiEntry entry);
	}

	/**
	 * A length that a cut or damaged file gives wrongly must not become an allocation: no block is longer than the file
	 * it is in.
	 */
	static byte[] readBlock(final DataInputStream in, final long fileLength) throws IOException {
		final int length = in.readInt();
		if ((length < 0) || (length > fileLength)) {
			throw new IOException("Damaged save: a block of " + length + " bytes in a file of " + fileLength);
		}
		final byte[] block = new byte[length];
		in.readFully(block);
		return block;
	}

	/**
	 * Goes to the end of the packed objects without reading them, which are most of a save: a save cut short while it
	 * was copied ends before them, or has zeros where the packed data ends with its own size.
	 */
	private static void checkObjectsNotCut(final DataInputStream in) throws IOException {
		final int length = in.readInt();
		if (length < 4) {
			throw new IOException("Damaged save: " + length + " bytes of objects");
		}
		int left = length - 4;
		while (left > 0) {
			final int skipped = in.skipBytes(left);
			if (skipped <= 0) {
				throw new EOFException("Damaged save: its objects are cut short");
			}
			left -= skipped;
		}
		if (in.readInt() == 0) {
			throw new IOException("Damaged save: its objects are cut short");
		}
	}

	/** The packed parts have checksums of their own; a changed header could start another map or another player's game. */
	private static void checkHeader(final DataInputStream in, final CRC32 headerSum) throws IOException {
		if (in.readInt() != (int) headerSum.getValue()) {
			throw new IOException("Damaged save: its header was changed");
		}
	}

	private static void checkIntact(final byte[] compressed) throws IOException {
		try (DataInputStream in = gunzip(compressed)) {
			final byte[] buffer = new byte[1 << 16];
			while (in.read(buffer) != -1) {
				// Reading to the end makes the gzip stream compare its checksum.
			}
		}
	}

	private static byte[] bytesOf(final CSaveStorage.Writer writer) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			writer.write(out);
		}
		return bytes.toByteArray();
	}

	static DataInputStream gunzip(final byte[] compressed) throws IOException {
		return new DataInputStream(
				new BufferedInputStream(new GZIPInputStream(new ByteArrayInputStream(compressed), 1 << 16), 1 << 16));
	}
}
