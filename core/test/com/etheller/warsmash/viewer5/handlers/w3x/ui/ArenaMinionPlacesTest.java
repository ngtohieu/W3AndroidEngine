package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.testing.TestObjects;

/** The buttons of the minions stand on the screen, clear of the block of round buttons, wherever the player has it. */
class ArenaMinionPlacesTest {
	private static final int[][] SCREENS = { { 1612, 720 }, { 2400, 1080 }, { 1280, 800 }, { 1024, 768 },
			{ 2960, 1848 } };
	private static final float SLACK = 0.5f;

	interface LayoutCheck {
		void on(HudStage hud, TouchHudLayout layout, String at);
	}

	private interface Check {
		/** @param usual the column as it stands to the block at its usual place, moved with the block */
		void on(HudStage hud, float[][] column, float[][] usual, int spells, String at);
	}

	private static void everywhere(final Check check) throws IOException {
		everyLayout((hud, layout, where) -> {
			final ArenaHudLayout at = hud.arenaHud().hudLayout();
			showOuterSpells(hud, false);
			check.on(hud, at.minions, moved(at, "usualMinions"), ArenaHudLayout.INNER_SLOTS, "near, " + where);
			showOuterSpells(hud, true);
			check.on(hud, at.minionsFar, moved(at, "usualMinionsFar"), ArenaHudLayout.ABILITY_SLOTS, "far, " + where);
		});
	}

	static void showOuterSpells(final HudStage hud, final boolean shown) {
		final Object[] slots = (Object[]) TestObjects.get(hud.arenaHud(), "slots");
		for (int i = ArenaHudLayout.INNER_SLOTS; i < slots.length; i++) {
			TestObjects.set(slots[i], "shown", shown);
		}
		hud.arenaHud().layout();
	}

	/** Every block the player can have, on every screen. */
	static void everyLayout(final LayoutCheck check) throws IOException {
		for (final int[] screen : SCREENS) {
			for (final int percent : new int[] { 100, 150 }) {
				for (final HudStage.Data data : HudStage.Data.values()) {
					try (HudStage hud = new HudStage(screen[0], screen[1], percent, data, true, 3)) {
						for (final float groups : new float[] { 1, 2 }) {
							for (final boolean mirrored : new boolean[] { false, true }) {
								for (final float size : new float[] { 0.7f, 1, 1.5f }) {
									for (final float gap : new float[] { 1, TouchHudLayout.SKILL_GAP_MAX }) {
										for (final float x : new float[] { -1, -0.45f, -0.3f, 0, 1 }) {
											for (final float y : new float[] { 0, 0.1f, 1 }) {
												final TouchHudLayout layout = new TouchHudLayout();
												layout.setMirrored(mirrored);
												layout.set(Element.ABILITIES, x, y, size);
												layout.setSkillGap(gap);
												hud.setGroupButtons(groups, layout);
												check.on(hud, layout, layout.toIni() + ", groups " + groups + " at " + screen[0]
														+ "x" + screen[1] + ", " + percent + " %, " + data);
											}
										}
									}
								}
							}
						}
					}
				}
			}
		}
	}

	private static float[][] moved(final ArenaHudLayout at, final String column) {
		final float[][] usual = (float[][]) TestObjects.get(at, column);
		final float[][] moved = new float[usual.length][];
		for (int i = 0; i < usual.length; i++) {
			moved[i] = new float[] { at.block[0] + ((usual[i][0] - at.blockUsual[0]) * at.blockScale),
					at.block[1] + ((usual[i][1] - at.blockUsual[1]) * at.blockScale), usual[i][2] * at.blockScale };
		}
		return moved;
	}

	/** The top of the free part of the screen, where the bar over it begins, in pixels. */
	static float top(final HudStage hud) {
		final float[] screen = (float[]) TestObjects.get(hud.arenaHud(), "screen");
		return ((screen[4] - screen[5]) * hud.arenaHud().hudLayout().height) / (screen[6] - screen[5]);
	}

	static boolean fits(final HudStage hud, final float[] circle) {
		final ArenaHudLayout at = hud.arenaHud().hudLayout();
		return ((circle[0] - circle[2]) >= (at.side - SLACK)) && ((circle[1] - circle[2]) >= -SLACK)
				&& ((circle[0] + circle[2]) <= ((at.width - at.side) + SLACK))
				&& ((circle[1] + circle[2]) <= (top(hud) + SLACK));
	}

	private static boolean fits(final HudStage hud, final float[][] column) {
		for (final float[] circle : column) {
			if (!fits(hud, circle)) {
				return false;
			}
		}
		return true;
	}

	private static boolean touch(final float[] a, final float[] b) {
		return Math.hypot(a[0] - b[0], a[1] - b[1]) < ((a[2] + b[2]) - SLACK);
	}

	@Test
	void theyAreOnTheScreenAndOnNoOtherRoundButton() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((hud, column, usual, spells, where) -> {
			if (!fits(hud, column)) {
				faults.add("off the screen: " + where);
			}
			final ArenaHudLayout at = hud.arenaHud().hudLayout();
			for (final float[] button : column) {
				boolean over = touch(button, at.attack) || touch(button, at.deny) || touch(button, at.lastHit)
						|| touch(button, at.heroes);
				for (int i = 0; i < spells; i++) {
					over |= touch(button, at.abilities[i]);
				}
				if (over) {
					faults.add("on the block: " + where);
				}
			}
			for (int i = 1; i < column.length; i++) {
				if (touch(column[i - 1], column[i])) {
					faults.add("on each other: " + where);
				}
			}
		});
		assertTrue(faults.isEmpty(), faults.size() + " places: " + faults.stream().limit(6).toList());
	}

	@Test
	void theyDoNotStandOnTheGroupButtonsWhereTheyHadToGoElsewhere() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((hud, column, usual, spells, where) -> {
			if (fits(hud, usual)) {
				return;
			}
			final Rectangle screen = hud.screen();
			final ArenaHudLayout at = hud.arenaHud().hudLayout();
			for (final float[] button : column) {
				final float perX = screen.width / at.width;
				final float perY = screen.height / at.height;
				final HudStage.Part part = new HudStage.Part("minion",
						new Rectangle(screen.x + ((button[0] - button[2]) * perX), screen.y + ((button[1] - button[2]) * perY),
								2 * button[2] * perX, 2 * button[2] * perY),
						true, true);
				for (int i = 0; i < 10; i++) {
					if (hud.overlap(part, hud.part("group " + i)) > HudPartsTest.SLACK) {
						faults.add("group " + i + ": " + where);
					}
				}
			}
		});
		assertTrue(faults.isEmpty(), faults.size() + " places: " + faults.stream().limit(6).toList());
	}

	@Test
	void theyKeepTheirPlaceBesideTheBlockWhereItIsOnTheScreen() throws IOException {
		final int[] kept = new int[1];
		everywhere((hud, column, usual, spells, where) -> {
			if (where.contains(" A:0.0000,0.0000,1.000")) {
				assertTrue(fits(hud, usual), where);
			}
			if (fits(hud, usual)) {
				kept[0]++;
				for (int i = 0; i < column.length; i++) {
					assertArrayEquals(usual[i], column[i], 0.01f, where);
				}
			}
		});
		assertTrue(kept[0] > 1000, "places kept: " + kept[0]);
	}
}
