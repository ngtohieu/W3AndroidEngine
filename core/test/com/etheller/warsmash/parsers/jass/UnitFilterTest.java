package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The units of an enumeration share one scope, but what a filter leaves behind keeps the unit it was started for. */
class UnitFilterTest {
	private final GlobalScope globalScope = new JassProgram().getGlobalScope();
	private final CUnit entering = TestObjects.allocate(CUnit.class);
	private final CUnit first = TestObjects.allocate(CUnit.class);
	private final CUnit second = TestObjects.allocate(CUnit.class);
	private final CUnit third = TestObjects.allocate(CUnit.class);
	private final CommonTriggerExecutionScope event = new CommonTriggerExecutionScope(
			(Trigger) null);

	UnitFilterTest() {
		TestObjects.set(this.event, "enteringUnit", this.entering);
	}

	@Test
	void theUnitsShareTheScopeAndReadTheEventInIt() {
		final List<CommonTriggerExecutionScope> scopes = new ArrayList<>();
		final List<CUnit> units = new ArrayList<>();
		final UnitFilter filter = new UnitFilter((scope, triggerScope) -> {
			final CommonTriggerExecutionScope own = (CommonTriggerExecutionScope) triggerScope;
			assertSame(this.entering, own.getEnteringUnit());
			scopes.add(own);
			return units.add(own.getFilterUnit());
		}, this.globalScope, this.event);
		assertTrue(filter.accepts(this.first));
		assertTrue(filter.accepts(this.second));
		assertEquals(List.of(this.first, this.second), units);
		assertSame(scopes.get(0), scopes.get(1));
		assertNotSame(this.event, scopes.get(0));
		assertSame(null, this.event.getFilterUnit());
	}

	@Test
	void aThreadThatTheFilterStartsKeepsItsUnit() {
		final List<JassThread> threads = new ArrayList<>();
		final UnitFilter filter = new UnitFilter((scope, triggerScope) -> {
			if (((CommonTriggerExecutionScope) triggerScope).getFilterUnit() != this.second) {
				threads.add(scope.createThread(0, triggerScope));
			}
			return true;
		}, this.globalScope, this.event);
		filter.accepts(this.first);
		filter.accepts(this.second);
		filter.accepts(this.third);
		filter.accepts(this.second);
		assertSame(this.first, ((CommonTriggerExecutionScope) threads.get(0).triggerScope).getFilterUnit());
		assertSame(this.third, ((CommonTriggerExecutionScope) threads.get(1).triggerScope).getFilterUnit());
	}

	@Test
	void anEnumerationInsideAFilterLeavesTheUnitOfTheOuterOne() {
		final UnitFilter outer = new UnitFilter((scope, triggerScope) -> {
			new UnitFilter((innerScope, innerTriggerScope) -> true, scope, triggerScope).accepts(this.second);
			assertSame(this.first, ((CommonTriggerExecutionScope) triggerScope).getFilterUnit());
			return true;
		}, this.globalScope, this.event);
		assertTrue(outer.accepts(this.first));
	}
}
