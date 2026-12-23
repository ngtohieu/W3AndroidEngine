package com.etheller.warsmash.parsers.jass.scope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * GetOrderPointX, GetOrderPointY, GetOrderPointLoc and GetEventDamage answer in the events that have a point or a damage and read 0, or a
 * null location, in every other one.
 */
class EventReaderScopeTest {
	private static final Set<JassGameEventsWar3> DAMAGE_EVENTS = EnumSet.of(JassGameEventsWar3.EVENT_UNIT_DAMAGED,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED, JassGameEventsWar3.EVENT_UNIT_DAMAGING,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING);
	private static final Trigger TRIGGER = new Trigger();

	private static JassProgram program;
	private static CSimulation simulation;

	@BeforeAll
	static void registerNatives() throws Exception {
		program = new JassProgram();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", simulation);
		final Class<?> triggerNatives = Class.forName("com.etheller.warsmash.parsers.jass.TriggerNatives");
		final Constructor<?> constructor = triggerNatives.getDeclaredConstructor(CommonEnvironment.class);
		constructor.setAccessible(true);
		final Object natives = constructor.newInstance(environment);
		register(triggerNatives.getDeclaredMethod("register"), natives);
		register(Class.forName("com.etheller.warsmash.parsers.jass.CustomMapNatives").getDeclaredMethod("register",
				JassProgram.class, War3MapViewer.class), null, program, TestObjects.allocate(War3MapViewer.class));
	}

	/** Registers natives, declaring the handle types they ask for, which a map's common.j declares otherwise. */
	private static void register(final Method method, final Object natives, final Object... arguments)
			throws Exception {
		method.setAccessible(true);
		while (true) {
			try {
				method.invoke(natives, arguments);
				return;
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

	private static JassValue call(final String name, final TriggerExecutionScope scope, final JassValue... arguments) {
		final List<JassValue> values = new ArrayList<>();
		Collections.addAll(values, arguments);
		return program.getJassNativeManager().getUndeclaredNative(name).call(values, program.getGlobalScope(), scope);
	}

	private static double read(final String name, final TriggerExecutionScope scope) {
		return call(name, scope).visit(RealJassValueVisitor.getInstance());
	}

	private static void assertPoint(final double x, final double y, final TriggerExecutionScope scope) {
		assertEquals(x, read("GetOrderPointX", scope));
		assertEquals(y, read("GetOrderPointY", scope));
	}

	private static LocationJass orderPoint(final TriggerExecutionScope scope) {
		return call("GetOrderPointLoc", scope).visit(ObjectJassValueVisitor.<LocationJass>getInstance());
	}

	private static void assertLocation(final float x, final float y, final TriggerExecutionScope scope) {
		assertPoint(x, y, scope);
		assertEquals(x, orderPoint(scope).x);
		assertEquals(y, orderPoint(scope).y);
	}

	private static void assertNoPoint(final TriggerExecutionScope scope) {
		assertPoint(0, 0, scope);
		final HandleIdAllocator handleIds = simulation.getHandleIdAllocator();
		final int before = handleIds.createHandleId();
		assertNull(orderPoint(scope));
		assertEquals(before + 1, handleIds.createHandleId(), "asking for a location that is not there takes no handle id");
	}

	private static CDamageEvent hit() {
		return new CDamageEvent(null, null, false, true, false, 12.5f, null, null, null);
	}

	@Test
	void thePointOrderEventsHaveTheOrderPoint() {
		for (final JassGameEventsWar3 event : EnumSet.of(JassGameEventsWar3.EVENT_UNIT_ISSUED_POINT_ORDER,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER)) {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.unitOrderPointScope(event, TRIGGER,
					null, 851986, 128.5f, -64f);
			assertLocation(128.5f, -64f, scope);
			// TriggerExecute and a group enumeration in the event keep its responses.
			assertLocation(128.5f, -64f, new CommonTriggerExecutionScope(TRIGGER, scope));
			assertLocation(128.5f, -64f, CommonTriggerExecutionScope.enumScope(scope, (CUnit) null));
		}
	}

	@Test
	void otherEventsHaveNoOrderPoint() {
		final CUnit target = TestObjects.allocate(CUnit.class);
		assertNoPoint(CommonTriggerExecutionScope.unitOrderScope(
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER, TRIGGER, null, 851972));
		assertNoPoint(CommonTriggerExecutionScope.unitOrderTargetScope(
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER, TRIGGER, null, 851971, target));
		assertNoPoint(CommonTriggerExecutionScope.unitSpellPointScope(
				JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT, TRIGGER, null, null,
				new AbilityPointTarget(128.5f, -64f), War3ID.fromString("AHbz")));
		assertNoPoint(CommonTriggerExecutionScope.unitDamageScope(JassGameEventsWar3.EVENT_UNIT_DAMAGED, TRIGGER,
				hit(), null));
		assertNoPoint(CommonTriggerExecutionScope.timerEventScope(TRIGGER));
		assertNoPoint(TriggerExecutionScope.EMPTY);
		for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
			if ((event != JassGameEventsWar3.EVENT_UNIT_ISSUED_POINT_ORDER)
					&& (event != JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER)) {
				assertNoPoint(CommonTriggerExecutionScope.unitOrderScope(event, TRIGGER, null, 0));
			}
		}
	}

	@Test
	void aPointOrderEventWithoutAPointHasTheOrigin() {
		assertLocation(0, 0, CommonTriggerExecutionScope.unitOrderScope(
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER, TRIGGER, null, 851986));
	}

	@Test
	void theDamageEventsHaveTheDamageAndTheChangeAScriptMakesToIt() {
		for (final JassGameEventsWar3 event : DAMAGE_EVENTS) {
			final CDamageEvent hit = hit();
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.unitDamageScope(event, TRIGGER, hit,
					null);
			assertEquals(12.5, read("GetEventDamage", scope));
			assertEquals(12.5, read("GetEventDamage", new CommonTriggerExecutionScope(TRIGGER, scope)));
			call("BlzSetEventDamage", scope, RealJassValue.of(50));
			assertEquals(50, read("GetEventDamage", scope));
			assertEquals(50f, hit.getDamage());
		}
	}

	@Test
	void otherEventsHaveNoDamageEvenAfterAScriptSetsOne() {
		for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
			if (DAMAGE_EVENTS.contains(event)) {
				continue;
			}
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.unitOrderScope(event, TRIGGER, null,
					0);
			assertEquals(0, read("GetEventDamage", scope), event.name());
			call("BlzSetEventDamage", scope, RealJassValue.of(50));
			assertEquals(0, read("GetEventDamage", scope), event.name());
		}
		final CommonTriggerExecutionScope noEvent = new CommonTriggerExecutionScope(TRIGGER);
		call("BlzSetEventDamage", noEvent, RealJassValue.of(50));
		assertEquals(0, read("GetEventDamage", noEvent));
		assertEquals(0, read("GetEventDamage", TriggerExecutionScope.EMPTY));
	}
}
