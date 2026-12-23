package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * The natives a computer player's script calls, each of them asked in the cases a script can get itself into: types
 * nobody has made, no group, no town, nobody left, places and players that do not exist.
 */
class ComputerPlayerNativesTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;

	/** What the natives of common.ai give back and take. */
	private static final String[] NATIVES = ("nothing DebugS string,nothing DebugFI string integer,"
			+ "nothing DebugUnitID string integer,nothing DisplayText integer string,"
			+ "nothing DisplayTextI integer string integer,nothing DisplayTextII integer string integer integer,"
			+ "nothing DisplayTextIII integer string integer integer integer,boolean DoAiScriptDebug,integer GetAiPlayer,"
			+ "integer GetHeroId,integer GetHeroLevelAI,integer GetUnitCount integer,"
			+ "integer GetPlayerUnitTypeCount player integer,integer GetUnitCountDone integer,"
			+ "integer GetTownUnitCount integer integer boolean,integer GetUnitGoldCost integer,"
			+ "integer GetUnitWoodCost integer,integer GetUnitBuildTime integer,integer GetMinesOwned,"
			+ "integer GetGoldOwned,integer TownWithMine,boolean TownHasMine integer,boolean TownHasHall integer,"
			+ "integer GetUpgradeLevel integer,integer GetUpgradeGoldCost integer,integer GetUpgradeWoodCost integer,"
			+ "integer GetNextExpansion,unit GetMegaTarget,unit GetBuilding player,integer GetEnemyPower,"
			+ "nothing SetAllianceTarget unit,unit GetAllianceTarget,boolean SetProduce integer integer integer,"
			+ "nothing Unsummon unit,boolean SetExpansion unit integer,boolean SetUpgrade integer,"
			+ "nothing SetHeroLevels code,nothing SetNewHeroes boolean,nothing PurchaseZeppelin,"
			+ "boolean MergeUnits integer integer integer integer,boolean ConvertUnits integer integer,"
			+ "nothing SetCampaignAI,nothing SetMeleeAI,nothing SetTargetHeroes boolean,nothing SetPeonsRepair boolean,"
			+ "nothing SetRandomPaths boolean,nothing SetDefendPlayer boolean,nothing SetHeroesFlee boolean,"
			+ "nothing SetHeroesBuyItems boolean,nothing SetWatchMegaTargets boolean,nothing SetIgnoreInjured boolean,"
			+ "nothing SetHeroesTakeItems boolean,nothing SetUnitsFlee boolean,nothing SetGroupsFlee boolean,"
			+ "nothing SetSlowChopping boolean,nothing SetCaptainChanges boolean,nothing SetSmartArtillery boolean,"
			+ "nothing SetReplacementCount integer,nothing GroupTimedLife boolean,nothing RemoveInjuries,"
			+ "nothing RemoveSiege,nothing InitAssault,boolean AddAssault integer integer,"
			+ "boolean AddDefenders integer integer,unit GetCreepCamp integer integer boolean,nothing StartGetEnemyBase,"
			+ "boolean WaitGetEnemyBase,unit GetEnemyBase,unit GetExpansionFoe,unit GetEnemyExpansion,"
			+ "integer GetExpansionX,integer GetExpansionY,nothing SetStagePoint real real,nothing AttackMoveKill unit,"
			+ "nothing AttackMoveXY integer integer,nothing LoadZepWave integer integer,"
			+ "boolean SuicidePlayer player boolean,boolean SuicidePlayerUnits player boolean,"
			+ "boolean CaptainInCombat boolean,boolean IsTowered unit,nothing ClearHarvestAI,"
			+ "nothing HarvestGold integer integer,nothing HarvestWood integer integer,unit GetExpansionPeon,"
			+ "nothing StopGathering,nothing AddGuardPost integer real real,nothing FillGuardPosts,"
			+ "nothing ReturnGuardPosts,nothing CreateCaptains,nothing SetCaptainHome integer real real,"
			+ "nothing ResetCaptainLocs,nothing ShiftTownSpot real real,nothing TeleportCaptain real real,"
			+ "nothing ClearCaptainTargets,nothing CaptainAttack real real,nothing CaptainVsUnits player,"
			+ "nothing CaptainVsPlayer player,nothing CaptainGoHome,boolean CaptainIsHome,boolean CaptainIsFull,"
			+ "boolean CaptainIsEmpty,integer CaptainGroupSize,integer CaptainReadiness,boolean CaptainRetreating,"
			+ "integer CaptainReadinessHP,integer CaptainReadinessMa,boolean CaptainAtGoal,boolean CreepsOnMap,"
			+ "nothing SuicideUnit integer integer,nothing SuicideUnitEx integer integer integer,nothing StartThread code,"
			+ "nothing Sleep real,boolean UnitAlive unit,boolean UnitInvis unit,integer IgnoredUnits integer,"
			+ "boolean TownThreatened,nothing DisablePathing,nothing SetAmphibious,integer CommandsWaiting,"
			+ "integer GetLastCommand,integer GetLastData,nothing PopLastCommand,integer MeleeDifficulty").split(",");

	/** A computer player with the natives of the game behind its script. */
	static final class Script {
		final CSimulation game;
		final int player;
		final JassProgram program = new JassProgram();
		final JassAIEnvironment environment;
		final AIController ai;
		final List<String> log = new ArrayList<>();

		Script(final CSimulation game, final int player) throws Exception {
			this.game = game;
			this.player = player;
			this.program.getGlobalScope().registerHandleType("unit");
			this.program.getGlobalScope().registerHandleType("player");
			this.environment = new JassAIEnvironment(this.program, null, null, null, game, player, null);
			this.ai = this.environment.getController();
			final Method shared = Class.forName("com.etheller.warsmash.parsers.jass.AINatives").getDeclaredMethod(
					"registerSharedCommonAIFunctions", JassProgram.class, War3MapViewer.class, WarsmashUI.class,
					CSimulation.class);
			shared.setAccessible(true);
			shared.invoke(null, this.program, null, null, game);
			this.program.getJassNativeManager().createNative("Log", (arguments, scope, triggerScope) -> {
				this.log.add(game.getGameTurnTick() + " " + arguments.get(0).visit(IntegerJassValueVisitor.getInstance()));
				return null;
			});
		}

		/** Starts the script as the game does: its main function is a thread of its own program. */
		Script start(final String source) throws Exception {
			final StringBuilder text = new StringBuilder("native Log takes integer value returns nothing\n");
			for (final String line : NATIVES) {
				final String[] parts = line.split(" ");
				final StringBuilder takes = new StringBuilder();
				for (int i = 2; i < parts.length; i++) {
					takes.append(i == 2 ? "" : ", ").append(parts[i]).append(" a").append(i);
				}
				text.append("native ").append(parts[1]).append(" takes ").append(takes.length() == 0 ? "nothing" : takes)
						.append(" returns ").append(parts[0]).append('\n');
			}
			new SmashJassParser(new StringReader(text + source)).scanAndParse("test.ai", this.program);
			this.program.initialize();
			this.game.getPlayer(this.player).setAiScript(this.environment);
			final JassThread main = this.program.getGlobalScope().createThread("main", Collections.emptyList(),
					TriggerExecutionScope.EMPTY);
			this.program.getGlobalScope().queueThread(main);
			return this;
		}

		JassValue call(final String name, final JassValue... arguments) {
			return this.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
					this.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
		}

		HandleJassType type(final String name) {
			return this.program.getGlobalScope().getHandleType(name);
		}

		JassValue unit(final CUnit unit) {
			return new HandleJassValue(type("unit"), unit);
		}

		boolean isTrue(final String name, final JassValue... arguments) {
			return call(name, arguments).visit(BooleanJassValueVisitor.getInstance());
		}

		int count(final String name, final JassValue... arguments) {
			return call(name, arguments).visit(IntegerJassValueVisitor.getInstance());
		}

		CUnit named(final String name, final JassValue... arguments) {
			return call(name, arguments).visit(ObjectJassValueVisitor.<CUnit>getInstance());
		}

		int errors() {
			return (Integer) TestObjects.get(this.environment, "errors");
		}
	}

	static JassValue integer(final int value) {
		return IntegerJassValue.of(value);
	}

	static JassValue id(final String type) {
		return integer(War3ID.fromString(type).getValue());
	}

	static CUnit unit(final CSimulation game, final String type, final int player, final float x, final float y) {
		return game.createUnitSimple(War3ID.fromString(type), player, x, y, 270);
	}

	static void run(final CSimulation game, final int steps) {
		for (int i = 0; i < steps; i++) {
			game.update();
		}
	}

	/** Player 0 runs the script; nobody plays for the other one. */
	private static Script script(final CSimulation game) throws Exception {
		final Script script = new Script(game, 0);
		game.getPlayer(0).setAiScript(script.environment);
		game.getPlayer(1).setAiScript(null);
		return script;
	}

	static CSimulation newGame() throws Exception {
		return new ComputerPlayersEconomyTest.Match(0, true).game;
	}

	@Test
	void everyNativeOfCommonAiIsThere() throws Exception {
		final TreeSet<String> missing = new TreeSet<>();
		for (final String line : NATIVES) {
			missing.add(line.split(" ")[1]);
		}
		assertEquals(NATIVES.length, missing.size());
		assertEquals(123, NATIVES.length);
		missing.removeAll(script(newGame()).program.getJassNativeManager().getUndeclaredNativeNames());
		assertEquals(Collections.emptySet(), missing);
	}

	private static List<JassValue> values(final Script script, final String type, final CUnit[] units) {
		final List<JassValue> values = new ArrayList<>();
		switch (type) {
		case "integer":
			for (final int value : new int[] { Integer.MIN_VALUE, -1, 0, 1, 99, Integer.MAX_VALUE }) {
				values.add(integer(value));
			}
			values.add(id("ha01"));
			values.add(id("hall"));
			break;
		case "real":
			for (final double value : new double[] { -99999, 0, 1300, 1e9 }) {
				values.add(RealJassValue.of(value));
			}
			break;
		case "boolean":
			values.add(BooleanJassValue.TRUE);
			values.add(BooleanJassValue.FALSE);
			break;
		case "code":
			values.add(JassType.CODE.getNullValue());
			break;
		case "unit":
			values.add(script.type("unit").getNullValue());
			for (final CUnit unit : units) {
				values.add(script.unit(unit));
			}
			break;
		default:
			values.add(script.type("player").getNullValue());
			for (final int player : new int[] { 0, 1, 5, 12, 15 }) {
				values.add(new HandleJassValue(script.type("player"), script.game.getPlayer(player)));
			}
		}
		return values;
	}

	/** Calls the native with every mix of the values and notes what is thrown. */
	private static void callWithAll(final Script script, final String[] parts, final JassValue[] arguments, final int at,
			final CUnit[] units, final TreeSet<String> failures) {
		if (at == arguments.length) {
			try {
				script.call(parts[1], arguments);
			}
			catch (final RuntimeException exc) {
				failures.add(parts[1] + ": " + exc);
			}
			return;
		}
		for (final JassValue value : values(script, parts[at + 2], units)) {
			arguments[at] = value;
			callWithAll(script, parts, arguments, at + 1, units, failures);
		}
	}

	private static void assertAnswersAll(final Script script, final String when) {
		final CUnit dead = unit(script.game, "ha01", 0, 1300, 1600);
		final CUnit removed = unit(script.game, "ha01", 0, 1400, 1600);
		run(script.game, 1);
		dead.setLife(script.game, 0);
		script.game.removeUnit(removed);
		run(script.game, 1);
		final CUnit[] units = { dead, removed, unit(script.game, "ha01", 0, 1500, 1600),
				unit(script.game, "hall", 1, 3500, 3500) };
		final TreeSet<String> failures = new TreeSet<>();
		for (final String line : NATIVES) {
			final String[] parts = line.split(" ");
			// These write on the screen, and there is none; Sleep needs a thread.
			if (!parts[1].startsWith("D") && !"Sleep".equals(parts[1])) {
				callWithAll(script, parts, new JassValue[parts.length - 2], 0, units, failures);
			}
		}
		assertEquals(Collections.emptySet(), failures, when);
		run(script.game, 5 * SECOND);
		assertEquals(0, script.errors(), when);
	}

	static void loseEverything(final CSimulation game, final int player, final boolean buildings) {
		for (final CUnit unit : new ArrayList<>(game.getUnits())) {
			if ((unit.getPlayerIndex() == player) && (buildings || !unit.isBuilding()) && !unit.isDead()) {
				unit.setLife(game, 0);
			}
		}
	}

	@Test
	void everyNativeAnswersWhateverItIsAsked() throws Exception {
		assertAnswersAll(script(newGame()), "before the first step of the script");

		final Script settled = script(newGame());
		run(settled.game, 5 * SECOND);
		assertAnswersAll(settled, "in its town");

		final Script lost = script(newGame());
		run(lost.game, SECOND);
		loseEverything(lost.game, 0, true);
		run(lost.game, 5 * SECOND);
		assertAnswersAll(lost, "with nothing left");

		final Script alone = script(newGame());
		loseEverything(alone.game, 0, true);
		loseEverything(alone.game, 1, true);
		assertAnswersAll(alone, "never had a town");
	}

	static CUnit first(final CSimulation game, final String type, final int player) {
		for (final CUnit unit : game.getUnits()) {
			if ((unit.getPlayerIndex() == player) && !unit.isDead() && unit.getTypeId().equals(War3ID.fromString(type))) {
				return unit;
			}
		}
		return null;
	}

	/** A computer player that has settled, with captains and this many Footmen among its defenders. */
	static Script settled(final int soldiers) throws Exception {
		final Script script = script(newGame());
		run(script.game, SECOND);
		script.call("StopGathering");
		script.call("CreateCaptains");
		for (int i = 0; i < soldiers; i++) {
			unit(script.game, "ha01", 0, 1700 + (i * 60), 1000);
		}
		run(script.game, 5 * SECOND);
		return script;
	}

	static String orderOf(final CUnit unit) {
		return unit.getCurrentOrder() == null ? "none" : String.valueOf(unit.getCurrentOrder().getOrderId());
	}

	@Test
	void aUnitSentAtAPlayerThatDoesNotExistStays() throws Exception {
		final Script script = settled(1);
		final CUnit soldier = first(script.game, "ha01", 0);
		script.call("SuicideUnitEx", integer(1), id("ha01"), integer(99));
		assertEquals("none", orderOf(soldier));
		script.call("SuicideUnitEx", integer(1), id("ha01"), integer(1));
		assertFalse("none".equals(orderOf(soldier)));
	}

	@Test
	void aRemovedUnitIsNotAliveAndNoTarget() throws Exception {
		final Script script = settled(3);
		final CUnit enemy = unit(script.game, "hall", 1, 3500, 3500);
		run(script.game, 1);
		assertTrue(script.isTrue("UnitAlive", script.unit(enemy)));
		script.game.removeUnit(enemy);
		run(script.game, 1);
		assertFalse(script.isTrue("UnitAlive", script.unit(enemy)));
		script.call("InitAssault");
		script.call("AddAssault", integer(3), id("ha01"));
		script.call("AttackMoveKill", script.unit(enemy));
		assertFalse(script.ai.attackCaptain.hasGoal());
	}

	@Test
	void aRemovedHeroIsNoIgnoredUnit() throws Exception {
		final Script script = script(newGame());
		final CUnit hero = unit(script.game, "Hero", 0, 1500, 1600);
		run(script.game, SECOND);
		assertEquals(1, script.count("IgnoredUnits", id("Hero")));
		script.game.removeUnit(hero);
		run(script.game, SECOND);
		assertEquals(0, script.count("IgnoredUnits", id("Hero")));
	}

	@Test
	void theGuardPostOfARemovedUnitIsTakenByTheNextOne() throws Exception {
		final Script script = settled(0);
		script.call("AddGuardPost", id("ha01"), RealJassValue.of(1700), RealJassValue.of(1700));
		final CUnit guard = unit(script.game, "ha01", 0, 1500, 1000);
		run(script.game, 10 * SECOND);
		assertTrue(guard.distance(1700, 1700) < 200, "at its post");
		script.game.removeUnit(guard);
		run(script.game, SECOND);
		assertFalse(script.ai.guardPositions.containsKey(guard));
		final CUnit next = unit(script.game, "ha01", 0, 1500, 1000);
		run(script.game, 10 * SECOND);
		assertTrue(next.distance(1700, 1700) < 200, "at the post");
	}

	@Test
	void anAllysBuildingIsNoEnemyBase() throws Exception {
		final Script script = settled(0);
		script.game.getPlayer(1).setSlotState(CPlayerSlotState.PLAYING);
		final CUnit base = script.named("GetEnemyBase");
		assertEquals(1, base.getPlayerIndex());
		script.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
		script.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
		assertNull(script.named("GetEnemyBase"));
		script.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, false);
		assertEquals(base, script.named("GetEnemyBase"));
	}

	@Test
	void workersAskedForInATownThatIsNotThereGoOnWithTheirWork() throws Exception {
		final Script script = settled(0);
		script.call("ClearHarvestAI");
		script.call("HarvestWood", integer(7), integer(5));
		run(script.game, 5 * SECOND);
		int idle = 0;
		for (final CUnit unit : script.game.getUnits()) {
			idle += (unit.getPlayerIndex() == 0) && AIUnits.isWorkerType(unit) && AIUnits.isIdle(unit) ? 1 : 0;
		}
		assertEquals(0, idle);
	}

	static Script playing(final String source) throws Exception {
		final CSimulation game = newGame();
		game.getPlayer(1).setAiScript(null);
		return new Script(game, 0).start(source);
	}

	@Test
	@NoSurvivedErrors.Expected("A thread without a function")
	void aThreadWithoutAFunctionEndsAndTheOthersGoOn() throws Exception {
		final Script script = playing("function main takes nothing returns nothing\ncall StartThread(null)\ncall Log(1)\n"
				+ "call SuicideUnitEx(1, 'ha01', 99)\ncall Log(2)\ncall Sleep(1.0)\ncall Log(3)\nendfunction\n");
		unit(script.game, "ha01", 0, 1500, 1500);
		run(script.game, 2 * SECOND);
		assertEquals(Arrays.asList("1", "2", "3"), values(script));
		assertEquals(0, script.errors());
	}

	static List<String> values(final Script script) {
		final List<String> values = new ArrayList<>();
		for (final String line : script.log) {
			values.add(line.substring(line.indexOf(' ') + 1));
		}
		return values;
	}

	/** The answers against what stands on the map, in a town, without a group, without a hall and with nobody left. */
	@Test
	void theAnswersFitWhatTheMatchHolds() throws Exception {
		final Script script = settled(3);
		final CUnit mine = script.ai.getTown(0).getMine();
		assertEquals(0, script.count("GetAiPlayer"));
		assertEquals(5, script.count("GetUnitCount", id("work")));
		assertEquals(5, script.count("GetTownUnitCount", id("work"), integer(0), BooleanJassValue.TRUE));
		assertEquals(0, script.count("GetTownUnitCount", id("work"), integer(4), BooleanJassValue.TRUE));
		assertEquals(5, script.count("GetPlayerUnitTypeCount",
				new HandleJassValue(script.type("player"), script.game.getPlayer(1)), id("work")));
		assertEquals(385, script.count("GetUnitGoldCost", id("hall")));
		assertEquals(205, script.count("GetUnitWoodCost", id("hall")));
		assertEquals(60, script.count("GetUnitBuildTime", id("hall")));
		assertEquals(0, script.count("GetUnitGoldCost", id("Hero")));
		assertEquals(1, script.count("GetMinesOwned"));
		assertEquals(mine.getGold(), script.count("GetGoldOwned"));
		assertEquals(0, script.count("TownWithMine"));
		assertTrue(script.isTrue("TownHasMine", integer(0)));
		assertFalse(script.isTrue("TownHasMine", integer(1)));
		assertTrue(script.isTrue("TownHasHall", integer(0)));
		assertFalse(script.isTrue("TownHasHall", integer(-1)));
		assertEquals(0, script.named("GetBuilding",
				new HandleJassValue(script.type("player"), script.game.getPlayer(0))).getPlayerIndex());
		assertEquals(1, script.count("GetNextExpansion"));
		assertEquals((int) script.ai.pendingExpansion.getMine().getX(), script.count("GetExpansionX"));
		assertTrue(AIUnits.isWorkerType(script.named("GetExpansionPeon")));
		assertTrue(script.isTrue("CreepsOnMap"));
		assertFalse(script.isTrue("TownThreatened"));

		// No group has been asked for, then one that dies.
		assertTrue(script.isTrue("CaptainIsEmpty"));
		assertEquals(0, script.count("CaptainGroupSize"));
		script.call("InitAssault");
		assertTrue(script.isTrue("AddAssault", integer(3), id("ha01")));
		assertFalse(script.isTrue("AddAssault", integer(1), id("hb01")));
		assertEquals(3, script.count("CaptainGroupSize"));
		assertEquals(100, script.count("CaptainReadinessHP"));
		loseEverything(script.game, 0, false);
		assertTrue(script.isTrue("CaptainIsEmpty"));
		assertEquals(0, script.count("CaptainGroupSize"));
		assertEquals(0, script.count("CaptainReadinessHP"));
		assertFalse(script.isTrue("CaptainInCombat", BooleanJassValue.TRUE));
		assertTrue(script.isTrue("CaptainAtGoal"));
		run(script.game, SECOND);
		assertEquals(0, script.count("GetUnitCount", id("work")));
		assertNull(script.named("GetExpansionPeon"));

		loseEverything(script.game, 0, true);
		run(script.game, 2 * SECOND);
		assertFalse(script.isTrue("TownHasHall", integer(0)));
		assertTrue(script.isTrue("TownHasMine", integer(0)));
		assertEquals(0, script.count("GetMinesOwned"));
		assertEquals(0, script.count("GetGoldOwned"));
		assertEquals(-1, script.count("TownWithMine"));
		assertNull(script.named("GetBuilding", new HandleJassValue(script.type("player"), script.game.getPlayer(0))));
		assertFalse(script.isTrue("SetProduce", integer(1), id("hall"), integer(-1)));
		assertEquals(0, script.errors());
	}
}
