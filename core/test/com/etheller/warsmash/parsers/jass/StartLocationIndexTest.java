package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;

import net.warsmash.parsers.jass.SmashJassParser;

/** Which start location a map script writes when it names one by an index that does not exist. */
class StartLocationIndexTest {
	private static final float X = 100f;
	private static final float Y = -200f;

	/** Every start location starts at its own place, then the script defines the one of the index at X, Y. */
	private static War3MapConfig define(final int slots, final int index, final boolean byLocation) throws Exception {
		final War3MapConfig config = new War3MapConfig(slots);
		for (int i = 0; i < slots; i++) {
			config.getStartLoc(i).setX(1000 + i);
			config.getStartLoc(i).setY(2000 + i);
		}
		final JassProgram program = new JassProgram();
		final HandleJassType locationType = program.getGlobalScope().registerHandleType("location");
		final HandleIdAllocator handleIds = new HandleIdAllocator();
		ConfigNatives.register(program, config, null, null, null, null, null, null, locationType, null, null, null, null,
				config, () -> handleIds, null);
		program.getJassNativeManager().createNative("TestLocation", (arguments, globalScope,
				triggerScope) -> new HandleJassValue(locationType, new LocationJass(X, Y, handleIds.createHandleId())));
		final String call = byLocation ? "DefineStartLocationLoc(" + index + ", TestLocation())"
				: "DefineStartLocation(" + index + ", 100.0, -200.0)";
		new SmashJassParser(new StringReader(String.join("\n", //
				"native TestLocation takes nothing returns location", //
				"native DefineStartLocation takes integer whichStartLoc, real x, real y returns nothing", //
				"native DefineStartLocationLoc takes integer whichStartLoc, location whichLocation returns nothing", //
				"function define takes nothing returns nothing", //
				"    call " + call, //
				"endfunction", //
				""))).scanAndParse("config.j", program);
		program.initialize();
		final JassThread thread = program.getGlobalScope().createThread("define", Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		return config;
	}

	/** @param written the only start location that moved, or -1 for none */
	private static void assertWrites(final int slots, final int index, final int written) throws Exception {
		for (final boolean byLocation : new boolean[] { false, true }) {
			final War3MapConfig config = define(slots, index, byLocation);
			for (int i = 0; i < slots; i++) {
				final String message = "index " + index + ", location " + i + ", by location " + byLocation;
				assertEquals(i == written ? X : 1000 + i, config.getStartLoc(i).getX(), message);
				assertEquals(i == written ? Y : 2000 + i, config.getStartLoc(i).getY(), message);
			}
		}
	}

	@Test
	void anIndexBelowTheFirstWritesTheFirst() throws Exception {
		assertWrites(28, -1, 0);
		assertWrites(12, Integer.MIN_VALUE, 0);
	}

	@Test
	void anIndexAboveTheLastPlayerWritesTheFirst() throws Exception {
		assertWrites(28, 24, 0);
		assertWrites(28, 28, 0);
		assertWrites(12, 24, 0);
	}

	private static String logOfDefining(final int index, final boolean byLocation) throws Exception {
		final PrintStream previous = System.err;
		final ByteArrayOutputStream captured = new ByteArrayOutputStream();
		System.setErr(new PrintStream(captured, true));
		try {
			define(28, index, byLocation);
		}
		finally {
			System.setErr(previous);
		}
		return captured.toString().trim();
	}

	@Test
	void anIndexThatIsNoPlayersIsReported() throws Exception {
		for (final boolean byLocation : new boolean[] { false, true }) {
			for (final int index : new int[] { -1, 24, 100 }) {
				final String log = logOfDefining(index, byLocation);
				assertTrue(log.contains("start location " + index + " "), log);
			}
			assertEquals("", logOfDefining(0, byLocation));
			assertEquals("", logOfDefining(23, byLocation));
		}
	}

	@Test
	void anIndexOfAPlayerWritesItsOwn() throws Exception {
		assertWrites(28, 0, 0);
		assertWrites(28, 23, 23);
		assertWrites(12, 11, 11);
	}

	@Test
	void anIndexOfAPlayerTheTableDoesNotHaveWritesNothing() throws Exception {
		assertWrites(12, 12, -1);
		assertWrites(12, 23, -1);
	}
}
