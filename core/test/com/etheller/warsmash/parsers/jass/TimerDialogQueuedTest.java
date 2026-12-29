package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/** The natives of a timer window with the simulation on its own thread: none of them waits for the render thread. */
class TimerDialogQueuedTest implements RenderEventSink {
	private final List<RenderEvent> events = new ArrayList<>();
	private final JassProgram program = new JassProgram();
	private final GlobalScope globals = this.program.getGlobalScope();
	private final SimpleFrame frame = new SimpleFrame("TimerDialog", null);
	private final CTimerDialog dialog = new CTimerDialog(null, null, this.frame, null, null);
	private int waits;

	TimerDialogQueuedTest() {
		for (final String type : new String[] { "timerdialog", "dialog", "button" }) {
			this.globals.registerHandleType(type);
		}
		this.frame.setVisible(false);
		final QuestNatives natives = TestObjects.allocate(QuestNatives.class);
		TestObjects.set(natives, "jassProgramVisitor", this.program);
		TestObjects.set(natives, "globals", this.globals);
		TestObjects.set(natives, "gameUI", TestObjects.allocate(GameUI.class));
		TestObjects.set(natives, "simulation", TestObjects.allocate(CSimulation.class));
		final LocalUiLink link = LocalUiLink.queued(this, new LocalUiLink.RenderCaller() {
			@Override
			public <T> T call(final String why, final Supplier<T> call) {
				TimerDialogQueuedTest.this.waits++;
				return call.get();
			}
		}, () -> 0);
		TestObjects.set(natives, "link", link);
		TestObjects.call(natives, "registerTimerDialogsAndLeaderboards", new Class<?>[0]);
	}

	@Override
	public RenderEvent begin(final int code) {
		final RenderEvent event = new RenderEvent();
		event.code = code;
		return event;
	}

	@Override
	public void emit(final RenderEvent event) {
		this.events.add(event);
	}

	private JassValue call(final String name, final JassValue... rest) {
		final List<JassValue> arguments = new ArrayList<>();
		arguments.add(new HandleJassValue(this.globals.getHandleType("timerdialog"), this.dialog));
		arguments.addAll(Arrays.asList(rest));
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(arguments, this.globals, null);
	}

	private void playAll() {
		for (final RenderEvent event : this.events) {
			((Runnable) event.o0).run();
		}
		this.events.clear();
	}

	@Test
	void theScriptSeesItsWindowDisplayedAtOnceAndTheFrameFollows() {
		assertEquals(BooleanJassValue.FALSE, call("IsTimerDialogDisplayed"));
		call("TimerDialogDisplay", BooleanJassValue.TRUE);
		assertEquals(BooleanJassValue.TRUE, call("IsTimerDialogDisplayed"));
		assertFalse(this.frame.isVisible(), "the frame belongs to the render thread");
		playAll();
		assertTrue(this.frame.isVisible());
		assertEquals(0, this.waits);
	}

	@Test
	void theInterfaceOfOneComputerDoesNotChangeTheAnswer() {
		call("TimerDialogDisplay", BooleanJassValue.TRUE);
		playAll();
		this.frame.setReplaced(true);
		assertEquals(BooleanJassValue.TRUE, call("IsTimerDialogDisplayed"));
	}

	@Test
	void theTimeAScriptSetsIsShownAlsoByADialogWithATimer() {
		final CSimulation game = (CSimulation) TestObjects.allocate(CSimulation.class);
		final CTimer timer = new CTimer() {
			@Override
			public void onFire(final CSimulation simulation) {
			}

			@Override
			public float getRemaining(final CSimulation simulation) {
				return 60;
			}
		};
		TestObjects.set(game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.dialog, "timer", timer);
		assertEquals(60, this.dialog.getRemainingSeconds(game));
		call("TimerDialogSetRealTimeRemaining", RealJassValue.of(30));
		assertEquals(30, this.dialog.getRemainingSeconds(game));
		TestObjects.set(game, "gameTurnTick", 200);
		assertEquals(20, this.dialog.getRemainingSeconds(game), 0.001f);
	}

	@Test
	void theTimeAndTheTitleAreTheScriptsAtOnce() {
		call("TimerDialogSetTitle", new StringJassValue("Wave 2"));
		call("TimerDialogSetRealTimeRemaining", RealJassValue.of(30));
		call("TimerDialogSetSpeed", RealJassValue.of(2));
		assertEquals("Wave 2", this.dialog.getTitle());
		assertEquals(30, this.dialog.getRemainingSeconds((CSimulation) TestObjects.allocate(CSimulation.class)));
		assertEquals(0, this.waits);
		assertEquals(1, this.events.size(), "only the title has a frame to change");
	}
}
