package com.etheller.warsmash.lua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

import org.junit.jupiter.api.Test;

/** Persisting suspended coroutines (Eris) with the engine's deterministic tables. */
class LuaPersistTest {
	static final String SCRIPT = String.join("\n",
			"local t = {}",
			"t.zeta = 1; t.alpha = 2; t.mid = 3; t[10] = 4; t[1] = 5; t.beta = 6; t.alpha = nil; t.alpha = 7",
			"world = {names = t, counter = 0}",
			"co = coroutine.create(function(a)",
			"  local acc = {}",
			"  for i = 1, 3 do",
			"    local v = wait('w' .. i, a + i)",
			"    world.counter = world.counter + 1",
			"    acc[#acc + 1] = v * 2",
			"  end",
			"  local ok, p = pcall(function() return wait('inpcall') .. '!' end)",
			"  local order = {}",
			"  for k in pairs(world.names) do order[#order + 1] = tostring(k) end",
			"  world.names.late = 8",
			"  for k in pairs(world.names) do order[#order + 1] = tostring(k) end",
			"  local viaGmatch = {}",
			"  for w in string.gmatch('a b c', '%a') do viaGmatch[#viaGmatch + 1] = w; wait('g' .. w) end",
			"  return table.concat(acc, ','), tostring(ok) .. p, table.concat(order, ','), table.concat(viaGmatch, ''),",
			"      world.counter, math.random(1000)",
			"end)",
			"function drive(...)",
			"  local r = table.pack(coroutine.resume(co, ...))",
			"  local out = {}",
			"  for i = 1, r.n do out[#out + 1] = tostring(r[i]) end",
			"  return table.concat(out, '|') .. ' status=' .. coroutine.status(co)",
			"end",
			"snapshot = {drive = drive, world = world}");

	/** {@link #SCRIPT} after three steps as saves had it before they kept the layout of the tables, zipped. */
	private static final String OLD_SAVE = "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";

	static LuaState newState(final List<String> printed) {
		final LuaState lua = new LuaState();
		lua.setPrintHandler(printed::add);
		lua.register("wait", l -> l.yield(l.getTop()));
		lua.setRandomSource(new LuaRandomSource() {
			private long state = 12345;

			@Override
			public long nextLong() {
				this.state = this.state * 6364136223846793005L + 1442695040888963407L;
				return this.state;
			}
		});
		return lua;
	}

	private static String drive(final LuaState lua, final int driveIndexInSnapshot, final Object... args) {
		// snapshot.drive(...) with snapshot at the stack bottom
		lua.getField(1, "drive");
		for (final Object arg : args) {
			if (arg instanceof Long) {
				lua.pushInteger((Long) arg);
			}
			else {
				lua.pushString(String.valueOf(arg));
			}
		}
		lua.call(args.length, 1);
		final String result = lua.toStringValue(-1);
		lua.pop(1);
		return result;
	}

	static List<String> runSteps(final LuaState lua, final int from, final int to) {
		final List<String> out = new ArrayList<>();
		for (int step = from; step < to; step++) {
			out.add(drive(lua, 0, Long.valueOf(step * 10L)));
		}
		return out;
	}

	@Test
	void aCoroutineSuspendedInAJavaFunctionContinuesIdenticallyAfterPersisting() {
		final int totalSteps = 9;
		final List<String> control;
		try (LuaState lua = newState(new ArrayList<>())) {
			lua.run(SCRIPT, "=script");
			lua.getGlobal("snapshot");
			control = runSteps(lua, 0, totalSteps);
		}
		assertTrue(control.get(0).contains("w1"), control.toString());
		assertTrue(control.get(totalSteps - 1).contains("status=dead"), control.toString());

		for (final int cut : new int[] { 1, 2, 3, 4, 6 }) {
			final List<String> result = new ArrayList<>();
			final byte[] bytes;
			try (LuaState first = newState(new ArrayList<>())) {
				first.run(SCRIPT, "=script");
				first.getGlobal("snapshot");
				result.addAll(runSteps(first, 0, cut));
				bytes = first.persist(1);
			}
			assertTrue(bytes.length > 100);
			// persisting is repeatable: the same state gives the same bytes
			try (LuaState second = newState(new ArrayList<>())) {
				second.unpersist(bytes);
				assertEquals(LuaState.TYPE_TABLE, second.type(1));
				assertEquals(1, second.getTop());
				result.addAll(runSteps(second, cut, totalSteps));
				second.setTop(0);
			}
			assertEquals(control, result, "cut after step " + cut);
		}
	}

	@Test
	void tableOrderSurvivesPersisting() {
		try (LuaState first = newState(new ArrayList<>())) {
			first.run(SCRIPT, "=script");
			first.run("local o = {} for k in pairs(world.names) do o[#o + 1] = tostring(k) end order = table.concat(o, ',')", "=o");
			first.getGlobal("order");
			final String before = first.toStringValue(-1);
			first.pop(1);
			first.getGlobal("snapshot");
			final byte[] bytes = first.persist(1);
			final byte[] again = first.persist(1);
			assertEquals(bytes.length, again.length);
			assertTrue(java.util.Arrays.equals(bytes, again));
			try (LuaState second = newState(new ArrayList<>())) {
				second.unpersist(bytes);
				second.getField(1, "world");
				second.getField(-1, "names");
				second.setGlobal("names");
				second.setTop(0);
				second.run("local o = {} for k in pairs(names) do o[#o + 1] = tostring(k) end order = table.concat(o, ',')", "=o");
				second.getGlobal("order");
				assertEquals(before, second.toStringValue(-1));
				assertTrue(before.contains("zeta") && before.contains("alpha"), before);
			}
		}
	}

	@Test
	void persistedStateIsTheSameOnEveryRun() {
		byte[][] runs = new byte[2][];
		for (int i = 0; i < 2; i++) {
			try (LuaState lua = newState(new ArrayList<>())) {
				if (i == 1) {
					lua.run("local junk = {} for n = 1, 3000 do junk[n] = {n} end", "=junk");
					lua.collectGarbage();
				}
				lua.run(SCRIPT, "=script");
				lua.getGlobal("snapshot");
				runSteps(lua, 0, 3);
				runs[i] = lua.persist(1);
			}
		}
		assertEquals(runs[0].length, runs[1].length);
		assertTrue(java.util.Arrays.equals(runs[0], runs[1]));
	}

	@Test
	void aSaveFromBeforeTheLayoutWasKeptGoesOn() throws IOException {
		final byte[] bytes = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(OLD_SAVE))).readAllBytes();
		try (LuaState control = newState(new ArrayList<>()); LuaState lua = newState(new ArrayList<>())) {
			control.run(SCRIPT, "=script");
			control.getGlobal("snapshot");
			runSteps(control, 0, 3);
			lua.unpersist(bytes);
			assertEquals(runSteps(control, 3, 9), runSteps(lua, 3, 9));
		}
	}

	/** Tables with holes, removed keys and every kind of object as a key, used on before and after the cut. */
	private static final String TABLES = String.join("\n",
			"local t, made, a, n = {}, {}, {}, 0",
			"local function key(i) local k = i % 8 if k == 0 then return {} elseif k == 1 then return function() return i end",
			"  elseif k == 2 then return coroutine.create(function() end) elseif k == 3 then return 'text' .. i",
			"  elseif k == 4 then return ('long '):rep(12) .. i elseif k == 5 then return i / 4 + 0.125 elseif k == 6 then return i * 7 else return -i end end",
			"local function fresh() return function() end end",
			"function step()",
			"  for _ = 1, 9 do n = n + 1 local k = key(n) t[k] = n made[#made + 1] = k end",
			"  for i = 1, #made, 3 do t[made[i]] = nil end for i = 2, #made, 6 do t[made[i]] = i end",
			"  a[#a + 1] = n a[n] = 1 if n % 2 == 0 then a[#a // 2] = nil end",
			"  local o = {} for _, v in pairs(t) do o[#o + 1] = v end",
			"  return table.concat(o, ' ') .. ' # ' .. #a .. ' ' .. tostring(fresh() == fresh()) .. ' ' .. tostring({})",
			"end", "snapshot = {drive = step}");

	@Test
	void everyTableStaysTheTableItWas() {
		final int end = 14;
		final List<String> control;
		try (LuaState lua = newState(new ArrayList<>())) {
			lua.run(TABLES, "=script");
			lua.getGlobal("snapshot");
			control = runSteps(lua, 0, end);
		}
		for (int cut = 0; cut < end; cut++) {
			try (LuaState first = newState(new ArrayList<>()); LuaState second = newState(new ArrayList<>())) {
				first.run("for i = 1, " + (cut * 700) + " do local junk = coroutine.create(function() end) end", "=junk");
				first.run(TABLES, "=script");
				first.getGlobal("snapshot");
				final List<String> said = runSteps(first, 0, cut);
				final byte[] bytes = first.persist(1);
				// The state that was only written goes on as if it had not been.
				final List<String> goesOn = new ArrayList<>(said);
				goesOn.addAll(runSteps(first, cut, end));
				assertEquals(control, goesOn, "written after step " + cut);
				second.unpersist(bytes);
				said.addAll(runSteps(second, cut, end));
				assertEquals(withoutIds(control), withoutIds(said), "read after step " + cut);
			}
		}
	}

	/** The sizes of a table are read before its values: a damaged one is refused, and no memory is asked for it. */
	@Test
	void aDamagedTableSizeIsRefused() {
		try (LuaState first = newState(new ArrayList<>()); LuaState second = newState(new ArrayList<>())) {
			first.run("local t = {} for i = 1, 64 do t[i] = true end snapshot = t", "=script");
			first.getGlobal("snapshot");
			final byte[] bytes = first.persist(-1);
			int at = 0;
			while ((bytes[at] != 64) || (bytes[at + 1] != 0) || (bytes[at + 2] != 0) || (bytes[at + 3] != 0)) {
				at++;
			}
			bytes[at + 3] = 4;
			final LuaException error = assertThrows(LuaException.class, () -> second.unpersist(bytes));
			assertTrue(error.getMessage().contains("bad table layout"), error.getMessage());
		}
	}

	/** The ids of what was printed stand beside the value, in the registry. */
	private static List<String> withoutIds(final List<String> lines) {
		return lines.stream().map(line -> line.replaceAll("table: \\w+", "")).collect(Collectors.toList());
	}

	/** The collector runs at other moments on another platform; the script must not see when. */
	@Test
	void aFunctionMadeAgainIsTheSameOneWheneverTheCollectorRuns() {
		final String code = "function make() return function() end end";
		for (final int rubbish : new int[] { 0, 1, 7, 40, 300 }) {
			try (LuaState lua = newState(new ArrayList<>())) {
				lua.run(code, "=script");
				for (int i = 0; i < 60; i++) {
					lua.run("local n = 0 for i = 1, 200 do local f = make() for _ = 1, " + rubbish
							+ " do local t = {} end if make() == f then n = n + 1 end end same = n", "=round");
					lua.getGlobal("same");
					assertEquals(200, lua.toInteger(-1), "round " + i + ", rubbish " + rubbish);
					lua.pop(1);
				}
			}
		}
	}

	@Test
	void permanentsKeepValuesOutOfTheBytes() {
		try (LuaState first = newState(new ArrayList<>())) {
			first.run("big = {1, 2, 3} data = {ref = big, n = 5}", "=perm");
			first.newTable(); // permanents: object -> name
			first.getGlobal("big");
			first.pushString("the big one");
			first.setTable(1);
			first.getGlobal("data");
			final byte[] bytes = first.persist(-1, 1);
			try (LuaState second = newState(new ArrayList<>())) {
				second.run("replacement = {'x'}", "=r");
				second.newTable();
				second.getGlobal("replacement");
				second.pushString("the big one");
				second.setTable(1);
				second.unpersist(bytes, 1);
				second.getField(2, "ref");
				second.getGlobal("replacement");
				assertEquals(second.display(3), second.display(4));
				second.getField(2, "n");
				assertEquals(5, second.toInteger(-1));
			}
		}
	}

	@Test
	void whatCannotBePersistedIsALuaException() {
		try (LuaState lua = newState(new ArrayList<>())) {
			lua.register("native", l -> 0);
			lua.run("t = {f = print, g = function() return 1 end}", "=t");
			lua.getGlobal("t");
			lua.persist(1); // library functions and Java functions are fine
			lua.run("u = {c = coroutine.running()}", "=main");
			lua.getGlobal("u");
			final LuaException error = assertThrows(LuaException.class, () -> lua.persist(-1));
			assertFalse(error.getMessage().isEmpty());
			assertThrows(LuaException.class, () -> lua.unpersist(new byte[] { 1, 2, 3 }));
		}
	}
}
