package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadRunner;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

import net.warsmash.parsers.jass.SmashJassParser;

/** A trigger on a unit's death that kills the next unit runs inside of itself once for every unit. */
class NestedDeathTriggerTest {
	private static final int UNITS = 330;
	private static final String SCRIPT = String.join("\n", //
			"native KillNext takes nothing returns nothing", //
			"native ExecuteFunc takes string name returns nothing", //
			"globals", //
			"    integer deaths = 0", //
			"    integer finished = 0", //
			"endglobals", //
			"function Count takes nothing returns nothing", //
			"    set deaths = deaths + 1", //
			"endfunction", //
			"function Kill takes nothing returns nothing", //
			"    call KillNext()", //
			"endfunction", //
			"function Direct takes nothing returns nothing", //
			"    set deaths = deaths + 1", //
			"    call KillNext()", //
			"    set finished = finished + 1", //
			"endfunction", //
			"function Indirect takes nothing returns nothing", //
			"    set deaths = deaths + 1", //
			"    call ExecuteFunc(\"Kill\")", //
			"    set finished = finished + 1", //
			"endfunction", //
			"");

	private static final class OneType extends CUnitData {
		private final CUnitType type;

		private OneType(final CUnitType type) {
			super(null, null, null, null, null, 0, 1);
			this.type = type;
		}

		@Override
		public CUnitType getUnitType(final War3ID typeId) {
			return this.type;
		}

		@Override
		public List<War3ID> getUpgradedFromTypeIds(final War3ID typeId) {
			return List.of();
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final JassProgram program = new JassProgram();
	private final CPlayer player;
	private final LinkedList<CUnit> living = new LinkedList<>();

	NestedDeathTriggerTest() {
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "removedDestructables",
				"projectiles", "newProjectiles", "unitInRangeEvents", "addedTimers", "addedOnTickTriggers",
				"removedOnTickTriggers", "postUpdateCallbacks", "runningPostUpdateCallbacks", "scriptTextTags",
				"timeOfDayVariableEvents", "gameStateVariableEvents" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "onTickTriggers", new LinkedList<>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "startTypeLastIndices",
				"queuedRequirementUpdates" }) {
			TestObjects.set(this.game, map, new HashMap<>());
		}
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "timeOfDayScale", 1f);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 1024, 1024), 32));
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[0]);
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "globalScope", this.program.getGlobalScope());
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "gameDayLength", 480f);
		TestObjects.set(constants, "gameDayHours", 24f);
		TestObjects.set(constants, "dawnTimeGameHours", 6f);
		TestObjects.set(constants, "duskTimeGameHours", 18f);
		TestObjects.set(constants, "defenseArmor", 0.06f);
		final float[][] damageTable = new float[CAttackType.values().length][CDefenseType.values().length];
		for (final float[] row : damageTable) {
			Arrays.fill(row, 1f);
		}
		TestObjects.set(constants, "damageBonusTable", damageTable);
		TestObjects.set(this.game, "gameplayConstants", constants);
		this.player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player)));

		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "upgradesUsed", new ArrayList<>());
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(type, "typeId", War3ID.fromString("hfoo"));
		TestObjects.set(this.game, "unitData", new OneType(type));
		for (int i = 0; i < UNITS; i++) {
			final CUnit unit = new CUnit(10 + i, 0, 10, 20, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 0f, 50, 270, 522,
					0, type);
			unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			unit.orders.currentBehavior = unit.getStopBehavior();
			this.living.add(unit);
		}
	}

	private int read(final String global) {
		return this.program.getGlobalScope().getGlobal(global).visit(IntegerJassValueVisitor.getInstance());
	}

	/** How many units died, and how many of the triggers came to their end, after the first unit is killed. */
	private static String killFirst(final String function, final long stackSize) throws Exception {
		final NestedDeathTriggerTest test = new NestedDeathTriggerTest();
		final GlobalScope scope = test.program.getGlobalScope();
		test.program.getJassNativeManager().createNative("KillNext", (arguments, globalScope, triggerScope) -> {
			if (!test.living.isEmpty()) {
				test.living.removeFirst().kill(test.game);
			}
			return null;
		});
		test.program.getJassNativeManager().createNative("ExecuteFunc", (arguments, globalScope, triggerScope) -> {
			globalScope.runThreadUntilSleep(
					globalScope.createThread(globalScope.getUserFunctionInstructionPtr("Kill"), triggerScope));
			return null;
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.j", test.program);
		test.program.initialize();
		final Trigger trigger = new Trigger();
		trigger.addAction(new InstructionCodeJassValue(scope.getUserFunctionInstructionPtr(function)));
		test.player.addEvent(
				new CPlayerEvent(scope, test.player, trigger, JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH, null));
		final Thread thread = new Thread(null, () -> scope.runThreadUntilCompletion(
				scope.createThread(scope.getUserFunctionInstructionPtr("Kill"), TriggerExecutionScope.EMPTY)), "game",
				stackSize);
		thread.start();
		thread.join();
		return test.read("deaths") + " " + test.read("finished");
	}

	/** How often a unit dies whose damaged event runs this for it, by a hit for this much. */
	private static int deathsOfHitUnit(final BiConsumer<NestedDeathTriggerTest, CUnit> inEvent, final float damage)
			throws Exception {
		final NestedDeathTriggerTest test = new NestedDeathTriggerTest();
		final CUnit target = test.living.removeFirst();
		final CUnit source = test.living.removeFirst();
		final GlobalScope scope = test.program.getGlobalScope();
		final boolean[] entered = new boolean[1];
		test.program.getJassNativeManager().createNative("KillNext", (arguments, globalScope, triggerScope) -> {
			if (!entered[0]) {
				entered[0] = true;
				inEvent.accept(test, target);
			}
			return null;
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.j", test.program);
		test.program.initialize();
		final Trigger damaged = new Trigger();
		damaged.addAction(new InstructionCodeJassValue(scope.getUserFunctionInstructionPtr("Kill")));
		test.player.addEvent(
				new CPlayerEvent(scope, test.player, damaged, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED, null));
		final Trigger dies = new Trigger();
		dies.addAction(new InstructionCodeJassValue(scope.getUserFunctionInstructionPtr("Count")));
		test.player.addEvent(new CPlayerEvent(scope, test.player, dies, JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH, null));
		hit(test, target, source, damage);
		return test.read("deaths");
	}

	private static void hit(final NestedDeathTriggerTest test, final CUnit target, final CUnit source, final float damage) {
		target.damage(test.game, source, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null,
				damage);
	}

	@Test
	void aUnitKilledInItsDamagedEventDiesOnce() throws Exception {
		assertEquals(1, deathsOfHitUnit((test, target) -> {
		}, 1000f), "by the hit alone");
		assertEquals(1, deathsOfHitUnit((test, target) -> target.kill(test.game), 10f), "killed by the script");
		assertEquals(1, deathsOfHitUnit((test, target) -> target.kill(test.game), 1000f), "killed by both");
		assertEquals(1, deathsOfHitUnit((test, target) -> hit(test, target, test.living.getFirst(), 1000f), 1000f),
				"killed by a hit inside of the hit");
		assertEquals(1, deathsOfHitUnit((test, target) -> {
			final CUnit other = test.living.getFirst();
			final boolean[] answered = new boolean[1];
			target.addDamageTakenListener((simulation, attacker, unit, flags, damageType, damage, bonus, trueDamage) -> {
				if (!answered[0]) {
					answered[0] = true;
					hit(test, unit, other, 1000f);
				}
			});
		}, 10f), "killed by a hit a listener answers with");
	}

	@Test
	void aUnitRemovedInItsDamagedEventDoesNotDie() throws Exception {
		assertEquals(0, deathsOfHitUnit((test, target) -> test.game.removeUnit(target), 1000f));
	}

	@Test
	void aChainOfDeathsReachesEveryUnit() throws Exception {
		final String all = UNITS + " " + UNITS;
		assertEquals(all, killFirst("Direct", SimThreadRunner.STACK_BYTES));
		assertEquals(all, killFirst("Indirect", SimThreadRunner.STACK_BYTES));
	}
}
