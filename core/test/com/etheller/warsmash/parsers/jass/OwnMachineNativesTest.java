package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.interpreter.ast.util.JassProgram;
import net.warsmash.parsers.jass.SmashJassParser;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.lan.LanCommandValidator;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameStartTime;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.AllyColorFilter;

/** Natives of a game platform that read or send what one machine has, in a game of several machines. */
class OwnMachineNativesTest {
	private static final String SCRIPT = String.join("\n", "type agent extends handle", "type player extends agent",
			"type trigger extends agent", "type triggeraction extends handle",
			"native CreateTrigger takes nothing returns trigger",
			"native TriggerAddAction takes trigger t, code c returns triggeraction",
			"native Say takes player who, string what returns nothing",
			"native DzTriggerRegisterSyncData takes trigger t, string prefix, boolean server returns nothing",
			"native DzSyncData takes string prefix, string data returns nothing",
			"native DzGetTriggerSyncData takes nothing returns string",
			"native DzGetTriggerSyncPlayer takes nothing returns player", "function Got takes nothing returns nothing",
			"call Say(DzGetTriggerSyncPlayer(), DzGetTriggerSyncData())", "endfunction",
			"function Listen takes nothing returns nothing", "local trigger t = CreateTrigger()",
			"call DzTriggerRegisterSyncData(t, \"p\", false)", "call TriggerAddAction(t, function Got)", "endfunction",
			"");

	private static final CGameCache.Disk NO_DISK = new CGameCache.Disk() {
		@Override
		public byte[] read() {
			return null;
		}

		@Override
		public boolean write(final byte[] bytes) {
			return true;
		}
	};

	/** What tells one machine from another: its clocks, zone, language, chance, window and devices. */
	private static final Pattern OWN = Pattern.compile("currentTimeMillis|nanoTime|new Date\\(|(Date|Time|Instant)\\.now\\("
			+ "|(TimeZone|Locale)\\.getDefault|systemDefault|Math\\.random|ThreadLocalRandom|SecureRandom|randomUUID"
			+ "|Gdx\\.(graphics|input)\\.(get|is)|GameLanguage\\.|getenv\\(|new Random\\(\\)");
	/** Statements that give a script no such value: the time a script took to load, and the lobby's window size. */
	private static final Set<String> NOT_IN_THE_GAME = new TreeSet<>(Arrays.asList(
			"Jass2.java: final long start = System.nanoTime()",
			"ReforgedInputNatives.java: return IntegerJassValue.of(Gdx.graphics == null ? 0 : Gdx.graphics.getWidth())",
			"ReforgedInputNatives.java: return IntegerJassValue.of(Gdx.graphics == null ? 0 : Gdx.graphics.getHeight())"));

	/** One machine of a game: what its scripts said and the commands its player sent. */
	private static final class Machine {
		private final List<String> said = new ArrayList<>();
		private final List<byte[]> sent = new ArrayList<>();
		private final NativeTestWorld world;
		private final JassFunction syncData;

		private Machine(final int player, final boolean network) throws Exception {
			this.world = new NativeTestWorld(true);
			TestObjects.set(this.world.viewer, "localPlayerIndex", player);
			if (network) {
				this.world.viewer.setGameTurnManager(TestObjects.allocate(LockstepTurnManager.class));
			}
			this.world.commands = (CPlayerUnitOrderListener) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
						final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
						method.invoke(encoder, args);
						this.sent.add(encoder.take());
						return null;
					});
			final JassProgram program = this.world.program;
			program.getJassNativeManager().createNative("Say", (arguments, globalScope, triggerScope) -> {
				final CPlayer sender = arguments.get(0).visit(ObjectJassValueVisitor.<CPlayer>getInstance());
				this.said.add(sender.getId() + " " + arguments.get(1).visit(StringJassValueVisitor.getInstance()));
				return null;
			});
			// A native a script declares is no undeclared one any more.
			this.syncData = program.getJassNativeManager().getUndeclaredNative("DzSyncData");
			new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("war3map.j", program);
			program.initialize();
			this.world.game.setGlobalScope(program.getGlobalScope());
			run("Listen");
		}

		private void run(final String function) {
			this.world.program.getGlobalScope().queueThread(this.world.program.getGlobalScope().createThread(function,
					Collections.emptyList(), TriggerExecutionScope.EMPTY));
			this.world.program.getGlobalScope().runThreads();
		}

		private JassValue call(final String name, final Object... arguments) {
			final List<JassValue> values = new ArrayList<>();
			for (final Object argument : arguments) {
				values.add(StagedNatives.value(argument));
			}
			final JassFunction function = name.equals("DzSyncData") ? this.syncData
					: this.world.program.getJassNativeManager().getUndeclaredNative(name);
			return function.call(values,
					this.world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
		}

		private void apply(final CPlayerUnitOrderExecutor sender, final byte[] command) {
			CPlayerCommandCodec.decode(command, sender);
			this.world.program.getGlobalScope().runThreads();
		}
	}

	/** A script asks for the locale to show its own texts in the language of the game. */
	@Test
	void theLocaleIsTheLanguageTheGameIsPlayedIn() throws Exception {
		final Machine machine = new Machine(0, false);
		final DataTable ini = new DataTable(null);
		GameLanguage.apply(ini, "zhCN");
		GameLanguage.useInGame(ini);
		try {
			for (final String name : new String[] { "DzGetLocale", "BlzGetLocale" }) {
				assertEquals("zhCN", machine.call(name).visit(StringJassValueVisitor.getInstance()), name);
			}
		}
		finally {
			GameLanguage.useInGame(new DataTable(null));
		}
	}

	@Test
	void theClockIsTheGames() throws Exception {
		final Machine machine = new Machine(0, false);
		final CSimulation game = machine.world.game;
		game.setStartTime(new CGameStartTime(1_700_000_000L, 9 * 3600));
		TestObjects.set(game, "gameTurnTick", 20 * 90 + 19);
		for (final String name : new String[] { "JNGetLocalUnixTime", "JNServerUnixTime" }) {
			assertEquals(1_700_000_090, (int) machine.call(name).visit(IntegerJassValueVisitor.getInstance()), name);
		}
		for (final String name : new String[] { "JNGetLocalDateTime", "JNServerTime" }) {
			assertEquals("2023-11-15 07:14:50", machine.call(name).visit(StringJassValueVisitor.getInstance()), name);
		}
		assertTrue(machine.world.viewer.describeOwnValues().contains("nothing"));
	}

	@Test
	void whatOneMachineSendsReachesTheHandlersOfAll() throws Exception {
		final Machine[] machines = { new Machine(0, true), new Machine(1, true) };
		final char[] letters = new char[1000];
		Arrays.fill(letters, 'x');
		final String longText = new String(letters) + "\uD83D\uDE00\uC548";
		machines[1].call("DzSyncData", "p", "mine");
		machines[1].call("DzSyncData", "other", "heard by none");
		machines[1].call("DzSyncData", "p", longText);
		assertEquals(Collections.emptyList(), machines[1].said, "nothing happens before the command comes back");
		final LanCommandValidator validator = new LanCommandValidator();
		for (final Machine machine : machines) {
			final CPlayerUnitOrderExecutor sender = new CPlayerUnitOrderExecutor(machine.world.game, 1);
			for (final byte[] command : machines[1].sent) {
				assertTrue(validator.accept(1, command));
				machine.apply(sender, command);
			}
			assertEquals(Arrays.asList("1 mine", "1 " + longText), machine.said);
		}
	}

	@Test
	void alonePlayerHearsHimselfWhenTheCommandComesBack() throws Exception {
		final Machine machine = new Machine(1, false);
		final char[] letters = new char[100_000];
		Arrays.fill(letters, '\uC548');
		final String longText = new String(letters);
		machine.call("DzSyncData", "p", "mine");
		machine.call("DzSyncData", "p", longText);
		assertEquals(Collections.emptyList(), machine.said);
		final LanCommandValidator validator = new LanCommandValidator();
		final CPlayerUnitOrderExecutor sender = new CPlayerUnitOrderExecutor(machine.world.game, 1);
		for (final byte[] command : machine.sent) {
			assertTrue(validator.accept(1, command));
			machine.apply(sender, command);
		}
		assertEquals(Arrays.asList("1 mine", "1 " + longText), machine.said);
	}

	@Test
	void aReplayOfANetworkGameKeepsItsRules() throws Exception {
		for (final boolean network : new boolean[] { false, true }) {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final CReplayWriter writer = new CReplayWriter(bytes,
					new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f, CMapDifficulty.NORMAL,
							16, Collections.emptyList(), null).withNetworkGame(network).withKeyboardAndMouseSlots(3)
									.withStartTime(new CGameStartTime(5, 6)));
			writer.end(1);
			final ReplayPlayback playback = TestObjects.allocate(ReplayPlayback.class);
			TestObjects.set(playback, "replay", CReplay.read(new ByteArrayInputStream(bytes.toByteArray())));
			final Machine watcher = new Machine(0, false);
			watcher.world.viewer.setReplaySession(playback);
			assertEquals(network, watcher.world.viewer.playsNetworkGame());
			assertFalse(watcher.world.viewer.isNetworkGame());
			CGameCache.setDisk(NO_DISK);
			try {
				assertEquals(!network, watcher.call("ReloadGameCachesFromDisk").visit(BooleanJassValueVisitor.getInstance()));
			}
			finally {
				CGameCache.setDisk(null);
			}
			watcher.call("DzSyncData", "p", "again");
			assertEquals(Collections.emptyList(), watcher.said);
		}
	}

	/** What only one machine has must pass a replayedLocal method, so that a replay and the log know of it. */
	@Test
	void noNativeReadsTheMachineWithoutTellingIt() throws Exception {
		final Set<String> found = new TreeSet<>();
		for (final String folder : new String[] { "jass", "lua" }) {
			final Path sources = Paths.get("src/com/etheller/warsmash/parsers", folder);
			assertTrue(Files.isDirectory(sources), sources.toAbsolutePath().toString());
			try (Stream<Path> files = Files.walk(sources)) {
				for (final Object file : files.filter(path -> path.toString().endsWith(".java")).toArray()) {
					final String source = new String(Files.readAllBytes((Path) file), StandardCharsets.UTF_8)
							.replaceAll("(?m)//.*$|^\\s*\\*.*$|^import .*$", "");
					for (final String statement : source.split("[;{}]")) {
						if (OWN.matcher(statement).find() && !statement.contains("replayedLocal")) {
							found.add(((Path) file).getFileName() + ": " + statement.trim().replaceAll("\\s+", " "));
						}
					}
				}
			}
		}
		found.removeAll(NOT_IN_THE_GAME);
		assertEquals(Collections.emptySet(), found);
	}

	@Test
	void readsOfThisMachineAreKeptForTheLog() throws Exception {
		final Machine machine = new Machine(0, true);
		TestObjects.set(machine.world.game, "gameTurnTick", 33);
		machine.call("DzGetWindowWidth");
		assertTrue(machine.world.viewer.describeOwnValues().contains("step 33"),
				machine.world.viewer.describeOwnValues());
	}

	/** The map button modes and the skin's files are the player's own choice too. */
	@Test
	void whatThePlayerChoseOnTheScreenIsReadAsHisOwn() throws Exception {
		final Machine machine = new Machine(0, false);
		TestObjects.set(machine.world.viewer, "allyColorFilter", TestObjects.allocate(AllyColorFilter.class));
		TestObjects.set(machine.world.viewer, "gameUI", null);
		for (final String name : new String[] { "GetCreepCampFilterState", "GetAllyColorFilterState",
				"SkinManagerGetLocalPath" }) {
			TestObjects.set(machine.world.viewer, "ownValueReads", 0);
			machine.call(name, name.startsWith("Skin") ? new Object[] { "AttackMarker" } : new Object[0]);
			assertTrue(machine.world.viewer.describeOwnValues().contains("read 1 values"), name);
		}
	}
}
