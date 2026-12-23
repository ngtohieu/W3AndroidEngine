package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The messages of the skipped part of a game: 20 steps are a second, and a message fades for 3 seconds. */
class SkippedMessagesTest {
	private static List<String> shown(final SkippedMessages<String> messages, final int tick) {
		final List<String> shown = new ArrayList<>();
		messages.show(tick, (text, duration, elapsed) -> shown.add(text + " " + duration + " " + elapsed));
		return shown;
	}

	@Test
	void onlyMessagesWithTimeLeftAreShownAndAsOldAsTheyAre() {
		final SkippedMessages<String> messages = new SkippedMessages<>(16, 3);
		messages.add("over", 10, 100);
		messages.add("stays", 0, 120);
		messages.add("fades", 10, 760);
		messages.add("new", 10, 960);
		messages.add("a hero's death, told a second later", 10, 1010);
		assertEquals(Arrays.asList("stays 0.0 44.0", "fades 10.0 12.0", "new 10.0 2.0",
				"a hero's death, told a second later 10.0 0.0"), shown(messages, 1000));
		assertEquals(Collections.emptyList(), shown(messages, 1000), "once");
	}

	@Test
	void fortyMinutesOfMessagesKeepNoMoreThanFitOnTheScreen() {
		final SkippedMessages<String> messages = new SkippedMessages<>(16, 3);
		for (int i = 0; i < 48000; i++) {
			messages.add("m" + i, 1000, i);
		}
		final List<String> shown = shown(messages, 48000);
		assertEquals(16, shown.size());
		assertEquals("m47984", shown.get(0).split(" ")[0]);
	}

	@Test
	void clearedMessagesDoNotComeBack() {
		final SkippedMessages<String> messages = new SkippedMessages<>(16, 3);
		messages.add("cleared", 10, 1);
		messages.clear();
		messages.add("after", 10, 1);
		assertEquals(Collections.singletonList("after 10.0 0.0"), shown(messages, 1));
	}
}
