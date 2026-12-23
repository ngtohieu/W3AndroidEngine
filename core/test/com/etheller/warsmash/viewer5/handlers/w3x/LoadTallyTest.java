package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;

/** The log of a load says how many of the file's entries were made, and a repeated problem is one line and a count. */
class LoadTallyTest {
	@BeforeEach
	@AfterEach
	void noCollectedProblems() {
		DataErrors.clear();
	}

	@Test
	void everyEntryOfTheFileIsAccountedFor() {
		final LoadTally tally = new LoadTally("units and items");
		for (int i = 0; i < 9; i++) {
			tally.made();
		}
		tally.expected("start location");
		tally.expected("start location");
		tally.dropped("unknown id", War3ID.fromString("h00A"));
		tally.dropped("unknown id", War3ID.fromString("h00B"));
		tally.dropped("unknown id", War3ID.fromString("h00A"));
		assertEquals("Placed units and items: 14 in the file, 9 made, 2 start location, 3 dropped (3 unknown id)",
				tally.line());
		assertEquals(Arrays.asList("dropped on load: units and items, unknown id h00A (x2)",
				"dropped on load: units and items, unknown id h00B"), DataErrors.entries());
	}

	@Test
	void reasonsAreCountedApart() {
		final LoadTally tally = new LoadTally("doodads and destructables");
		tally.dropped("unknown id", "D000");
		tally.dropped("no place", "D001");
		tally.dropped("unknown id", "D002");
		assertEquals("Placed doodads and destructables: 3 in the file, 0 made, 3 dropped (1 no place, 2 unknown id)",
				tally.line());
	}

	@Test
	void entriesThatAreNotPlacedAreNoProblem() throws Exception {
		final LoadTally tally = new LoadTally("doodads and destructables");
		tally.made();
		tally.expected("not placed");
		assertEquals("Placed doodads and destructables: 2 in the file, 1 made, 1 not placed, 0 dropped", tally.line());
		assertEquals(Collections.emptyList(), DataErrors.entries());
		assertEquals("", warnings(tally::log));
	}

	@Test
	void droppedEntriesAreOneWarning() throws Exception {
		final LoadTally tally = new LoadTally("units and items");
		tally.dropped("unknown id", "h00A");
		tally.dropped("unknown id", "h00A");
		assertEquals(tally.line(), warnings(tally::log).trim());
	}

	private static JassProgram unitNatives() throws Exception {
		final JassProgram program = new JassProgram();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives");
		final Constructor<?> constructor = type.getDeclaredConstructor(CommonEnvironment.class);
		constructor.setAccessible(true);
		final Object natives = constructor.newInstance(environment);
		final Method register = type.getDeclaredMethod("register");
		register.setAccessible(true);
		// The natives look their types up, which the game's script declares.
		while (true) {
			try {
				register.invoke(natives);
				return program;
			}
			catch (final InvocationTargetException exc) {
				final String message = String.valueOf(exc.getCause().getMessage());
				if (!message.startsWith("Unknown type: ")) {
					throw exc;
				}
				program.getGlobalScope().loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
			}
		}
	}

	@Test
	void setUnitStateOfNoUnitIsLoggedOnceAndCounted() throws Exception {
		final JassProgram program = unitNatives();
		final HandleJassType handle = new HandleJassType(null, "handle");
		final JassFunction setUnitState = program.getJassNativeManager().getUndeclaredNative("SetUnitState");
		final String logged = warnings(() -> {
			for (int i = 0; i < 20000; i++) {
				setUnitState.call(Arrays.asList(handle.getNullValue(),
						new HandleJassValue(handle, CUnitState.LIFE), RealJassValue.of(i)), program.getGlobalScope(),
						TriggerExecutionScope.EMPTY);
			}
		});
		assertEquals("got SetUnitState(null,LIFE,0.0)  call (skipping because unit is null)", logged.trim());
		assertEquals(Collections.singletonList("script call: SetUnitState null unit (x20000)"), DataErrors.entries());
	}

	@Test
	void anUnknownUpgradeEffectIsLoggedOnceAndCounted() throws Exception {
		final StringBuilder upgrades = new StringBuilder();
		for (int i = 10; i < 20; i++) {
			upgrades.append("[R0").append(i).append("]\nmaxlevel=1\neffect1=zzzz\neffect2=")
					.append(i == 19 ? "yyyy" : "_").append("\n");
		}
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(upgrades.toString().getBytes(StandardCharsets.UTF_8)), true);
		final WarcraftData data = new WarcraftData(null);
		data.add(table, "UpgradeData", true);
		final String logged = warnings(() -> {
			final CUpgradeData upgradeData = new CUpgradeData(null, data, null, 1);
			for (int i = 10; i < 20; i++) {
				upgradeData.getType(War3ID.fromString("R0" + i));
			}
		});
		assertEquals(Arrays.asList("No such UpgradeEffect: zzzz", "No such UpgradeEffect: yyyy"),
				Arrays.asList(logged.trim().split("\\R")));
		assertEquals(Arrays.asList("unknown id: upgrade effect zzzz (x10)", "unknown id: upgrade effect yyyy"),
				DataErrors.entries());
	}

	private interface Action {
		void run() throws Exception;
	}

	private static String warnings(final Action action) throws Exception {
		final PrintStream previous = System.err;
		final ByteArrayOutputStream captured = new ByteArrayOutputStream();
		System.setErr(new PrintStream(captured, true, "UTF-8"));
		try {
			action.run();
		}
		finally {
			System.setErr(previous);
		}
		return captured.toString("UTF-8");
	}
}
