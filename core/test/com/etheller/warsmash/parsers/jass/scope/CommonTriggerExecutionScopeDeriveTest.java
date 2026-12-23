package com.etheller.warsmash.parsers.jass.scope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;

/**
 * The scope made for each unit of an enumeration holds everything the scope it comes from holds, and only the unit
 * (or item, destructable, player) differs.
 */
class CommonTriggerExecutionScopeDeriveTest {
	private static List<Field> fields() {
		final List<Field> fields = new ArrayList<>();
		for (final Field field : CommonTriggerExecutionScope.class.getDeclaredFields()) {
			if (!Modifier.isStatic(field.getModifiers())) {
				field.setAccessible(true);
				fields.add(field);
			}
		}
		return fields;
	}

	/** Every field of the scope set to something that is not its default, as far as an object of the type can be made. */
	private static CommonTriggerExecutionScope filled(final Trigger trigger, final List<Field> unset) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger);
		int seed = 3;
		for (final Field field : fields()) {
			final Class<?> type = field.getType();
			try {
				if (type == int.class) {
					field.setInt(scope, seed++);
				}
				else if (type == float.class) {
					field.setFloat(scope, seed++ + 0.5f);
				}
				else if (type == boolean.class) {
					field.setBoolean(scope, true);
				}
				else if (type == String.class) {
					field.set(scope, "s" + seed++);
				}
				else if (type.isAssignableFrom(HashMap.class)) {
					field.set(scope, new HashMap<>());
				}
				else if (type.isEnum()) {
					field.set(scope, type.getEnumConstants()[type.getEnumConstants().length - 1]);
				}
				else if (!type.isInterface() && !Modifier.isAbstract(type.getModifiers())) {
					field.set(scope, TestObjects.allocate(type));
				}
				else {
					unset.add(field);
				}
			}
			catch (final ReflectiveOperationException | RuntimeException e) {
				unset.add(field);
			}
		}
		return scope;
	}

	private static void assertSameFieldsExcept(final CommonTriggerExecutionScope expected,
			final CommonTriggerExecutionScope actual, final String... except) {
		final List<String> skipped = new ArrayList<>(List.of(except));
		// say who holds this very object and whether a script changed it
		skipped.add("kept");
		skipped.add("changed");
		for (final Field field : fields()) {
			if (skipped.contains(field.getName())) {
				continue;
			}
			try {
				if (field.getType().isPrimitive()) {
					assertEquals(field.get(expected), field.get(actual), field.getName());
				}
				else {
					assertSame(field.get(expected), field.get(actual), field.getName());
				}
			}
			catch (final IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	@Test
	void everyFieldOfTheParentScopeReachesTheScopeOfAUnit() {
		final List<Field> unset = new ArrayList<>();
		final Trigger trigger = TestObjects.allocate(Trigger.class);
		final CommonTriggerExecutionScope parent = filled(trigger, unset);
		assertTrue(unset.size() < (fields().size() / 4), "fields left empty: " + unset);
		final CUnit unit = TestObjects.allocate(CUnit.class);

		final CommonTriggerExecutionScope filter = CommonTriggerExecutionScope.filterScope(parent, unit);
		assertSame(unit, filter.getFilterUnit());
		assertSame(trigger, filter.getTriggeringTrigger());
		assertSameFieldsExcept(parent, filter, "filterUnit");

		final CommonTriggerExecutionScope enumUnit = CommonTriggerExecutionScope.enumScope(parent, unit);
		assertSame(unit, enumUnit.getEnumUnit());
		assertSameFieldsExcept(parent, enumUnit, "enumUnit");

		final CItem item = TestObjects.allocate(CItem.class);
		assertSame(item, CommonTriggerExecutionScope.filterScope(parent, item).getFilterItem());
		assertSameFieldsExcept(parent, CommonTriggerExecutionScope.filterScope(parent, item), "filterItem");
		assertSameFieldsExcept(parent, CommonTriggerExecutionScope.enumScope(parent, item), "enumItem");

		final CDestructable destructable = TestObjects.allocate(CDestructable.class);
		assertSameFieldsExcept(parent, CommonTriggerExecutionScope.filterScope(parent, destructable),
				"filterDestructable");
		assertSameFieldsExcept(parent, CommonTriggerExecutionScope.enumScope(parent, destructable),
				"enumDestructable", "filterDestructable");

		final CPlayerJass player = (CPlayerJass) java.lang.reflect.Proxy.newProxyInstance(
				CPlayerJass.class.getClassLoader(), new Class<?>[] { CPlayerJass.class }, (proxy, method, args) -> null);
		assertSameFieldsExcept(parent, CommonTriggerExecutionScope.filterScope(parent, player), "filterPlayer");
		assertSameFieldsExcept(parent, CommonTriggerExecutionScope.enumScope(parent, player), "enumPlayer");

		assertSameFieldsExcept(parent, CommonTriggerExecutionScope.enumFileScope(parent, "x.txt"), "enumFilePath");
	}

	@Test
	void theScopeOfAUnitIsTheOneTheConstructorWithAParentMade() {
		final List<Field> unset = new ArrayList<>();
		final Trigger trigger = TestObjects.allocate(Trigger.class);
		final CommonTriggerExecutionScope parent = filled(trigger, unset);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final CommonTriggerExecutionScope viaConstructor = new CommonTriggerExecutionScope(trigger, parent);
		TestObjects.set(viaConstructor, "filterUnit", unit);
		assertSameFieldsExcept(viaConstructor, CommonTriggerExecutionScope.filterScope(parent, unit));
	}

	@Test
	void changingTheScopeOfAUnitLeavesTheParentAndTheNextUnitAlone() {
		final CommonTriggerExecutionScope parent = new CommonTriggerExecutionScope((Trigger) null);
		final CUnit first = TestObjects.allocate(CUnit.class);
		final CUnit second = TestObjects.allocate(CUnit.class);
		final CommonTriggerExecutionScope one = CommonTriggerExecutionScope.filterScope(parent, first);
		final CommonTriggerExecutionScope two = CommonTriggerExecutionScope.filterScope(parent, second);
		assertSame(first, one.getFilterUnit());
		assertSame(second, two.getFilterUnit());
		assertNull(parent.getFilterUnit());
	}

	@Test
	void aPlainParentScopeGivesAScopeWithNothingButTheUnit() {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.filterScope(TriggerExecutionScope.EMPTY,
				unit);
		assertSame(unit, scope.getFilterUnit());
		assertNull(scope.getTriggeringTrigger());
		assertNull(scope.getTriggeringUnit());
	}
}
