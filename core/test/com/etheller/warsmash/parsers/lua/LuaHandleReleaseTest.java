package com.etheller.warsmash.parsers.lua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

import net.warsmash.parsers.jass.SmashJassParser;

/** What a script holds of the engine's objects leaves with them: a long game does not keep every unit it ever saw. */
class LuaHandleReleaseTest {
	private static final String COMMON = String.join("\n",
			"type unit extends handle",
			"type timer extends handle",
			"type effect extends handle",
			"native CreateUnit takes nothing returns unit",
			"native RemoveUnit takes unit u returns nothing",
			"native GetUnitX takes unit u returns integer",
			"native CreateTimer takes nothing returns timer",
			"native DestroyTimer takes timer t returns nothing",
			"native AddSpecialEffect takes nothing returns effect",
			"native DestroyEffect takes effect e returns nothing",
			"native GetHandleId takes handle h returns integer",
			"");

	private static final class Unit extends AllocatedHandle {
	}

	private final List<Unit> units = new ArrayList<>();
	private int nextId = 0x100000;
	private int lastUnitXArgument = -1;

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

	private LuaEnvironment environment() throws Exception {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final HandleJassType unit = globals.registerHandleType("unit");
		final HandleJassType timer = globals.registerHandleType("timer");
		final HandleJassType effect = globals.registerHandleType("effect");
		final var natives = program.getJassNativeManager();
		natives.createNative("CreateUnit", (arguments, scope, t) -> {
			final Unit made = new Unit();
			made.setHandleId(this.nextId++);
			this.units.add(made);
			return new HandleJassValue(unit, made);
		});
		natives.createNative("RemoveUnit", (arguments, scope, t) -> null);
		natives.createNative("GetUnitX", (arguments, scope, t) -> {
			this.lastUnitXArgument = ((HandleJassValue) arguments.get(0)).getJavaValue() == null ? 0 : 1;
			return IntegerJassValue.of(7);
		});
		natives.createNative("CreateTimer", (arguments, scope, t) -> new HandleJassValue(timer, new Object()));
		natives.createNative("DestroyTimer", (arguments, scope, t) -> null);
		natives.createNative("AddSpecialEffect", (arguments, scope, t) -> new HandleJassValue(effect, new Object()));
		natives.createNative("DestroyEffect", (arguments, scope, t) -> null);
		natives.createNative("GetHandleId", (arguments, scope, t) -> IntegerJassValue
				.of(((Unit) ((HandleJassValue) arguments.get(0)).getJavaValue()).getHandleId()));
		new SmashJassParser(new StringReader(COMMON)).scanAndParse("common.j", program);
		program.initialize();
		return new LuaEnvironment(globals, host());
	}

	private static void run(final LuaEnvironment lua, final String... lines) {
		lua.runNow(lua.loadChunk(String.join("\n", lines).getBytes(StandardCharsets.UTF_8), "test"));
	}

	private static long global(final LuaEnvironment lua, final String name) {
		lua.lua().getGlobal(name);
		final long value = lua.lua().toInteger(-1);
		lua.lua().pop(1);
		return value;
	}

	@Test
	void tenThousandCreatedAndDestroyedObjectsLeaveNothingHeld() throws Exception {
		try (LuaEnvironment lua = environment()) {
			run(lua,
					"for i = 1, 10000 do",
					"  local u = CreateUnit()",
					"  local t = CreateTimer()",
					"  local e = AddSpecialEffect()",
					"  DestroyEffect(e)",
					"  DestroyTimer(t)",
					"  RemoveUnit(u)",
					"end");
			assertEquals(30000, lua.handles().size());
			assertEquals(0, lua.handles().liveSize());
		}
	}

	/** The numbers of the destroyed ones stay taken, nothing else of them does: a long game makes millions. */
	@Test
	void aDestroyedObjectNobodyHasAnyMoreLeavesOnlyItsNumber() {
		final HandleJassType type = new GlobalScope().registerHandleType("unit");
		final LuaHandles handles = new LuaHandles();
		final Unit kept = new Unit();
		kept.setHandleId(0x100000);
		final long keptNumber = handles.idOf(new HandleJassValue(type, kept));
		handles.release(kept);
		final int count = 200_000;
		final long before = usedMemory();
		for (int i = 1; i <= count; i++) {
			final Unit made = new Unit();
			made.setHandleId(0x100000 + i);
			assertEquals(i + 1, handles.idOf(new HandleJassValue(type, made)));
			handles.release(made);
			if ((i % 20_000) == 0) {
				System.gc();
			}
		}
		final long perObject = (usedMemory() - before) / count;
		System.out.println("bytes kept for each destroyed object: " + perObject);
		assertTrue(perObject < 70, perObject + " bytes for each");
		assertEquals(keptNumber, handles.idOf(new HandleJassValue(type, kept)));
		assertEquals(kept, handles.objectOf(keptNumber));
		assertEquals(0x100001 + (count / 2), handles.releasedHandleId(2 + (count / 2)));
	}

	private static long usedMemory() {
		for (int i = 0; i < 4; i++) {
			System.gc();
			try {
				// The collector hands the objects it found on by a thread of its own.
				Thread.sleep(50);
			}
			catch (final InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
		return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
	}

	@Test
	void objectsTheGameDestroysOnItsOwnAreReleasedToo() throws Exception {
		try (LuaEnvironment lua = environment()) {
			run(lua, "units = {} for i = 1, 5000 do units[i] = CreateUnit() end");
			assertEquals(5000, lua.handles().liveSize());
			for (final Unit made : this.units) {
				assertTrue(lua.released(made));
			}
			assertEquals(0, lua.handles().liveSize());
		}
	}

	@Test
	void aDestroyedObjectIsANullHandleToNativesAndItsIdIsStillThere() throws Exception {
		try (LuaEnvironment lua = environment()) {
			run(lua,
					"u = CreateUnit()",
					"n = GetUnitX(u)",
					"RemoveUnit(u)",
					"id = GetHandleId(u)",
					"x = GetUnitX(u)");
			assertEquals(0x100000, global(lua, "id"));
			assertEquals(0, this.lastUnitXArgument);
			assertEquals(7, global(lua, "x"));
		}
	}

	@Test
	void numbersAreNotGivenAgainAfterAnObjectIsDestroyed() throws Exception {
		try (LuaEnvironment lua = environment()) {
			run(lua,
					"a = CreateUnit()",
					"RemoveUnit(a)",
					"b = CreateUnit()",
					"same = (a == b) and 1 or 0");
			assertEquals(0, global(lua, "same"));
		}
	}

	@Test
	void aSavedGameKeepsTheNumbersOfHeldAndOfDestroyedObjects() {
		final HandleJassType type = new HandleJassType(null, "unit");
		final Unit first = new Unit();
		first.setHandleId(0x100000);
		final Unit second = new Unit();
		second.setHandleId(0x100001);
		final LuaHandles before = new LuaHandles();
		before.idOf(new HandleJassValue(type, first));
		before.idOf(new HandleJassValue(type, second));
		first.releaseHandle();
		before.release(first);

		final LuaHandles after = new LuaHandles();
		after.restore(before.snapshot(), before.snapshotReleasedIds());
		assertEquals(2, after.size());
		assertEquals(1, after.liveSize());
		assertTrue(after.isReleased(1));
		assertEquals(0x100000, after.releasedHandleId(1));
		assertEquals(2, after.idOf(new HandleJassValue(type, second)));
		// A corpse the game hands out again has the number it had.
		assertEquals(1, after.idOf(new HandleJassValue(type, first)));
		assertEquals(1, after.liveSize());
	}

	@Test
	void anIdTheGameGivesAgainIsANewNumberAndTheDestroyedObjectIsStillFound() {
		final HandleJassType type = new HandleJassType(null, "location");
		final Unit first = new Unit();
		first.setHandleId(0x100000);
		final LuaHandles handles = new LuaHandles();
		assertEquals(1, handles.idOf(new HandleJassValue(type, first)));
		handles.release(first);
		// While the game holds the destroyed object, the references of the script to it can still be counted.
		assertEquals(first, handles.objectOf(1));
		assertEquals(null, handles.objectOf(2));

		final Unit second = new Unit();
		second.setHandleId(0x100000);
		assertEquals(2, handles.idOf(new HandleJassValue(type, second)));
		assertEquals(second, handles.objectOf(2));
		assertTrue(handles.isReleased(1));
		assertEquals(0x100000, handles.releasedHandleId(1));
		// The destroyed object does not take the number back from the one that has its id now.
		assertEquals(3, handles.idOf(new HandleJassValue(type, first)));
	}

	@Test
	void aHandWrittenScriptKeepsTheIdsOfTheObjectsItHeldForGood() throws Exception {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final LuaHandles handles = new LuaHandles();
		final HandleJassType type = new HandleJassType(null, "unit");
		final Unit unit = allocator.assign(new Unit());
		handles.idOf(new HandleJassValue(type, unit));
		allocator.release(unit);
		allocator.endStep();
		final Unit next = allocator.assign(new Unit());
		assertTrue(unit.getHandleId() != next.getHandleId());
	}

	@Test
	void aTranspiledScriptsDestroyedObjectGivesItsIdBack() throws Exception {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final LuaHandles handles = new LuaHandles();
		handles.setReuseIds(true);
		final HandleJassType type = new HandleJassType(null, "unit");
		final Unit unit = allocator.assign(new Unit());
		handles.idOf(new HandleJassValue(type, unit));
		allocator.release(unit);
		allocator.endStep();
		final Unit next = allocator.assign(new Unit());
		assertEquals(unit.getHandleId(), next.getHandleId());
		assertEquals(2, handles.idOf(new HandleJassValue(type, next)));
	}

	@Test
	void anObjectMadeAfterALoadIsNotTheDestroyedOneWhoseIdItTakes() throws Exception {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final LuaHandles before = new LuaHandles();
		before.setReuseIds(true);
		final HandleJassType type = new HandleJassType(null, "unit");
		final Unit gone = allocator.assign(new Unit());
		before.idOf(new HandleJassValue(type, gone));
		allocator.setReleaseListener(before::release);
		allocator.release(gone);
		allocator.endStep();

		final LuaHandles after = new LuaHandles();
		after.setReuseIds(true);
		after.restore(before.snapshot(), before.snapshotReleasedIds());
		final Unit next = allocator.assign(new Unit());
		assertEquals(gone.getHandleId(), next.getHandleId());
		final long number = after.idOf(new HandleJassValue(type, next));
		assertEquals(2, number);
		assertEquals(next, after.objectOf(number));
	}

	@Test
	void aHeldObjectKeepsItsNumber() throws Exception {
		try (LuaEnvironment lua = environment()) {
			run(lua,
					"a = CreateUnit()",
					"b = CreateUnit()",
					"RemoveUnit(b)",
					"id = GetHandleId(a)");
			assertEquals(1, lua.handles().liveSize());
			assertEquals(0x100000, global(lua, "id"));
		}
	}

	@Test
	void aWaitCountsTheStartingValueOfEveryLocalOnTheStackOnce() throws Exception {
		try (LuaEnvironment lua = environment()) {
			lua.lua().getField(com.etheller.warsmash.lua.LuaState.REGISTRY_INDEX, "wc.engine");
			lua.lua().getField(-1, "__wc_count");
			lua.lua().remove(-2);
			lua.lua().setGlobal("CountSleep");
			run(lua,
					"local function inner()",
					"  local b = CreateUnit() local __c_b = false",
					"  local c = CreateUnit() local __c_c = true",
					"  local d = nil local __c_d = false",
					"  CountSleep()",
					"  CountSleep()",
					"end",
					"local a = CreateUnit() local __c_a = false",
					"inner()",
					"counted = __c_a");
			assertEquals(3, this.units.size());
			assertEquals(1, this.units.get(0).getReferenceCount());
			assertEquals(1, this.units.get(1).getReferenceCount());
			assertEquals(0, this.units.get(2).getReferenceCount());
		}
	}
}
