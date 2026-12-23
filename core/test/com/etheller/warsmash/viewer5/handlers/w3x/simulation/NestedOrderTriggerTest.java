package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassLog;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.parsers.jass.triggers.BoolExprCondition;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadRunner;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A trigger on any issued order that places its own unit raises the next order event with it. Such a chain has to end
 * at the same count on every device, whatever the size of the thread's stack.
 */
class NestedOrderTriggerTest {
	private static final String SCRIPT = String.join("\n", //
			"native Place takes nothing returns nothing", //
			"globals", //
			"    integer started = 0", //
			"    integer finished = 0", //
			"endglobals", //
			"function Once takes nothing returns nothing", //
			"    set started = started + 1", //
			"    call Place()", //
			"    set finished = finished + 1", //
			"endfunction", //
			"function Twice takes nothing returns nothing", //
			"    set started = started + 1", //
			"    call Place()", //
			"    call Place()", //
			"    set finished = finished + 1", //
			"endfunction", //
			"function Check takes nothing returns boolean", //
			"    call Once()", //
			"    return true", //
			"endfunction", //
			"");

	private static final long SMALL_STACK = SimThreadRunner.STACK_BYTES / 4;
	private static final long TINY_STACK = 512L << 10;
	private static final long LARGE_STACK = SimThreadRunner.STACK_BYTES * 4;

	private enum Role {
		ACTION, CONDITION, FILTER
	}

	private CSimulation game;
	private CUnit unit;
	private JassProgram program;
	/** Calls that Place makes of its own before it orders, so that a chain ends a small stack, compiled or not. */
	private int callsInPlace;

	/** A player's unit whose every order fires the trigger with this function as its action, its condition or the filter of its event. */
	private void listen(final String function, final Role role) throws Exception {
		this.game = TestObjects.allocate(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		players.add(player);
		TestObjects.set(this.game, "players", players);

		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		this.unit = new CUnit(1, 0, 10, 20, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 0f, 50, 270, 522, 0, type);
		this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.unit.orders.currentBehavior = this.unit.getStopBehavior();

		this.program = new JassProgram();
		this.program.getJassNativeManager().createNative("Place", (arguments, scope, triggerScope) -> {
			place(this.callsInPlace);
			return null;
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.j", this.program);
		this.program.initialize();
		final GlobalScope scope = this.program.getGlobalScope();
		final Trigger trigger = new Trigger();
		final InstructionCodeJassValue code = new InstructionCodeJassValue(
				scope.getUserFunctionInstructionPtr(function));
		final BoolExprCondition expression = new BoolExprCondition(code, scope);
		if (role == Role.ACTION) {
			trigger.addAction(code);
		}
		else if (role == Role.CONDITION) {
			trigger.addCondition(expression);
		}
		player.addEvent(new CPlayerEvent(scope, player, trigger, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER,
				role == Role.FILTER ? expression : null));
	}

	private int place(final int calls) {
		if (calls > 0) {
			return 1 + place(calls - 1);
		}
		if ((this.callsInPlace > 0) && (read("started") > 2000)) {
			// Far too many: a chain that branches at every level would not end within the test.
			return 0;
		}
		CUnitScriptPlacement.endOrder(this.unit, this.game);
		return 0;
	}

	private int read(final String global) {
		return this.program.getGlobalScope().getGlobal(global).visit(IntegerJassValueVisitor.getInstance());
	}

	/** How often the function started and finished after one order from the player. */
	private String count(final String function, final Role role, final long stackSize) throws Exception {
		listen(function, role);
		final Thread thread = new Thread(null,
				() -> this.unit.fireOrderEvents(this.game, new COrderNoTarget(0, 0, OrderIds.stop, false)), "game",
				stackSize);
		thread.start();
		thread.join();
		return read("started") + " " + read("finished");
	}

	/** The same with a script in Lua, whose own calls into the game are limited too. */
	private String countLua(final long stackSize) throws Exception {
		listen("Once", Role.ACTION);
		final Trigger trigger = new Trigger();
		this.program.getJassNativeManager().createNative("Listen", (arguments, scope, triggerScope) -> {
			trigger.addAction((CodeJassValue) arguments.get(0));
			return null;
		});
		TestObjects.set(this.game.getPlayer(0), "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		this.game.getPlayer(0).addEvent(this.program.getGlobalScope(), trigger,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER);
		final int[] counts = new int[2];
		this.program.getJassNativeManager().createNative("Started", (arguments, scope, triggerScope) -> {
			counts[0]++;
			return null;
		});
		this.program.getJassNativeManager().createNative("Finished", (arguments, scope, triggerScope) -> {
			counts[1]++;
			return null;
		});
		new SmashJassParser(new StringReader("native Listen takes code c returns nothing\n"
				+ "native Started takes nothing returns nothing\nnative Finished takes nothing returns nothing\n")).scanAndParse("lua.j",
				this.program);
		this.program.initialize();
		final Thread thread = new Thread(null, () -> {
			try (LuaEnvironment lua = new LuaEnvironment(this.program.getGlobalScope(), host())) {
				lua.runNow(lua.loadChunk(("Listen(function() Started() Place() Place() Finished() end) Place()")
						.getBytes(StandardCharsets.UTF_8), "test"));
			}
		}, "game", stackSize);
		thread.start();
		thread.join();
		return counts[0] + " " + counts[1];
	}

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

	private void assertSameCount(final String expected, final String function, final Role role) throws Exception {
		assertEquals(expected, count(function, role, SMALL_STACK), "small stack");
		assertEquals(expected, count(function, role, LARGE_STACK), "large stack");
	}

	@Test
	void aChainOfActionsEndsAtTheSameCountOnEveryStack() throws Exception {
		assertSameCount("1000 1000", "Once", Role.ACTION);
	}

	@Test
	void aChainOfConditionsOrFiltersEndsAtTheSameCountOnEveryStack() throws Exception {
		assertSameCount("1000 1000", "Check", Role.CONDITION);
		assertSameCount("1000 1000", "Check", Role.FILTER);
	}

	/** Two placements in each trigger would double the triggers at every level. */
	@Test
	void aTriggerThatPlacesItsUnitTwiceEndsToo() throws Exception {
		final String count = count("Twice", Role.ACTION, SMALL_STACK);
		assertEquals(count, count("Twice", Role.ACTION, LARGE_STACK), "large stack");
		assertTrue(read("started") < 100000, "started and finished " + count);
	}

	@Test
	@NoSurvivedErrors.Expected("Lua's own limit of nested calls")
	void aChainInLuaEndsAtTheSameCountOnEveryStack() throws Exception {
		final String count = countLua(SMALL_STACK);
		assertEquals(count, countLua(LARGE_STACK), "large stack");
		assertTrue(Integer.parseInt(count.split(" ")[0]) < 100000, "started and finished " + count);
	}

	/** A placement in the last events of a cast raises the order event of its stop, but none of the two again. */
	@Test
	void aPlacementAtTheEndOfACastEndsToo() throws Exception {
		for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH,
				JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST }) {
			assertEquals("1 1", countCastEnd(event, false), event + " alone");
			assertEquals("1000 1000", countCastEnd(event, true), event + " and the order");
		}
	}

	/** Places the unit in this event of its cast, and in the order event that raises if the trigger has that too. */
	private String countCastEnd(final JassGameEventsWar3 event, final boolean ordersToo) throws Exception {
		listen("Once", Role.ACTION);
		final CPlayer player = this.game.getPlayer(0);
		if (!ordersToo) {
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		}
		final Trigger trigger = new Trigger();
		trigger.addAction(new InstructionCodeJassValue(
				this.program.getGlobalScope().getUserFunctionInstructionPtr("Once")));
		player.addEvent(this.program.getGlobalScope(), trigger,
				event == JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH ? JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH
						: JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST);
		this.unit.orders.currentBehavior = (CBehavior) Proxy.newProxyInstance(CBehavior.class.getClassLoader(),
				new Class<?>[] { CBehavior.class }, (proxy, method, arguments) -> {
					switch (method.getName()) {
					case "getBehaviorCategory":
						return CBehaviorCategory.SPELL;
					case "interruptable":
						return true;
					default:
						throw new AssertionError("the cast is over: " + method.getName());
					}
				});
		this.unit.setCastOrderId(OrderIds.holybolt);
		final CAbility ability = (CAbility) Proxy.newProxyInstance(CAbility.class.getClassLoader(),
				new Class<?>[] { CAbility.class }, (proxy, method, arguments) -> War3ID.fromString("AHhb"));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		final Thread thread = new Thread(null, () -> this.unit.fireSpellEvents(this.game, event, ability, null), "game",
				SMALL_STACK);
		thread.start();
		thread.join();
		return read("started") + " " + read("finished");
	}

	/** On a stack too small for the chain, which no thread of the game has, the chain ends once and the game goes on. */
	@Test
	@NoSurvivedErrors.Expected("The end of the stack")
	void aChainThatEndsTheStackEndsOnlyOnce() throws Exception {
		this.callsInPlace = 200;
		final AtomicReference<Throwable> escaped = new AtomicReference<>();
		final Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler((thread, error) -> escaped.set(error));
		try {
			count("Twice", Role.ACTION, TINY_STACK);
			assertTrue(read("started") < 2000, "started " + read("started"));
			for (final Role role : new Role[] { Role.CONDITION, Role.FILTER }) {
				count("Check", role, TINY_STACK);
				final int started = read("started");
				assertTrue((started > 0) && (started < 1000), "started " + started);
				assertNull(escaped.get(), "error in the thread of the game");
			}
		}
		finally {
			Thread.setDefaultUncaughtExceptionHandler(before);
		}
	}

	/** Every thread of the chain fails at Lua's own limit; the report of each would name all the threads below it. */
	@Test
	@NoSurvivedErrors.Expected("Lua's own limit of nested calls")
	void aChainInLuaDoesNotFillTheLog() throws Exception {
		final PrintStream before = JassLog.jassLogWriter;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		JassLog.jassLogWriter = new PrintStream(log);
		try {
			countLua(LARGE_STACK);
		}
		finally {
			JassLog.jassLogWriter = before;
		}
		assertTrue((log.size() > 0) && (log.size() < 4_000_000), "bytes " + log.size());
	}

	@Test
	void theNextOrderStartsANewChain() throws Exception {
		count("Once", Role.ACTION, LARGE_STACK);
		final Thread thread = new Thread(null,
				() -> this.unit.fireOrderEvents(this.game, new COrderNoTarget(0, 0, OrderIds.stop, false)), "game",
				LARGE_STACK);
		thread.start();
		thread.join();
		assertEquals(2000, read("started"));
	}
}
