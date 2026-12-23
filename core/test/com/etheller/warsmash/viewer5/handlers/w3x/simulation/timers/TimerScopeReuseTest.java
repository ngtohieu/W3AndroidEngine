package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.util.JassProgram;
import net.warsmash.parsers.jass.SmashJassParser;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** A periodic timer tells its callback and its triggers the same each time and makes the telling only once. */
class TimerScopeReuseTest {
	private static final int FIRES = 2000;

	private final CSimulation simulation = TestObjects.allocate(CSimulation.class);
	private final List<CommonTriggerExecutionScope> scopes = new ArrayList<>();
	private final GlobalScope scope;
	private boolean noting = true;

	TimerScopeReuseTest() throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("Note", (arguments, globalScope, triggerScope) -> {
			if (this.noting) {
				this.scopes.add((CommonTriggerExecutionScope) triggerScope);
			}
			return null;
		});
		new SmashJassParser(new StringReader(String.join("\n", //
				"native Note takes nothing returns nothing", //
				"function Callback takes nothing returns nothing", //
				"    call Note()", //
				"endfunction", //
				""))).scanAndParse("timer.j", program);
		program.initialize();
		this.scope = program.getGlobalScope();
		TestObjects.set(this.simulation, "globalScope", this.scope);
	}

	private InstructionCodeJassValue callback() {
		return new InstructionCodeJassValue(this.scope.getUserFunctionInstructionPtr("Callback"));
	}

	private Trigger trigger() {
		final Trigger trigger = new Trigger();
		trigger.addAction(callback());
		return trigger;
	}

	private static long allocatedBytes() {
		return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
				.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	private double bytesPerFire(final CTimer timer) {
		this.noting = false;
		double best = Double.MAX_VALUE;
		for (int round = 0; round < 5; round++) {
			final long before = allocatedBytes();
			for (int i = 0; i < FIRES; i++) {
				timer.onFire(this.simulation);
			}
			best = Math.min(best, (allocatedBytes() - before) / (double) FIRES);
		}
		return best;
	}

	private CTimerJass timer(final boolean repeats) {
		final CTimerJass timer = new CTimerJass(1);
		timer.setRepeats(repeats);
		return timer;
	}

	@Test
	void thePeriodicCallbackGetsTheSameScope() {
		final CTimerJass timer = timer(true);
		timer.setHandlerFunc(callback());
		// the thread made for the first callback holds that one's
		timer.onFire(this.simulation);
		this.scopes.clear();
		timer.onFire(this.simulation);
		timer.onFire(this.simulation);
		final double bytes = bytesPerFire(timer);
		assertEquals(2, this.scopes.size());
		assertSame(this.scopes.get(0), this.scopes.get(1));
		assertSame(timer, this.scopes.get(0).getExpiringTimer());
		assertSame(null, this.scopes.get(0).getTriggeringTrigger());
		assertTrue(bytes < 400, bytes + " bytes per expiry");
	}

	@Test
	void eachTriggerOfATimerGetsItsOwn() {
		final CTimerJass timer = timer(true);
		final Trigger first = trigger();
		final Trigger second = trigger();
		timer.addEvent(first);
		timer.addEvent(second);
		timer.onFire(this.simulation);
		timer.onFire(this.simulation);
		assertEquals(4, this.scopes.size());
		for (int i = 0; i < 4; i++) {
			assertSame((i % 2) == 0 ? first : second, this.scopes.get(i).getTriggeringTrigger());
			assertSame(timer, this.scopes.get(i).getExpiringTimer());
			assertEquals(JassGameEventsWar3.EVENT_GAME_TIMER_EXPIRED, this.scopes.get(i).getTriggerEventId());
		}
	}

	@Test
	void thePeriodicTimeEventOfATriggerGetsTheSameScope() {
		final Trigger trigger = trigger();
		final CTimerNativeEvent timer = new CTimerNativeEvent(this.scope, trigger);
		timer.setRepeats(true);
		timer.onFire(this.simulation);
		timer.onFire(this.simulation);
		final double bytes = bytesPerFire(timer);
		assertEquals(2, this.scopes.size());
		assertSame(this.scopes.get(0), this.scopes.get(1));
		assertSame(trigger, this.scopes.get(0).getTriggeringTrigger());
		assertSame(null, this.scopes.get(0).getExpiringTimer());
		assertTrue(bytes < 500, bytes + " bytes per expiry");
	}

	@Test
	void aTimerThatExpiresOnceKeepsNothing() {
		final CTimerJass timer = timer(false);
		timer.setHandlerFunc(callback());
		timer.onFire(this.simulation);
		timer.onFire(this.simulation);
		assertNotSame(this.scopes.get(0), this.scopes.get(1));
	}
}
