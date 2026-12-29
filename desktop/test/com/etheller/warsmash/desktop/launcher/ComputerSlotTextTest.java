package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.FittedLine;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.QuestionLayout;

/** A computer's slot in the LAN room names its level whole, on its button and in the list that opens from it. */
class ComputerSlotTextTest {
	private static final int[][] WINDOWS = { { 1280, 720 }, { 1280, 800 }, { 1366, 768 }, { 1600, 900 }, { 1920, 1080 },
			{ 1920, 1200 }, { 2560, 1080 }, { 3840, 2160 } };

	/** Letters about as wide as those of the game's fonts, each for whole pixels of the window. */
	private static QuestionLayout.Measure letters(final float scale) {
		return new QuestionLayout.Measure() {
			@Override
			public float width(final String text, final float size) {
				float pixels = 0;
				for (int i = 0; i < text.length(); i++) {
					final char c = text.charAt(i);
					final float part = c >= 0x1100 ? 1 : c == ' ' ? 0.27f : (c == '(') || (c == ')') ? 0.34f
							: Character.isUpperCase(c) ? 0.68f : c >= 0x400 ? 0.58f : "ijlrt".indexOf(c) >= 0 ? 0.32f : 0.53f;
					pixels += Math.ceil(part * size * scale);
				}
				return pixels / scale;
			}

			@Override
			public float height(final String text, final float width, final float size) {
				int lines = 1;
				String line = "";
				for (final String word : text.split(" ")) {
					final String longer = line.isEmpty() ? word : line + " " + word;
					if (!line.isEmpty() && (width(longer, size) > width)) {
						lines++;
						line = word;
					}
					else {
						line = longer;
					}
				}
				return (lines * size * 1.2f) + (size * 0.3f);
			}
		};
	}

	/** "Computer (Normal)" and the other levels as the lobby writes them, in every language. */
	private static List<String> levels() throws Exception {
		final List<String> levels = new ArrayList<>();
		for (final File values : new File("../android/res").listFiles()) {
			final File file = new File(values, "strings.xml");
			if (values.getName().startsWith("values") && file.isFile()) {
				try (InputStream in = new FileInputStream(file)) {
					final LauncherStrings strings = new LauncherStrings(in);
					for (final String level : new String[] { "easy", "normal", "insane" }) {
						levels.add(strings.get("lan_computer", strings.get("lan_level_" + level)));
					}
				}
			}
		}
		assertTrue(levels.contains("Computer (Normal)"));
		assertTrue(levels.size() >= 36, levels.size() + " levels");
		return levels;
	}

	@Test
	void theButtonOfTheSlotHoldsEveryLevel() throws Exception {
		final Set<String> cut = new TreeSet<>();
		for (final int[] window : WINDOWS) {
			for (int percent = LauncherBoard.UI_MIN; percent <= LauncherBoard.UI_MAX; percent += 5) {
				final LauncherBoard b = LauncherBoard.window(window[0], window[1], percent);
				final float leftW = b.contentW - (b.tablet ? 760 + 36 : 470 + 10);
				final float w = LanPages.nameWidth(b.tablet, leftW) - 8;
				final float h = b.tablet ? 84 : 72;
				final QuestionLayout.Measure measure = letters(b.scale);
				for (final boolean reforged : new boolean[] { false, true }) {
					for (final String level : levels()) {
						final float room = Gui.dropdownRoom(measure, level, w, h, b.tablet ? 30 : 17, reforged);
						final FittedLine fitted = FittedLine.lineOrTwo(measure, level, room, h, b.tablet ? 30 : 17,
								Gui.DROPDOWN_LEAST);
						if (!fitted.wrapped && (measure.width(level, fitted.size) > room)) {
							cut.add(level + " in " + window[0] + "x" + window[1] + " at " + percent + " %");
						}
					}
				}
			}
		}
		assertTrue(cut.isEmpty(), cut::toString);
	}

	/** The compact row's race, team, colour and ready mark stand after the name, inside the list. */
	@Test
	void theWiderNameLeavesTheRestOfTheRowItsRoom() {
		for (final int[] window : WINDOWS) {
			for (int percent = LauncherBoard.UI_TABLET_MAX + 5; percent <= LauncherBoard.UI_MAX; percent += 5) {
				final LauncherBoard b = LauncherBoard.window(window[0], window[1], percent);
				final float leftW = b.contentW - 480;
				final float ready = b.pageFrame + 8 + 74 + LanPages.nameWidth(false, leftW) + 150
						+ LanPages.teamWidth(false) + 62 + (3 * 6) + 6;
				assertTrue((ready + 30) <= (leftW - b.pageFrame - 8), window[0] + "x" + window[1] + " at " + percent);
			}
		}
	}

	@Test
	void theButtonOfTheTeamHoldsEveryNumber() {
		final Set<String> cut = new TreeSet<>();
		for (final boolean tablet : new boolean[] { false, true }) {
			for (final float scale : new float[] { 0.5f, 0.75f, 1, 1.5f, 2 }) {
				final QuestionLayout.Measure measure = letters(scale);
				for (final boolean reforged : new boolean[] { false, true }) {
					for (int team = 1; team <= 24; team++) {
						final String number = Integer.toString(team);
						final float room = Gui.dropdownRoom(measure, number, LanPages.teamWidth(tablet), tablet ? 84 : 72,
								tablet ? 30 : 17, reforged);
						final float size = FittedLine.size(measure, number, room, tablet ? 30 : 17, Gui.DROPDOWN_LEAST);
						if (measure.width(number, size) > room) {
							cut.add(number + (tablet ? " tablet" : " compact") + (reforged ? " reforged" : " classic"));
						}
					}
				}
			}
		}
		assertTrue(cut.isEmpty(), cut::toString);
	}

	@Test
	void theListIsAsWideAsItsLongestLevel() throws Exception {
		final QuestionLayout.Measure measure = letters(1);
		final String[] levels = levels().toArray(new String[0]);
		final float w = Gui.menuWidth(measure, levels, 17, 142, 8);
		for (final String level : levels) {
			assertTrue(measure.width(level, 17) <= (w - (2 * 8) - 24), level);
		}
		assertEquals(142, Gui.menuWidth(measure, new String[] { "Open" }, 17, 142, 8));
	}
}
