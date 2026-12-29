package com.etheller.warsmash.parsers.lua;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.execution.ScriptWatch;
import com.etheller.interpreter.ast.function.JassParameter;
import com.etheller.interpreter.ast.function.NativeJassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.util.HandleReferences;
import com.etheller.interpreter.ast.util.JassNumbers;
import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.interpreter.ast.value.ArrayJassValue;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.lua.LuaCoroutine;
import com.etheller.warsmash.lua.LuaException;
import com.etheller.warsmash.lua.LuaFunction;
import com.etheller.warsmash.lua.LuaNativeError;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Runs the Lua script of a map beside the engine's JASS machinery: every native the engine has is a Lua global that
 * converts its arguments by the type common.j gives, and Lua functions are code that natives take. A Lua function runs
 * on a thread of the same queue the JASS threads run on, so a wait (TriggerSleepAction) suspends it as it suspends
 * JASS code.
 */
public final class LuaEnvironment implements AutoCloseable {
	/** What the environment needs from the game around it. */
	public interface Host {
		/** The random numbers of the game: math.random takes from them. */
		LuaRandomSource random();

		/** The text a script prints. */
		void print(String text);

		/** The seconds of game time, for os.clock. */
		double gameSeconds();

		/** The game's start in seconds since 1970 (UTC), for os.time and os.date. */
		long startTimeSeconds();

		/** How far the game's local time (os.date without "!") is ahead of UTC. */
		default int timeZoneOffsetSeconds() {
			return 0;
		}

		/**
		 * While the initializers of the globals run, the handles they make take the early ids of the handle table,
		 * as they do for JASS.
		 */
		default void setEarlyHandleIds(final boolean early) {
		}

		/** The destroyed objects whose ids were not given back yet. */
		default void forEachUnreturnedHandle(final Consumer<Object> action) {
		}

		/** Tells the listener of every object the game destroys, so the script can let go of it. */
		default void watchReleases(final Consumer<Object> listener) {
		}

		/** Whether an object a script ended goes later; the listener of the releases is told when it does. */
		default boolean isStillThere(final Object handle) {
			return false;
		}

		/** The id a script was given of the object, 0 for none. */
		default int handleIdOf(final Object handle) {
			return handle instanceof CHandle ? ((CHandle) handle).getHandleId() : 0;
		}

		/** The script let go of the object: the game's own tables of script handles let go of it too. */
		default void forgetHandle(final Object handle) {
		}

		/** True while the script runs in the lobby (its config function), where the game's natives do not exist. */
		default boolean isLobby() {
			return false;
		}
	}

	/**
	 * Functions that scripts get which are not natives, and the engine's own ones; they are registered in this order.
	 * It runs as an engine chunk: what it defines is the engine's, what scripts see is set on _G.
	 */
	private static final String BOOTSTRAP = String.join("\n",
			"local _G = _G function _G.__jarray(default)",
			"  return setmetatable({}, {__index = function() return default end})",
			"end",
			// Generated scripts keep their real globals in this table and fill it by calling it with a function.
			"do",
			"  local store = {}",
			"  globals = setmetatable({}, {",
			"    __index = function(t, k) local v = store[k] if v ~= nil then return v end return _G[k] end,",
			"    __newindex = function(t, k, v)",
			"      local old = store[k]",
			"      store[k] = v",
			"      if type(v) == 'number' then __wc_variable(k, old or 0.0, v) end",
			"    end,",
			"    __call = function(self, declare) declare(self) end})",
			"end",
			"_G.loadstring = nil",
			// The random numbers of a script are the game's: the same draws as GetRandomInt and GetRandomReal, and
			// the seed is the game's seed.
			"if SetRandomSeed and GetRandomInt and GetRandomReal then",
			"  local seed, int, real = SetRandomSeed, GetRandomInt, GetRandomReal",
			"  function math.randomseed(x) seed(x) end",
			"  function math.random(m, n)",
			"    if m == nil then return real(0, 1) end",
			"    if n == nil then return int(1, m) end",
			"    return int(m, n)",
			"  end",
			"end",
			// A function a native keeps as code has a count of what holds it; at zero it leaves the tables, which is
			// when it can be collected. Numbers are never reused, so a saved game and a replay agree on them.
			"function __wc_retain(id)",
			"  local refs = __wc.refs",
			"  refs[id] = (refs[id] or 0) + 1",
			"end",
			"function __wc_release(id)",
			"  local refs = __wc.refs",
			"  local n = (refs[id] or 0) - 1",
			"  if n > 0 then refs[id] = n return end",
			"  refs[id] = nil",
			"  local dropped = __wc.dropped",
			"  if dropped and dropped[id] then return end",
			"  local f = __wc.codes[id]",
			"  if f ~= nil then __wc.ids[f] = nil __wc.codes[id] = nil end",
			"end",
			// The conditions a trigger is asking all run, also when one destroys the trigger: the code of what was
			// destroyed stays until the game time has moved on.
			"function __wc_sweep()",
			"  local wc = __wc",
			"  for id in next, wc.dropped or {} do",
			"    if not wc.refs[id] then",
			"      local f = wc.codes[id]",
			"      if f ~= nil then wc.ids[f] = nil wc.codes[id] = nil end",
			"    end",
			"  end",
			"  wc.dropped = nil",
			"end",
			// What the objects of triggers hold. A condition or filter holds the code it was made with, a trigger's
			// action or condition holds its own share; they let go when the object or the trigger is destroyed.
			"function __wc_track(kind, a, b, r, id)",
			"  local wc = __wc",
			"  local owned = wc.owned or {}",
			"  wc.owned = owned",
			"  local shared = wc.shared or {}",
			"  wc.shared = shared",
			"  local function free(h)",
			"    local held = owned[h]",
			"    if held then",
			"      owned[h] = nil",
			"      wc.dropped = wc.dropped or {}",
			"      wc.dropped[held] = true",
			"      __wc_release(held)",
			"    end",
			"  end",
			"  local function lists(trigger)",
			"    local s = shared[trigger]",
			"    if not s then s = {actions = {}, conditions = {}} shared[trigger] = s end",
			"    return s",
			"  end",
			"  local function clear(list)",
			"    for i = 1, #list do free(list[i]) end",
			"    return {}",
			"  end",
			"  if kind == 1 then",
			"    if r and id then owned[r] = id end",
			"  elseif kind == 2 then",
			"    if r and id then owned[r] = id local s = lists(a) s.actions[#s.actions + 1] = r end",
			"  elseif kind == 3 then",
			"    local held = b and owned[b]",
			"    if r and held then",
			"      __wc_retain(held)",
			"      owned[r] = held",
			"      local s = lists(a)",
			"      s.conditions[#s.conditions + 1] = r",
			"    end",
			"  elseif kind == 4 then",
			"    if a then free(a) end",
			"  elseif kind == 5 then",
			"    if b then free(b) end",
			"  elseif kind == 6 then",
			"    local s = a and shared[a]",
			"    if s then s.actions = clear(s.actions) end",
			"  elseif kind == 7 then",
			"    local s = a and shared[a]",
			"    if s then s.conditions = clear(s.conditions) end",
			"  elseif kind == 8 then",
			"    local s = a and shared[a]",
			"    if s then",
			"      clear(s.actions)",
			"      clear(s.conditions)",
			"      shared[a] = nil",
			"    end",
			"  end",
			"end",
			"function __wc_stats()",
			"  local function count(t) local n = 0 for _ in pairs(t or {}) do n = n + 1 end return n end",
			"  return 'codes ' .. count(__wc.codes) .. ', refs ' .. count(__wc.refs) .. ', timers ' .. count(__wc.timers)",
			"    .. ', owned ' .. count(__wc.owned) .. ', triggers ' .. count(__wc.shared)",
			"end",
			// The code of each timer that was started with one; a timer keeps one handler.
			"function __wc_timer(timer, id)",
			"  local timers = __wc.timers",
			"  local old = timers[timer]",
			"  timers[timer] = id",
			"  if old then __wc_release(old) end",
			"  __wc.starts = __wc.starts + 1",
			"  return __wc.starts % 64 == 0",
			"end",
			"function __wc_timer_drop(timer)",
			"  local old = __wc.timers[timer]",
			"  if old then __wc.timers[timer] = nil __wc_release(old) end",
			"end",
			"function __wc_timer_keys()",
			"  local keys = {}",
			"  for k in pairs(__wc.timers) do keys[#keys + 1] = k end",
			"  table.sort(keys)",
			"  return keys",
			"end",
			// A saved game keeps the globals, the engine's table and the suspended coroutines: _G and the engine's
			// table themselves stay, their contents are copied.
			"function __wc_capture(threads)",
			"  local globals, engine = {}, {}",
			"  for k, v in next, _G do globals[k] = v end",
			"  for k, v in next, _ENV do if k ~= '__wc_perms' then engine[k] = v end end",
			"  return {globals = globals, engine = engine, threads = threads}",
			"end",
			"function __wc_restore(root)",
			"  local next, globals, engine = next, _G, _ENV",
			"  for k in next, globals do globals[k] = nil end",
			"  for k, v in next, root.globals do globals[k] = v end",
			// A save from before the engine's functions left the globals keeps them there, where its functions look
			// for them; only the state of the code comes over.
			"  for k, v in next, root.engine or {__wc = root.globals.__wc} do engine[k] = v end",
			"  return root.threads",
			"end",
			// The functions the game gives a script, by the names they have before any script runs: a script may keep
			// a native under another global (a hook that calls the old one), and a save names them as they were.
			"function __wc_freeze_perms()",
			"  local perms, names = {}, {'_G', 'coroutine', 'table', 'string', 'math', 'utf8', 'os', 'debug'}",
			"  local function add(lib, t)",
			"    for k, v in next, t do",
			"      if type(k) == 'string' and type(v) == 'function' and debug.getinfo(v, 'S').what == 'C' then",
			"        local name = 'wc.' .. lib .. '.' .. k",
			"        if perms[v] == nil or name < perms[v] then perms[v] = name end",
			"      end",
			"    end",
			"  end",
			"  for _, lib in ipairs(names) do",
			"    local t = lib == '_G' and _G or _G[lib]",
			"    if type(t) == 'table' then add(lib, t) end",
			"  end",
			// the engine's functions were globals once, and saves name them so
			"  add('_G', _ENV)",
			"  __wc_perms = perms",
			"end",
			"function __wc_fill_perms(into)",
			"  for f, name in next, __wc_perms do into[f] = name end",
			"end",
			// Newer scripts call this; the common.j of the game data does not declare it.
			"if UnitAlive == nil then",
			"  function _G.UnitAlive(id) return not IsUnitType(id, UNIT_TYPE_DEAD) and GetUnitTypeId(id) ~= 0 end",
			"end");

	/**
	 * FourCC as the game's helper file has it: on line 40 of luahelper.lua, and a text of fewer than four characters
	 * fails in its arithmetic on the missing byte.
	 */
	private static final String FOUR_CC = "\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n"
			+ "function FourCC(id) return string.byte(id, 1) * 16777216 + string.byte(id, 2) * 65536 + string.byte(id, 3) * 256 + string.byte(id, 4) end";

	/** What a native does with the code of the objects of triggers; the numbers are those of __wc_track. */
	private static final Map<String, Integer> CODE_OWNERSHIP = new java.util.HashMap<>();
	static {
		CODE_OWNERSHIP.put("Condition", 1);
		CODE_OWNERSHIP.put("Filter", 1);
		CODE_OWNERSHIP.put("TriggerAddAction", 2);
		CODE_OWNERSHIP.put("TriggerAddCondition", 3);
		CODE_OWNERSHIP.put("DestroyBoolExpr", 4);
		CODE_OWNERSHIP.put("DestroyCondition", 4);
		CODE_OWNERSHIP.put("DestroyFilter", 4);
		CODE_OWNERSHIP.put("TriggerRemoveAction", 5);
		CODE_OWNERSHIP.put("TriggerRemoveCondition", 5);
		CODE_OWNERSHIP.put("TriggerClearActions", 6);
		CODE_OWNERSHIP.put("TriggerClearConditions", 7);
		CODE_OWNERSHIP.put("DestroyTrigger", 8);
	}

	/** The number of the natives that end a condition; the ones from it on end what holds code. */
	private static final int DESTROYING = 4;

	/** Natives that end an object the way the Destroy ones do. */
	private static final Set<String> REMOVING_NATIVES = new java.util.HashSet<>(
			java.util.Arrays.asList("RemoveUnit", "RemoveItem", "RemoveDestructable", "RemoveLocation", "RemoveRect",
					"RemoveRegion", "RemoveWeatherEffect"));

	/** True for a native that ends the object it takes first: the script holds it no longer. */
	private static boolean destroysFirstArgument(final String name, final List<JassParameter> parameters) {
		return !parameters.isEmpty() && (parameters.get(0).getType() instanceof HandleJassType)
				&& (name.startsWith("Destroy") || REMOVING_NATIVES.contains(name));
	}

	private static final String[] SLEEPING_NATIVES = { "TriggerSleepAction", "TriggerWaitForSound", "TriggerSyncReady",
			"Sleep" };
	/** Natives that run their code at once and keep nothing of it. */
	private static final Set<String> CODE_ONLY_DURING_CALL = new java.util.HashSet<>(
			java.util.Arrays.asList("ForGroup", "ForForce", "EnumDestructablesInRect", "EnumItemsInRect"));
	/**
	 * The instructions one run of a script may take without a wait before it is stopped (a loop that never ends); 0 for
	 * no limit. The game's own Lua stops nothing that was tried (loops of 1e8 iterations, about 4e8 instructions, run
	 * to the end), so this is only the guard against a loop that never ends.
	 */
	private static final long OPERATION_LIMIT = Long.getLong("warsmash.lua.operations", 4_000_000_000L);

	/** Logs {@link #statistics()} once a minute of game time, to find what a long game keeps. */
	private static final boolean MEMORY_LOG = Boolean.getBoolean("warsmash.lua.memlog");

	/** Whether the script destroyed objects that held code, and when last. */
	private boolean codeDropped;
	private double codeDroppedAt;
	private double nextMemoryLog = Double.MAX_VALUE;
	private final LuaState lua;
	private final GlobalScope globalScope;
	private final Host host;
	private final LuaHandles handles = new LuaHandles();
	/**
	 * The scripts are JASS written out as Lua: their functions are always there, like the one condition the engine keeps
	 * for each, so what holds them is not counted.
	 */
	private boolean mapInJass;
	/** How many natives are running, and what the game destroyed while they ran. */
	private int callDepth;
	private final List<Object> pendingReleases = new ArrayList<>();
	private final Deque<LuaContinuation> running = new ArrayDeque<>();
	private final List<String> nativeNames = new ArrayList<>();
	private final java.util.Set<String> missingReported = new java.util.HashSet<>();
	/** The continuations that have a coroutine, in the order they got it. */
	private final Set<LuaContinuation> live = new LinkedHashSet<>();
	/** The engine's functions and tables that calls of natives need, by their references in the Lua state. */
	private int retainFunction;
	private int releaseFunction;
	private int trackFunction;
	private int timerFunction;
	private int codesTable;
	private int idsTable;
	/** The lists of arguments of the running natives, the outermost first, and spare ones. */
	private final List<List<JassValue>> argumentLists = new ArrayList<>();

	public LuaEnvironment(final GlobalScope globalScope, final Host host) {
		this.globalScope = globalScope;
		this.host = host;
		this.lua = new LuaState();
		this.lua.setRandomSource(host.random());
		this.lua.setPrintHandler(host::print);
		updateClock();
		this.lua.setOperationLimit(OPERATION_LIMIT);
		// The engine keeps the libraries of Lua for itself: a script may use their names for its own variables.
		this.lua.load("local libraries = {} for name, value in next, _G do "
				+ "if type(value) == 'table' and value ~= _G then local own = {} "
				+ "for k, v in next, value do own[k] = v end value = own end libraries[name] = value end "
				+ "return setmetatable({}, {__index = setmetatable(libraries, {__index = _G})})", "=wc");
		this.lua.call(0, 1);
		this.lua.setField(LuaState.REGISTRY_INDEX, ENGINE);
		runEngine("__wc = {codes = {}, ids = {}, count = 0, refs = {}, timers = {}, starts = 0}");
		bindNatives();
		this.lua.register("ExecuteFunc", this::executeFunc);
		registerEngine("__report", state -> {
			Log.error(state.getTop() > 0 ? state.display(1) : "script error");
			return 0;
		});
		runEngine(BOOTSTRAP);
		this.lua.run(FOUR_CC, "=luahelper.lua");
		registerArithmetic();
		registerEngine("__early", state -> {
			host.setEarlyHandleIds(state.toBoolean(1));
			return 0;
		});
		registerEngine("__wc_variable", state -> {
			this.globalScope.scriptVariableChanged(state.toStringValue(1), state.toNumber(2), state.toNumber(3));
			return 0;
		});
		registerEngine("__wc_tostring", state -> {
			// a handle prints as its type and a number, as the game's own handles do
			final HandleJassValue handle = this.handles.get(state.toLightUserdata(1));
			final String type = handle == null ? "userdata" : handle.getType().getName();
			state.pushString(type + ": " + String.format("%016X", 0x1FB8F8D0000L + (state.toLightUserdata(1) * 16)));
			return 1;
		});
		this.lua.load("local _ENV, handle = ... debug.setmetatable(handle, {__tostring = __wc_tostring})", "=wc");
		pushEngine();
		this.lua.pushLightUserdata(0);
		this.lua.call(2, 0);
		exportGlobals();
		this.nextMemoryLog = 0;
		runEngine("__wc_freeze_perms()");
		referEngine();
		runEngine(HIDDEN_LIBRARIES);
		host.watchReleases(this::gameReleased);
	}

	/**
	 * The game destroyed the object (a unit that decayed, a timer, an effect): the script no longer holds it.
	 *
	 * @return true if the script held it
	 */
	boolean released(final Object javaValue) {
		if (!this.handles.release(javaValue, this.host::handleIdOf)) {
			return false;
		}
		this.host.forgetHandle(javaValue);
		return true;
	}

	/** The game's own notice that an object is destroyed; while a native runs, it waits until the native is done. */
	private void gameReleased(final Object javaValue) {
		if (this.callDepth > 0) {
			this.pendingReleases.add(javaValue);
		}
		else {
			released(javaValue);
		}
	}

	private void releasePending() {
		if (this.pendingReleases.isEmpty()) {
			return;
		}
		final List<Object> pending = new ArrayList<>(this.pendingReleases);
		this.pendingReleases.clear();
		for (final Object javaValue : pending) {
			released(javaValue);
		}
	}

	/**
	 * Run by a wait before the thread yields: every transpiled local that points at a handle by its starting value
	 * only (its __c_ flag is false) counts that handle now, in the functions of the whole stack, as the interpreter does.
	 * A function with many locals has them, and their flags, in the table __l.
	 */
	private static final String SLEEP_COUNT = "__wc_count = (function() local getinfo, getlocal, setlocal, sub = "
			+ "debug.getinfo, debug.getlocal, debug.setlocal, string.sub local next = next "
			+ "return function() local level = 2 while getinfo(level, 'l') do "
			+ "local values, pending, i = {}, {}, 1 "
			+ "while true do local name, value = getlocal(level, i) if not name then break end "
			+ "if sub(name, 1, 4) == '__c_' then if value == false then pending[#pending + 1] = i end "
			+ "elseif name == '__l' then "
			+ "for k, v in next, value do if v == false and sub(k, 1, 4) == '__c_' then value[k] = true "
			+ "if value[sub(k, 5)] ~= nil then __href(nil, value[sub(k, 5)]) end end end "
			+ "else values[name] = value end i = i + 1 end "
			+ "for _, index in ipairs(pending) do local name = getlocal(level, index) "
			+ "local value = values[sub(name, 5)] if value ~= nil then __href(nil, value) end "
			+ "setlocal(level, index, true) end "
			+ "level = level + 1 end end end)() ";

	/**
	 * What the game's Lua does not have: no debug library and no collectgarbage. The engine keeps the traceback for its own
	 * error reports.
	 */
	private static final String HIDDEN_LIBRARIES = SLEEP_COUNT + "__wc_traceback = debug.traceback _G.debug = nil "
			+ "_G.collectgarbage = nil";

	/** The registry's key of the engine's own table: what it defines for itself, out of the script's globals. */
	private static final String ENGINE = "wc.engine";
	/** The registry's key of the numbers tables and functions got when they were made text. */
	private static final String PRINTED = "wc.objids";

	/** Pushes the engine's table, whose missing fields are read from the globals. */
	private void pushEngine() {
		this.lua.getField(LuaState.REGISTRY_INDEX, ENGINE);
	}

	/** Pushes the engine's value of the name. */
	private void getEngine(final String name) {
		pushEngine();
		this.lua.getField(-1, name);
		this.lua.remove(-2);
	}

	private void referEngine() {
		getEngine("__wc_retain");
		this.retainFunction = this.lua.reference();
		getEngine("__wc_release");
		this.releaseFunction = this.lua.reference();
		getEngine("__wc_track");
		this.trackFunction = this.lua.reference();
		getEngine("__wc_timer");
		this.timerFunction = this.lua.reference();
		getEngine("__wc");
		this.lua.getField(-1, "codes");
		this.codesTable = this.lua.reference();
		this.lua.getField(-1, "ids");
		this.idsTable = this.lua.reference();
		this.lua.pop(1);
	}

	/** A loaded game brings its own functions and tables of the engine. */
	private void referEngineAgain() {
		for (final int reference : new int[] { this.retainFunction, this.releaseFunction, this.trackFunction,
				this.timerFunction, this.codesTable, this.idsTable }) {
			this.lua.releaseReference(reference);
		}
		referEngine();
	}

	private void registerEngine(final String name, final LuaFunction function) {
		pushEngine();
		this.lua.pushFunction(function);
		this.lua.setField(-2, name);
		this.lua.pop(1);
	}

	/** Runs Lua text whose globals are the engine's table; the line numbers stay those of the text. */
	private void runEngine(final String code) {
		this.lua.load("local _ENV = ... " + code, "=wc");
		pushEngine();
		this.lua.call(1, 0);
	}

	/**
	 * The reals of transpiled JASS are the original game's software floats, which the script's own arithmetic is not:
	 * these do the arithmetic the interpreter does. They come last in the registration order.
	 */
	private void registerArithmetic() {
		registerEngine("__ra", state -> {
			return state.returnNumber(
					JassNumbers.round(JassNumbers.add(state.numberArgument(1), state.numberArgument(2))));
		});
		registerEngine("__rs", state -> {
			return state.returnNumber(
					JassNumbers.round(JassNumbers.subtract(state.numberArgument(1), state.numberArgument(2))));
		});
		registerEngine("__rm", state -> {
			return state.returnNumber(
					JassNumbers.round(JassNumbers.multiply(state.numberArgument(1), state.numberArgument(2))));
		});
		registerEngine("__rd", state -> {
			final double divisor = state.numberArgument(2);
			if (divisor == 0) {
				throw new LuaNativeError("division by zero");
			}
			return state.returnNumber(JassNumbers.round(JassNumbers.divide(state.numberArgument(1), divisor)));
		});
		registerEngine("__req", state -> {
			return state.returnBoolean(JassNumbers.equal(state.numberArgument(1), state.numberArgument(2)));
		});
		registerEngine("__i2r", state -> {
			return state.returnNumber(JassNumbers.fromInt((int) state.integerArgument(1)));
		});
		// The variables of transpiled JASS count the handles they point at, as the interpreter's do.
		registerEngine("__href", state -> {
			HandleReferences.replace(this.handles.objectOf(state.lightUserdataArgument(1)),
					this.handles.objectOf(state.lightUserdataArgument(2)));
			return 0;
		});
		registerEngine("__stop", state -> {
			throw new LuaNativeError("read of the variable " + state.toStringValue(1) + ", which was never set");
		});
		registerEngine("__heq", state -> {
			state.pushBoolean(isSameHandle(state.toLightUserdata(1), state.toLightUserdata(2)));
			return 1;
		});
		registerEngine("__hkeep", state -> {
			for (int i = 1; i <= state.argumentCount(); i++) {
				final Object handle = this.handles.objectOf(state.lightUserdataArgument(i));
				if (handle instanceof CAllocatedHandle) {
					HandleReferences.keepId((CAllocatedHandle) handle);
				}
			}
			return 0;
		});
	}

	/** The game keeps enum handles as plain integers and null as 0, so an enum of value 0 equals null. */
	private boolean isSameHandle(final long left, final long right) {
		if (left == right) {
			return true;
		}
		if ((left != 0) && (right != 0)) {
			// One constant the script has under two types.
			final Object object = this.handles.objectOf(left);
			return (object instanceof Enum) && (object == this.handles.objectOf(right));
		}
		final HandleJassValue handle = this.handles.get(left == 0 ? right : left);
		return (handle != null) && handle.getType().isEnumZero(handle.getJavaValue());
	}

	/** The scripts are JASS written out as Lua: natives take and give null texts, and make nothing of no code. */
	void setMapInJass() {
		this.mapInJass = true;
		this.handles.setReuseIds(true);
	}

	LuaState lua() {
		return this.lua;
	}

	public GlobalScope getGlobalScope() {
		return this.globalScope;
	}

	LuaHandles handles() {
		return this.handles;
	}

	@Override
	public void close() {
		this.lua.close();
	}

	/** Advances the clock scripts see (os.clock) to the time of the game. */
	public void updateClock() {
		final double seconds = this.host.gameSeconds();
		if (this.codeDropped && (seconds != this.codeDroppedAt)) {
			sweepDroppedCode();
		}
		this.lua.setClock(this.host.startTimeSeconds() + (long) seconds, this.host.timeZoneOffsetSeconds(), seconds);
		if (MEMORY_LOG && (seconds >= this.nextMemoryLog)) {
			this.nextMemoryLog = seconds + 60;
			Log.info("Lua memory at " + (int) seconds + " s: " + statistics());
		}
	}

	/** The functions of the triggers and conditions that were destroyed go, if nothing else holds them. */
	private void sweepDroppedCode() {
		this.codeDropped = false;
		getEngine("__wc_sweep");
		this.lua.call(0, 0);
	}

	/** What the script holds: its memory in kilobytes, the functions kept as code, the handles it has met. */
	public String statistics() {
		final long kilobytes = this.lua.getMemoryUsed() / 1024;
		getEngine("__wc_stats");
		this.lua.call(0, 1);
		final String counts = this.lua.toStringValue(-1);
		this.lua.pop(1);
		return kilobytes + " KB, " + counts + ", handles " + this.handles.liveSize() + " of "
				+ this.handles.size() + " (" + this.handles.heldByType() + ")";
	}

	// --- natives

	private void bindNatives() {
		// By id, which is the order common.j declares them in: the same on every run, which a saved game relies on.
		final Map<Integer, String> byId = new TreeMap<>();
		for (final Map.Entry<String, Integer> entry : this.globalScope.getNativeIds().entrySet()) {
			byId.put(entry.getValue(), entry.getKey());
		}
		for (final Map.Entry<Integer, String> entry : byId.entrySet()) {
			final NativeJassFunction function = this.globalScope.getNativeById(entry.getKey());
			if ((function == null) || "ExecuteFunc".equals(entry.getValue())) {
				continue;
			}
			if ((function.getImplementation() == null) && !this.host.isLobby()) {
				continue;
			}
			if (function.getImplementation() == null) {
				// A script's top level calls natives while the lobby reads it (Filter, Condition, ...), before the
				// game's natives exist; those calls do nothing.
				final String missing = entry.getValue();
				this.nativeNames.add(missing);
				this.lua.register(missing, state -> {
					if (this.missingReported.add(missing)) {
						Log.warn("Lua: native " + missing + " is not implemented; the call does nothing");
					}
					state.setTop(0);
					return 0;
				});
				continue;
			}
			this.nativeNames.add(entry.getValue());
			this.lua.register(entry.getValue(), new LuaNative(function));
		}
	}

	private static final java.util.regex.Pattern COMMON_AI_NATIVE = java.util.regex.Pattern
			.compile("^\\s*native\\s+(\\w+)\\s+takes\\s+(.*?)\\s+returns\\s+(\\w+)", java.util.regex.Pattern.MULTILINE);

	/**
	 * The natives common.ai declares are globals of the script too. The ones the game has code for outside a computer
	 * player's script (Sleep, the Debug and DisplayText ones) run that code; the others act on the script of one computer
	 * player, which a map's script is not, so a call from it does nothing and reads as nothing.
	 *
	 * @param commonAi the text of common.ai
	 * @param natives the natives the game made code for, or null
	 * @return the names that were added
	 */
	public List<String> bindCommonAiNatives(final String commonAi,
			final com.etheller.interpreter.ast.function.JassNativeManager natives) {
		final List<String> added = new ArrayList<>();
		final java.util.regex.Matcher matcher = COMMON_AI_NATIVE.matcher(commonAi);
		while (matcher.find()) {
			final String name = matcher.group(1);
			this.lua.getGlobal(name);
			final boolean exists = this.lua.type(-1) != LuaState.TYPE_NIL;
			this.lua.pop(1);
			if (exists) {
				continue;
			}
			final List<JassParameter> parameters = new ArrayList<>();
			final JassType returnType;
			try {
				final String takes = matcher.group(2).trim();
				if (!"nothing".equals(takes)) {
					for (final String part : takes.split(",")) {
						final String[] words = part.trim().split("\\s+");
						parameters.add(new JassParameter(this.globalScope.parseType(words[0]), words[1]));
					}
				}
				returnType = this.globalScope.parseType(matcher.group(3));
			}
			catch (final RuntimeException e) {
				Log.warn("Lua: common.ai native " + name + " has a type the game does not know: " + e.getMessage());
				continue;
			}
			com.etheller.interpreter.ast.function.JassFunction code = natives == null ? null
					: natives.getUndeclaredNative(name);
			if (code == null) {
				code = (arguments, scope, trigger) -> {
					if (this.missingReported.add(name)) {
						Log.warn("Lua: common.ai native " + name
								+ " acts on a computer player's script; the call from a map script does nothing");
					}
					return returnType == JassType.NOTHING ? null : returnType.getNullValue();
				};
			}
			this.lua.register(name, new LuaNative(new NativeJassFunction(parameters, returnType, name, code)));
			added.add(name);
		}
		if (!added.isEmpty()) {
			// a saved game names the functions the game gives a script, as __wc_freeze_perms does for the others
			runEngine("for name in ('" + String.join(",", added) + "'):gmatch('[^,]+') do local f = _G[name] "
					+ "if __wc_perms[f] == nil then __wc_perms[f] = 'wc._G.' .. name end end");
		}
		return added;
	}

	private final class LuaNative implements LuaFunction {
		private final NativeJassFunction function;
		private final String name;
		private final List<JassParameter> parameters;
		private final boolean sleeps;
		private final int[] codeParameters;
		private final boolean duringCall;
		private final boolean timerStart;
		private final int ownership;
		private final boolean makesCodeObject;
		private final boolean destroys;
		private final boolean handleIdOf;

		LuaNative(final NativeJassFunction function) {
			this.function = function;
			this.name = function.getName();
			this.parameters = function.getParameters();
			boolean isSleeping = false;
			for (final String sleeping : SLEEPING_NATIVES) {
				isSleeping |= sleeping.equals(this.name);
			}
			this.sleeps = isSleeping;
			final List<Integer> codes = new ArrayList<>();
			for (int i = 0; i < this.parameters.size(); i++) {
				if (this.parameters.get(i).getType() == JassType.CODE) {
					codes.add(i);
				}
			}
			this.codeParameters = codes.stream().mapToInt(Integer::intValue).toArray();
			this.duringCall = CODE_ONLY_DURING_CALL.contains(this.name);
			this.timerStart = "TimerStart".equals(this.name);
			this.ownership = CODE_OWNERSHIP.getOrDefault(this.name, 0);
			this.makesCodeObject = (this.ownership >= 1) && (this.ownership <= 3);
			this.destroys = destroysFirstArgument(this.name, this.parameters);
			this.handleIdOf = "GetHandleId".equals(this.name);
		}

		@Override
		public int call(final LuaState state) {
			final int count = this.parameters.size();
			final int given = state.argumentCount();
			if (this.handleIdOf && (given >= 1) && (state.argumentType(1) == LuaState.TYPE_LIGHTUSERDATA)
					&& LuaEnvironment.this.handles.isReleased(state.lightUserdataArgument(1))) {
				// The object is gone, but a script still keys its tables by the id the object had.
				return state.returnInteger(
						LuaEnvironment.this.handles.releasedHandleId(state.lightUserdataArgument(1)));
			}
			// one list for each native that runs in another; no native keeps the one it gets
			final int depth = LuaEnvironment.this.callDepth;
			if (depth == LuaEnvironment.this.argumentLists.size()) {
				LuaEnvironment.this.argumentLists.add(new ArrayList<>());
			}
			final List<JassValue> arguments = LuaEnvironment.this.argumentLists.get(depth);
			// what a call left that failed at one of its arguments
			arguments.clear();
			for (int i = 0; i < count; i++) {
				arguments.add(toNativeArgument(this.name, this.parameters.get(i).getType(), i + 1, i < given));
			}
			final LuaContinuation active = LuaEnvironment.this.running.peek();
			if (this.sleeps && ((active == null) || !state.isRunning(active.getCoroutine()))) {
				if ("TriggerSyncReady".equals(this.name)) {
					// it does not wait where nothing can, as in a condition
					state.setTop(0);
					return 0;
				}
				throw new LuaNativeError("cannot wait in " + this.name + " outside the function the thread runs");
			}
			final List<LuaCodeJassValue> held = holdCode(arguments);
			final JassThread current = LuaEnvironment.this.globalScope.getCurrentThread();
			final TriggerExecutionScope scope = current == null ? TriggerExecutionScope.EMPTY : current.triggerScope;
			final JassValue result;
			// What the game destroys during the call is let go of after it, once the call has used the numbers.
			LuaEnvironment.this.callDepth++;
			try {
				try {
					final ScriptWatch watch = LuaEnvironment.this.globalScope.getScriptWatch();
					if (watch == null) {
						result = this.function.call(arguments, LuaEnvironment.this.globalScope, scope);
					}
					else {
						final long before = watch.beforeNative();
						result = this.function.call(arguments, LuaEnvironment.this.globalScope, scope);
						watch.afterNative("a Lua function", this.name, before);
					}
				}
				finally {
					if (this.duringCall) {
						for (final LuaCodeJassValue code : held) {
							releaseCode(code.getId());
						}
					}
				}
				if ((this.ownership == 1) && isSet(result)) {
					// One function has one condition: made again after it was destroyed, it is there again.
					LuaEnvironment.this.handles.giveAgain((HandleJassValue) result);
				}
				if (!LuaEnvironment.this.mapInJass) {
					followCode(arguments, result, held);
				}
				if (this.destroys && isSet(arguments.get(0))) {
					final Object destroyed = ((HandleJassValue) arguments.get(0)).getJavaValue();
					if (!LuaEnvironment.this.host.isStillThere(destroyed)) {
						released(destroyed);
					}
				}
			}
			finally {
				arguments.clear();
				if (--LuaEnvironment.this.callDepth == 0) {
					releasePending();
				}
			}
			final boolean yields = this.sleeps && (active != null) && (current != null)
					&& (current == active.getThread()) && current.isSleeping();
			final JassValue returned = this.makesCodeObject && !LuaEnvironment.this.mapInJass
					? withoutNullObject(result) : result;
			if (!yields) {
				return returnJassValue(returned);
			}
			state.setTop(0);
			getEngine("__wc_count");
			state.call(0, 0);
			return state.yield(pushJassValue(returned) ? 1 : 0);
		}

		/** Notes what this call made hold a function, or let go of one. */
		private void followCode(final List<JassValue> arguments, final JassValue result,
				final List<LuaCodeJassValue> held) {
			if (this.timerStart) {
				keepTimerCode(arguments, held);
			}
			else if ("DestroyTimer".equals(this.name)) {
				forgetTimerCode(arguments);
			}
			else if (this.ownership != 0) {
				trackCode(this.ownership, arguments, result, held);
			}
		}

		/**
		 * The functions this call takes as code are held for the call; a native that keeps one (a timer, a trigger)
		 * holds it from here on, as nothing else releases it.
		 */
		private List<LuaCodeJassValue> holdCode(final List<JassValue> arguments) {
			if ((this.codeParameters.length == 0) || LuaEnvironment.this.mapInJass) {
				return Collections.emptyList();
			}
			final List<LuaCodeJassValue> held = new ArrayList<>(this.codeParameters.length);
			for (final int index : this.codeParameters) {
				if (arguments.get(index) instanceof LuaCodeJassValue) {
					final LuaCodeJassValue code = (LuaCodeJassValue) arguments.get(index);
					retainCode(code.getId());
					held.add(code);
				}
			}
			return held;
		}
	}

	/**
	 * The natives that make an object of the code a trigger holds give one even when the trigger or the code is missing:
	 * a script gets a handle of its own, never nil, from Condition, Filter, TriggerAddAction and TriggerAddCondition.
	 * One that only finds such an object (in a hashtable) gives nil where there is none, as a JASS script reads null.
	 */
	private static JassValue withoutNullObject(final JassValue result) {
		if ((result instanceof HandleJassValue) && (((HandleJassValue) result).getJavaValue() == null)) {
			return new HandleJassValue((HandleJassType) ((HandleJassValue) result).getType(), new Object());
		}
		return result;
	}

	/** Tells the script which object holds the code of a call, or which holds are let go. */
	private void trackCode(final int kind, final List<JassValue> arguments, final JassValue result,
			final List<LuaCodeJassValue> held) {
		if (kind >= DESTROYING) {
			this.codeDropped = true;
			this.codeDroppedAt = this.host.gameSeconds();
		}
		this.lua.pushReference(this.trackFunction);
		this.lua.pushInteger(kind);
		for (int i = 0; i < 2; i++) {
			if ((i < arguments.size()) && isSet(arguments.get(i))) {
				this.lua.pushInteger(this.handles.idOf((HandleJassValue) arguments.get(i)));
			}
			else {
				this.lua.pushNil();
			}
		}
		if (isSet(result)) {
			this.lua.pushInteger(this.handles.idOf((HandleJassValue) result));
		}
		else {
			this.lua.pushNil();
		}
		if (held.isEmpty()) {
			this.lua.pushNil();
		}
		else {
			this.lua.pushInteger(held.get(0).getId());
		}
		this.lua.call(5, 0);
	}

	private void retainCode(final int id) {
		if (this.mapInJass) {
			return;
		}
		this.lua.callReference(this.retainFunction, id);
	}

	/** A thread that runs the function holds it until the thread ends. */
	void holdFunction(final int id) {
		retainCode(id);
	}

	void releaseCode(final int id) {
		if (this.mapInJass) {
			return;
		}
		this.lua.callReference(this.releaseFunction, id);
	}

	private static boolean isSet(final JassValue value) {
		return (value instanceof HandleJassValue) && (((HandleJassValue) value).getJavaValue() != null);
	}

	/** A timer holds the code it was started with until it is started again, destroyed, or has run out. */
	private void keepTimerCode(final List<JassValue> arguments, final List<LuaCodeJassValue> held) {
		if (!isSet(arguments.get(0))) {
			for (final LuaCodeJassValue code : held) {
				releaseCode(code.getId());
			}
			return;
		}
		this.lua.pushReference(this.timerFunction);
		this.lua.pushInteger(this.handles.idOf((HandleJassValue) arguments.get(0)));
		if (held.isEmpty()) {
			this.lua.pushNil();
		}
		else {
			this.lua.pushInteger(held.get(0).getId());
		}
		this.lua.call(2, 1);
		final boolean sweep = this.lua.toBoolean(-1);
		this.lua.pop(1);
		if (sweep) {
			sweepTimers();
		}
	}

	private void forgetTimerCode(final List<JassValue> arguments) {
		if (isSet(arguments.get(0))) {
			getEngine("__wc_timer_drop");
			this.lua.pushInteger(this.handles.idOf((HandleJassValue) arguments.get(0)));
			this.lua.call(1, 0);
		}
	}

	/** Lets go of the code of the timers that have run out; they cannot start it again. */
	private void sweepTimers() {
		getEngine("__wc_timer_keys");
		this.lua.call(0, 1);
		final int keys = this.lua.getTop();
		final int count = (int) this.lua.rawLength(keys);
		final List<Long> expired = new ArrayList<>();
		for (int i = 1; i <= count; i++) {
			this.lua.getIndex(keys, i);
			final long number = this.lua.toInteger(-1);
			this.lua.pop(1);
			final HandleJassValue handle = this.handles.get(number);
			if ((handle != null) && (handle.getJavaValue() instanceof CTimer)) {
				final CTimer timer = (CTimer) handle.getJavaValue();
				if (!timer.isRunning() && !timer.isPaused() && !timer.isRepeats()) {
					expired.add(number);
				}
			}
		}
		this.lua.pop(1);
		for (final long number : expired) {
			getEngine("__wc_timer_drop");
			this.lua.pushInteger(number);
			this.lua.call(1, 0);
		}
	}

	private JassValue toNativeArgument(final String nativeName, final JassType type, final int index,
			final boolean given) {
		final int luaType = given ? this.lua.argumentType(index) : LuaState.TYPE_NIL;
		final boolean numeric = given && ((luaType == LuaState.TYPE_NUMBER)
				|| ((luaType == LuaState.TYPE_STRING) && this.lua.isNumber(index)));
		if (type == JassType.INTEGER) {
			if (numeric) {
				if ((luaType == LuaState.TYPE_NUMBER) && this.lua.isIntegerArgument(index)) {
					return IntegerJassValue.of((int) this.lua.integerArgument(index));
				}
				final double number = this.lua.numberArgument(index);
				// Lua's integers have 64 bits, of which a native takes the lower 32.
				if ((number != Math.floor(number)) || (number < -0x1p63) || (number >= 0x1p63)) {
					throw new LuaNativeError("bad argument #" + index + " to '" + nativeName
							+ "' (number has no integer representation)");
				}
				return IntegerJassValue.of((int) (long) number);
			}
			throw badArgument(nativeName, index, "number", luaType, given);
		}
		if (type == JassType.REAL) {
			if (numeric) {
				return RealJassValue.of(this.lua.numberArgument(index));
			}
			throw badArgument(nativeName, index, "number", luaType, given);
		}
		if (type == JassType.STRING) {
			if ((luaType == LuaState.TYPE_STRING) || (luaType == LuaState.TYPE_NUMBER)) {
				return StringJassValue.of(fromLuaBytes(this.lua.toBytes(index)));
			}
			if (this.mapInJass && (luaType == LuaState.TYPE_NIL)) {
				return JassType.STRING.getNullValue();
			}
			throw badArgument(nativeName, index, "string", luaType, given);
		}
		if (type == JassType.BOOLEAN) {
			return BooleanJassValue.of(this.lua.booleanArgument(index));
		}
		if (type == JassType.CODE) {
			if (luaType == LuaState.TYPE_FUNCTION) {
				return new LuaCodeJassValue(this, codeFor(index));
			}
			if (luaType == LuaState.TYPE_NIL) {
				return null;
			}
			throw badArgument(nativeName, index, "function", luaType, given);
		}
		if (type instanceof HandleJassType) {
			final HandleJassType handleType = (HandleJassType) type;
			if (luaType == LuaState.TYPE_NIL) {
				return handleType.getNullValue();
			}
			if (luaType == LuaState.TYPE_LIGHTUSERDATA) {
				final long number = this.lua.lightUserdataArgument(index);
				final HandleJassValue handle = this.handles.as(number, handleType);
				if (handle != null) {
					return handle;
				}
				if (this.handles.isReleased(number)) {
					return handleType.getNullValue();
				}
			}
			// the game's own message names the handle type and nothing else
			throw new LuaNativeError("bad argument #" + index + " to '" + nativeName + "' (" + handleType.getName()
					+ " expected)");
		}
		return null;
	}

	private static String fromLuaBytes(final byte[] bytes) {
		return JassStrings.fromBytes(bytes, 0, bytes.length);
	}

	private static LuaNativeError badArgument(final String nativeName, final int index, final String expected,
			final int luaType, final boolean given) {
		final String[] names = { "nil", "boolean", "userdata", "number", "string", "table", "function", "userdata",
				"thread" };
		return new LuaNativeError("bad argument #" + index + " to '" + nativeName + "' (" + expected + " expected, got "
				+ (given && (luaType >= 0) && (luaType < names.length) ? names[luaType] : "no value") + ")");
	}

	/**
	 * Gives the script the result of a native: what is no object of Lua crosses with the return.
	 *
	 * @return what the Java function has to return
	 */
	private int returnJassValue(final JassValue value) {
		if (value instanceof IntegerJassValue) {
			return this.lua.returnInteger(((IntegerJassValue) value).getValue());
		}
		if (value instanceof RealJassValue) {
			return this.lua.returnNumber(((RealJassValue) value).getValue());
		}
		if (value instanceof BooleanJassValue) {
			return this.lua.returnBoolean(((BooleanJassValue) value).getValue());
		}
		if (value instanceof HandleJassValue) {
			final HandleJassValue handle = (HandleJassValue) value;
			return handle.getJavaValue() == null ? this.lua.returnNil()
					: this.lua.returnLightUserdata(this.handles.idOf(handle));
		}
		if (value == null) {
			return 0;
		}
		this.lua.setTop(0);
		pushJassValue(value);
		return 1;
	}

	/**
	 * Pushes the value for the script.
	 *
	 * @return false if there was no value to push (a native with no result)
	 */
	boolean pushJassValue(final JassValue value) {
		if (value == null) {
			return false;
		}
		if (value instanceof IntegerJassValue) {
			this.lua.pushInteger(((IntegerJassValue) value).getValue());
		}
		else if (value instanceof RealJassValue) {
			this.lua.pushNumber(((RealJassValue) value).getValue());
		}
		else if (value instanceof BooleanJassValue) {
			this.lua.pushBoolean(((BooleanJassValue) value).getValue());
		}
		else if (value instanceof StringJassValue) {
			final String string = ((StringJassValue) value).getValue();
			if ((string == null) && this.mapInJass) {
				this.lua.pushNil();
			}
			else if (string == null) {
				// the game's Lua gives an empty text where a native has no string
				this.lua.pushBytes(new byte[0]);
			}
			else {
				this.lua.pushBytes(JassStrings.toBytes(string));
			}
		}
		else if (value instanceof HandleJassValue) {
			final HandleJassValue handle = (HandleJassValue) value;
			if (handle.getJavaValue() == null) {
				this.lua.pushNil();
			}
			else {
				this.lua.pushLightUserdata(this.handles.idOf(handle));
			}
		}
		else if (value instanceof LuaCodeJassValue) {
			pushCode(((LuaCodeJassValue) value).getId());
		}
		else {
			this.lua.pushNil();
		}
		return true;
	}

	/** The value at the stack index as a JASS value, by what it is. */
	JassValue toJassValue(final int index) {
		switch (this.lua.type(index)) {
		case LuaState.TYPE_BOOLEAN:
			return BooleanJassValue.of(this.lua.toBoolean(index));
		case LuaState.TYPE_NUMBER:
			return this.lua.isInteger(index) ? IntegerJassValue.of((int) this.lua.toInteger(index))
					: RealJassValue.of(this.lua.toNumber(index));
		case LuaState.TYPE_STRING:
			return StringJassValue.of(fromLuaBytes(this.lua.toBytes(index)));
		case LuaState.TYPE_LIGHTUSERDATA:
			return this.handles.valueOf(this.lua.toLightUserdata(index));
		case LuaState.TYPE_FUNCTION:
			return new LuaCodeJassValue(this, codeFor(index));
		default:
			return BooleanJassValue.FALSE;
		}
	}

	/** What the coroutine that has just finished returned, as a JASS value by what it is. */
	JassValue firstResult() {
		switch (this.lua.firstType()) {
		case LuaState.TYPE_BOOLEAN:
			return BooleanJassValue.of(this.lua.firstInteger() != 0);
		case LuaState.TYPE_NUMBER:
			return this.lua.isFirstInteger() ? IntegerJassValue.of((int) this.lua.firstInteger())
					: RealJassValue.of(this.lua.firstNumber());
		case LuaState.TYPE_LIGHTUSERDATA:
			return this.handles.valueOf(this.lua.firstInteger());
		case LuaState.TYPE_NIL:
			return BooleanJassValue.FALSE;
		default:
			return toJassValue(-1);
		}
	}

	private int executeFunc(final LuaState state) {
		if (this.mapInJass && (state.type(1) == LuaState.TYPE_NIL)) {
			return 0;
		}
		if ((state.getTop() < 1) || (state.type(1) != LuaState.TYPE_STRING)) {
			throw new LuaNativeError("bad argument #1 to 'ExecuteFunc' (string expected)");
		}
		final String name = state.toStringValue(1);
		final LuaCodeJassValue code = this.mapInJass ? getScriptFunction(name) : getGlobalFunction(name);
		if (code == null) {
			Log.info("ExecuteFunc (\"" + name + "\"): no such function");
		}
		else {
			final JassThread current = this.globalScope.getCurrentThread();
			this.globalScope.runThreadUntilSleep(this.globalScope.createThread(code,
					current == null ? TriggerExecutionScope.EMPTY : current.triggerScope));
		}
		return 0;
	}

	/** The globals common.j defines (constants such as UNIT_TYPE_HERO) as globals of the script. */
	private void exportGlobals() {
		final Map<Integer, String> byId = new TreeMap<>();
		for (final Map.Entry<String, Integer> entry : this.globalScope.getGlobalIds().entrySet()) {
			byId.put(entry.getValue(), entry.getKey());
		}
		for (final Map.Entry<Integer, String> entry : byId.entrySet()) {
			final JassValue value = this.globalScope.getGlobalById(entry.getKey());
			if ((value == null) || (value instanceof ArrayJassValue) || (value instanceof CodeJassValue)) {
				continue;
			}
			if (pushJassValue(value)) {
				this.lua.setGlobal(entry.getValue());
			}
		}
	}

	// --- Lua functions as code

	/** The number of the function at the stack index; the same function always gets the same number. */
	int codeFor(final int functionIndex) {
		final int absolute = functionIndex < 0 ? this.lua.getTop() + functionIndex + 1 : functionIndex;
		this.lua.pushReference(this.idsTable);
		this.lua.pushValue(absolute);
		if (this.lua.getTable(-2) == LuaState.TYPE_NUMBER) {
			final int id = (int) this.lua.toInteger(-1);
			this.lua.pop(2);
			return id;
		}
		this.lua.pop(2);
		getEngine("__wc");
		this.lua.getField(-1, "ids");
		this.lua.getField(-2, "count");
		final int id = (int) this.lua.toInteger(-1) + 1;
		this.lua.pop(1);
		this.lua.pushInteger(id);
		this.lua.setField(-3, "count");
		this.lua.pushValue(absolute);
		this.lua.pushInteger(id);
		this.lua.setTable(-3);
		this.lua.getField(-2, "codes");
		this.lua.pushValue(absolute);
		this.lua.setIndex(-2, id);
		this.lua.pop(3);
		return id;
	}

	/** Pushes the function with the number. */
	void pushCode(final int id) {
		this.lua.pushReference(this.codesTable);
		this.lua.getIndex(-1, id);
		this.lua.remove(-2);
	}

	/** A coroutine that will run the function with the number. */
	LuaCoroutine newCoroutine(final int id) {
		return this.lua.newCoroutineOf(this.codesTable, id);
	}

	// --- running scripts

	/**
	 * Compiles a chunk as a function that can be run as code.
	 *
	 * @throws com.etheller.warsmash.lua.LuaSyntaxException if the text does not compile
	 */
	public LuaCodeJassValue loadChunk(final byte[] source, final String chunkName) {
		this.lua.load(source, "=" + chunkName);
		final int id = codeFor(-1);
		this.lua.pop(1);
		return new LuaCodeJassValue(this, id);
	}

	/** Compiles the text and keeps the function under this name in the engine's table, which scripts do not see. */
	public void defineChunk(final String name, final byte[] source, final String chunkName) {
		this.lua.load(source, "=" + chunkName);
		pushEngine();
		this.lua.pushValue(-2);
		this.lua.setField(-2, name);
		this.lua.pop(2);
	}

	/** Runs Lua text whose globals are the engine's table, where it defines the engine's own functions. */
	public void runEngineChunk(final String code) {
		runEngine(code);
	}

	/** The function a script defines under the name; null for a native, which ExecuteFunc in JASS does not find. */
	private LuaCodeJassValue getScriptFunction(final String name) {
		getEngine("__wc_perms");
		this.lua.getGlobal(name);
		if (this.lua.type(-1) != LuaState.TYPE_FUNCTION) {
			this.lua.pop(2);
			return null;
		}
		this.lua.pushValue(-1);
		this.lua.getTable(-3);
		final boolean isNative = this.lua.type(-1) != LuaState.TYPE_NIL;
		this.lua.pop(1);
		this.lua.remove(-2);
		if (isNative) {
			this.lua.pop(1);
			return null;
		}
		return functionOnTop();
	}

	/** The global function of the script with this name, or null. */
	public LuaCodeJassValue getGlobalFunction(final String name) {
		this.lua.getGlobal(name);
		return functionOnTop();
	}

	/** The engine's function of this name, or null. */
	public LuaCodeJassValue getEngineFunction(final String name) {
		getEngine(name);
		return functionOnTop();
	}

	private LuaCodeJassValue functionOnTop() {
		try {
			if (this.lua.type(-1) != LuaState.TYPE_FUNCTION) {
				return null;
			}
			return new LuaCodeJassValue(this, codeFor(-1));
		}
		finally {
			this.lua.pop(1);
		}
	}

	/**
	 * Runs the function on a thread now, until it ends or waits; a wait stops it for good, as it does in the map's
	 * main function of JASS.
	 */
	public void runNow(final LuaCodeJassValue code) {
		final JassThread thread = this.globalScope.createThread(code, TriggerExecutionScope.EMPTY);
		thread.setSleepEndsThread(true);
		this.globalScope.runThreadUntilCompletion(thread);
	}

	/** Starts the function on a thread of the queue. */
	public void queue(final LuaCodeJassValue code, final boolean sleepEndsThread) {
		final JassThread thread = this.globalScope.createThread(code, TriggerExecutionScope.EMPTY);
		thread.setSleepEndsThread(sleepEndsThread);
		this.globalScope.queueThread(thread);
	}

	void started(final LuaContinuation continuation) {
		this.live.add(continuation);
	}

	void finished(final LuaContinuation continuation) {
		this.live.remove(continuation);
	}

	/** What a saved game keeps of the script: the Lua state and the engine objects the script holds. */
	public static final class Snapshot {
		byte[] state;
		List<HandleJassValue> handles;
		/** The handle ids the destroyed objects of the numbers had; null in saves from before they were let go. */
		int[] releasedHandleIds;
	}

	/**
	 * The script's state for a save: the globals, everything they lead to, the coroutines of the threads that wait. The
	 * continuations of the threads get the place of their coroutine in it. Call it between steps, not from the script.
	 */
	public Snapshot capture() {
		sweepDroppedCode();
		final int base = this.lua.getTop();
		final long objects = this.lua.objectCount();
		final List<LuaContinuation> waiting = new ArrayList<>(this.live);
		getEngine("__wc_capture");
		this.lua.newTable();
		for (int i = 0; i < waiting.size(); i++) {
			this.lua.pushCoroutine(waiting.get(i).getCoroutine());
			this.lua.setIndex(-2, i + 1);
			waiting.get(i).setSaveIndex(i + 1);
		}
		this.lua.call(1, 1);
		final int root = this.lua.getTop();
		captureOrder(root);
		final int permanents = pushPermanents();
		final Snapshot snapshot = new Snapshot();
		snapshot.state = this.lua.persist(root, permanents, objects);
		snapshot.handles = this.handles.snapshot();
		snapshot.releasedHandleIds = this.handles.snapshotReleasedIds();
		this.lua.setTop(base);
		return snapshot;
	}

	/**
	 * The globals in their order with their metatable, the metatables all strings and all handles have, and the numbers
	 * of the objects that were made text.
	 */
	private void captureOrder(final int root) {
		this.lua.getGlobal("_G");
		this.lua.copyTable(-1);
		this.lua.setField(root, "globals");
		this.lua.setTop(root);
		this.lua.pushString("");
		if (this.lua.getMetatable(-1)) {
			this.lua.setField(root, "strings");
		}
		this.lua.pushLightUserdata(0);
		if (this.lua.getMetatable(-1)) {
			this.lua.setField(root, "handles");
		}
		this.lua.getField(LuaState.REGISTRY_INDEX, PRINTED);
		this.lua.setField(root, "printed");
		this.lua.setTop(root);
	}

	private void restoreOrder(final int root) {
		if (this.lua.getField(root, "strings") == LuaState.TYPE_NIL) {
			// A save from before these were kept.
			this.lua.setTop(root);
			return;
		}
		this.lua.pushString("");
		this.lua.pushValue(-2);
		this.lua.setMetatable(-2);
		this.lua.pushLightUserdata(0);
		this.lua.getField(root, "handles");
		this.lua.setMetatable(-2);
		this.lua.getField(root, "printed");
		this.lua.setField(LuaState.REGISTRY_INDEX, PRINTED);
		this.lua.getGlobal("_G");
		final int globals = this.lua.getTop();
		this.lua.getField(root, "globals");
		if (this.lua.getMetatable(-1)) {
			this.lua.setMetatable(globals);
		}
		this.lua.exchangeTables(globals, -1);
		this.lua.setTop(root);
	}

	/** The table that keeps the globals table itself out of the bytes: the loading side puts its own there. */
	private int pushPermanents() {
		this.lua.newTable();
		this.lua.getGlobal("_G");
		this.lua.pushString("wc.globals");
		this.lua.setTable(-3);
		pushEngine();
		this.lua.pushString(ENGINE);
		this.lua.setTable(-3);
		getEngine("__wc_fill_perms");
		this.lua.pushValue(-2);
		this.lua.call(1, 0);
		return this.lua.getTop();
	}

	/**
	 * Puts the state of a save in place of the script's: the globals take the saved values, and each continuation that
	 * the save held gets its coroutine back.
	 *
	 * @param continuations the continuations of the threads the save held
	 */
	public void restore(final Snapshot snapshot, final Collection<LuaContinuation> continuations) {
		final int base = this.lua.getTop();
		this.live.clear();
		final long objects = this.lua.objectCount();
		final int permanents = pushPermanents();
		this.lua.unpersist(snapshot.state, permanents, objects);
		final int root = this.lua.getTop();
		getEngine("__wc_restore");
		this.lua.pushValue(root);
		this.lua.call(1, 1);
		referEngineAgain();
		restoreOrder(root);
		this.lua.getField(root, "threads");
		final int threads = this.lua.getTop();
		final Map<Integer, LuaCoroutine> coroutines = new java.util.HashMap<>();
		final int count = (int) this.lua.rawLength(threads);
		for (int i = 1; i <= count; i++) {
			this.lua.getIndex(threads, i);
			coroutines.put(i, this.lua.toCoroutine(-1));
			this.lua.pop(1);
		}
		for (final LuaContinuation continuation : continuations) {
			final LuaCoroutine coroutine = coroutines.get(continuation.getSaveIndex());
			if (coroutine != null) {
				continuation.attach(coroutine);
			}
		}
		this.handles.restore(snapshot.handles, snapshot.releasedHandleIds);
		this.host.forEachUnreturnedHandle(this.handles::notReturned);
		for (final TriggerBooleanExpression condition : this.globalScope.getFunctionBoolExprs()) {
			if (condition instanceof CHandle) {
				this.handles.notReturned(condition);
			}
		}
		// The loaded game has a handle allocator of its own.
		this.host.watchReleases(this::gameReleased);
		this.lua.setTop(base);
	}

	void enter(final LuaContinuation continuation) {
		this.running.push(continuation);
	}

	void leave(final LuaContinuation continuation) {
		this.running.pop();
	}

	/** The names of the natives the script has, in the order they were registered. */
	public List<String> getNativeNames() {
		return Collections.unmodifiableList(this.nativeNames);
	}

	/** Runs Lua text as a chunk on the caller's stack; for tests and tools. */
	public void run(final String code, final String chunkName) {
		this.lua.run(code, chunkName);
	}

	public LuaState getLuaState() {
		return this.lua;
	}
}
