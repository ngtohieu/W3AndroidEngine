package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * What a trigger, a handle or the timer queue holds is written into every save with all it holds. An inner class would
 * bring the object it was made in along, and one made in a native the whole holder of the natives, with the viewer and
 * the interface behind it.
 */
class SavedOuterObjectsTest {
	private static final String NATIVES = "com[.]etheller[.]warsmash[.]parsers[.]jass[.](\\w+Natives|Jass2)";

	private static boolean isHeld(final Class<?> type) {
		return RemovableTriggerEvent.class.isAssignableFrom(type) || TriggerBooleanExpression.class.isAssignableFrom(type)
				|| CHandle.class.isAssignableFrom(type);
	}

	private static List<Class<?>> saved(final boolean timers) throws Exception {
		final List<Class<?>> classes = SavedFieldAuditTest.scanClasses(CSimulation.class, "com/etheller/warsmash");
		classes.addAll(SavedFieldAuditTest.scanClasses(CHandle.class, "com/etheller/interpreter"));
		final List<Class<?>> held = new ArrayList<>();
		for (final Class<?> type : classes) {
			if (!type.isInterface() && !type.isEnum() && !Modifier.isAbstract(type.getModifiers())
					&& (isHeld(type) || (timers && CTimer.class.isAssignableFrom(type)))
					&& !SavedGameRules.isDroppedClass(type) && !SavedGameRules.isNameable(type)
					&& !SavedGameRules.isReplaceable(type)) {
				held.add(type);
			}
		}
		return held;
	}

	@Test
	void noClassOfATriggerOrAHandleKeepsTheObjectItWasMadeIn() throws Exception {
		final Set<String> inner = new TreeSet<>();
		final List<Class<?>> held = saved(false);
		for (final Class<?> type : held) {
			for (final Field field : SavedFieldAuditTest.savedFields(type)) {
				if (field.getName().startsWith("this$")) {
					inner.add(type.getName() + " keeps " + field.getType().getName());
				}
			}
		}
		assertTrue(held.size() > 50, "only " + held.size() + " classes looked at");
		assertEquals(Set.of(), inner);
	}

	@Test
	void nothingHeldLeadsToAHolderOfNatives() throws Exception {
		final Set<String> leaks = new TreeSet<>();
		final Map<Class<?>, String> ways = new HashMap<>();
		final Deque<Class<?>> open = new ArrayDeque<>();
		for (final Class<?> type : saved(true)) {
			ways.put(type, type.getName());
			open.add(type);
		}
		while (!open.isEmpty()) {
			final Class<?> type = open.poll();
			for (final Field field : SavedFieldAuditTest.savedFields(type)) {
				Class<?> next = field.getType();
				while (next.isArray()) {
					next = next.getComponentType();
				}
				final String way = ways.get(type) + "#" + field.getName();
				if (next.getName().matches(NATIVES)) {
					leaks.add(way + " : " + next.getName());
				}
				else if (next.getName().startsWith("com.etheller.") && !next.isEnum()
						&& !SavedGameRules.isDroppedClass(next) && !SavedGameRules.isNameable(next)
						&& !SavedGameRules.isReplaceable(next) && (ways.putIfAbsent(next, way) == null)) {
					open.add(next);
				}
			}
		}
		assertEquals(Set.of(), leaks);
	}

	@Test
	void aCooldownResetOfAnOlderSaveIsReadAsItsNamedClass() throws Exception {
		final String natives = "com.etheller.warsmash.parsers.jass.CampaignNatives$";
		assertEquals(natives + "CooldownReset", SavedObjectGraph.loadedClassName(natives + "1"));
		Class.forName(natives + "CooldownReset");
	}
}
