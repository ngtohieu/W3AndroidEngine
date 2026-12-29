package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ArenaHudLayoutTest {
	/** Screens of the targets: a tablet, a phone and a wide phone, as pixels, pixels per inch and density. */
	private static final float[][] SCREENS = { { 2960, 1848, 359, 2f }, { 1600, 720, 400, 1.875f },
			{ 2400, 1080, 420, 2.625f }, { 1600, 720, 96, 1.875f }, { 2960, 1848, 96, 0.6f },
			{ 3440, 1440, 109, 0.6f } };
	/** Phones and small screens less wide than the targets, down to the shape of 4:3. */
	private static final float[][] NARROW_SCREENS = { { 2220, 1080, 396, 2.625f }, { 2160, 1080, 402, 2.625f },
			{ 1920, 1080, 401, 2.625f }, { 1280, 720, 294, 2f }, { 1920, 1200, 323, 2f }, { 1024, 768, 320, 2f },
			{ 1280, 800, 189, 1.33f }, { 1024, 768, 163, 1f } };

	@Test
	void tabletsAndPhonesAreToldApart() {
		assertTrue(ArenaHudLayout.isTablet(2960, 1848, 359, 2f));
		assertFalse(ArenaHudLayout.isTablet(1600, 720, 400, 1.875f));
		assertFalse(ArenaHudLayout.isTablet(2400, 1080, 420, 2.625f));
		assertTrue(ArenaHudLayout.isTablet(2960, 1848, 96, 0.6f), "a desktop window of tablet shape");
		assertTrue(ArenaHudLayout.isTablet(3440, 1440, 109, 0.6f), "a wide monitor");
		assertFalse(ArenaHudLayout.isTablet(1600, 720, 160, 1.875f), "a phone that tells a wrong density");
	}

	@Test
	void aWideMonitorShowsTheConsoleAsLargeAsAnOrdinaryOne() {
		final ArenaHudLayout wide = new ArenaHudLayout();
		wide.layout(3440, 1440, 109, 0.6f);
		final ArenaHudLayout ordinary = new ArenaHudLayout();
		ordinary.layout(2560, 1440, 109, 0.6f);
		assertEquals(ordinary.inventory[0][3], wide.inventory[0][3], 0.01f);
		assertEquals(ordinary.attack[2], wide.attack[2], 0.01f);
	}

	@Test
	void theBarsStandInTheMiddleAtFullSizeWhereTheyHaveTheRoom() {
		for (final float[] screen : SCREENS) {
			final ArenaHudLayout layout = new ArenaHudLayout();
			layout.layout(screen[0], screen[1], screen[2], screen[3]);
			assertEquals(screen[0] / 2, layout.hp[0] + (layout.hp[2] / 2), 0.01f, "at " + screen[0]);
			assertEquals(screen[1] / (layout.tablet ? 924 : 411), layout.dp, 1e-4f, "at " + screen[0]);
		}
	}

	@Test
	void aSmallTabletsItemSlotIsAsWideAsAFinger() {
		for (final float[] screen : new float[][] { { 1280, 800, 189, 1.33f }, { 1024, 768, 163, 1f } }) {
			final ArenaHudLayout layout = new ArenaHudLayout();
			layout.layout(screen[0], screen[1], screen[2], screen[3]);
			assertTrue(layout.tablet);
			assertEquals((48 / 160f) * screen[2], layout.inventory[0][2], 0.01f, "slot at " + screen[0]);
			assertEquals((200 / 924f) * screen[1], layout.minimap[2], 0.01f, "minimap at " + screen[0]);
		}
		final ArenaHudLayout large = new ArenaHudLayout();
		large.layout(2960, 1848, 240, 2f);
		assertEquals(2f, large.dp, 1e-4f, "a large tablet keeps its size");
	}

	@Test
	void nothingOverlapsOnANarrowScreen() {
		for (final float[] screen : NARROW_SCREENS) {
			for (int variant = 0; variant < 4; variant++) {
				final boolean raceBars = (variant & 1) != 0;
				final float skillGap = (variant & 2) != 0 ? 1.33f : 1f;
				final ArenaHudLayout layout = new ArenaHudLayout();
				layout.raceBars = raceBars;
				layout.frameBottomShare = raceBars ? 0.85f : 1f;
				layout.layout(screen[0], screen[1], screen[2], screen[3], skillGap);
				final String at = " at " + screen[0] + (raceBars ? " framed" : "") + " spread " + skillGap;
				final float ring = layout.frameRing;
				final float reach = raceBars ? ring : layout.barPad;
				final float[] bars = { layout.mana[0] - reach, layout.mana[1] - reach, layout.mana[2] + (2 * reach),
						((layout.xp[1] + layout.xp[3]) - layout.mana[1]) + (2 * reach) };
				final float[] items = { layout.mana[0], layout.inventory[0][1], layout.mana[2], layout.inventory[0][3] };
				assertTrue((layout.minimap[0] + layout.minimap[2] + ring) <= (layout.portrait[0] - ring),
						"portrait on the minimap" + at);
				assertTrue((layout.portrait[0] + layout.portrait[2] + ring) <= bars[0], "portrait on the bars" + at);
				for (int i = 0; i < ArenaHudLayout.INNER_SLOTS; i++) {
					assertFalse(boxCircle(bars, layout.abilities[i]) || boxCircle(items, layout.abilities[i]),
							"spell " + i + " on the bars or the items" + at);
					assertFalse(circles(layout.attribute, layout.abilities[i]), "attribute bonus on spell " + i + at);
				}
				for (int i = ArenaHudLayout.INNER_SLOTS; i < ArenaHudLayout.ABILITY_SLOTS; i++) {
					assertFalse(boxCircle(items, layout.abilities[i]), "outer spell " + i + " on the items" + at);
					assertTrue(onScreen(layout.abilities[i], screen), "outer spell " + i + " on screen" + at);
					for (int j = 0; j < i; j++) {
						assertFalse(circles(layout.abilities[i], layout.abilities[j]), "spells " + i + ", " + j + at);
					}
				}
				final int last = (ArenaHudLayout.GRID_COLUMNS * ArenaHudLayout.GRID_ROWS) - 1;
				final float[] corner = layout.grid[(ArenaHudLayout.GRID_ROWS - 1) * ArenaHudLayout.GRID_COLUMNS];
				assertTrue(corner[0] >= (bars[0] + bars[2]), "a building's grid on the bars" + at);
				assertTrue(layout.grid[last][0] > (layout.grid[last - 1][0] + layout.grid[last - 1][2]),
						"squares of the grid on each other" + at);
				assertTrue((layout.grid[last][0] + layout.grid[last][2]) <= screen[0], "grid on screen" + at);
				assertFalse(boxCircle(bars, layout.attribute) || boxCircle(items, layout.attribute),
						"attribute bonus on the bars or the items" + at);
				assertTrue(onScreen(layout.attribute, screen), "attribute bonus on screen" + at);
				for (int i = 0; i < ArenaHudLayout.MINION_SLOTS; i++) {
					assertFalse(boxCircle(bars, layout.minions[i]) || boxCircle(items, layout.minions[i]),
							"minion " + i + " on the bars or the items" + at);
					assertTrue(onScreen(layout.minions[i], screen), "minion " + i + " on screen" + at);
					assertFalse(circles(layout.minions[i], layout.attribute), "minion " + i + " on attribute bonus" + at);
					for (int j = 0; j < ArenaHudLayout.INNER_SLOTS; j++) {
						assertFalse(circles(layout.minions[i], layout.abilities[j]), "minion on spell" + at);
					}
				}
			}
		}
	}

	@Test
	void aUnitWithoutItemsHasANarrowerFrameWithoutTheirEmptyPlace() {
		for (final float[][] screens : new float[][][] { SCREENS, NARROW_SCREENS }) {
			for (final float[] screen : screens) {
				final ArenaHudLayout with = new ArenaHudLayout();
				with.layout(screen[0], screen[1], screen[2], screen[3]);
				final ArenaHudLayout without = new ArenaHudLayout();
				without.layout(screen[0], screen[1], screen[2], screen[3]);
				without.showItems(false);
				final String at = " at " + screen[0];
				final float slot = with.inventory[0][2];
				for (final float[][] bars : new float[][][] { { with.hp, without.hp }, { with.mana, without.mana },
					{ with.xp, without.xp } }) {
					assertTrue(bars[1][2] <= (bars[0][2] - (2 * slot)), "narrower by two slots" + at);
					assertEquals(bars[0][0], bars[1][0], 0f, "beside the portrait as before" + at);
				}
				assertArrayEquals(with.portrait, without.portrait, "the portrait stays" + at);
				assertArrayEquals(with.attribute, without.attribute, "the attribute bonus stays" + at);
				assertEquals(with.buffBottom, without.buffBottom, 0f, "what stands over the items stays" + at);
				assertEquals(without.inventory[0][1], without.shownBuffBottom, 0f, "buffs where the items were" + at);
				assertTrue(without.shownBuffBottom > (without.xp[1] + without.xp[3]), "buffs clear of the bars" + at);
				assertTrue(without.row[0][1] > (without.shownBuffBottom + without.buffSize), "the row over the buffs" + at);
				assertTrue(without.row[0][1] < with.row[0][1], "the row lower" + at);
				final float buffs = (MeleeUI.BUFF_DISPLAY_MAX * (without.buffSize + without.buffGap)) - without.buffGap;
				assertTrue((without.buffMiddle - (buffs / 2) + 0.01f) >= (without.portrait[0] + without.portrait[2]
						+ without.frameRing), "a full row of buffs clear of the portrait's frame" + at);
				without.showItems(true);
				assertArrayEquals(with.hp, without.hp, "wide again for a unit with items" + at);
				assertEquals(with.shownBuffBottom, without.shownBuffBottom, 0f, "buffs over the items again" + at);
				assertEquals(with.row[0][1], without.row[0][1], 0f, "the row over them again" + at);
			}
		}
	}

	@Test
	void buttonsAreBigEnoughForAThumbAndNothingOverlaps() {
		for (final float[] screen : SCREENS) {
			final ArenaHudLayout layout = new ArenaHudLayout();
			layout.layout(screen[0], screen[1], screen[2], screen[3]);
			final float min = 48 * layout.dp / 2;
			assertTrue(layout.attack[2] >= min, "attack radius");
			for (int i = 0; i < ArenaHudLayout.ABILITY_SLOTS; i++) {
				assertTrue((2 * layout.abilities[i][2]) >= (44 * layout.dp), "spell button " + i);
				assertFalse(circles(layout.abilities[i], layout.attack), "spell " + i + " on attack");
				for (int j = i + 1; j < ArenaHudLayout.ABILITY_SLOTS; j++) {
					assertFalse(circles(layout.abilities[i], layout.abilities[j]), "spells " + i + ", " + j);
				}
				assertTrue(onScreen(layout.abilities[i], screen), "spell " + i + " on screen");
			}
			assertTrue((layout.attribute[0] + layout.attribute[2]) < (layout.block[0]),
					"attribute bonus left of the block at " + screen[0]);
			assertTrue(layout.portrait[0] > (layout.minimap[0] + layout.minimap[2]), "portrait right of minimap");
			assertEquals(layout.inventory[0][1] + layout.inventory[0][3], layout.portrait[1] + layout.portrait[3],
					0.01f, "portrait top level with the inventory top");
			assertEquals(layout.mana[1], layout.portrait[1], 0.01f, "portrait bottom level with the mana bar");
			assertEquals(layout.xp[2], layout.hp[2], 0.01f, "experience bar as long as the health bar");
			assertEquals(layout.xp[2], layout.mana[2], 0.01f, "experience bar as long as the mana bar");
			assertTrue(layout.xp[1] >= layout.hp[1] + layout.hp[3], "experience bar above the health bar");
			assertTrue(layout.xp[3] < layout.hp[3] / 2, "experience bar thinner than the health bar");
			assertTrue(layout.inventory[0][1] > layout.xp[1] + layout.xp[3], "inventory above the experience bar");
			assertTrue(layout.portrait[0] + layout.portrait[2] + layout.frameRing < layout.hp[0], "portrait and its frame left of the bars");
			assertTrue(layout.portrait[1] >= layout.frameRing, "portrait frame on the screen");
		}
	}

	@Test
	void minionButtonsStandClearOfEverythingElse() {
		for (final float[] screen : SCREENS) {
			for (final float gap : new float[] { 1f, 1.33f }) {
				final ArenaHudLayout layout = new ArenaHudLayout();
				layout.layout(screen[0], screen[1], screen[2], screen[3], gap);
				for (int i = 0; i < ArenaHudLayout.MINION_SLOTS; i++) {
					final float[] near = layout.minions[i];
					final float[] far = layout.minionsFar[i];
					assertTrue((2 * near[2]) >= (48 * layout.dp) - 0.01f, "minion button size");
					assertTrue(onScreen(near, screen) && onScreen(far, screen), "minion " + i + " on screen at " + screen[0]);
					assertFalse(circles(near, layout.attack) || circles(far, layout.attack), "minion " + i + " on attack");
					assertFalse(circles(near, layout.attribute) || circles(far, layout.attribute),
							"minion " + i + " on the attribute bonus at " + screen[0]);
					for (int j = 0; j < ArenaHudLayout.ABILITY_SLOTS; j++) {
						assertFalse(circles(far, layout.abilities[j]), "far minion " + i + " on spell " + j);
						if (j < ArenaHudLayout.INNER_SLOTS) {
							assertFalse(circles(near, layout.abilities[j]), "minion " + i + " on spell " + j);
						}
					}
					for (int k = 0; k < ArenaHudLayout.INVENTORY_SLOTS; k++) {
						assertFalse(boxCircle(layout.inventory[k], near) || boxCircle(layout.inventory[k], far),
								"minion " + i + " on item slot " + k + " at " + screen[0]);
					}
				}
			}
		}
	}

	@Test
	void denyIsSmallerThanAttackAndStandsClearOfTheOtherButtons() {
		for (final float[] screen : SCREENS) {
			for (final float gap : new float[] { 1f, 1.33f }) {
				final ArenaHudLayout layout = new ArenaHudLayout();
				layout.layout(screen[0], screen[1], screen[2], screen[3], gap);
				final float slack = 4 * layout.dp;
				assertTrue(layout.deny[2] < layout.attack[2], "smaller than attack");
				assertTrue((2 * layout.deny[2]) >= (40 * layout.dp), "big enough for a thumb");
				assertTrue(onScreen(layout.deny, screen), "on screen at " + screen[0]);
				assertTrue(layout.deny[0] < layout.attack[0], "left of attack");
				assertFalse(touchAreasOverlap(layout.deny, layout.attack, slack), "touch areas of deny and attack overlap");
				for (int i = 0; i < ArenaHudLayout.ABILITY_SLOTS; i++) {
					assertFalse(touchAreasOverlap(layout.deny, layout.abilities[i], slack), "deny touches spell " + i);
				}
				for (int i = 0; i < ArenaHudLayout.MINION_SLOTS; i++) {
					assertFalse(circles(layout.deny, layout.minions[i]) || circles(layout.deny, layout.minionsFar[i]),
							"deny on minion " + i);
				}
				assertTrue((layout.attribute[0] + layout.attribute[2]) < (layout.deny[0] - layout.deny[2]),
						"deny right of the attribute bonus");
			}
		}
	}

	@Test
	void denyMovesAndScalesWithTheBlock() {
		final ArenaHudLayout layout = new ArenaHudLayout();
		layout.layout(2960, 1848, 359, 2f);
		final float dx = layout.attack[0] - layout.deny[0];
		final float radius = layout.deny[2];
		layout.placeBlock(new float[] { 100, 200, layout.blockUsual[2] * 1.5f, layout.blockUsual[3] * 1.5f });
		assertEquals(dx * 1.5f, layout.attack[0] - layout.deny[0], 1e-2f);
		assertEquals(radius * 1.5f, layout.deny[2], 1e-3f);
	}

	@Test
	void lastHitAndTheHeroesToggleStandInTheGapsOfTheSpellsClearOfEverything() {
		final List<float[]> screens = new ArrayList<>(Arrays.asList(SCREENS));
		screens.addAll(Arrays.asList(NARROW_SCREENS));
		for (final float[] screen : screens) {
			for (final float gap : new float[] { 1f, 1.33f }) {
				final ArenaHudLayout layout = new ArenaHudLayout();
				layout.layout(screen[0], screen[1], screen[2], screen[3], gap);
				final float slack = 3 * layout.dp;
				for (final float[] small : new float[][] { layout.lastHit, layout.heroes }) {
					final String at = " at " + screen[0] + " gap " + gap;
					assertTrue((2 * small[2]) >= (40 * layout.dp) - 0.01f, "big enough for a thumb" + at);
					assertTrue(onScreen(small, screen), "on screen" + at);
					assertFalse(touchAreasOverlap(small, layout.attack, slack), "touches attack" + at);
					assertFalse(touchAreasOverlap(small, layout.deny, slack), "touches deny" + at);
					for (int i = 0; i < ArenaHudLayout.ABILITY_SLOTS; i++) {
						assertFalse(touchAreasOverlap(small, layout.abilities[i], slack), "touches spell " + i + at);
					}
					for (int i = 0; i < ArenaHudLayout.MINION_SLOTS; i++) {
						assertFalse(circles(small, layout.minions[i]) || circles(small, layout.minionsFar[i]),
								"on minion " + i + at);
					}
					assertTrue((layout.attribute[0] + layout.attribute[2]) < (small[0] - small[2]),
							"right of the attribute bonus" + at);
				}
				assertFalse(touchAreasOverlap(layout.lastHit, layout.heroes, slack), "last hit touches heroes");
			}
		}
	}

	@Test
	void lastHitAndTheHeroesToggleMoveAndScaleWithTheBlock() {
		final ArenaHudLayout layout = new ArenaHudLayout();
		layout.layout(2960, 1848, 359, 2f);
		final float dx = layout.attack[0] - layout.lastHit[0];
		final float dy = layout.heroes[1] - layout.attack[1];
		final float radius = layout.heroes[2];
		layout.placeBlock(new float[] { 100, 200, layout.blockUsual[2] * 1.5f, layout.blockUsual[3] * 1.5f });
		assertEquals(dx * 1.5f, layout.attack[0] - layout.lastHit[0], 1e-2f);
		assertEquals(dy * 1.5f, layout.heroes[1] - layout.attack[1], 1e-2f);
		assertEquals(radius * 1.5f, layout.heroes[2], 1e-3f);
	}

	/** Whether the touch areas, the circles and the slack round each, overlap. */
	private static boolean touchAreasOverlap(final float[] a, final float[] b, final float slack) {
		return Math.hypot(a[0] - b[0], a[1] - b[1]) < (a[2] + b[2] + (2 * slack));
	}

	private static boolean boxCircle(final float[] box, final float[] circle) {
		final float nx = Math.max(box[0], Math.min(circle[0], box[0] + box[2]));
		final float ny = Math.max(box[1], Math.min(circle[1], box[1] + box[3]));
		final float dx = circle[0] - nx;
		final float dy = circle[1] - ny;
		return ((dx * dx) + (dy * dy)) < (circle[2] * circle[2]);
	}

	@Test
	void theBlockKeepsItsShapeWhenMovedAndScaled() {
		final ArenaHudLayout layout = new ArenaHudLayout();
		layout.layout(2960, 1848, 359, 2f);
		final float dx = layout.abilities[0][0] - layout.attack[0];
		final float radius = layout.attack[2];
		final float[] placed = { 100, 200, layout.blockUsual[2] * 1.5f, layout.blockUsual[3] * 1.5f };
		layout.placeBlock(placed);
		assertEquals(1.5f, layout.blockScale, 1e-4f);
		assertEquals(radius * 1.5f, layout.attack[2], 1e-3f);
		assertEquals(dx * 1.5f, layout.abilities[0][0] - layout.attack[0], 1e-2f);
		assertEquals(placed[0] + placed[2], layout.attack[0] + layout.attack[2], 1e-2f);
	}

	@Test
	void theWidestSkillSpacingKeepsEverySpellButtonOnTheScreen() {
		for (final float[] screen : SCREENS) {
			final ArenaHudLayout layout = new ArenaHudLayout();
			layout.layout(screen[0], screen[1], screen[2], screen[3], 1.33f);
			for (int i = 0; i < ArenaHudLayout.INNER_SLOTS; i++) {
				assertTrue(onScreen(layout.abilities[i], screen), "spell " + i + " on screen at " + screen[0]);
			}
		}
	}

	@Test
	void aBuildingsGridIsFourByThreeSquaresInTheBlocksCorner() {
		final ArenaHudLayout layout = new ArenaHudLayout();
		layout.layout(1600, 720, 400, 1.875f);
		final float[] first = layout.grid[0];
		final float[] last = layout.grid[(ArenaHudLayout.GRID_COLUMNS * ArenaHudLayout.GRID_ROWS) - 1];
		assertEquals(layout.block[0] + layout.block[2], last[0] + last[2], 0.01f, "right edge is the block's");
		assertEquals(layout.block[1], last[1], 0.01f, "bottom is the block's");
		assertTrue(first[1] > last[1], "first row on top");
		assertTrue(first[0] < last[0], "first column left");
		assertEquals(first[2], first[3], 0f, "squares");
	}

	private static boolean circles(final float[] a, final float[] b) {
		return Math.hypot(a[0] - b[0], a[1] - b[1]) < (a[2] + b[2]);
	}

	private static boolean onScreen(final float[] c, final float[] screen) {
		return ((c[0] - c[2]) >= 0) && ((c[0] + c[2]) <= screen[0]) && ((c[1] - c[2]) >= 0)
				&& ((c[1] + c[2]) <= screen[1]);
	}
}
