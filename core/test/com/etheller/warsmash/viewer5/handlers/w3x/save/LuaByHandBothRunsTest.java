package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/**
 * What only a script written in Lua by hand can do: coroutines, protected calls, metatables, the libraries of Lua. Two
 * runs say the same, and so does a game saved after any of its first steps and loaded.
 */
@NoSurvivedErrors.Expected("Threads that end by an error")
class LuaByHandBothRunsTest {
	private static final int END = 90;

	private static final String NATIVES = String.join("\n", "type group extends agent", "type event extends agent",
			"type triggercondition extends agent", "type triggeraction extends handle",
			"type conditionfunc extends boolexpr", "type filterfunc extends boolexpr",
			"native ExecuteFunc takes string f returns nothing", "native TriggerSleepAction takes real r returns nothing",
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition",
			"native Condition takes code c returns conditionfunc", "native Filter takes code c returns filterfunc",
			"native TriggerExecute takes trigger t returns nothing",
			"native TriggerEvaluate takes trigger t returns boolean",
			"native DestroyTrigger takes trigger t returns nothing",
			"native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native DestroyTimer takes timer t returns nothing", "native CreateGroup takes nothing returns group",
			"native GroupAddUnit takes group g, unit u returns nothing",
			"native DestroyGroup takes group g returns nothing", "native ForGroup takes group g, code c returns nothing",
			"native GetEnumUnit takes nothing returns unit",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native RemoveUnit takes unit u returns nothing", "native KillUnit takes unit u returns nothing",
			"native GetUnitX takes unit u returns real", "native SetUnitX takes unit u, real x returns nothing",
			"native GetRandomInt takes integer a, integer b returns integer",
			"native GetRandomReal takes real a, real b returns real", "native SetRandomSeed takes integer s returns nothing",
			"native GetUnitTypeId takes unit u returns integer", "native S2I takes string s returns integer",
			"native SubString takes string s, integer a, integer b returns string", "");

	private static final Map<String, String> STORIES = new LinkedHashMap<>();

	private static void story(final String name, final String... lines) {
		STORIES.put(name, String.join("\n", lines));
	}

	static {
		story("waitInCoroutines", "local g = one()",
				"local function try(where, f) local ok, what = pcall(f) say(where, ok, what) end",
				"local function own() local c = coroutine.wrap(function() TriggerSleepAction(0) return 'slept' end) return c() end",
				"try('plain', own)", "ForGroup(g, function() try('group', own) end)",
				"ForGroup(g, function() try('wait in group', function() TriggerSleepAction(0) end) end)",
				"local t = CreateTrigger()", "TriggerAddCondition(t, Condition(function() try('condition', own) return true end))",
				"TriggerAddAction(t, function() try('action', own) TriggerSleepAction(0) say('after the wait') end)",
				"say(TriggerEvaluate(t)) TriggerExecute(t)",
				"local c = coroutine.create(function() ForGroup(g, function() say('in', tostring(GetEnumUnit() == unit)) end) return 1 end)",
				"say(coroutine.resume(c)) say(coroutine.status(c)) say(coroutine.resume(c))");
		story("yieldToTheEngine", "local g = one()",
				"ForGroup(g, function() say('before') say(pcall(coroutine.yield, 1)) say('after') end) say('group done')",
				"local t = CreateTrigger()",
				"TriggerAddAction(t, function() say('acts') coroutine.yield(7) say('acts again') end)",
				"TriggerAddCondition(t, Condition(function() say('asked') coroutine.yield(true) return true end))",
				"say(TriggerEvaluate(t)) TriggerExecute(t) say('done')", "coroutine.yield() say('main again')");
		story("resumeAWaitingThread", "local me = coroutine.running() say(coroutine.isyieldable(), coroutine.status(me))",
				"after(0.12, function() say('resumed', coroutine.status(me)) say(pcall(coroutine.resume, me, 5)) say(coroutine.status(me)) end)",
				"say(pcall(coroutine.resume, me))", "TriggerSleepAction(0.3) say('woke') TriggerSleepAction(0.2) say('woke again')");
		story("waitInsideProtected", "say(pcall(function() TriggerSleepAction(0.1) say('a') TriggerSleepAction(0.1) error('late') end))",
				"say(xpcall(function() TriggerSleepAction(0.1) error({}) end, function(e) return type(e) end))",
				"say(pcall(pcall, pcall, function() TriggerSleepAction(0.1) error() end))");
		story("waitInMetamethods",
				"local m = setmetatable({}, {__index = function(t, k) TriggerSleepAction(0.1) return k .. '!' end,",
				" __newindex = function(t, k, v) TriggerSleepAction(0.1) rawset(t, k, v) end, __call = function(s, x) TriggerSleepAction(0) return x + 1 end,",
				" __eq = function() TriggerSleepAction(0) return true end, __lt = function() TriggerSleepAction(0) return true end,",
				" __concat = function(a, b) TriggerSleepAction(0) return 'joined' end, __len = function() TriggerSleepAction(0) return 9 end,",
				" __pairs = function(t) TriggerSleepAction(0.1) return function(_, k) if not k then TriggerSleepAction(0) return 1, 2 end end, t end})",
				"say(m.a) m.b = 4 say(m.b, m(1), m == setmetatable({}, getmetatable(m)), m < m, m .. 'x', #m)",
				"say(pcall(function() for k, v in pairs(m) do say(k, v) end end))", "say(pcall(tostring, setmetatable({}, {__tostring = function() TriggerSleepAction(0) return 'x' end})))");
		story("pairsOrder", "local t = {} for i = 1, 12 do t['k' .. i] = i t[i * 7] = i t[{}] = i end t.k5 = nil t[14] = nil",
				"for k, v in pairs(t) do say(type(k), v) TriggerSleepAction(0) end",
				"for k, v in pairs(t) do say(type(k), v) end");
		story("waitInLoops", "for w in string.gmatch('one two three', '%a+') do say(w) TriggerSleepAction(0.1) end",
				"for i, v in ipairs({5, 6, 7}) do say(i, v) TriggerSleepAction(0.05) end",
				"for i, v in ipairs(setmetatable({}, {__index = function(t, i) if i < 3 then return i * 2 end end})) do say(i, v) TriggerSleepAction(0) end",
				"for _, c in utf8.codes('aä') do say(c) TriggerSleepAction(0) end",
				"for i = 1.0, 2.0, 0.5 do say(i) TriggerSleepAction(0) end");
		story("waitWhereLuaCannot", "say(pcall(table.sort, {3, 2, 1}, function(a, b) TriggerSleepAction(0) return a < b end))",
				"say(pcall(string.gsub, 'abc', '%a', function(c) TriggerSleepAction(0) return 'x' end))",
				"say(pcall(load, function() TriggerSleepAction(0) return nil end))", "say('goes on')");
		story("keptIterators", "local words = string.gmatch('a b c d e f g h', '%a') local n = 0",
				"local codes, s, at = utf8.codes('abcdefgh') local step, list, i = ipairs({9, 8, 7, 6, 5, 4, 3, 2, 1})",
				"every(8, function() local v at = codes(s, at) i, v = step(list, i) say(words(), at, i, v) end)");
		story("errors", "local g = one()", "for _, what in ipairs({'text', 5, 5.5, true, {}, unit}) do",
				" local ok, e = pcall(error, what) say(ok, type(e), e == what) ok, e = pcall(error, what, 2) say(ok, e == what) end",
				"say(pcall(error)) say(select('#', pcall(error, nil)))",
				"ForGroup(g, function() say(pcall(error, 'inner', 1)) error('lost') end) say('after the group')",
				"say(pcall(function() ForGroup(g, function() error('thrown') end) return 'kept' end))",
				"say(pcall(function() local x = nil; return x.y end)) say(pcall(function() return {} + 1 end))",
				"say(pcall(function() return unit.x end)) say(pcall(function() return unit < unit end)) say(pcall(function() return #unit end))",
				"say(xpcall(function() error('a') end, function(e) error('b') end))",
				"say(xpcall(function() error('a') end, function(e) ForGroup(g, function() say('handler asks') end) return e end))",
				"say(pcall(string.rep)) say(pcall(setmetatable, 1, 2)) say(pcall(assert, false, 'said')) say(pcall(assert, nil)) say(pcall(assert))",
				"local function deep(n) return n + deep(n + 1) end local ok, e = pcall(deep, 1) say(ok, #tostring(e) > 0)");
		story("nativesWrong", "for _, bad in ipairs({'x', 1, 1.5, true, {}, print, unit, '12', '0x10'}) do",
				" say(type(bad), pcall(GetUnitX, bad)) say(pcall(I2S, bad)) say(pcall(R2S, bad)) say(pcall(CreateUnit, bad, bad, bad, bad, bad)) end",
				"say(pcall(GetUnitX)) say(pcall(GetUnitX, nil)) say(pcall(GetUnitX, unit, 1, 2)) say(pcall(I2S, 2^53)) say(pcall(I2S, 1/0)) say(pcall(I2S, 0/0)) say(pcall(I2S, -2^31 - 1))",
				"say(pcall(ForGroup, one(), 5)) say(pcall(ForGroup, one(), nil)) say(pcall(ForGroup, one(), 'Say')) say(pcall(TimerStart, nil, 1, false, nil))",
				"say(pcall(SubString, 'abc', -5, 99)) say(pcall(S2I, '12abc')) say(pcall(ExecuteFunc, 'nothingThere')) say(pcall(TriggerSleepAction, 'x'))");
		story("metatablesAndHandles", "local other = CreateUnit(Player(0), FourCC('x001'), 700, 700, 0)",
				"local data = setmetatable({}, {__index = function(t, u) return 'unit ' .. GetHandleId(u) - GetHandleId(unit) end})",
				"local weak = setmetatable({[other] = {other}, [unit] = {unit}}, {__mode = 'k'})",
				"local P = {} P.__index = P P.__eq = function(a, b) return a.u == b.u end P.__lt = function(a, b) return GetUnitX(a.u) < GetUnitX(b.u) end",
				"P.__tostring = function(p) return 'P' .. R2S(GetUnitX(p.u)) end P.__gc = function() Say('collected') end",
				"local a, b, c = setmetatable({u = unit}, P), setmetatable({u = other}, P), setmetatable({u = unit}, P)",
				"local proxy = setmetatable({}, {__newindex = function(t, k, v) rawset(t, k, v) say('set', v) end, __metatable = 'locked'})",
				"every(8, function(n) SetUnitX(other, 700 + n * 10) proxy[n] = n say(data[unit], data[other], a == b, a == c, b < a, tostring(b))",
				" say(getmetatable(proxy), pcall(setmetatable, proxy, {})) for u, l in pairs(weak) do say(u == l[1], u == unit) end",
				" if n == 5 then RemoveUnit(other) end end)");
		story("sharedMetatables", "string.shout = function(s) return s:upper() .. '!' end local m = getmetatable('') say(type(m), m and m.__index == string)",
				"if m then m.__add = function(a, b) return a .. '+' .. b end m.__call = function(s, x) return s .. '(' .. x .. ')' end end",
				"local h = getmetatable(unit) say(type(h)) if type(h) == 'table' then h.__index = function(u, k) return k .. ' of it' end h.__call = function() return 'called' end end",
				"every(8, function() say(('a'):shout(), pcall(function() return 'a' + 'b' end)) say(pcall(function() return ('f')(3) end))",
				" say(pcall(function() return unit.name end)) say(pcall(function() return unit() end)) say((getmetatable('') or {}).__index == string) end)");
		story("otherTypesMetatables", "say(getmetatable(1), getmetatable(nil), getmetatable(print), getmetatable(true), getmetatable(coroutine.running()))",
				"say(debug, io, package, require, dofile, loadfile, collectgarbage, os.execute, os.getenv, os.remove, os.rename, os.tmpname, os.exit, os.setlocale, os.difftime ~= nil)",
				"local names = {} for k, v in pairs(os) do names[#names + 1] = k end table.sort(names) say(table.concat(names, ' '))",
				"every(4, function() say(os.time(), os.clock(), os.date('!%c'), os.date('%x %X'), os.time({year = 2020, month = 14, day = -3, hour = 5})) say(pcall(os.date, '%Q')) say(pcall(os.time, {})) end)");
		story("format", "local odd = {0, -1, 1.5, 3.0, 1/0, -1/0, 0/0, 2^63, math.mininteger, '7', '7.5', 'x', true, {}, unit, print, '\\0a\\n\"', 1e300, 0.1, -0.0}",
				"every(3, function() for _, f in ipairs({'%d', '%5d', '%-5d|', '%05d', '%+d', '%i', '%u', '%x', '%X', '%#x', '%o', '%c', '%s', '%.2s', '%10s', '%q', '%f', '%.0f', '%.20f', '%e', '%g', '%G', '%a', '%.3a', '%%', '%', '%y', '%p', '%.100f', '%200d', '%*d', '%ld'}) do",
				" for i, v in ipairs(odd) do say(f, i, pcall(string.format, f, v)) end say(f, pcall(string.format, f)) end end)");
		story("texts", "every(3, function() say(tostring(1e15), 1e16, 2^53, 1e100, -0.0, 0.1, 1/3, 3 | 0, 10 // 3, 10.0 // 3, -7 % 3, -7.5 % 2, 5 % math.huge)",
				" say(pcall(function() return 1 // 0 end)) say(pcall(function() return 1 % 0 end)) say(pcall(function() return 1.5 | 1 end)) say(1 << 63, 1 << 64, 1 >> -1, '10' + 5, '0x10' * 2, 10 .. 20)",
				" say(math.type(3), math.type(3.0), math.tointeger(3.5), math.tointeger('8'), tonumber('z', 36), tonumber('1e1'), tonumber('  5  '), tonumber('5x'), tonumber(''), tonumber('0x1p4'))",
				" say(math.maxinteger + 1 == math.mininteger, math.abs(math.mininteger), math.fmod(-7, 3), pcall(math.fmod, 1, 0)) say(math.ult(1, -1), math.floor(-1.5), math.ceil(2^70))",
				" say(('x'):rep(3, ','), ('abc'):sub(-2), ('abc'):sub(0), ('abc'):sub(2, 1), ('abc'):byte(-1), ('äb'):len(), ('äb'):reverse():len(), utf8.char(228, 8364), utf8.len('\\xff'))",
				" say(('a.b'):find('.', 1, true), ('abc'):find('b()'), ('k=v'):match('(%w+)=(%w+)'), ('abc'):gsub('', '-'), pcall(string.find, 'a', '[')) say(string.pack('>i4', -2):byte(1, -1))",
				" say(pcall(string.rep, 'x', 1 << 40)) say(pcall(table.concat, {1, {}, 3})) say(pcall(table.unpack, {}, 1, 1e8)) say(table.unpack({1, nil, 3}, 1, 3)) say(select(-1, 1, 2), pcall(select, 0)) end)");
		story("loadedCode", "local f = load('local a = ... kept = (kept or 0) + a return kept', 'mine') local up = load('return ...') say(load('x ='))",
				"say(string.dump, pcall(load, '\27Lua', 'again', 'b'))",
				"local env = {} local inEnv = load('n = (n or 0) + 1 return n', 'e', 't', env)",
				"every(8, function(n) say(f(n), inEnv(), env.n, up(n)) say(pcall(load('error(\"in it\")', '=named'))) end)");
		story("objectsAsText", "local t, f = {}, function() end local c = coroutine.create(f)",
				"every(8, function() say(tostring(t), tostring(f), tostring(c), tostring(unit), tostring(print), tostring(Say)) say(tostring({}), tostring(function() end))",
				" local u = CreateUnit(Player(0), FourCC('x001'), 800, 800, 0) say(tostring(u)) RemoveUnit(u) end)");
		story("orderOfTables", "local t, all = {}, {} local function key(i) local k = i % 9",
				" if k == 0 then return 'name' .. i elseif k == 1 then return i elseif k == 2 then return i + 0.25 elseif k == 3 then return {} elseif k == 4 then return function() return i end",
				" elseif k == 5 then return ('long text '):rep(6) .. i elseif k == 6 then return coroutine.create(function() end) elseif k == 7 then return CreateTimer() else return -i end end",
				"local n = 0 every(12, function() for _ = 1, 11 do n = n + 1 local k = key(n) t[k] = n all[#all + 1] = k end",
				" for i = 1, #all, 3 do t[all[i]] = nil end", " local o = {} for k, v in pairs(t) do o[#o + 1] = v end say(table.concat(o, ' '))",
				" o = {} for k in pairs(_G) do o[#o + 1] = type(k) == 'string' and k or '?' end say(#o, table.concat(o, ' ')) end)");
		story("removeWhileWalking", "local t = {} for i = 1, 40 do t['k' .. i] = i t[i * 1000] = i end",
				"for k, v in pairs(t) do say(k, v) t[k] = nil if v % 9 == 0 then TriggerSleepAction(0) end end say(next(t))");
		story("holes", "local t = {1, 2, nil, 4, nil, nil, 7} local a = {n = 0} for i = 1, 20 do a[i] = i end for i = 5, 20 do a[i] = nil end",
				"every(12, function(n) say(#t, #a, select('#', table.unpack(t))) t[n + 7] = n a[#a + 1] = n if n % 3 == 0 then t[n] = nil a[n] = nil end",
				" table.insert(t, n) say(#t, table.remove(t), #t) table.move(a, 1, 3, 10) say(#a) end)");
		story("sort", "local function bad(a, b) return true end every(4, function(n) local l = {} for i = 1, 60 do l[i] = (i * 37 + n) % 23 end",
				" say(pcall(table.sort, l, bad)) say(table.concat(l, ' ')) local r = {} for i = 1, 60 do r[i] = {k = i * 7 % 5, i = i} end table.sort(r, function(a, b) return a.k < b.k end)",
				" local o = {} for i = 1, 60 do o[i] = r[i].i end say(table.concat(o, ' ')) say(pcall(table.sort, {1, 'a', unit})) end)");
		story("closures", "local n = 0 local function add() n = n + 1 return n end local function get() return n end",
				"local list = {} for i = 1, 3 do local x = i list[i] = {function() x = x + 1 return x end, function() return x end} end",
				"every(8, function() add() say(get(), list[1][1](), list[1][2](), list[2][2]()) end)", "TriggerSleepAction(0.2) add() say(n, get())");
		story("generators", "local function gen(n) return coroutine.wrap(function() for i = 1, n do coroutine.yield(i, GetUnitX(unit)) end end) end",
				"local g = gen(5) local co = coroutine.create(function(a) while true do a = coroutine.yield(a * 2) if a > 6 then error('too big') end end end)",
				"local nested = coroutine.wrap(function() for v in gen(3) do coroutine.yield('n' .. v) end return 'end' end)",
				"every(9, function(n) say(pcall(g)) say(coroutine.resume(co, n)) say(coroutine.status(co)) say(pcall(nested)) end)");
		story("random", "every(8, function() say(math.random(1, 1000), math.random(5), math.random(), GetRandomInt(1, 1000), pcall(math.random, 5, 1)) say(pcall(math.random, 1.5)) end)",
				"math.randomseed(5) say(math.random(1, 1000)) say(pcall(math.randomseed))");
		story("globalsTable", "setmetatable(_G, {__index = function(t, k) return 'no ' .. tostring(k) end, __newindex = function(t, k, v) rawset(t, k, v) end})",
				"every(8, function(n) _G['made' .. n] = n say(notThere, _G['made' .. n], _ENV == _G, _G._G == _G, rawget(_G, 'nope')) end)");
		story("hooks", "local old = GetUnitX local count = 0 GetUnitX = function(u) count = count + 1 return old(u) end",
				"local oldPairs = pairs local remove = RemoveUnit RemoveUnit = function(u) say('removes') remove(u) end",
				"every(8, function() say(GetUnitX(unit), count) local u = CreateUnit(Player(0), FourCC('x001'), 900, 900, 0) RemoveUnit(u) say(GetUnitTypeId(u)) end)");
	}

	private static String script(final Iterable<String> names) {
		final StringBuilder text = new StringBuilder(String.join("\n",
				"local function shown(v) if type(v) == 'number' or type(v) == 'string' or type(v) == 'boolean' or v == nil then return tostring(v) end return type(v) end",
				"local function sayer(name) return function(...) local o = {name .. ':'} for i = 1, select('#', ...) do o[#o + 1] = shown((select(i, ...))) end Say(table.concat(o, ' ')) end end",
				"function after(s, f) local t = CreateTimer() TimerStart(t, s, false, function() DestroyTimer(t) f() end) end",
				"function every(n, f) local t, i = CreateTimer(), 0 TimerStart(t, 0.05, true, function() i = i + 1 if i > n then DestroyTimer(t) else f(i) end end) end",
				"function one() local g = CreateGroup() GroupAddUnit(g, unit) return g end", "stories = {}", ""));
		for (final String name : names) {
			text.append("stories[#stories + 1] = function() local say = sayer('").append(name).append("')\n")
					.append(STORIES.get(name)).append("\nend\n");
		}
		return text.append(String.join("\n", "function main()", "unit = CreateUnit(Player(0), FourCC('x001'), 600, 600, 0)",
				"for i = 1, #stories do local t = CreateTrigger() TriggerAddAction(t, stories[i]) TriggerRegisterTimerEvent(t, 0.01, false) end",
				"end", "")).toString();
	}

	private static SameScriptBothWays.Told told(final String script) {
		return new SameScriptBothWays.Told(NATIVES) {
			@Override
			boolean inLua() {
				return true;
			}

			@Override
			String lua() {
				return script;
			}
		};
	}

	/** What the script said and the world after each step. */
	private static List<String> play(final String script, final int saveAt) throws IOException {
		return play(script, saveAt, true);
	}

	/** @param load whether the saved game goes on as a loaded one, or as if it had not been saved */
	private static List<String> play(final String script, final int saveAt, final boolean load) throws IOException {
		final SameScriptBothWays.Told story = told(script);
		ContinuedGame game = new ContinuedGame(story);
		final List<String> all = new ArrayList<>();
		for (int step = 1; step <= END; step++) {
			game.playTo(step);
			all.addAll(game.said);
			game.said.clear();
			for (final String row : game.rows()) {
				all.add(step + " " + row);
			}
			if (step == saveAt) {
				final ContinuedGame loaded = ContinuedGame.load(story, game.save());
				(load ? game : loaded).close();
				game = load ? loaded : game;
			}
		}
		game.close();
		return all;
	}

	private static String firstDifferences(final List<String> one, final List<String> other) {
		final List<String> found = new ArrayList<>();
		final List<String> rest = new ArrayList<>(other);
		for (final String line : one) {
			if (!rest.remove(line)) {
				found.add("only the first: " + line);
			}
		}
		for (final String line : rest) {
			found.add("only the other: " + line);
		}
		return one.equals(other) ? "" : "differ " + String.join("\n", found.subList(0, Math.min(8, found.size())));
	}

	@Test
	void eachStoryAlone() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final String name : STORIES.keySet()) {
			final String script = script(java.util.Collections.singletonList(name));
			final List<String> first = play(script, 0);
			assertTrue(first.stream().anyMatch(line -> line.contains(name + ":")), name + " said nothing");
			for (final int save : new int[] { 0, 1, 2, 3, 5, 8, 17, 33 }) {
				String found;
				try {
					found = firstDifferences(first, play(script, save));
				}
				catch (final Exception exc) {
					found = exc.toString();
				}
				if (!found.isEmpty()) {
					wrong.append("\n## ").append(name).append(" saved after ").append(save).append(": ").append(found);
				}
			}
		}
		assertEquals("", wrong.toString());
	}

	@Test
	void allTogether() throws IOException {
		final String script = script(STORIES.keySet());
		final List<String> first = play(script, 0);
		for (final int save : new int[] { 0, 1, 2, 4, 7, 23, 41 }) {
			assertEquals("", firstDifferences(first, play(script, save)), "saved after " + save);
		}
		assertEquals("", firstDifferences(first, play(script, 2, false)), "goes on after it was saved");
	}
}
