package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.toggle.MeleeToggleUI;

/** The natives of boards, timers, dialogs and quests, called as a script calls them, on the frames of a stage. */
final class StagedNatives {
	private static final String[] TYPES = { "multiboard", "multiboarditem", "leaderboard", "timerdialog", "dialog",
			"button", "quest", "questitem", "defeatcondition", "player" };

	final InterfaceStage stage;
	final JassProgram program = new JassProgram();
	final List<CPlayer> players = new ArrayList<>();

	StagedNatives(final InterfaceStage stage) {
		this.stage = stage;
		final GlobalScope globals = this.program.getGlobalScope();
		for (final String type : TYPES) {
			globals.registerHandleType(type);
		}
		for (int i = 0; i < 4; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "id", i);
			this.players.add(player);
		}
		TestObjects.set(stage.simulation, "players", this.players);
		final GameDataConstants gameData = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(gameData, "maxPlayers", this.players.size());
		TestObjects.set(stage.simulation, "gameData", gameData);
		final MeleeToggleUI ui = TestObjects.allocate(MeleeToggleUI.class);
		TestObjects.set(ui, "meleeUI", stage.ui);
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", stage.simulation);
		TestObjects.set(environment, "gameUI", stage.root);
		TestObjects.set(environment, "war3MapViewer", stage.viewer);
		TestObjects.set(environment, "meleeUI", ui);
		new QuestNatives(environment).register();
		register(TestObjects.allocate(ScriptObjectNatives.class), ui, "registerMultiboards");
		register(TestObjects.allocate(CampaignNatives.class), ui, "registerLeaderboards", "registerTimerDialogs");
	}

	private void register(final Object natives, final MeleeToggleUI ui, final String... parts) {
		TestObjects.set(natives, "program", this.program);
		TestObjects.set(natives, "viewer", this.stage.viewer);
		TestObjects.set(natives, "simulation", this.stage.simulation);
		if (natives instanceof CampaignNatives) {
			TestObjects.set(natives, "globals", this.program.getGlobalScope());
			TestObjects.set(natives, "ui", ui);
			TestObjects.set(natives, "link", LocalUiLink.of(this.stage.viewer, ui));
		}
		for (final String part : parts) {
			TestObjects.call(natives, part, new Class<?>[0]);
		}
	}

	/** An argument as a script would hand it over: a number, a text, a flag or the object of a handle. */
	static JassValue value(final Object argument) {
		if (argument instanceof Integer) {
			return IntegerJassValue.of((Integer) argument);
		}
		if (argument instanceof Double) {
			return RealJassValue.of((Double) argument);
		}
		if (argument instanceof Boolean) {
			return BooleanJassValue.of((Boolean) argument);
		}
		if (argument instanceof String) {
			return StringJassValue.of((String) argument);
		}
		return argument instanceof JassValue ? (JassValue) argument : new HandleJassValue(null, argument);
	}

	JassValue callValue(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(value(argument));
		}
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				this.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	/** The object of the handle a native returns. */
	<T> T make(final String name, final Object... arguments) {
		return callValue(name, arguments).visit(ObjectJassValueVisitor.<T>getInstance());
	}

	/** What a native reads, as text. */
	String read(final String name, final Object... arguments) {
		return String.valueOf(callValue(name, arguments));
	}

	/**
	 * Calls every native, given as its name and the types it takes, with every mix of the values of the types.
	 *
	 * @return the first failure of each native that has one, by name
	 */
	Map<String, String> callAll(final List<String> signatures, final Map<String, List<Object>> values,
			final Runnable afterEach) {
		final Map<String, String> failures = new TreeMap<>();
		for (final String signature : signatures) {
			final String[] words = signature.trim().split(" ");
			List<List<Object>> mixes = Collections.singletonList(Collections.emptyList());
			for (final String type : Arrays.asList(words).subList(1, words.length)) {
				final List<List<Object>> longer = new ArrayList<>();
				for (final List<Object> mix : mixes) {
					for (final Object value : values.get(type)) {
						final List<Object> next = new ArrayList<>(mix);
						next.add(value);
						longer.add(next);
					}
				}
				mixes = longer;
			}
			for (final List<Object> mix : mixes) {
				try {
					callValue(words[0], mix.toArray());
					afterEach.run();
				}
				catch (final RuntimeException | AssertionError exc) {
					failures.putIfAbsent(words[0], mix + ": " + exc + " at " + exc.getStackTrace()[0]);
				}
			}
		}
		return failures;
	}
}
