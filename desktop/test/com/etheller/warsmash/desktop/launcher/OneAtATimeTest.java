package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class OneAtATimeTest {
	@Test
	void aSecondAskingBringsTheOpenOneForwardInsteadOfOpeningAnother() {
		final OneAtATime one = new OneAtATime();
		final List<String> done = new ArrayList<>();
		one.ask(forward -> {
			forward.accept(() -> done.add("forward"));
			done.add("open");
			// Asked again while the first one still waits for its answer, as a modal dialog's event loop allows.
			one.ask(again -> done.add("second"));
		});
		assertEquals(List.of("open", "forward"), done);
		one.ask(forward -> done.add("after"));
		assertEquals("after", done.get(2));
	}
}
