package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.TestObjects;

/** The lines of the Message Log and the messages on the screen, as the maps' texts make them. */
class MessageLogTest {
	@TempDir
	Path saves;
	private GameWindows windows;
	private MeleeMessageLog log;

	@BeforeEach
	void open() throws IOException {
		this.windows = new GameWindows(
				new HudStage(1600, 1200, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.432f)), 2,
				this.saves);
		this.windows.messageLog();
		this.log = this.windows.hud.stage.ui.messageLog;
		TestObjects.set(this.log, "lines", new ArrayDeque<>());
	}

	@AfterEach
	void close() {
		this.windows.close();
	}

	private List<?> shownLines() {
		return (List<?>) TestObjects.get(TestObjects.get(this.log, "area"), "listItems");
	}

	@Test
	void aColorEndsWithItsMessage() {
		this.log.add("|cffff0000Red|nstill red|n");
		this.log.add("White |cff00ff00green|r");
		this.log.add("Bars||not a break");
		this.log.update();
		assertEquals(Arrays.asList("|cffff0000Red|r", "|cffff0000still red|r", "White |cff00ff00green|r",
				"Bars||not a break"), shownLines());
	}

	@Test
	void manyMessagesOfOneStepAreLaidOutOnce() {
		final Object before = shownLines().toString();
		for (int i = 0; i < 200; i++) {
			this.log.add("message " + i);
		}
		assertEquals(before, shownLines().toString(), "the lines are made once, for the next frame");
		this.log.update();
		assertEquals(128, shownLines().size());
		assertEquals("message 72", shownLines().get(0));
		assertEquals("message 199", shownLines().get(127));
	}
}
