package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.AllyColorFilter;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

import net.warsmash.parsers.jass.SmashJassParser;

class NullAndOptionNativesTest {
	private static List<Integer> run(final JassProgram program, final String... lines) throws Exception {
		final List<Integer> reported = new ArrayList<>();
		program.getJassNativeManager().createNative("Report", (arguments, globalScope, triggerScope) -> {
			reported.add(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()));
			return null;
		});
		new SmashJassParser(new StringReader("native Report takes integer value returns nothing\n"
				+ String.join("\n", lines) + "\n")).scanAndParse("war3map.j", program);
		program.initialize();
		final JassThread thread = program.getGlobalScope().createThread("test", Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		return reported;
	}

	@Test
	void removingNoUnitDoesNothingAndTheThreadGoesOn() throws Exception {
		final JassProgram program = NativeNullHandlesTest.registerNatives();
		final CSimulation simulation = (CSimulation) NativeNullHandlesTest.instanceOf(CSimulation.class);
		final int units = simulation.getUnits().size();
		assertEquals(List.of(1), run(program, //
				"native RemoveUnit takes unit whichUnit returns nothing", //
				"function test takes nothing returns nothing", //
				"    call RemoveUnit(null)", //
				"    call Report(1)", //
				"endfunction"));
		assertEquals(units, simulation.getUnits().size());
	}

	@Test
	void noItemHasNoPlayer() throws Exception {
		assertEquals(List.of(1), run(NativeNullHandlesTest.registerNatives(), //
				"native GetItemPlayer takes item whichItem returns player", //
				"function test takes nothing returns nothing", //
				"    if GetItemPlayer(null) == null then", //
				"        call Report(1)", //
				"    endif", //
				"endfunction"));
	}

	@Test
	void aScriptSetsTheAllyColorFilterOfTheGameAndReadsItBack() throws Exception {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final AllyColorFilter filter = new AllyColorFilter(null);
		filter.setState(1);
		TestObjects.set(viewer, "allyColorFilter", filter);
		final JassProgram program = new JassProgram();
		final Constructor<CampaignNatives> constructor = CampaignNatives.class.getDeclaredConstructor(JassProgram.class,
				War3MapViewer.class, WarsmashUI.class);
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(program, viewer, null), "registerAllyColorFilter", new Class<?>[0]);
		assertEquals(List.of(1, 2), run(program, //
				"native SetAllyColorFilterState takes integer state returns nothing", //
				"native GetAllyColorFilterState takes nothing returns integer", //
				"function test takes nothing returns nothing", //
				"    call Report(GetAllyColorFilterState())", //
				"    call SetAllyColorFilterState(2)", //
				"    call Report(GetAllyColorFilterState())", //
				"endfunction"));
		assertEquals(2, filter.getState());
	}
}
