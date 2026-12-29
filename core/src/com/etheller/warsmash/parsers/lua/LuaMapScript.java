package com.etheller.warsmash.parsers.lua;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collection;
import java.nio.charset.StandardCharsets;

import org.apache.commons.io.IOUtils;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.parsers.jass.BlizzardSupplement;
import com.etheller.warsmash.parsers.jass.CommonSupplement;
import com.etheller.warsmash.util.Log;

/**
 * The Lua script of a map (war3map.lua) with blizzard.j as Lua before it. Loading compiles both, so a script that does
 * not compile is known before the game starts; starting runs them and then the map's main or config function, on one
 * thread of the game.
 */
public final class LuaMapScript {
	private static final String[] MAP_SCRIPTS = { "war3map.lua", "Scripts\\war3map.lua" };
	private static final String[] JASS_MAP_SCRIPTS = { "war3map.j", "Scripts\\war3map.j" };
	private static final String[] COMMON = { "Scripts\\common.j", "common.j" };
	private static final String[] COMMON_AI = { "Scripts\\common.ai", "common.ai" };
	private static final String[] BLIZZARD = { "Scripts\\Blizzard.j", "Scripts\\blizzard.j", "Blizzard.j" };

	/**
	 * Runs as an engine chunk. A script written from JASS gets the arithmetic of the game's reals as the arguments of
	 * its chunk; a script of the map's own gets none.
	 */
	private static final String DRIVER = String.join("\n",
			"local arithmetic = {__ra, __rs, __rm, __rd, __req, __i2r, __href, __hkeep, __stop, __heq,"
					+ " __wc_variable}",
			"local function run(name, chunk, ...)",
			"  local ok, err = xpcall(chunk, __wc_traceback, ...)",
			"  if not ok then __report(name .. ': ' .. tostring(err)) end",
			"  return ok",
			"end",
			"local function map()",
			// Its functions come first: what can fail is the value of a variable, and main runs all the same.
			"  if __map_written then run('war3map.lua', __map, table.unpack(arithmetic)) return true end",
			"  return run('war3map.lua', __map)",
			"end",
			"function __start()",
			"  __early(true)",
			"  run('blizzard.j', __blizzard, table.unpack(arithmetic))",
			"  local loaded = map()",
			"  __early(false)",
			"  if loaded then",
			"    if main then run('main', main) else __report('war3map.lua has no main function') end",
			"  end",
			"end",
			"function __config()",
			"  run('blizzard.j', __blizzard, table.unpack(arithmetic))",
			"  if map() then",
			"    if config then run('config', config) else __report('war3map.lua has no config function') end",
			"  end",
			"end");

	private final LuaEnvironment environment;

	private LuaMapScript(final LuaEnvironment environment) {
		this.environment = environment;
	}

	/** Developer switch that makes maps with Lua scripts unplayable: -Dwarsmash.lua.disabled=true. */
	private static final String DISABLE_PROPERTY = "warsmash.lua.disabled";

	/** Lua scripts are run unless a developer turned them off or this system cannot load the Lua library. */
	public static boolean isEnabled() {
		return !Boolean.getBoolean(DISABLE_PROPERTY) && LuaState.isSupported();
	}

	/** True if the map has a Lua script and no JASS script. */
	public static boolean usesLua(final DataSource map) {
		return has(map, MAP_SCRIPTS) && !has(map, JASS_MAP_SCRIPTS);
	}

	private static boolean has(final DataSource source, final String[] paths) {
		for (final String path : paths) {
			if (source.has(path)) {
				return true;
			}
		}
		return false;
	}

	private static String read(final DataSource source, final String[] paths) throws IOException {
		return new String(readBytes(source, paths), StandardCharsets.UTF_8);
	}

	private static byte[] readBytes(final DataSource source, final String[] paths) throws IOException {
		for (final String path : paths) {
			if (source.has(path)) {
				try (InputStream stream = source.requireStream(path)) {
					return IOUtils.toByteArray(stream);
				}
			}
		}
		throw new IOException("The game data has none of " + String.join(", ", paths));
	}

	/**
	 * Blizzard.j as Lua, which the lobby writes for the map's settings and the game runs again. Only softly kept, as the
	 * compiled JASS scripts are, so that memory the game needs is never held for this.
	 */
	private static final class WrittenBlizzard {
		private final byte[] sources;
		private final boolean mapInJass;
		private final byte[] lua;

		private WrittenBlizzard(final byte[] sources, final boolean mapInJass, final byte[] lua) {
			this.sources = sources;
			this.mapInJass = mapInJass;
			this.lua = lua;
		}
	}

	private static SoftReference<WrittenBlizzard> writtenBlizzard = new SoftReference<>(null);

	/**
	 * @param mapInJass whether the map's script is JASS written out as Lua
	 * @param keep whether a later load will want it again (the lobby's), or it is the last (the game's)
	 */
	private static synchronized byte[] blizzardAsLua(final DataSource map, final boolean mapInJass, final boolean keep)
			throws IOException {
		final byte[] common = readBytes(map, COMMON);
		final byte[] blizzard = readBytes(map, BLIZZARD);
		final MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		}
		catch (final NoSuchAlgorithmException e) {
			throw new IOException(e);
		}
		digest.update((common.length + "\n").getBytes(StandardCharsets.UTF_8));
		digest.update(common);
		digest.update(blizzard);
		final byte[] sources = digest.digest();
		WrittenBlizzard written = writtenBlizzard.get();
		if ((written == null) || (written.mapInJass != mapInJass) || !Arrays.equals(written.sources, sources)) {
			final String commonFile = new String(common, StandardCharsets.UTF_8);
			final String commonText = commonFile + "\n" + CommonSupplement.missingFrom(commonFile);
			final String blizzardFile = new String(blizzard, StandardCharsets.UTF_8);
			final String blizzardText = blizzardFile + "\n" + BlizzardSupplement.missingFrom(commonFile, blizzardFile);
			final String text = mapInJass ? JassToLuaTranspiler.transpileForJassMap(commonText, blizzardText)
					: JassToLuaTranspiler.transpile(commonText, blizzardText);
			written = new WrittenBlizzard(sources, mapInJass, text.getBytes(StandardCharsets.UTF_8));
		}
		writtenBlizzard = new SoftReference<>(keep ? written : null);
		return written.lua;
	}

	/**
	 * @param map the map's data, which also finds the game's scripts
	 * @param globalScope the program the engine's natives and constants are in
	 * @throws IOException if a script file is missing
	 * @throws com.etheller.warsmash.lua.LuaSyntaxException if a script does not compile
	 */
	public static LuaMapScript load(final DataSource map, final GlobalScope globalScope,
			final LuaEnvironment.Host host) throws IOException {
		return load(map, globalScope, host, null, false);
	}

	/**
	 * @param natives the natives the game made code for, which the natives of common.ai use where the game has code
	 *            for them outside a computer player's script
	 * @param keep whether the game will load the same scripts again after this load (the lobby's)
	 */
	public static LuaMapScript load(final DataSource map, final GlobalScope globalScope,
			final LuaEnvironment.Host host, final com.etheller.interpreter.ast.function.JassNativeManager natives,
			final boolean keep) throws IOException {
		final byte[] mapScript;
		try (InputStream stream = map.requireStream(has(map, new String[] { MAP_SCRIPTS[0] }) ? MAP_SCRIPTS[0]
				: MAP_SCRIPTS[1])) {
			mapScript = withoutByteOrderMark(IOUtils.toByteArray(stream));
		}
		final boolean mapInJass = JassToLuaTranspiler.isWritten(mapScript);
		final byte[] blizzardLua = blizzardAsLua(map, mapInJass, keep);
		final LuaEnvironment environment = new LuaEnvironment(globalScope, host);
		try {
			if (has(map, COMMON_AI)) {
				environment.bindCommonAiNatives(read(map, COMMON_AI), natives);
			}
			environment.runEngineChunk(CommonSupplement.spellFieldsInLua(new String(mapScript, StandardCharsets.ISO_8859_1)));
			environment.defineChunk("__blizzard", blizzardLua, "blizzard.lua");
			environment.defineChunk("__map", mapScript, "war3map.lua");
			if (mapInJass) {
				environment.runEngineChunk("__map_written = true");
				environment.setMapInJass();
			}
			environment.runEngineChunk(DRIVER);
		}
		catch (final RuntimeException e) {
			environment.close();
			throw e;
		}
		return new LuaMapScript(environment);
	}

	/**
	 * Some map tools save the script with a UTF-8 byte order mark in front; Lua's own file loader skips one, its buffer
	 * loader does not.
	 */
	static byte[] withoutByteOrderMark(final byte[] script) {
		if ((script.length >= 3) && ((script[0] & 0xFF) == 0xEF) && ((script[1] & 0xFF) == 0xBB)
				&& ((script[2] & 0xFF) == 0xBF)) {
			return Arrays.copyOfRange(script, 3, script.length);
		}
		return script;
	}

	/** Which natives of the game's common.j the script can call; logged by the loader of a map. */
	public LuaNativeReport nativeReport(final DataSource map, final Collection<String> undeclaredByEngine)
			throws IOException {
		return LuaNativeReport.compute(read(map, COMMON), this.environment, undeclaredByEngine);
	}

	public LuaEnvironment getEnvironment() {
		return this.environment;
	}

	/** Starts blizzard.j, the script and its main function on a thread of the game; a wait there ends the thread. */
	public void start() {
		this.environment.queue(this.environment.getEngineFunction("__start"), true);
	}

	/** Runs blizzard.j, the script and its config function now. */
	public void runConfig() {
		Log.info("Lua script: config");
		this.environment.runNow(this.environment.getEngineFunction("__config"));
	}

	public void close() {
		this.environment.close();
	}
}
