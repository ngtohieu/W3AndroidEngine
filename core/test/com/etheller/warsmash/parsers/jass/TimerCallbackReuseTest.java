package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerNativeEvent;

import net.warsmash.parsers.jass.SmashJassParser;

/** Timer callbacks run on a thread and with an event used before; what one of them left there no later one sees. */
class TimerCallbackReuseTest {
	private static final String SCRIPT = String.join("\n", //
			"native Look takes nothing returns nothing", //
			"native SetDamage takes nothing returns nothing", //
			"native Keep takes nothing returns nothing", //
			"native Wait takes nothing returns nothing", //
			"globals", //
			"    integer runs = 0", //
			"endglobals", //
			"function Quick takes nothing returns nothing", //
			"    set runs = 5", //
			"endfunction", //
			"function Looks takes nothing returns nothing", //
			"    call Look()", //
			"endfunction", //
			"function SetsDamage takes nothing returns nothing", //
			"    call SetDamage()", //
			"    call Look()", //
			"endfunction", //
			"function LooksAndSets takes nothing returns nothing", //
			"    call Look()", //
			"    call SetDamage()", //
			"endfunction", //
			"function Keeps takes nothing returns nothing", //
			"    call Keep()", //
			"    call Look()", //
			"endfunction", //
			"function Waits takes nothing returns nothing", //
			"    call Wait()", //
			"    call Look()", //
			"endfunction", //
			"function Condition takes nothing returns boolean", //
			"    call Look()", //
			"    return true", //
			"endfunction", //
			"");

	private final List<CommonTriggerExecutionScope> scopes = new ArrayList<>();
	private final List<Float> damages = new ArrayList<>();
	private final List<Boolean> sleepEnds = new ArrayList<>();
	private GlobalScope scope;
	private CSimulation simulation;

	@BeforeEach
	void setUp() throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("Look", (arguments, globals, triggerScope) -> {
			final CommonTriggerExecutionScope event = CommonTriggerExecutionScope.of(triggerScope);
			this.scopes.add(event);
			this.damages.add(event.getDamageTaken());
			this.sleepEnds.add(globals.getCurrentThread().isSleepEndsThread());
			return null;
		});
		program.getJassNativeManager().createNative("SetDamage", (arguments, globals, triggerScope) -> {
			CommonTriggerExecutionScope.of(triggerScope).setDamageTaken(7);
			return null;
		});
		program.getJassNativeManager().createNative("Keep", (arguments, globals, triggerScope) -> {
			triggerScope.keep();
			return null;
		});
		program.getJassNativeManager().createNative("Wait", (arguments, globals, triggerScope) -> {
			CommonNatives.scriptWait(null, globals, 1);
			return null;
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("timer.j", program);
		program.initialize();
		this.scope = program.getGlobalScope();
		this.simulation = TestObjects.allocate(CSimulation.class);
		this.simulation.setGlobalScope(this.scope);
	}

	private InstructionCodeJassValue code(final String function) {
		return new InstructionCodeJassValue(this.scope.getUserFunctionInstructionPtr(function));
	}

	private void fire(final CTimerJass timer, final String function) {
		timer.setHandlerFunc(code(function));
		timer.onFire(this.simulation);
	}

	@Test
	void expiryOfATimerMakesNoGarbage() {
		final CTimerJass timer = new CTimerJass(1);
		timer.setHandlerFunc(code("Quick"));
		assertEquals(0, AllocatedBytes.perRun(() -> timer.onFire(this.simulation)));
	}

	@Test
	void whatACallbackSetOrKeptIsNotSeenByTheNext() {
		final CTimerJass timer = new CTimerJass(1);
		fire(timer, "Looks");
		fire(timer, "SetsDamage");
		fire(timer, "Looks");
		assertEquals(Arrays.asList(0f, 7f, 0f), this.damages);
		for (final CommonTriggerExecutionScope event : this.scopes) {
			assertSame(timer, event.getExpiringTimer());
		}
		this.scopes.clear();
		fire(timer, "Keeps");
		fire(timer, "Looks");
		assertNotSame(this.scopes.get(0), this.scopes.get(1));
	}

	@Test
	void callbackThatWaitedEndsAloneAndAConditionAfterACallbackIsNoCallback() {
		final CTimerJass timer = new CTimerJass(1);
		fire(timer, "Waits");
		assertTrue(this.sleepEnds.isEmpty());
		fire(timer, "Looks");
		assertSame(BooleanJassValue.TRUE, code("Condition").callAndExecuteCapturingReturnValue(this.scope,
				TriggerExecutionScope.EMPTY, "condition", BooleanJassValue.FALSE));
		fire(timer, "Looks");
		assertEquals(Arrays.asList(true, false, true), this.sleepEnds);
		assertFalse(this.scopes.get(1) == this.scopes.get(0));
	}

	/** The triggers of a repeating timer are told of its expiry with one event as well. */
	@Test
	void whatATriggerOfTheTimerSetIsNotSeenAtTheNextExpiry() {
		final CTimerJass timer = new CTimerJass(1);
		timer.setRepeats(true);
		final Trigger trigger = new Trigger();
		trigger.addAction(code("LooksAndSets"));
		timer.addEvent(trigger);
		timer.onFire(this.simulation);
		timer.onFire(this.simulation);
		final CTimerNativeEvent event = new CTimerNativeEvent(this.scope, trigger);
		event.setRepeats(true);
		event.onFire(this.simulation);
		event.onFire(this.simulation);
		assertEquals(Arrays.asList(0f, 0f, 0f, 0f), this.damages);
	}
}
