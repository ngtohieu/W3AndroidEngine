package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

class AbilityTargetVisitorJassTest {
	@Test
	void aTargetReachesTheScriptAsAHandleOfItsOwnType() {
		final GlobalScope globalScope = new JassProgram().getGlobalScope();
		for (final String type : new String[] { "unit", "item", "destructable", "location" }) {
			globalScope.loadTypeDefinition(type, "handle");
		}
		final List<String> types = new ArrayList<>();
		final AbilityTargetVisitorJass visitor = new AbilityTargetVisitorJass(1, globalScope) {
			@Override
			public void runMethodReturnNothing(final GlobalScope globalScope, final Integer idxVtable,
					final List<JassValue> arguments) {
				types.add(((HandleJassValue) arguments.get(0)).getType().getName());
			}
		};
		visitor.accept(TestObjects.allocate(CUnit.class));
		visitor.accept(TestObjects.allocate(CItem.class));
		visitor.accept(TestObjects.allocate(CDestructable.class));
		visitor.accept(new AbilityPointTarget(0, 0));
		assertEquals("[unit, item, destructable, location]", types.toString());
	}
}
