package com.etheller.warsmash.parsers.jass;

import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.interpreter.ast.debug.JassException;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassLog;
import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.util.CompiledScripts;
import com.etheller.interpreter.ast.util.JassParseCache;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.MapIssueException;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameSkin;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.CForce;
import com.etheller.warsmash.parsers.jass.triggers.CRect;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.parsers.lua.LuaMapScript;
import com.etheller.warsmash.parsers.lua.LuaNativeReport;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameStartTime;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CGameType;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import net.warsmash.parsers.jass.SmashJassParser;

import static com.etheller.warsmash.parsers.jass.CommonNatives.enumValue;
import static com.etheller.warsmash.parsers.jass.CommonNatives.nullable;

public class Jass2 {
	public static CommonEnvironment loadCommon(final DataSource dataSource, final Viewport uiViewport,
			final Scene uiScene, final War3MapViewer war3MapViewer, final WarsmashUI meleeUI, final String... files) {
		final CommonLoad load = new CommonLoad(dataSource, uiViewport, uiScene, war3MapViewer, meleeUI, files);
		while (!load.next()) {
		}
		return load.getEnvironment();
	}

	/**
	 * {@link #loadCommon} in slices: the natives, each script file, the initializers and each AI script's parse are
	 * a slice of their own, in the order the one call ran them, so a loading screen can draw between them.
	 */
	public static final class CommonLoad {
		private final DataSource dataSource;
		private final Viewport uiViewport;
		private final Scene uiScene;
		private final War3MapViewer war3MapViewer;
		private final WarsmashUI meleeUI;
		private final String[] files;
		private final Deque<Runnable> slices = new ArrayDeque<>();
		private final List<String> readPaths = new ArrayList<>();
		private JassProgram jassProgramVisitor;
		private CommonEnvironment environment;
		private DataSource scripts;
		private int slicesRun;

		public CommonLoad(final DataSource dataSource, final Viewport uiViewport, final Scene uiScene,
				final War3MapViewer war3MapViewer, final WarsmashUI meleeUI, final String... files) {
			this.dataSource = dataSource;
			this.uiViewport = uiViewport;
			this.uiScene = uiScene;
			this.war3MapViewer = war3MapViewer;
			this.meleeUI = meleeUI;
			this.files = files;
			this.slices.add(this::createEnvironment);
		}

		/** @return whether the load is done */
		public boolean next() {
			final Runnable slice = this.slices.pollFirst();
			if (slice != null) {
				final long start = System.nanoTime();
				slice.run();
				PerfStats.slowSetupPart("script slice " + this.slicesRun++, start);
			}
			return this.slices.isEmpty();
		}

		public CommonEnvironment getEnvironment() {
			return this.environment;
		}

		private void createEnvironment() {
			this.jassProgramVisitor = new JassProgram();
			this.environment = new CommonEnvironment(this.jassProgramVisitor, this.dataSource, this.uiViewport,
					this.uiScene, this.war3MapViewer, this.meleeUI, this.files);
			// The scripts of the game are simulation data: the same for every graphics set.
			this.scripts = this.dataSource.graphicsIndependent();
			for (int part = 0; part < CommonEnvironment.NATIVE_PARTS; part++) {
				final int nativePart = part;
				this.slices.add(() -> this.environment.registerNatives(nativePart));
			}
			this.slices.add(this::takeCompiledScripts);
			this.slices.add(this::initialize);
			this.slices.add(this::initializeLua);
		}

		/** A map with a Lua script gets it compiled, with blizzard.j as Lua, once the natives are in. */
		private void initializeLua() {
			if (!LuaMapScript.isEnabled() || !LuaMapScript.usesLua(this.scripts)) {
				return;
			}
			try {
				this.environment.luaScript = LuaMapScript.load(this.scripts, this.jassProgramVisitor.getGlobals(),
						luaHost(this.war3MapViewer, this.war3MapViewer.simulation, this.meleeUI),
						this.jassProgramVisitor.getJassNativeManager(), false);
				logLuaNatives(this.environment.luaScript, this.scripts, this.jassProgramVisitor);
			}
			catch (final Exception e) {
				Log.error(e);
				JassLog.report(e);
				this.environment.scriptFailed(e);
			}
		}

		/** The lobby compiled these files for the map's settings; only if it did not are they read and compiled here. */
		private void takeCompiledScripts() {
			final ScriptFiles scriptFiles = ScriptFiles.read(this.scripts, this.files);
			final CompiledScripts compiled = scriptFiles == null ? null
					: JassParseCache.takeCompiled(scriptFiles.fingerprint());
			if (compiled == null) {
				for (int i = this.files.length - 1; i >= 0; i--) {
					final String file = this.files[i];
					this.slices.addFirst(() -> queueFile(file));
				}
				return;
			}
			Log.info("The scripts are the ones the map's settings were read with; taken as compiled then");
			this.jassProgramVisitor.useCompiledScripts(compiled);
			final List<JassDefinitionBlock> engineBlocks = new ArrayList<>();
			for (int i = 0; i < scriptFiles.getPaths().size(); i++) {
				final String path = scriptFiles.getPaths().get(i);
				final List<JassDefinitionBlock> fileBlocks = compiled.getFiles().get(i);
				if (isMapScript(path)) {
					// What the script returns was checked when it was compiled.
					this.environment.scriptFailed(checkMapScriptNatives(engineBlocks, fileBlocks));
				}
				engineBlocks.addAll(fileBlocks);
				this.readPaths.add(path);
			}
		}

		private void queueFile(final String file) {
			String jassFilePath = preferRootMapScript(this.scripts, file);
			final Deque<Runnable> reads = new ArrayDeque<>();
			if (!this.scripts.has(jassFilePath)) {
				jassFilePath = jassFilePath
						.substring(Math.max(jassFilePath.lastIndexOf('/'), jassFilePath.lastIndexOf('\\')) + 1);
			}
			if (!this.scripts.has(jassFilePath)) {
				final Map<String, String> fixedListfile = new HashMap<>();
				for (final String path : listedAs(this.scripts, file)) {
					fixedListfile.put(path.toLowerCase(Locale.US), path);
				}
				for (final String realPath : fixedListfile.values()) {
					reads.add(() -> readFile(realPath));
				}
				if (reads.isEmpty()) {
					requireEngineScript(file);
				}
			}
			else {
				final String path = jassFilePath;
				reads.add(() -> readFile(path));
			}
			// What a file asks for comes before the files after it.
			while (!reads.isEmpty()) {
				this.slices.addFirst(reads.pollLast());
			}
		}

		private void readFile(final String path) {
			final List<JassDefinitionBlock> blocks = this.jassProgramVisitor.everythingElse;
			final int engineBlocks = blocks.size();
			Exception failure = readJassFile(this.scripts, this.jassProgramVisitor, path, null, false);
			if ((failure == null) && isMapScript(path)) {
				failure = checkMapScriptNatives(new ArrayList<>(blocks.subList(0, engineBlocks)),
						new ArrayList<>(blocks.subList(engineBlocks, blocks.size())));
			}
			if ((failure == null) && isMapScript(path)) {
				failure = checkMapScriptReturns(new ArrayList<>(blocks.subList(0, engineBlocks)),
						new ArrayList<>(blocks.subList(engineBlocks, blocks.size())));
			}
			this.environment.scriptFailed(failure);
			this.readPaths.add(path);
		}

		/** @return the reason the map script returns values the original game's script check refuses, or null */
		private Exception checkMapScriptReturns(final List<JassDefinitionBlock> engineBlocks,
				final List<JassDefinitionBlock> mapBlocks) {
			return Jass2.checkReturnTypes(engineBlocks, mapBlocks);
		}

		/** @return the reason the map script declares natives the original game refuses, or null */
		private Exception checkMapScriptNatives(final List<JassDefinitionBlock> engineBlocks,
				final List<JassDefinitionBlock> mapBlocks) {
			Set<String> sharedWithAI = Collections.emptySet();
			final String aiCommon = aiCommonScript(this.scripts);
			if (this.scripts.has(aiCommon)) {
				try (InputStream stream = this.scripts.requireStream(aiCommon)) {
					sharedWithAI = MapScriptNatives
							.declaredIn(new String(StreamBytes.readAll(stream), StandardCharsets.UTF_8));
				}
				catch (final IOException e) {
					Log.error(e);
					return null;
				}
			}
			final String refusal = MapScriptNatives.refusal(engineBlocks, mapBlocks, sharedWithAI);
			if (refusal == null) {
				return null;
			}
			final Exception failure = new IllegalStateException(refusal);
			Log.error(failure);
			JassLog.report(failure);
			return failure;
		}

		private void initialize() {
			// The handles the global initializers make come before the players in 1.29.
			this.war3MapViewer.simulation.getHandleIdAllocator().setEarlyIds(true);
			try {
				this.jassProgramVisitor.initialize();
			}
			catch (final Exception e) {
				Log.error(e);
				JassLog.report(e);
			}
			finally {
				this.war3MapViewer.simulation.getHandleIdAllocator().setEarlyIds(false);
			}
			this.jassProgramVisitor.getJassNativeManager().checkUnregisteredNatives();
			for (final String path : this.readPaths) {
				if (!isEngineScript(path)) {
					this.slices.add(() -> beginAIPreparse(path));
				}
			}
		}

		private void beginAIPreparse(final String mapScriptPath) {
			final List<Runnable> parses = new ArrayList<>();
			final boolean[] failed = new boolean[1];
			try {
				preparseAIScriptsPlan(this.scripts, mapScriptPath, parses, this.jassProgramVisitor, this.dataSource,
						this.uiViewport, this.uiScene, this.war3MapViewer, this.meleeUI);
			}
			catch (final Exception e) {
				Log.info("AI script preparse skipped: " + e);
				return;
			}
			for (int i = parses.size() - 1; i >= 0; i--) {
				final Runnable parse = parses.get(i);
				this.slices.addFirst(() -> {
					if (!failed[0]) {
						try {
							parse.run();
						}
						catch (final Exception e) {
							// Only an optimisation: a script that does not parse reports its error when the AI starts.
							failed[0] = true;
							Log.info("AI script preparse skipped: " + e);
						}
					}
				});
			}
		}
	}

	/** @return a refusal of the script for return types the original game does not compile, or null */
	static Exception checkReturnTypes(final List<JassDefinitionBlock> engineBlocks,
			final List<JassDefinitionBlock> mapBlocks) {
		final String refusal = ReturnTypeCheck.refusal(engineBlocks, mapBlocks);
		if (refusal == null) {
			return null;
		}
		Log.error("The map's script is refused: " + refusal);
		final Exception failure = new MapIssueException(MapIssue.OLD_SCRIPT, null);
		JassLog.report(failure);
		return failure;
	}

	/**
	 * Measured on 1.29: a map that holds both war3map.j and Scripts\war3map.j runs the one in the root; the one in
	 * Scripts\ is the script of a map that has no other.
	 */
	private static String preferRootMapScript(final DataSource dataSource, final String file) {
		if (file.equalsIgnoreCase("Scripts\\war3map.j") && dataSource.has("war3map.j")) {
			return "war3map.j";
		}
		return file;
	}

	static boolean isMapScript(final String path) {
		return path.toLowerCase(Locale.US).endsWith("war3map.j");
	}

	/** The listed paths that start with the file's name, in any case. */
	static Collection<String> listedAs(final DataSource dataSource, final String file) {
		final String lowerCaseDirectoryPath = file.toLowerCase(Locale.US);
		final String lowerCaseDirectoryPathLinux = lowerCaseDirectoryPath.replace("\\", "/");
		// only the matching paths are kept: the whole list of a big map's archive is hundreds of thousands of
		// strings, which a copy of it in lower case doubles while the heap is at its fullest
		return dataSource.getListfile(path -> {
			final String lowerCasePath = path.toLowerCase(Locale.US);
			return lowerCasePath.startsWith(lowerCaseDirectoryPath)
					|| lowerCasePath.startsWith(lowerCaseDirectoryPathLinux);
		});
	}

	/** Where the script file of this name is, in its folder or in the root, or null if neither has it. */
	static String scriptPath(final DataSource dataSource, final String file) {
		final String path = preferRootMapScript(dataSource, file);
		if (dataSource.has(path)) {
			return path;
		}
		final String name = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
		return dataSource.has(name) ? name : null;
	}

	/**
	 * @param knownBytes the file's bytes, or null to read them
	 * @param keep whether the game will load the same file again after this load (the lobby's)
	 * @return the reason the file does not compile, or null
	 */
	private static Exception readJassFile(final DataSource dataSource, final JassProgram jassProgramVisitor,
			final String jassFilePath, final byte[] knownBytes, final boolean keep) {
		final String jassFile = jassFilePath;
		try {
			final String name = jassFile.toLowerCase(Locale.US);
			byte[] bytes = knownBytes;
			if (bytes == null) {
				try (InputStream stream = dataSource.requireStream(jassFile)) {
					bytes = StreamBytes.readAll(stream);
				}
			}
			JassParseCache.parse(jassFile, bytes, jassProgramVisitor, keep);
			// older game data lacks what a newer editor's scripts call: those are declared after the file
			String missing = "";
			if (name.endsWith("common.j")) {
				final String common = new String(bytes, StandardCharsets.ISO_8859_1);
				missing = CommonSupplement.missingFrom(common,
						CommonSupplement.hasSpellFields(common) ? "" : scriptText(dataSource, "Scripts\\war3map.j"));
			}
			else if (name.endsWith("blizzard.j")) {
				missing = BlizzardSupplement.missingFrom(scriptText(dataSource, "Scripts\\common.j"),
						new String(bytes, StandardCharsets.ISO_8859_1));
			}
			if (!missing.isEmpty()) {
				JassParseCache.parse(jassFile + "#supplement", missing.getBytes(StandardCharsets.ISO_8859_1),
						jassProgramVisitor, keep);
			}
			return null;
		}
		catch (final Exception e) {
			Log.error(e);
			JassLog.report(e);
			return e;
		}
	}

	/** The text of a script, or an empty text if there is none, as of a map in Lua. */
	private static String scriptText(final DataSource dataSource, final String file) throws IOException {
		final String path = scriptPath(dataSource, file);
		if (path == null) {
			return "";
		}
		try (InputStream stream = dataSource.requireStream(path)) {
			return new String(StreamBytes.readAll(stream), StandardCharsets.ISO_8859_1);
		}
	}

	/** The scripts every map is run on: the game data without them cannot start any map, so it is said at once. */
	private static void requireEngineScript(final String file) {
		final String name = file.substring(Math.max(file.lastIndexOf('/'), file.lastIndexOf('\\')) + 1)
				.toLowerCase(Locale.US);
		if (name.equals("common.j") || name.equals("blizzard.j")) {
			throw new java.io.UncheckedIOException(new java.io.FileNotFoundException(file + " (not in the game data)"));
		}
	}

	public static ConfigEnvironment loadConfig(final DataSource dataSource, final Viewport uiViewport,
			final Scene uiScene, final GameUI gameUI, final War3MapConfig mapConfig, final String... files) {
		mapConfig.selectGameType(CGameType.MELEE);
		final JassProgram jassProgramVisitor = new JassProgram();
		final ConfigEnvironment environment = new ConfigEnvironment(jassProgramVisitor, dataSource, uiViewport, uiScene,
				gameUI, mapConfig);
		final ScriptFiles scriptFiles = ScriptFiles.read(dataSource, files);
		final String fingerprint = scriptFiles == null ? null : scriptFiles.fingerprint();
		final CompiledScripts compiled = scriptFiles == null ? null : JassParseCache.getCompiled(fingerprint);
		final List<List<JassDefinitionBlock>> outlines = new ArrayList<>();
		for (final String file : compiled == null ? files : new String[0]) {
			String jassFilePath = preferRootMapScript(dataSource, file);
			if (!dataSource.has(jassFilePath)) {
				jassFilePath = jassFilePath
						.substring(Math.max(jassFilePath.lastIndexOf('/'), jassFilePath.lastIndexOf('\\')) + 1);
			}
			if (!dataSource.has(jassFilePath)) {
				final String lowerCaseDirectoryPath = file.toLowerCase(Locale.US);
				final String lowerCaseDirectoryPathLinux = file.toLowerCase(Locale.US).replace("\\", "/");

				final Collection<String> listfile = dataSource.getListfile();
				final Map<String, String> fixedListfile = new HashMap<>();
				for (final String path : listfile) {
					fixedListfile.put(path.toLowerCase(Locale.US), path);
				}
				boolean found = false;
				for (final Map.Entry<String, String> pathAndPath : fixedListfile.entrySet()) {
					final String lowerCasePath = pathAndPath.getKey();
					final String realPath = pathAndPath.getValue();
					if (lowerCasePath.startsWith(lowerCaseDirectoryPath)
							|| lowerCasePath.startsWith(lowerCaseDirectoryPathLinux)) {
						found = true;
						try {
							environment.scriptFailed(
									readJassFile(dataSource, jassProgramVisitor, realPath, null, true));
						}
						catch (final Exception e) {
							Log.error(e);
							JassLog.report(e);
						}
					}
				}
				if (!found) {
					requireEngineScript(file);
				}
			}
			else {
				final List<JassDefinitionBlock> blocks = jassProgramVisitor.everythingElse;
				final int engineBlocks = blocks.size();
				Exception failure = readJassFile(dataSource, jassProgramVisitor, jassFilePath,
						scriptFiles == null ? null : scriptFiles.take(jassFilePath), true);
				outlines.add(CompiledScripts.outline(blocks.subList(engineBlocks, blocks.size())));
				if ((failure == null) && isMapScript(jassFilePath)) {
					failure = checkReturnTypes(new ArrayList<>(blocks.subList(0, engineBlocks)),
							new ArrayList<>(blocks.subList(engineBlocks, blocks.size())));
				}
				environment.scriptFailed(failure);
			}
		}
		if (compiled != null) {
			jassProgramVisitor.useCompiledScripts(compiled);
		}
		else if ((scriptFiles != null) && (environment.getScriptError() == null) && !outlines.contains(null)
				&& jassProgramVisitor.libraries.isEmpty() && jassProgramVisitor.scopes.isEmpty()) {
			jassProgramVisitor.keepCompiledScripts(outlines);
			for (final String path : scriptFiles.getPaths()) {
				// The parse of common.j and blizzard.j is for the next map the player looks at.
				if (!isEngineScript(path)) {
					JassParseCache.forget(path);
				}
			}
		}
		try {
			jassProgramVisitor.initialize();
			final CompiledScripts own = jassProgramVisitor.takeCompiledScripts();
			if (own != null) {
				JassParseCache.putCompiled(fingerprint, own);
			}
		}
		catch (final Exception e) {
			Log.error(e);
			JassLog.report(e);
		}
		jassProgramVisitor.getJassNativeManager().checkUnregisteredNatives();
		if (LuaMapScript.isEnabled() && LuaMapScript.usesLua(dataSource)) {
			try {
				environment.luaScript = LuaMapScript.load(dataSource, jassProgramVisitor.getGlobals(),
						luaHost(null, null, null), jassProgramVisitor.getJassNativeManager(), true);
				logLuaNatives(environment.luaScript, dataSource, jassProgramVisitor);
			}
			catch (final Exception e) {
				Log.error(e);
				JassLog.report(e);
				environment.scriptFailed(e);
			}
		}
		return environment;
	}

	private static void logLuaNatives(final LuaMapScript script, final DataSource dataSource,
			final JassProgram program) {
		try {
			final LuaNativeReport report = script.nativeReport(dataSource,
					program.getJassNativeManager().getUndeclaredNativeNames());
			if (report.getHidden().isEmpty() && report.getWithoutCode().isEmpty()) {
				Log.info(report.summary());
			}
			else {
				Log.warn(report.detail());
			}
		}
		catch (final Exception e) {
			Log.error(e);
		}
	}

	/** What a Lua script sees of the game: the simulation's random numbers and time, the text it prints. */
	private static LuaEnvironment.Host luaHost(final War3MapViewer viewer, final CSimulation simulation,
			final WarsmashUI ui) {
		final java.util.Random configRandom = new java.util.Random(0);
		final CGameStartTime lobbyStart = simulation == null ? CGameStartTime.chosen() : null;
		if (simulation != null) {
			simulation.setLateCreationRegionEvents(true);
		}
		return new LuaEnvironment.Host() {
			@Override
			public com.etheller.warsmash.lua.LuaRandomSource random() {
				return () -> simulation == null ? configRandom.nextLong() : simulation.getSeededRandom().nextLong();
			}

			@Override
			public void print(final String text) {
				final String line = text.endsWith("\n") ?text.substring(0, text.length() - 1) : text;
				if (ui != null) {
					final float duration = Math.min(2.8f + (0.1f * line.length()), 10.7f);
					RenderSide.of(viewer).post(RenderSide.TEXT, () -> ui.displayTimedText(0f, 0f, duration, line));
				}
				else {
					Log.info(line);
				}
			}

			@Override
			public double gameSeconds() {
				return simulation == null ? 0 : simulation.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME;
			}

			@Override
			public long startTimeSeconds() {
				// The clock of a game is its own: the same on every machine and in a replay.
				return simulation == null ? lobbyStart.getSeconds() : simulation.getStartTimeSeconds();
			}

			@Override
			public int timeZoneOffsetSeconds() {
				return simulation == null ? lobbyStart.getZoneOffsetSeconds()
						: simulation.getStartTimeZoneOffset();
			}

			@Override
			public boolean isLobby() {
				return simulation == null;
			}

			@Override
			public void setEarlyHandleIds(final boolean early) {
				if (simulation != null) {
					simulation.getHandleIdAllocator().setEarlyIds(early);
				}
			}

			@Override
			public void watchReleases(final java.util.function.Consumer<Object> listener) {
				if (simulation != null) {
					simulation.getHandleIdAllocator().setReleaseListener(listener);
				}
			}

			@Override
			public void forEachUnreturnedHandle(final java.util.function.Consumer<Object> action) {
				if (simulation != null) {
					simulation.forEachUnreturnedHandle(action);
				}
			}

			/** A removed unit is there until the step ends, for a script in JASS too. */
			@Override
			public boolean isStillThere(final Object handle) {
				return (handle instanceof CUnit) && ((CUnit) handle).isRemovalPending();
			}

			@Override
			public int handleIdOf(final Object handle) {
				return simulation == null ? 0 : simulation.getHandleIdAllocator().knownHandleIdOf(handle);
			}

			@Override
			public void forgetHandle(final Object handle) {
				if (simulation != null) {
					simulation.getHandleIdAllocator().forgetScriptHandle(handle);
				}
			}
		};
	}

	public static JUIEnvironment loadJUI(final DataSource dataSource, final Viewport uiViewport, final Scene uiScene,
			final War3MapViewer war3MapViewer, final RootFrameListener rootFrameListener, final String... files) {

		final JassProgram jassProgramVisitor = new JassProgram();
		final JUIEnvironment environment = new JUIEnvironment(jassProgramVisitor, dataSource, uiViewport, uiScene,
				war3MapViewer, rootFrameListener);
		for (final String jassFile : files) {
			try {
				try (InputStreamReader reader = new InputStreamReader(dataSource.requireStream(jassFile),
						StandardCharsets.UTF_8)) {
					final SmashJassParser smashJassParser = new SmashJassParser(reader);
					smashJassParser.scanAndParse(jassFile, jassProgramVisitor);
				}
			}
			catch (final Exception e) {
				Log.error(e);
			}
		}
		try {
			jassProgramVisitor.initialize();
		}
		catch (final Exception e) {
			Log.error(e);
			JassLog.report(e);
		}
		jassProgramVisitor.getJassNativeManager().checkUnregisteredNatives();
		return environment;
	}

	public static interface RootFrameListener {
		void onCreate(GameUI rootFrame);
	}

	private static final class JUIEnvironment {
		private GameUI gameUI;
		private Element skin;

		public JUIEnvironment(final JassProgram jassProgramVisitor, final DataSource dataSource,
				final Viewport uiViewport, final Scene uiScene, final War3MapViewer war3MapViewer,
				final RootFrameListener rootFrameListener) {
			final GlobalScope globals = jassProgramVisitor.getGlobalScope();
			final HandleJassType frameHandleType = globals.registerHandleType("framehandle");
			final HandleJassType framePointType = globals.registerHandleType("framepointtype");
			final HandleJassType triggerType = globals.registerHandleType("trigger");
			final HandleJassType triggerActionType = globals.registerHandleType("triggeraction");
			final HandleJassType triggerConditionType = globals.registerHandleType("triggercondition");
			final HandleJassType boolExprType = globals.registerHandleType("boolexpr");
			final HandleJassType conditionFuncType = globals.registerHandleType("conditionfunc");
			final HandleJassType filterType = globals.registerHandleType("filterfunc");
			final HandleJassType eventidType = globals.registerHandleType("eventid");
			jassProgramVisitor.getJassNativeManager().createNative("LogError",
					(arguments, globalScope, triggerScope) -> {
						final String stringValue = arguments.get(0).visit(StringJassValueVisitor.getInstance());
						Log.warn(stringValue);
						return null;
					});
			jassProgramVisitor.getJassNativeManager().createNative("ConvertFramePointType",
					(arguments, globalScope, triggerScope) -> {
						final int value = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
						return enumValue(framePointType, FramePoint.values(), value);
					});
			jassProgramVisitor.getJassNativeManager().createNative("CreateRootFrame",
					(arguments, globalScope, triggerScope) -> {
						final String skinArg = arguments.get(0).visit(StringJassValueVisitor.getInstance());
						final GameSkin skin = GameUI.loadSkin(dataSource, skinArg);
						final GameUI gameUI = new GameUI(dataSource, skin, uiViewport, uiScene, war3MapViewer, 0,
								war3MapViewer.getAllObjectData().getWts(), war3MapViewer.getGameData().getGameVersion());
						JUIEnvironment.this.gameUI = gameUI;
						JUIEnvironment.this.skin = skin.getSkin();
						rootFrameListener.onCreate(gameUI);
						return new HandleJassValue(frameHandleType, gameUI);
					});
			jassProgramVisitor.getJassNativeManager().createNative("LoadTOCFile",
					(arguments, globalScope, triggerScope) -> {
						final String tocFileName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
						try {
							JUIEnvironment.this.gameUI.loadTOCFile(tocFileName);
						}
						catch (final IOException e) {
							throw new RuntimeException(e);
						}
						return BooleanJassValue.TRUE;
					});
			jassProgramVisitor.getJassNativeManager().createNative("CreateSimpleFrame",
					(arguments, globalScope, triggerScope) -> {
						final String templateName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
						final UIFrame ownerFrame = arguments.get(1)
								.visit(ObjectJassValueVisitor.<UIFrame>getInstance());
						final int createContext = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
						final UIFrame simpleFrame = JUIEnvironment.this.gameUI.createSimpleFrame(templateName,
								ownerFrame, createContext);
						return new HandleJassValue(frameHandleType, simpleFrame);
					});
			jassProgramVisitor.getJassNativeManager().createNative("CreateFrame",
					(arguments, globalScope, triggerScope) -> {
						final String templateName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
						final UIFrame ownerFrame = arguments.get(1)
								.visit(ObjectJassValueVisitor.<UIFrame>getInstance());
						final int priority = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
						final int createContext = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
						final UIFrame simpleFrame = JUIEnvironment.this.gameUI.createFrame(templateName, ownerFrame,
								priority, createContext);
						return new HandleJassValue(frameHandleType, simpleFrame);
					});
			jassProgramVisitor.getJassNativeManager().createNative("GetFrameByName",
					(arguments, globalScope, triggerScope) -> {
						final String templateName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
						final int createContext = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
						final UIFrame simpleFrame = JUIEnvironment.this.gameUI.getFrameByName(templateName,
								createContext);
						return new HandleJassValue(frameHandleType, simpleFrame);
					});
			jassProgramVisitor.getJassNativeManager().createNative("FrameSetAnchor",
					(arguments, globalScope, triggerScope) -> {
						final UIFrame frame = arguments.get(0).visit(ObjectJassValueVisitor.<UIFrame>getInstance());
						final FramePoint framePoint = arguments.get(1)
								.visit(ObjectJassValueVisitor.<FramePoint>getInstance());
						final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
						final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());

						frame.addAnchor(new AnchorDefinition(framePoint, GameUI.convertX(uiViewport, (float) x),
								GameUI.convertY(uiViewport, (float) y)));
						return null;
					});
			jassProgramVisitor.getJassNativeManager().createNative("FrameSetAbsPoint",
					(arguments, globalScope, triggerScope) -> {
						final UIFrame frame = arguments.get(0).visit(ObjectJassValueVisitor.<UIFrame>getInstance());
						final FramePoint framePoint = arguments.get(1)
								.visit(ObjectJassValueVisitor.<FramePoint>getInstance());
						final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
						final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
						frame.setFramePointX(framePoint, GameUI.convertX(uiViewport, (float) x));
						frame.setFramePointY(framePoint, GameUI.convertY(uiViewport, (float) y));
						return null;
					});
			jassProgramVisitor.getJassNativeManager().createNative("FrameSetPoint",
					(arguments, globalScope, triggerScope) -> {
						final UIFrame frame = arguments.get(0).visit(ObjectJassValueVisitor.<UIFrame>getInstance());
						final FramePoint framePoint = arguments.get(1)
								.visit(ObjectJassValueVisitor.<FramePoint>getInstance());
						final UIFrame otherFrame = arguments.get(2)
								.visit(ObjectJassValueVisitor.<UIFrame>getInstance());
						final FramePoint otherPoint = arguments.get(3)
								.visit(ObjectJassValueVisitor.<FramePoint>getInstance());
						final double x = arguments.get(4).visit(RealJassValueVisitor.getInstance());
						final double y = arguments.get(5).visit(RealJassValueVisitor.getInstance());

						frame.addSetPoint(new SetPoint(framePoint, otherFrame, otherPoint,
								GameUI.convertX(uiViewport, (float) x), GameUI.convertY(uiViewport, (float) y)));
						return null;
					});
			jassProgramVisitor.getJassNativeManager().createNative("FrameSetText",
					(arguments, globalScope, triggerScope) -> {
						final StringFrame frame = arguments.get(0)
								.visit(ObjectJassValueVisitor.<StringFrame>getInstance());
						final String text = JUIEnvironment.this.gameUI.getDisplayedTrigStr(
								nullable(arguments, 1, StringJassValueVisitor.getInstance()));

						JUIEnvironment.this.gameUI.setText(frame, text);
						return null;
					});
			jassProgramVisitor.getJassNativeManager().createNative("FrameSetTextColor",
					(arguments, globalScope, triggerScope) -> {
						final StringFrame frame = arguments.get(0)
								.visit(ObjectJassValueVisitor.<StringFrame>getInstance());
						final int colorInt = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
						if (frame == null) {
							return null;
						}
						frame.setColor(new Color(colorInt));
						return null;
					});
			jassProgramVisitor.getJassNativeManager().createNative("ConvertColor",
					(arguments, globalScope, triggerScope) -> {
						final int a = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
						final int r = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
						final int g = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
						final int b = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
						return IntegerJassValue.of(a | (b << 8) | (g << 16) | (r << 24));
					});
			jassProgramVisitor.getJassNativeManager().createNative("FramePositionBounds",
					(arguments, globalScope, triggerScope) -> {
						final UIFrame frame = arguments.get(0).visit(ObjectJassValueVisitor.<UIFrame>getInstance());
						if (frame == null) {
							return null;
						}
						frame.positionBounds(JUIEnvironment.this.gameUI, uiViewport);
						return null;
					});
			jassProgramVisitor.getJassNativeManager().createNative("SkinGetField",
					(arguments, globalScope, triggerScope) -> {
						final String fieldName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
						return new StringJassValue(JUIEnvironment.this.skin.getField(fieldName));
					});
			final HandleIdAllocator handleIds = new HandleIdAllocator();
			TriggerNatives.setupTriggerAPI(jassProgramVisitor, triggerType, triggerActionType, triggerConditionType, boolExprType,
					conditionFuncType, filterType, eventidType, () -> handleIds);
			jassProgramVisitor.getJassNativeManager().createNative("TriggerEvaluate",
					(arguments, globalScope, triggerScope) -> {
						final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
						if (whichTrigger == null) {
							return BooleanJassValue.FALSE;
						}
						return BooleanJassValue.of(whichTrigger.evaluate(globalScope,
								new CommonTriggerExecutionScope(whichTrigger, triggerScope)));
					});
			jassProgramVisitor.getJassNativeManager().createNative("TriggerExecute",
					(arguments, globalScope, triggerScope) -> {
						final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
						if (whichTrigger != null) {
							whichTrigger.execute(globalScope,
									new CommonTriggerExecutionScope(whichTrigger, triggerScope));
						}
						return null;
					});
		}
	}

	public static final class CommonEnvironment {

		final GameUI gameUI;
		private Element skin;
		final JassProgram jassProgramVisitor;
		final CSimulation simulation;
		final DataSource dataSource;
		final Viewport uiViewport;
		final Scene uiScene;
		final War3MapViewer war3MapViewer;
		final WarsmashUI meleeUI;
		final String[] originalFiles;
		final Rectangle tempRect = new Rectangle();
		private final SavedGame.AiScriptStarter aiScriptStarter;
		private Exception scriptError;
		private LuaMapScript luaScript;

		private CommonEnvironment(final JassProgram jassProgramVisitor, final DataSource dataSource,
				final Viewport uiViewport, final Scene uiScene, final War3MapViewer war3MapViewer,
				final WarsmashUI meleeUI, final String[] originalFiles) {
			this.jassProgramVisitor = jassProgramVisitor;
			this.gameUI = war3MapViewer.getGameUI();
			this.simulation = war3MapViewer.simulation;
			this.dataSource = dataSource;
			this.uiViewport = uiViewport;
			this.uiScene = uiScene;
			this.war3MapViewer = war3MapViewer;
			this.meleeUI = meleeUI;
			this.originalFiles = originalFiles;
			war3MapViewer.setScriptEnvironment(this, uiScene.audioContext);
			this.aiScriptStarter = entry -> {
				if (entry.playerIndex < 0) {
					doPreloadScript(dataSource, PreloadFiles.read(entry.scriptFile), uiViewport, uiScene, war3MapViewer,
							entry.scriptFile, meleeUI,
							originalFiles, jassProgramVisitor, entry.mainFunction, false);
				}
				else {
					doAIScript(dataSource, uiViewport, uiScene, war3MapViewer,
							this.simulation.getPlayer(entry.playerIndex), entry.scriptFile, meleeUI, originalFiles,
							jassProgramVisitor, this.simulation, entry.mainFunction, false);
				}
			};
			final GlobalScope globals = jassProgramVisitor.getGlobalScope();
			globals.registerHandleType("handle");
			globals.registerHandleType("agent");
			globals.registerHandleType("event");
			final HandleJassType playerType = globals.registerHandleType("player");
			globals.registerHandleType("widget");
			globals.registerHandleType("unit");
			globals.registerHandleType("destructable");
			globals.registerHandleType("item");
			globals.registerHandleType("ability");
			globals.registerHandleType("buff");
			globals.registerHandleType("force");
			globals.registerHandleType("group");
			globals.registerHandleType("trigger");
			globals.registerHandleType("triggercondition");
			globals.registerHandleType("triggeraction");
			globals.registerHandleType("timer");
			final HandleJassType locationType = globals.registerHandleType("location");
			globals.registerHandleType("region");
			globals.registerHandleType("rect");
			globals.registerHandleType("boolexpr");
			globals.registerHandleType("sound");
			globals.registerHandleType("conditionfunc");
			globals.registerHandleType("filterfunc");
			globals.registerHandleType("unitpool");
			globals.registerHandleType("itempool");
			final HandleJassType raceType = globals.registerHandleType("race");
			final HandleJassType alliancetypeType = globals.registerHandleType("alliancetype");
			final HandleJassType racepreferenceType = globals.registerHandleType("racepreference");
			globals.registerHandleType("gamestate");
			final HandleJassType igamestateType = globals.registerHandleType("igamestate");
			final HandleJassType fgamestateType = globals.registerHandleType("fgamestate");
			final HandleJassType playerstateType = globals.registerHandleType("playerstate");
			final HandleJassType playerscoreType = globals.registerHandleType("playerscore");
			final HandleJassType playergameresultType = globals.registerHandleType("playergameresult");
			final HandleJassType unitstateType = globals.registerHandleType("unitstate");
			final HandleJassType aidifficultyType = globals.registerHandleType("aidifficulty");
			globals.registerHandleType("eventid");
			final HandleJassType gameeventType = globals.registerHandleType("gameevent");
			final HandleJassType playereventType = globals.registerHandleType("playerevent");
			final HandleJassType playeruniteventType = globals.registerHandleType("playerunitevent");
			final HandleJassType uniteventType = globals.registerHandleType("unitevent");
			final HandleJassType limitopType = globals.registerHandleType("limitop");
			final HandleJassType widgeteventType = globals.registerHandleType("widgetevent");
			final HandleJassType dialogeventType = globals.registerHandleType("dialogevent");
			final HandleJassType unittypeType = globals.registerHandleType("unittype");
			final HandleJassType gamespeedType = globals.registerHandleType("gamespeed");
			final HandleJassType gamedifficultyType = globals.registerHandleType("gamedifficulty");
			final HandleJassType gametypeType = globals.registerHandleType("gametype");
			final HandleJassType mapflagType = globals.registerHandleType("mapflag");
			final HandleJassType mapvisibilityType = globals.registerHandleType("mapvisibility");
			final HandleJassType mapsettingType = globals.registerHandleType("mapsetting");
			final HandleJassType mapdensityType = globals.registerHandleType("mapdensity");
			final HandleJassType mapcontrolType = globals.registerHandleType("mapcontrol");
			final HandleJassType playerslotstateType = globals.registerHandleType("playerslotstate");
			final HandleJassType volumegroupType = globals.registerHandleType("volumegroup");
			final HandleJassType camerafieldType = globals.registerHandleType("camerafield");
			globals.registerHandleType("camerasetup");
			final HandleJassType playercolorType = globals.registerHandleType("playercolor");
			final HandleJassType placementType = globals.registerHandleType("placement");
			final HandleJassType startlocprioType = globals.registerHandleType("startlocprio");
			final HandleJassType raritycontrolType = globals.registerHandleType("raritycontrol");
			final HandleJassType blendmodeType = globals.registerHandleType("blendmode");
			final HandleJassType texmapflagsType = globals.registerHandleType("texmapflags");
			globals.registerHandleType("effect");
			final HandleJassType effecttypeType = globals.registerHandleType("effecttype");
			globals.registerHandleType("weathereffect");
			globals.registerHandleType("terraindeformation");
			final HandleJassType fogstateType = globals.registerHandleType("fogstate");
			globals.registerHandleType("fogmodifier");
			globals.registerHandleType("dialog");
			globals.registerHandleType("button");
			globals.registerHandleType("quest");
			globals.registerHandleType("questitem");
			globals.registerHandleType("defeatcondition");
			globals.registerHandleType("timerdialog");
			globals.registerHandleType("leaderboard");
			globals.registerHandleType("multiboard");
			globals.registerHandleType("multiboarditem");
			globals.registerHandleType("trackable");
			globals.registerHandleType("gamecache");
			final HandleJassType versionType = globals.registerHandleType("version");
			final HandleJassType itemtypeType = globals.registerHandleType("itemtype");
			globals.registerHandleType("texttag");
			final HandleJassType attacktypeType = globals.registerHandleType("attacktype");
			final HandleJassType damagetypeType = globals.registerHandleType("damagetype");
			final HandleJassType weapontypeType = globals.registerHandleType("weapontype");
			final HandleJassType soundtypeType = globals.registerHandleType("soundtype");
			globals.registerHandleType("lightning");
			final HandleJassType pathingtypeType = globals.registerHandleType("pathingtype");
			globals.registerHandleType("image");
			globals.registerHandleType("ubersplat");
			globals.registerHandleType("hashtable");
			globals.registerHandleType("framehandle");
			globals.registerHandleType("minimapicon");
			globals.registerHandleType("commandbuttoneffect");

			// Warsmash Ability API
			globals.registerHandleType("abilitytype");
			globals.registerHandleType("orderbutton");
			globals.registerHandleType("orderbuttontype");
			globals.registerHandleType("behavior");
			globals.registerHandleType("behaviorexpr");
			globals.registerHandleType("iconui");

			// Warsmash Ability API 2 "Ability Builder ported to Jass"
			globals.registerHandleType("abilitytypeleveldata");
			globals.registerHandleType("targettype");
			globals.registerHandleType("targettypes");
			globals.registerHandleType("texttagconfigtype");
			globals.registerHandleType("activeability");
			globals.registerHandleType("localstore");
			globals.registerHandleType("destructablebuff");
			globals.registerHandleType("abtimeofdayevent");
			globals.registerHandleType("worldeditordatatype");
			globals.registerHandleType("gameobject");
			globals.registerHandleType("projectile");
			globals.registerHandleType("abilityprojectile");
			globals.registerHandleType("nonstackingstatbonus");
			globals.registerHandleType("nonstackingstatbonustype");
			globals.registerHandleType("statemod");
			globals.registerHandleType("statemodtype");
			globals.registerHandleType("datafieldletter");
			globals.registerHandleType("autocasttype");
			globals.registerHandleType("abconftype");
			globals.registerHandleType("abilitybuilderconfiguration");
			globals.registerHandleType("abtimer");
			globals.registerHandleType("abilitydisabletype");
			globals.registerHandleType("resourcetype");
			globals.registerHandleType("intexpr");

			// Warsmash Ability API 3
			globals.registerHandleType("handlelist");
			globals.registerHandleType("behaviorcategory");
			globals.registerHandleType("abilitycategory");
			globals.registerHandleType("stringlist");
			globals.registerHandleType("abilitytarget");
			globals.registerHandleType("abilitytargetvisitor");

			globals.registerHandleType("primarytag");
			globals.registerHandleType("primarytags");
			globals.registerHandleType("secondarytag");
			globals.registerHandleType("secondarytags");

			globals.registerHandleType("rangedbehavior");
			globals.registerHandleType("abstractrangedbehavior");

			ConversionNatives.registerTypingNatives(jassProgramVisitor, raceType, alliancetypeType, racepreferenceType, igamestateType,
					fgamestateType, playerstateType, playerscoreType, playergameresultType, unitstateType,
					aidifficultyType, gameeventType, playereventType, playeruniteventType, uniteventType, limitopType,
					widgeteventType, dialogeventType, unittypeType, gamespeedType, gamedifficultyType, gametypeType,
					mapflagType, mapvisibilityType, mapsettingType, mapdensityType, mapcontrolType, playerslotstateType,
					volumegroupType, camerafieldType, playercolorType, placementType, startlocprioType,
					raritycontrolType, blendmodeType, texmapflagsType, effecttypeType, fogstateType, versionType,
					itemtypeType, attacktypeType, damagetypeType, weapontypeType, soundtypeType, pathingtypeType,
					war3MapViewer.getGameData().getRaceManager());
			ConversionNatives.registerConversionAndStringNatives(jassProgramVisitor, war3MapViewer.getGameUI());
			final War3MapConfig mapConfig = war3MapViewer.getMapConfig();
			ConfigNatives.register(jassProgramVisitor, mapConfig, startlocprioType, gametypeType, placementType,
					gamespeedType, gamedifficultyType, mapdensityType, locationType, playerType, playercolorType,
					mapcontrolType, playerslotstateType, this.simulation, this.simulation::getHandleIdAllocator,
					war3MapViewer.getGameUI());
		}

		/** The number of slices {@link #registerNatives} is called for. */
		static final int NATIVE_PARTS = 12;

		/** Registers the natives in parts, so that a loading screen can draw between them. */
		void registerNatives(final int part) {
			switch (part) {
			case 0:
				new ScriptNatives(this).register();
				new TimerNatives(this).register();
				new GroupNatives(this).register();
				break;
			case 1:
				new OrderNatives(this).register();
				new PlayerNatives(this).register();
				new RegionNatives(this).register();
				break;
			case 2:
				new TriggerNatives(this).register();
				new QuestNatives(this).register();
				new InterfaceNatives(this).register();
				break;
			case 3:
				new DestructableNatives(this).register();
				new ItemNatives(this).register();
				new PoolNatives(this).register();
				new WorldNatives(this).register();
				break;
			case 4:
				new CameraNatives(this).register();
				new SoundNatives(this).register();
				new EffectNatives(this).register();
				break;
			case 5:
				new HashtableNatives(this).register();
				new AINatives(this).register();
				new UnitNatives(this).register();
				break;
			case 6:
				new HeroNatives(this).register();
				new AbilityNatives(this).register();
				new AbilityBehaviorNatives(this).register();
				break;
			case 7:
				new AbilityDataNatives(this).register();
				new ProjectileBuffNatives(this).register();
				CampaignNatives.register(this.jassProgramVisitor, this.war3MapViewer, this.meleeUI);
				break;
			case 8:
				BlzNatives.register(this.jassProgramVisitor, this.war3MapViewer);
				CustomMapNatives.register(this.jassProgramVisitor, this.war3MapViewer);
				PlatformNatives.register(this.jassProgramVisitor, this.war3MapViewer, this.meleeUI);
				ObjectFieldNatives.register(this.jassProgramVisitor, this.war3MapViewer);
				break;
			case 9:
				ReforgedInputNatives.register(this.jassProgramVisitor, this.war3MapViewer, this.meleeUI);
				ReforgedEffectNatives.register(this.jassProgramVisitor, this.war3MapViewer, this.meleeUI);
				AbilityFieldNatives.register(this.jassProgramVisitor, this.war3MapViewer);
				break;
			case 10:
				WeaponFieldNatives.register(this.jassProgramVisitor, this.war3MapViewer);
				ReforgedMiscNatives.register(this.jassProgramVisitor, this.war3MapViewer, this.meleeUI);
				ReforgedDoodadNatives.register(this.jassProgramVisitor, this.war3MapViewer, this.meleeUI);
				break;
			case 11:
				FrameNatives.register(this.jassProgramVisitor, this.war3MapViewer, uiViewport, this.meleeUI);
				ScriptObjectNatives.register(this.jassProgramVisitor, this.war3MapViewer);
				break;
			default:
				break;
			}
		}

		public SavedGame.Loading beginSavedGameLoad(final War3MapViewer viewer, final FileHandle file) {
			this.simulation.setGlobalScope(this.jassProgramVisitor.getGlobals());
			return new SavedGame.Loading(viewer, file, this.aiScriptStarter);
		}

		private void scriptFailed(final Exception error) {
			if ((error != null) && (this.scriptError == null)) {
				this.scriptError = error;
			}
		}

		/**
		 * Why the scripts do not compile, or null. The original game does not start such a map: it shows an error
		 * instead of playing the map without its script.
		 */
		public Exception getScriptError() {
			return this.scriptError;
		}

		/** The Lua environment of a map with a Lua script, or null. */
		public LuaEnvironment getLuaEnvironment() {
			return this.luaScript == null ? null : this.luaScript.getEnvironment();
		}

		public void main() {
			this.simulation.setGlobalScope(this.jassProgramVisitor.getGlobals());
			if (this.luaScript != null) {
				this.luaScript.start();
				this.simulation.startScriptOnFirstStep();
				return;
			}
			// The JASS ability layer is optional: abilities_main exists only when JassFileList names
			// Scripts\abilitiesDefaults.j.
			if (this.jassProgramVisitor.getGlobals().getUserFunctionInstructionPtr("abilities_main") != null) {
				try {
					final JassThread abilitiesThread = this.jassProgramVisitor.getGlobals()
							.createThread("abilities_main", Collections.emptyList(), TriggerExecutionScope.EMPTY);
					this.jassProgramVisitor.getGlobals().queueThread(abilitiesThread);
				}
				catch (final Exception exc) {
					Log.error(new JassException(this.jassProgramVisitor.getGlobals(),
							"Exception on Line " + this.jassProgramVisitor.getGlobals().getLineNumber(), exc));
				}
			}
			try {
				final JassThread mainThread = this.jassProgramVisitor.getGlobals().createThread("main",
						Collections.emptyList(), TriggerExecutionScope.EMPTY);
				mainThread.setSleepEndsThread(true);
				this.jassProgramVisitor.getGlobals().queueThread(mainThread);
				this.simulation.startScriptOnFirstStep();
			}
			catch (final Exception exc) {
				throw new JassException(this.jassProgramVisitor.getGlobals(),
						"Exception on Line " + this.jassProgramVisitor.getGlobals().getLineNumber(), exc);
			}
			// Automated test scripts added through JassFileList define test_main; it runs after the map's main.
			if (this.jassProgramVisitor.getGlobals().getUserFunctionInstructionPtr("test_main") != null) {
				final JassThread testThread = this.jassProgramVisitor.getGlobals().createThread("test_main",
						Collections.emptyList(), TriggerExecutionScope.EMPTY);
				this.jassProgramVisitor.getGlobals().queueThread(testThread);
			}
		}

	}

	public static final class ConfigEnvironment implements AutoCloseable {

		private final GameUI gameUI;
		private Element skin;
		private final JassProgram jassProgramVisitor;
		private Exception scriptError;
		private LuaMapScript luaScript;

		private ConfigEnvironment(final JassProgram jassProgramVisitor, final DataSource dataSource,
				final Viewport uiViewport, final Scene uiScene, final GameUI gameUI, final War3MapConfig mapConfig) {
			this.jassProgramVisitor = jassProgramVisitor;
			this.gameUI = gameUI;
			final Rectangle tempRect = new Rectangle();
			final GlobalScope globals = jassProgramVisitor.getGlobalScope();
			final HandleJassType agentType = globals.registerHandleType("agent");
			final HandleJassType eventType = globals.registerHandleType("event");
			final HandleJassType playerType = globals.registerHandleType("player");
			final HandleJassType widgetType = globals.registerHandleType("widget");
			final HandleJassType unitType = globals.registerHandleType("unit");
			final HandleJassType destructableType = globals.registerHandleType("destructable");
			final HandleJassType itemType = globals.registerHandleType("item");
			final HandleJassType abilityType = globals.registerHandleType("ability");
			final HandleJassType buffType = globals.registerHandleType("buff");
			final HandleJassType forceType = globals.registerHandleType("force");
			final HandleJassType groupType = globals.registerHandleType("group");
			final HandleJassType triggerType = globals.registerHandleType("trigger");
			final HandleJassType triggerconditionType = globals.registerHandleType("triggercondition");
			final HandleJassType triggeractionType = globals.registerHandleType("triggeraction");
			final HandleJassType timerType = globals.registerHandleType("timer");
			final HandleJassType locationType = globals.registerHandleType("location");
			final HandleJassType regionType = globals.registerHandleType("region");
			final HandleJassType rectType = globals.registerHandleType("rect");
			final HandleJassType boolexprType = globals.registerHandleType("boolexpr");
			final HandleJassType soundType = globals.registerHandleType("sound");
			final HandleJassType conditionfuncType = globals.registerHandleType("conditionfunc");
			final HandleJassType filterfuncType = globals.registerHandleType("filterfunc");
			final HandleJassType unitpoolType = globals.registerHandleType("unitpool");
			final HandleJassType itempoolType = globals.registerHandleType("itempool");
			final HandleJassType raceType = globals.registerHandleType("race");
			final HandleJassType alliancetypeType = globals.registerHandleType("alliancetype");
			final HandleJassType racepreferenceType = globals.registerHandleType("racepreference");
			final HandleJassType gamestateType = globals.registerHandleType("gamestate");
			final HandleJassType igamestateType = globals.registerHandleType("igamestate");
			final HandleJassType fgamestateType = globals.registerHandleType("fgamestate");
			final HandleJassType playerstateType = globals.registerHandleType("playerstate");
			final HandleJassType playerscoreType = globals.registerHandleType("playerscore");
			final HandleJassType playergameresultType = globals.registerHandleType("playergameresult");
			final HandleJassType unitstateType = globals.registerHandleType("unitstate");
			final HandleJassType aidifficultyType = globals.registerHandleType("aidifficulty");
			final HandleJassType eventidType = globals.registerHandleType("eventid");
			final HandleJassType gameeventType = globals.registerHandleType("gameevent");
			final HandleJassType playereventType = globals.registerHandleType("playerevent");
			final HandleJassType playeruniteventType = globals.registerHandleType("playerunitevent");
			final HandleJassType uniteventType = globals.registerHandleType("unitevent");
			final HandleJassType limitopType = globals.registerHandleType("limitop");
			final HandleJassType widgeteventType = globals.registerHandleType("widgetevent");
			final HandleJassType dialogeventType = globals.registerHandleType("dialogevent");
			final HandleJassType unittypeType = globals.registerHandleType("unittype");
			final HandleJassType gamespeedType = globals.registerHandleType("gamespeed");
			final HandleJassType gamedifficultyType = globals.registerHandleType("gamedifficulty");
			final HandleJassType gametypeType = globals.registerHandleType("gametype");
			final HandleJassType mapflagType = globals.registerHandleType("mapflag");
			final HandleJassType mapvisibilityType = globals.registerHandleType("mapvisibility");
			final HandleJassType mapsettingType = globals.registerHandleType("mapsetting");
			final HandleJassType mapdensityType = globals.registerHandleType("mapdensity");
			final HandleJassType mapcontrolType = globals.registerHandleType("mapcontrol");
			final HandleJassType playerslotstateType = globals.registerHandleType("playerslotstate");
			final HandleJassType volumegroupType = globals.registerHandleType("volumegroup");
			final HandleJassType camerafieldType = globals.registerHandleType("camerafield");
			final HandleJassType camerasetupType = globals.registerHandleType("camerasetup");
			final HandleJassType playercolorType = globals.registerHandleType("playercolor");
			final HandleJassType placementType = globals.registerHandleType("placement");
			final HandleJassType startlocprioType = globals.registerHandleType("startlocprio");
			final HandleJassType raritycontrolType = globals.registerHandleType("raritycontrol");
			final HandleJassType blendmodeType = globals.registerHandleType("blendmode");
			final HandleJassType texmapflagsType = globals.registerHandleType("texmapflags");
			final HandleJassType effectType = globals.registerHandleType("effect");
			final HandleJassType effecttypeType = globals.registerHandleType("effecttype");
			final HandleJassType weathereffectType = globals.registerHandleType("weathereffect");
			final HandleJassType terraindeformationType = globals.registerHandleType("terraindeformation");
			final HandleJassType fogstateType = globals.registerHandleType("fogstate");
			final HandleJassType fogmodifierType = globals.registerHandleType("fogmodifier");
			final HandleJassType dialogType = globals.registerHandleType("dialog");
			final HandleJassType buttonType = globals.registerHandleType("button");
			final HandleJassType questType = globals.registerHandleType("quest");
			final HandleJassType questitemType = globals.registerHandleType("questitem");
			final HandleJassType defeatconditionType = globals.registerHandleType("defeatcondition");
			final HandleJassType timerdialogType = globals.registerHandleType("timerdialog");
			final HandleJassType leaderboardType = globals.registerHandleType("leaderboard");
			final HandleJassType multiboardType = globals.registerHandleType("multiboard");
			final HandleJassType multiboarditemType = globals.registerHandleType("multiboarditem");
			final HandleJassType trackableType = globals.registerHandleType("trackable");
			final HandleJassType gamecacheType = globals.registerHandleType("gamecache");
			final HandleJassType versionType = globals.registerHandleType("version");
			final HandleJassType itemtypeType = globals.registerHandleType("itemtype");
			final HandleJassType texttagType = globals.registerHandleType("texttag");
			final HandleJassType attacktypeType = globals.registerHandleType("attacktype");
			final HandleJassType damagetypeType = globals.registerHandleType("damagetype");
			final HandleJassType weapontypeType = globals.registerHandleType("weapontype");
			final HandleJassType soundtypeType = globals.registerHandleType("soundtype");
			final HandleJassType lightningType = globals.registerHandleType("lightning");
			final HandleJassType pathingtypeType = globals.registerHandleType("pathingtype");
			final HandleJassType imageType = globals.registerHandleType("image");
			final HandleJassType ubersplatType = globals.registerHandleType("ubersplat");
			final HandleJassType hashtableType = globals.registerHandleType("hashtable");
			final HandleJassType frameHandleType = globals.registerHandleType("framehandle");
			final HandleJassType minimapiconType = globals.registerHandleType("minimapicon");
			globals.registerHandleType("commandbuttoneffect");

			// Warsmash Ability API
			final HandleJassType abilitytypeType = globals.registerHandleType("abilitytype");
			final HandleJassType orderbuttonType = globals.registerHandleType("orderbutton");
			final HandleJassType orderbuttontypeType = globals.registerHandleType("orderbuttontype");
			final HandleJassType abilitybehaviorType = globals.registerHandleType("behavior");
			final HandleJassType behaviorexprType = globals.registerHandleType("behaviorexpr");
			final HandleJassType iconuiType = globals.registerHandleType("iconui");

			// Warsmash Ability API 2 "Ability Builder ported to Jass"
			final HandleJassType abilitytypeleveldataType = globals.registerHandleType("abilitytypeleveldata");
			final HandleJassType targettypeType = globals.registerHandleType("targettype");
			final HandleJassType targettypesType = globals.registerHandleType("targettypes");
			final HandleJassType texttagconfigtypeType = globals.registerHandleType("texttagconfigtype");
			final HandleJassType activeabilityType = globals.registerHandleType("activeability");
			final HandleJassType localstoreType = globals.registerHandleType("localstore");
			final HandleJassType destructablebuffType = globals.registerHandleType("destructablebuff");
			final HandleJassType abtimeofdayeventType = globals.registerHandleType("abtimeofdayevent");
			final HandleJassType worldeditordatatypeType = globals.registerHandleType("worldeditordatatype");
			final HandleJassType gameobjectType = globals.registerHandleType("gameobject");
			final HandleJassType projectileType = globals.registerHandleType("projectile");
			final HandleJassType nonstackingstatbuffType = globals.registerHandleType("nonstackingstatbuff");
			final HandleJassType nonstackingstatbufftypeType = globals.registerHandleType("nonstackingstatbufftype");
			final HandleJassType datafieldletterType = globals.registerHandleType("datafieldletter");
			final HandleJassType autocasttypeType = globals.registerHandleType("autocasttype");
			final HandleJassType abconftypeType = globals.registerHandleType("abconftype");
			final HandleJassType abilitybuilderconfigurationType = globals
					.registerHandleType("abilitybuilderconfiguration");
			final HandleJassType abtimerType = globals.registerHandleType("abtimer");
			final HandleJassType abilitydisabletypeType = globals.registerHandleType("abilitydisabletype");
			final HandleJassType resourcetypeType = globals.registerHandleType("resourcetype");
			final HandleJassType intexprType = globals.registerHandleType("intexpr");

			// Warsmash Ability API 3
			final HandleJassType handlelistType = globals.registerHandleType("handlelist");
			final HandleJassType behaviorcategoryType = globals.registerHandleType("behaviorcategory");
			final HandleJassType abilitycategoryType = globals.registerHandleType("abilitycategory");
			final HandleJassType stringlistType = globals.registerHandleType("stringlist");
			final HandleJassType abilitytargetType = globals.registerHandleType("abilitytarget");
			final HandleJassType abilitytargetvisitorType = globals.registerHandleType("abilitytargetvisitor");

			final HandleJassType primarytagType = globals.registerHandleType("primarytag");
			final HandleJassType primarytagsType = globals.registerHandleType("primarytags");
			final HandleJassType secondarytagType = globals.registerHandleType("secondarytag");
			final HandleJassType secondarytagsType = globals.registerHandleType("secondarytags");

			final HandleJassType rangedbehaviorType = globals.registerHandleType("rangedbehavior");
			final HandleJassType abstractrangedbehaviorType = globals.registerHandleType("abstractrangedbehavior");

			ConversionNatives.registerTypingNatives(jassProgramVisitor, raceType, alliancetypeType, racepreferenceType, igamestateType,
					fgamestateType, playerstateType, playerscoreType, playergameresultType, unitstateType,
					aidifficultyType, gameeventType, playereventType, playeruniteventType, uniteventType, limitopType,
					widgeteventType, dialogeventType, unittypeType, gamespeedType, gamedifficultyType, gametypeType,
					mapflagType, mapvisibilityType, mapsettingType, mapdensityType, mapcontrolType, playerslotstateType,
					volumegroupType, camerafieldType, playercolorType, placementType, startlocprioType,
					raritycontrolType, blendmodeType, texmapflagsType, effecttypeType, fogstateType, versionType,
					itemtypeType, attacktypeType, damagetypeType, weapontypeType, soundtypeType, pathingtypeType,
					GameDataConstants.current().getRaceManager());
			ConversionNatives.registerConversionAndStringNatives(jassProgramVisitor, gameUI);
			final HandleIdAllocator configHandleIds = new HandleIdAllocator();
			ConfigNatives.register(jassProgramVisitor, mapConfig, startlocprioType, gametypeType, placementType,
					gamespeedType, gamedifficultyType, mapdensityType, locationType, playerType, playercolorType,
					mapcontrolType, playerslotstateType, mapConfig, () -> configHandleIds, gameUI);
			// Blizzard.j global initializers create timers and groups while the config phase loads it.
			jassProgramVisitor.getJassNativeManager().createNative("CreateTimer",
					(arguments, globalScope, triggerScope) -> new HandleJassValue(timerType,
							new CTimerJass(configHandleIds.createHandleId())));
			jassProgramVisitor.getJassNativeManager().createNative("CreateGroup",
					(arguments, globalScope, triggerScope) -> new HandleJassValue(groupType,
							new UnitGroup(configHandleIds.createHandleId())));
			// The map's own global initializers run in this phase too, and create these as well.
			jassProgramVisitor.getJassNativeManager().createNative("Location",
					(arguments, globalScope, triggerScope) -> new HandleJassValue(locationType,
							new LocationJass(arguments.get(0).visit(RealJassValueVisitor.getInstance()).floatValue(),
									arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue(),
									configHandleIds.createHandleId())));
			jassProgramVisitor.getJassNativeManager().createNative("CreateTrigger",
					(arguments, globalScope, triggerScope) -> new HandleJassValue(triggerType,
							configHandleIds.assign(new Trigger())));
			jassProgramVisitor.getJassNativeManager().createNative("CreateForce",
					(arguments, globalScope, triggerScope) -> new HandleJassValue(forceType,
							configHandleIds.assign(new CForce())));
			jassProgramVisitor.getJassNativeManager().createNative("CreateRegion",
					(arguments, globalScope, triggerScope) -> new HandleJassValue(regionType,
							configHandleIds.assign(new CRegion())));
			jassProgramVisitor.getJassNativeManager().createNative("Rect", (arguments, globalScope, triggerScope) -> {
				final float minx = arguments.get(0).visit(RealJassValueVisitor.getInstance()).floatValue();
				final float miny = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
				final float maxx = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
				final float maxy = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
				return new HandleJassValue(rectType,
						configHandleIds.assign(new CRect(minx, miny, maxx - minx, maxy - miny)));
			});
			new HashtableNatives(jassProgramVisitor, configHandleIds).register();
			new PoolNatives(jassProgramVisitor, configHandleIds).register();
			CampaignNatives.registerGameCacheStore(jassProgramVisitor);
			ReforgedInputNatives.registerClientSize(jassProgramVisitor);
			jassProgramVisitor.getJassNativeManager().setNoGame(true);
			// There is no screen in this phase; a dialog made here only holds what the script gives it.
			jassProgramVisitor.getJassNativeManager().createNative("DialogCreate",
					(arguments, globalScope, triggerScope) -> new HandleJassValue(dialogType,
							configHandleIds.assign(new CScriptDialog(globalScope, null, null))));
			jassProgramVisitor.getJassNativeManager().createNative("SetPlayerState",
					(arguments, globalScope, triggerScope) -> {
						final CBasePlayer player = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
						final CPlayerState whichPlayerState = nullable(arguments, 1,
								ObjectJassValueVisitor.getInstance());
						if ((player != null) && (whichPlayerState != null)) {
							player.setConfigPlayerState(whichPlayerState,
									arguments.get(2).visit(IntegerJassValueVisitor.getInstance()));
						}
						return null;
					});

		}

		private void scriptFailed(final Exception error) {
			if ((error != null) && (this.scriptError == null)) {
				this.scriptError = error;
			}
		}

		/** Why the scripts do not compile, or null. */
		public Exception getScriptError() {
			return this.scriptError;
		}

		public void config() {
			if (this.luaScript != null) {
				this.luaScript.runConfig();
				return;
			}
			try {
				final JassThread configThread = this.jassProgramVisitor.getGlobals().createThread("config",
						Collections.emptyList(), TriggerExecutionScope.EMPTY);
				this.jassProgramVisitor.getGlobals().runThreadUntilCompletion(configThread);
			}
			catch (final Exception exc) {
				// A script that does not compile defines no config function; the reason is what matters.
				throw new JassException(this.jassProgramVisitor.getGlobals(),
						"Exception on Line " + this.jassProgramVisitor.getGlobals().getLineNumber(),
						this.scriptError != null ? this.scriptError : exc);
			}
		}

		/** Lua keeps its memory outside the Java heap and what it calls in it, until it is told to let go. */
		@Override
		public void close() {
			if (this.luaScript != null) {
				this.luaScript.close();
				this.luaScript = null;
			}
		}

	}

	/** @param playersFile the bytes of the player's own file, read when the game data have none of that name */
	static void doPreloadScript(final DataSource dataSource, final byte[] playersFile, final Viewport uiViewport,
			final Scene uiScene,
			final War3MapViewer war3MapViewer, final String filename, final WarsmashUI meleeUI,
			final String[] originalFiles, final JassProgram jassProgramVisitor, final String mainFunction, final boolean runMain) {
		final Integer prevPtr = jassProgramVisitor.getGlobals().getUserFunctionInstructionPtr(mainFunction);
		try {
			final boolean inData = dataSource.graphicsIndependent().has(filename);
			if (!inData && (playersFile == null)) {
				throw new IOException("No preload file: " + filename);
			}
			try (InputStreamReader reader = new InputStreamReader(
					inData ? dataSource.graphicsIndependent().requireStream(filename)
							: new ByteArrayInputStream(playersFile),
					StandardCharsets.UTF_8)) {
				final SmashJassParser smashJassParser = new SmashJassParser(reader);
				smashJassParser.scanAndParse(filename, jassProgramVisitor);
			}
			jassProgramVisitor.initialize();
		}
		catch (final Exception e) {
			Log.error(e);
			JassLog.report(e);
		}
		final Integer loadedPtr = jassProgramVisitor.getGlobals().getUserFunctionInstructionPtr(mainFunction);
		war3MapViewer.addLoadedScript(new SavedGame.AiEntry(-1, filename, mainFunction));
		if (runMain && (prevPtr != loadedPtr)) {
			// else we didn't actually load a new fxn
			try {
				final JassThread preloadThread = jassProgramVisitor.getGlobals().createThread(mainFunction,
						Collections.emptyList(), TriggerExecutionScope.EMPTY);
				// The file's lines act before the next line of the script that called Preloader, which reads them back.
				jassProgramVisitor.getGlobals().runThreadUntilCompletion(preloadThread);
			}
			catch (final Exception e) {
				throw new JassException(jassProgramVisitor.getGlobals(), "Unable to run: " + filename, e);
			}
		}
	}

	private static final String AI_COMMON_SCRIPT = "Scripts\\common.ai";

	/** Measured: a map's common.ai in the archive root is the one its computer players run on, over a Scripts\\ one. */
	private static String aiCommonScript(final DataSource scripts) {
		return scripts.has("common.ai") ? "common.ai" : AI_COMMON_SCRIPT;
	}
	private static final Pattern AI_SCRIPT_LITERAL = Pattern.compile("\"([^\"\\r\\n]+\\.ai)\"",
			Pattern.CASE_INSENSITIVE);

	private static boolean isEngineScript(final String file) {
		final String lower = file.toLowerCase(Locale.US);
		return lower.endsWith("blizzard.j") || lower.endsWith("common.j");
	}

	/**
	 * The parse of an AI file, shared by every AI player of the game: parsing is the expensive part of starting a
	 * computer player.
	 */
	private static List<JassDefinitionBlock> parseAIFile(final DataSource scripts, final String aiFile,
			final JassProgram cacheOwner) throws IOException {
		final List<JassDefinitionBlock> cached = cacheOwner.getParsedBlocks(aiFile);
		if (cached != null) {
			return cached;
		}
		final List<JassDefinitionBlock> blocks = new ArrayList<>();
		final JassProgram collector = new JassProgram() {
			@Override
			public void addAll(final List<JassDefinitionBlock> parsed) {
				blocks.addAll(parsed);
			}
		};
		try (InputStreamReader reader = new InputStreamReader(scripts.requireStream(aiFile),
				StandardCharsets.UTF_8)) {
			new SmashJassParser(reader).scanAndParse(aiFile, collector);
		}
		cacheOwner.putParsedBlocks(aiFile, blocks);
		return blocks;
	}

	/**
	 * Lists the parses of what the map's own script says its computer players need while the map loads, not in the
	 * first game ticks, one entry for each so they can be told apart by a loading screen.
	 *
	 * @param parses receives the parses in the order they are to run
	 */
	private static void preparseAIScriptsPlan(final DataSource scripts, final String mapScriptPath,
			final List<Runnable> parses, final JassProgram jassProgram, final DataSource dataSource,
			final Viewport uiViewport, final Scene uiScene, final War3MapViewer war3MapViewer,
			final WarsmashUI meleeUI) throws IOException {
		boolean startsAI = false;
		final List<String> filenames = new ArrayList<>();
		// By line, as none of this goes over one: the text of a large map's script takes many megabytes.
		try (BufferedReader reader = new BufferedReader(
				new InputStreamReader(scripts.requireStream(mapScriptPath), StandardCharsets.UTF_8))) {
			final Matcher matcher = AI_SCRIPT_LITERAL.matcher("");
			String line;
			while ((line = reader.readLine()) != null) {
				startsAI = startsAI || line.contains("StartCampaignAI") || line.contains("StartMeleeAI")
						|| line.contains("MeleeStartingAI");
				if (line.indexOf('"') != -1) {
					matcher.reset(line);
					while (matcher.find()) {
						filenames.add(matcher.group(1));
					}
				}
			}
		}
		final String aiCommon = aiCommonScript(scripts);
		if (!startsAI || !scripts.has(aiCommon)) {
			return;
		}
		parses.add(() -> parseAIFileUnchecked(scripts, aiCommon, jassProgram));
		// The first computer player pays for the class loading of its natives; a throwaway one makes that
		// happen here. It is built like a real one and then dropped, so no game state is touched.
		parses.add(() -> {
			final JassProgram warm = new JassProgram();
			warm.inheritFrom(jassProgram);
			new JassAIEnvironment(warm, dataSource, uiViewport, uiScene, war3MapViewer.simulation, 0, meleeUI);
			AINatives.registerSharedCommonAIFunctions(warm, war3MapViewer, meleeUI, war3MapViewer.simulation);
		});
		for (final String filename : filenames) {
			final String scriptPath = scripts.has(filename) ? filename : "Scripts\\" + filename;
			if (scripts.has(scriptPath)) {
				parses.add(() -> parseAIFileUnchecked(scripts, scriptPath, jassProgram));
			}
		}
	}

	private static void parseAIFileUnchecked(final DataSource scripts, final String aiFile,
			final JassProgram cacheOwner) {
		try {
			parseAIFile(scripts, aiFile, cacheOwner);
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static void doAIScript(final DataSource dataSource, final Viewport uiViewport, final Scene uiScene,
			final War3MapViewer war3MapViewer, final CPlayer player, final String filename, final WarsmashUI meleeUI,
			final String[] originalFiles, final JassProgram jassProgramVisitor, final CSimulation game,
			final String mainFunction, final boolean runMain) {
		final JassProgram jassProgram = new JassProgram();
		jassProgram.inheritFrom(jassProgramVisitor);
		final JassAIEnvironment jassAIEnvironment = new JassAIEnvironment(jassProgram, dataSource, uiViewport, uiScene,
				game, player.getId(), meleeUI);
		// common.ai declares these again, so the AI program needs its own implementations.
		AINatives.registerSharedCommonAIFunctions(jassProgram, war3MapViewer, meleeUI, game);
		final Integer prevPtr = jassProgram.getGlobals().getUserFunctionInstructionPtr(mainFunction);
		// Blizzard.j names the melee scripts without their folder; every AI script runs on top of common.ai.
		final DataSource scripts = dataSource.graphicsIndependent();
		final String scriptPath = scripts.has(filename) ? filename : "Scripts\\" + filename;
		if (!scripts.has(scriptPath)) {
			// Measured: the original ignores an AI script that is not there.
			return;
		}
		try {
			for (final String aiFile : new String[] { aiCommonScript(scripts), scriptPath }) {
				jassProgram.addAll(parseAIFile(scripts, aiFile, jassProgramVisitor));
			}
			jassProgram.initialize();
		}
		catch (final IllegalStateException e) {
			// A syntax error is the script's, not the engine's: the original only reports that it did not compile.
			Log.warn("AI script " + scriptPath + " does not compile: " + e.getMessage());
			return;
		}
		catch (final Exception e) {
			// The original runs nothing of an AI script that does not compile, as with the map's own script.
			Log.error(e);
			JassLog.report(e);
			return;
		}
		final Integer loadedPtr = jassProgram.getGlobals().getUserFunctionInstructionPtr(mainFunction);
		if (runMain && (prevPtr != loadedPtr)) {
			// else we didn't actually load a new fxn
			try {
				final JassThread preloadThread = jassProgram.getGlobals().createThread(mainFunction,
						Collections.emptyList(), TriggerExecutionScope.EMPTY);
				jassProgram.getGlobals().queueThread(preloadThread);
			}
			catch (final Exception e) {
				throw new JassException(jassProgram.getGlobals(), "Unable to run: " + filename, e);
			}
		}
		jassAIEnvironment.setScript(filename, mainFunction);
		war3MapViewer.addLoadedScript(new SavedGame.AiEntry(player.getId(), filename, mainFunction));
		player.setAiScript(jassAIEnvironment);
	}

}
