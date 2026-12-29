package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.OwnTime;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;

/** The boards remember what they measured of their texts; what they show is what a board laid out anew shows. */
class BoardTextsTest {
	private static final String[] WORDS = { "", " ", "Player", "|cffff0000Red|r", "||", "12", "of", "Wwwwwww", "|cff00", "|r",
			"iiii", "Łódź", "\uD83D\uDE00" };
	private static final int ROWS = 6;

	private static final class Boards {
		private final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);
		private final StagedNatives natives = new StagedNatives(this.stage);
		private final CLeaderboard leaderboard = this.natives.make("CreateLeaderboard");
		private final CMultiboard multiboard = this.natives.make("CreateMultiboard");
		private final List<CMultiboard.ItemHandle> cells = new ArrayList<>();

		private Boards() {
			for (int i = 0; i < ROWS; i++) {
				this.leaderboard.addItem("", 0, -2 - i);
			}
			this.natives.callValue("MultiboardSetRowCount", this.multiboard, ROWS);
			this.natives.callValue("MultiboardSetColumnCount", this.multiboard, 2);
			for (int i = 0; i < (2 * ROWS); i++) {
				this.cells.add(this.natives.make("MultiboardGetItem", this.multiboard, i / 2, i % 2));
			}
			this.natives.callValue("LeaderboardDisplay", this.leaderboard, true);
			this.natives.callValue("MultiboardDisplay", this.multiboard, true);
		}

		private void set(final String[] labels, final int[] values, final String[] texts, final double[] widths) {
			for (int i = 0; i < ROWS; i++) {
				this.natives.callValue("LeaderboardSetItemLabel", this.leaderboard, i, labels[i]);
				this.natives.callValue("LeaderboardSetItemValue", this.leaderboard, i, values[i]);
			}
			for (int i = 0; i < texts.length; i++) {
				this.natives.callValue("MultiboardSetItemValue", this.cells.get(i), texts[i]);
				this.natives.callValue("MultiboardSetItemWidth", this.cells.get(i), widths[i % 2]);
			}
			this.stage.frame();
		}

		private String shown() {
			final StringBuilder shown = new StringBuilder();
			final Object messages = TestObjects.get(this.stage.ui, "messages");
			shown.append(((StringFrame) TestObjects.get(messages, "leaderboardLabels")).getText()).append('\n');
			shown.append(((StringFrame) TestObjects.get(messages, "leaderboardValues")).getText()).append('\n');
			final List<?> cellTexts = (List<?>) TestObjects.get(TestObjects.get(this.stage.ui, "multiboard"), "cellTexts");
			for (int i = 0; i < cellTexts.size(); i++) {
				final StringFrame text = (StringFrame) cellTexts.get(i);
				if (text.isVisible()) {
					shown.append(i).append(text.getText()).append('\n');
				}
			}
			return shown.toString();
		}
	}

	private static String text(final Random random) {
		final StringBuilder text = new StringBuilder();
		for (int i = random.nextInt(9); i > 0; i--) {
			text.append(WORDS[random.nextInt(WORDS.length)]).append(random.nextBoolean() ? " " : "");
		}
		return text.toString();
	}

	@Test
	void aBoardChangedOftenShowsWhatAFreshOneShows() {
		final Random random = new Random(7);
		final Boards old = new Boards();
		final String[] labels = new String[ROWS];
		final int[] values = new int[ROWS];
		final String[] texts = new String[2 * ROWS];
		final double[] widths = { 0.05, 0.05 };
		for (int round = 0; round < 40; round++) {
			for (int i = 0; i < labels.length; i++) {
				labels[i] = (round > 0) && random.nextBoolean() ? labels[i] : text(random);
				values[i] = random.nextInt(random.nextBoolean() ? 9 : 99999);
			}
			for (int i = 0; i < texts.length; i++) {
				texts[i] = (round > 0) && random.nextBoolean() ? texts[i] : text(random);
			}
			widths[random.nextInt(2)] = 0.01 + (random.nextInt(8) * 0.01);
			old.set(labels, values, texts, widths);
			final Boards fresh = new Boards();
			fresh.set(labels, values, texts, widths);
			assertEquals(fresh.shown(), old.shown());
		}
	}

	@Test
	void aLabelOfThousandsOfLettersDoesNotHoldTheFrame() {
		final Boards boards = new Boards();
		final StringBuilder label = new StringBuilder();
		for (int i = 0; i < 2000; i++) {
			label.append("word").append(i % 7).append(' ');
		}
		boards.natives.callValue("LeaderboardSetItemLabel", boards.leaderboard, 3, label.toString());
		final long start = OwnTime.nanos();
		for (int i = 0; i < 5; i++) {
			boards.natives.callValue("LeaderboardSetItemValue", boards.leaderboard, i % ROWS, i);
			boards.stage.frame();
		}
		assertTrue((OwnTime.nanos() - start) < 4_000_000_000L);
	}
}
