package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/** The simulation reads the timer windows while the interface makes and destroys them. */
class SimHeroArenaSourceTest {
	/** The interface destroys the last window as soon as the simulation has asked how many there are. */
	private static final class ShrinkingList extends CopyOnWriteArrayList<CTimerDialog> {
		@Override
		public int size() {
			final int size = super.size();
			if (size > 0) {
				super.remove(size - 1);
			}
			return size;
		}
	}

	private static CTimerDialog dialog(final String title) {
		final CTimerDialog dialog = TestObjects.allocate(CTimerDialog.class);
		TestObjects.set(dialog, "title", title);
		TestObjects.set(dialog, "timerDialogFrame", new SimpleFrame(title, null));
		TestObjects.set(dialog, "visible", true);
		TestObjects.set(dialog, "realTime", true);
		TestObjects.set(dialog, "realTimeBase", 30f);
		return dialog;
	}

	@Test
	void aWindowDestroyedMeanwhileDoesNotBreakThePass() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "units", new ArrayList<CUnit>());
		final ShrinkingList dialogs = new ShrinkingList();
		dialogs.add(dialog("Round"));
		dialogs.add(dialog("Arena"));
		final SimHeroArenaSource source = new SimHeroArenaSource(game, () -> 0, 0, dialogs);
		source.begin();
		assertEquals(2, source.timerCount());
		assertEquals("Arena", source.timerTitle(1));
	}
}
