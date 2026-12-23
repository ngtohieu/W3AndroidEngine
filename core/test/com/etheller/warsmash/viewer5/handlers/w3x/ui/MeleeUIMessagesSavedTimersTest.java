package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

class MeleeUIMessagesSavedTimersTest {
	@Test
	void aWindowTheScriptDestroyedIsNotSavedWhileItWaitsToBeRemoved() {
		final CTimerDialog kept = new CTimerDialog(null, null, new SimpleFrame("TimerDialog", null), null, null);
		final CTimerDialog destroyed = new CTimerDialog(null, null, new SimpleFrame("TimerDialog", null), null, null);
		destroyed.markDestroyed();
		assertEquals(List.of(kept), MeleeUIMessages.keptTimerDialogs(Arrays.asList(kept, destroyed)));
	}
}
