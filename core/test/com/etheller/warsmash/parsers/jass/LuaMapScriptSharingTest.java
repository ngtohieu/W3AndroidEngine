package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.CompiledScripts;
import com.etheller.interpreter.ast.util.JassParseCache;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.parsers.lua.LuaMapScript;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;

/**
 * A map with a Lua script runs on common.j and Blizzard.j too: the game takes them as the lobby compiled them, as it
 * does for a map with a JASS script, and the script finds the same program.
 */
class LuaMapScriptSharingTest {
	private static final String[] FILES = { "Scripts\\common.j", "Scripts\\Blizzard.j", "Scripts\\war3map.j" };

	private final List<Jass2.ConfigEnvironment> lobbies = new ArrayList<>();

	@TempDir
	Path folder;

	@BeforeEach
	@AfterEach
	void forgetScripts() throws Exception {
		this.lobbies.forEach(Jass2.ConfigEnvironment::close);
		this.lobbies.clear();
		writtenBlizzard().set(null, new SoftReference<>(null));
		JassParseCache.takeCompiled("");
		for (final String file : FILES) {
			JassParseCache.forget(file);
		}
	}

	private static Field writtenBlizzard() throws NoSuchFieldException {
		final Field field = LuaMapScript.class.getDeclaredField("writtenBlizzard");
		field.setAccessible(true);
		return field;
	}

	private static Object keptBlizzard() throws Exception {
		return ((SoftReference<?>) writtenBlizzard().get(null)).get();
	}

	private static String common(final int size) {
		final StringBuilder text = new StringBuilder(String.join("\n", //
				"type agent extends handle", //
				"type thing extends agent", //
				"native Say takes string s returns nothing", //
				"native MakeThing takes integer id returns thing", //
				"native Add takes integer a, integer b returns integer", //
				""));
		for (int i = 0; i < size; i++) {
			text.append("native Native").append(i).append(" takes thing t, integer a, real b, string c returns integer\n");
		}
		text.append("globals\n    constant thing FIRST = MakeThing(1)\n");
		for (int i = 0; i < size; i++) {
			text.append("    constant integer CONSTANT_").append(i).append(" = ").append(i).append("\n");
		}
		return text.append("endglobals\n").toString();
	}

	private static String blizzard(final int size) {
		final StringBuilder text = new StringBuilder("globals\n    thing bj_thing = MakeThing(2)\n    integer bj_sum = 0\n");
		for (int i = 0; i < size; i++) {
			text.append("    integer array bj_list").append(i).append("\n");
		}
		text.append("endglobals\n");
		for (int i = 0; i < size; i++) {
			text.append(String.join("\n", //
					"function Step" + i + "BJ takes thing whichThing, integer count returns integer", //
					"    local integer index = 0", //
					"    local thing local_thing = null", //
					"    loop", //
					"        exitwhen index >= count", //
					"        if whichThing != null and local_thing == null then", //
					"            set local_thing = whichThing", //
					"            set bj_list" + i + "[index] = Add(index, " + i + ")", //
					"        endif", //
					"        set bj_sum = bj_sum + bj_list" + i + "[index]", //
					"        set index = index + 1", //
					"    endloop", //
					"    set local_thing = null", //
					"    return bj_sum", //
					"endfunction", //
					""));
		}
		return text.toString();
	}

	private static final String MAP = String.join("\n", //
			"kept = {FIRST, bj_thing}", //
			"function config() Say('config ' .. Step0BJ(FIRST, 3)) end", //
			"function main()", //
			"  Say('main ' .. Step1BJ(bj_thing, 4) .. ' ' .. tostring(kept[1] == FIRST) .. ' ' .. tostring(bj_thing))", //
			"end", //
			"function later()", //
			"  Say('later ' .. Step2BJ(kept[2], 2) .. ' ' .. bj_sum .. ' ' .. tostring(kept[1] == FIRST))", //
			"end", //
			"");

	private void write(final String name, final String text) throws IOException {
		Files.createDirectories(this.folder.resolve("Scripts"));
		Files.write(this.folder.resolve(name), text.getBytes(StandardCharsets.UTF_8));
	}

	private DataSource luaMap(final int size) throws IOException {
		write("Scripts/common.j", common(size));
		write("Scripts/Blizzard.j", blizzard(size));
		write("war3map.lua", MAP);
		return new FolderDataSource(this.folder);
	}

	private static byte[] bytes(final DataSource map, final String file) throws IOException {
		try (InputStream stream = map.getResourceAsStream(file)) {
			return IOUtils.toByteArray(stream);
		}
	}

	/** The game's program with its own natives, the way the loader of a game fills it. */
	private static final class Game implements AutoCloseable {
		final JassProgram program = new JassProgram();
		final List<String> said = new ArrayList<>();
		final LuaMapScript script;
		/** How long the program took to compile or to take over, without the script in Lua. */
		final long programNanos;

		Game(final DataSource map, final CompiledScripts compiled) throws Exception {
			final GlobalScope globals = this.program.getGlobalScope();
			final HandleJassType thing = globals.registerHandleType("thing");
			this.program.getJassNativeManager().createNative("Say", (arguments, scope, triggerScope) -> {
				this.said.add(arguments.get(0).visit(StringJassValueVisitor.getInstance()));
				return null;
			});
			this.program.getJassNativeManager().createNative("MakeThing",
					(arguments, scope, triggerScope) -> new HandleJassValue(thing, "thing " + arguments.get(0)
							.visit(com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor.getInstance())));
			this.program.getJassNativeManager().createNative("Add",
					(arguments, scope, triggerScope) -> com.etheller.interpreter.ast.value.IntegerJassValue
							.of(arguments.get(0).visit(RealJassValueVisitor.getInstance()).intValue()
									+ arguments.get(1).visit(RealJassValueVisitor.getInstance()).intValue()));
			final long start = System.nanoTime();
			if (compiled == null) {
				final byte[] common = bytes(map, FILES[0]);
				JassParseCache.parse(FILES[0], common, this.program, false);
				JassParseCache.parse(FILES[0] + "#supplement",
						CommonSupplement.missingFrom(new String(common, StandardCharsets.ISO_8859_1))
								.getBytes(StandardCharsets.ISO_8859_1),
						this.program, false);
				JassParseCache.parse(FILES[1], bytes(map, FILES[1]), this.program, false);
				JassParseCache.parse(FILES[1] + "#supplement",
						BlizzardSupplement.missingFrom(new String(common, StandardCharsets.ISO_8859_1),
								new String(bytes(map, FILES[1]), StandardCharsets.ISO_8859_1))
								.getBytes(StandardCharsets.ISO_8859_1),
						this.program, false);
			}
			else {
				this.program.useCompiledScripts(compiled);
			}
			this.program.initialize();
			this.programNanos = System.nanoTime() - start;
			this.script = LuaMapScript.load(map, globals, host());
		}

		void start() {
			this.script.start();
			this.program.getGlobalScope().runThreads();
		}

		LuaEnvironment lua() {
			return this.script.getEnvironment();
		}

		/** Everything the script's globals hold, by name; a native only says that it is one. */
		String globals() {
			lua().run("local keys = {} for k in pairs(_G) do keys[#keys + 1] = tostring(k) end table.sort(keys) "
					+ "for i, k in ipairs(keys) do local v = _G[k] keys[i] = k .. '=' .. (type(v) == 'function' and "
					+ "'function' or type(v) == 'table' and 'table' or tostring(v)) end Say(table.concat(keys, '\\n'))",
					"=globals");
			return this.said.remove(this.said.size() - 1);
		}

		/** What the program compiled, without the objects that are its own. */
		String compiledProgram() {
			final StringBuilder text = new StringBuilder();
			final GlobalScope globals = this.program.getGlobalScope();
			for (final JassInstruction instruction : globals.getInstructions()) {
				text.append(instruction.getClass().getSimpleName()).append('\n');
			}
			text.append(new java.util.TreeMap<>(globals.getFunctionInstructionPtrs()));
			for (int i = 0; globals.getGlobalName(i) != null; i++) {
				text.append('\n').append(globals.getGlobalName(i));
			}
			return text.toString();
		}

		@Override
		public void close() {
			this.script.close();
		}
	}

	private static LuaEnvironment.Host host() {
		return new LuaEnvironment.Host() {
			@Override
			public LuaRandomSource random() {
				return () -> 4;
			}

			@Override
			public void print(final String text) {
			}

			@Override
			public double gameSeconds() {
				return 0;
			}

			@Override
			public long startTimeSeconds() {
				return 1_000_000;
			}
		};
	}

	private Jass2.ConfigEnvironment lobby(final DataSource map) {
		final Jass2.ConfigEnvironment lobby = Jass2.loadConfig(map, null, null, null,
				new War3MapConfig(WarsmashConstants.MAX_PLAYERS), FILES);
		this.lobbies.add(lobby);
		return lobby;
	}

	@Test
	void aLobbyThatIsLeftLetsGoOfItsLua() throws Exception {
		final DataSource map = luaMap(5);
		lobby(map);
		final WeakReference<LuaEnvironment> lua = new WeakReference<>(
				((LuaMapScript) TestObjects.get(this.lobbies.get(0), "luaScript")).getEnvironment());
		assertNotNull(lua.get());
		this.lobbies.remove(0).close();
		for (int i = 0; (i < 20) && (lua.get() != null); i++) {
			System.gc();
			Thread.sleep(20);
		}
		assertNull(lua.get());
	}

	private static String fingerprint(final DataSource map) {
		final ScriptFiles files = ScriptFiles.read(map, FILES);
		return files == null ? null : files.fingerprint();
	}

	@Test
	void theLobbyCompilesTheEnginesScriptsOfALuaMapForTheGame() throws Exception {
		final DataSource map = luaMap(5);
		final Jass2.ConfigEnvironment lobby = lobby(map);
		assertNull(lobby.getScriptError());
		final String fingerprint = fingerprint(map);
		assertNotNull(fingerprint, "the script files are read together");
		final CompiledScripts compiled = JassParseCache.getCompiled(fingerprint);
		assertNotNull(compiled, "the lobby keeps what it compiled");
		assertEquals(2, compiled.getFiles().size());
		assertNull(lobby(map).getScriptError());
		assertSame(compiled, JassParseCache.getCompiled(fingerprint), "the next lobby takes it");
	}

	@Test
	void theLobbyWritesBlizzardJAsLuaForTheGame() throws Exception {
		final DataSource map = luaMap(5);
		assertNull(lobby(map).getScriptError());
		final Object kept = keptBlizzard();
		assertNotNull(kept);
		assertNull(lobby(map).getScriptError());
		assertSame(kept, keptBlizzard(), "the next lobby takes it");
		write("Scripts/Blizzard.j", blizzard(6));
		final DataSource changed = new FolderDataSource(this.folder);
		assertNull(lobby(changed).getScriptError());
		assertNotSame(kept, keptBlizzard(), "another Blizzard.j is written anew");
		try (Game game = new Game(changed, take(changed))) {
			game.start();
			assertTrue(game.said.get(0).startsWith("main 1 true thing: "), game.said.toString());
			assertNull(keptBlizzard(), "nothing is kept beside the game");
		}
	}

	@Test
	void theScriptFindsTheSameProgramAlsoAfterASaveAndLoad() throws Exception {
		final DataSource map = luaMap(5);
		lobby(map);
		final CompiledScripts compiled = JassParseCache.getCompiled(fingerprint(map));
		assertNotNull(compiled);
		final List<List<String>> said = new ArrayList<>();
		final List<String> globals = new ArrayList<>();
		final List<String> programs = new ArrayList<>();
		// Saved and loaded in each combination of a game that compiled and one that took the lobby's.
		for (final CompiledScripts[] use : new CompiledScripts[][] { { null, null }, { compiled, compiled },
				{ null, compiled }, { compiled, null } }) {
			try (Game game = new Game(map, use[0]); Game loaded = new Game(map, use[1])) {
				globals.add(game.globals());
				programs.add(game.compiledProgram());
				game.start();
				globals.add(game.globals());
				final LuaEnvironment.Snapshot snapshot = game.lua().capture();
				loaded.lua().restore(snapshot, new ArrayList<>());
				globals.add(loaded.globals());
				loaded.lua().run("later()", "=later");
				final List<String> all = new ArrayList<>(game.said);
				all.addAll(loaded.said);
				said.add(all);
			}
		}
		assertTrue(said.get(0).get(0).startsWith("main 1 true thing: "), said.toString());
		assertEquals("later 3 3 true", said.get(0).get(1));
		for (int i = 1; i < said.size(); i++) {
			assertEquals(said.get(0), said.get(i));
			assertEquals(programs.get(0), programs.get(i));
			assertEquals(globals.subList(0, 3), globals.subList(i * 3, (i * 3) + 3));
		}
	}

	@Test
	void otherFilesThatAreMissingAreStillLoadedOneByOne() throws Exception {
		final DataSource map = luaMap(1);
		Files.delete(this.folder.resolve("war3map.lua"));
		assertNull(ScriptFiles.read(new FolderDataSource(this.folder), FILES), "no script at all");
		write("war3map.lua", MAP);
		Files.delete(this.folder.resolve("Scripts/Blizzard.j"));
		assertNull(ScriptFiles.read(new FolderDataSource(this.folder), FILES), "no Blizzard.j");
	}

	private static long liveBytes() throws InterruptedException {
		for (int i = 0; i < 4; i++) {
			System.gc();
			Thread.sleep(30);
		}
		return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
	}

	private static CompiledScripts take(final DataSource map) {
		final String fingerprint = fingerprint(map);
		return fingerprint == null ? null : JassParseCache.takeCompiled(fingerprint);
	}

	private static long median(final long[] values) {
		final long[] sorted = values.clone();
		java.util.Arrays.sort(sorted);
		return sorted[sorted.length / 2];
	}

	/** Prints what the start of a map with a Lua script costs; scripts of about the size of the game's own. */
	@Test
	void speed() throws Exception {
		final DataSource map = luaMap(900);
		final int runs = 3;
		final long[] lobbyTime = new long[runs];
		final long[] gameTime = new long[runs];
		final long[] programTime = new long[runs];
		final long[] lobbyBytes = new long[runs];
		final long[] gameBytes = new long[runs];
		for (int run = 0; run < runs; run++) {
			forgetScripts();
			final long before = liveBytes();
			final long start = System.nanoTime();
			Jass2.ConfigEnvironment lobby = lobby(map);
			lobbyTime[run] = System.nanoTime() - start;
			lobbyBytes[run] = liveBytes() - before;
			this.lobbies.clear();
			lobby.close();
			lobby = null;
			final long gameStart = System.nanoTime();
			try (Game game = new Game(map, take(map))) {
				gameTime[run] = System.nanoTime() - gameStart;
				programTime[run] = game.programNanos;
				gameBytes[run] = liveBytes() - before;
			}
		}
		System.out.printf("LUA MAP START lobby %d us, game %d us, of that its program %d us,"
				+ " live with the lobby %d KB, with the game %d KB%n", median(lobbyTime) / 1000,
				median(gameTime) / 1000, median(programTime) / 1000, median(lobbyBytes) / 1024,
				median(gameBytes) / 1024);
	}
}
