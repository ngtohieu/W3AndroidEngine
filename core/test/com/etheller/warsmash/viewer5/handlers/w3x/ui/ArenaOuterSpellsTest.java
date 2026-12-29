package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;

/** The fifth to seventh spell stand out of the block of round buttons, which stops earlier while they are shown. */
class ArenaOuterSpellsTest {
	private static float[] block(final HudStage hud) {
		return hud.arenaHud().hudLayout().block.clone();
	}

	/** Where the outer spells would be with the block where the player has it. */
	private static boolean wouldFit(final HudStage hud) {
		for (int i = ArenaHudLayout.INNER_SLOTS; i < ArenaHudLayout.ABILITY_SLOTS; i++) {
			if (!ArenaMinionPlacesTest.fits(hud, hud.arenaHud().hudLayout().abilities[i])) {
				return false;
			}
		}
		return true;
	}

	@Test
	void everySpellIsOnTheScreenWhereverTheBlockIs() throws IOException {
		final Set<String> faults = new TreeSet<>();
		ArenaMinionPlacesTest.everyLayout((hud, layout, where) -> {
			ArenaMinionPlacesTest.showOuterSpells(hud, true);
			final ArenaHudLayout at = hud.arenaHud().hudLayout();
			for (int i = ArenaHudLayout.INNER_SLOTS; i < ArenaHudLayout.ABILITY_SLOTS; i++) {
				if (!ArenaMinionPlacesTest.fits(hud, at.abilities[i])) {
					faults.add("spell " + i + ": " + where);
				}
			}
			for (final float[] button : new float[][] { at.attack, at.deny, at.lastHit, at.heroes }) {
				if (!ArenaMinionPlacesTest.fits(hud, button)) {
					faults.add("another button: " + where);
				}
			}
		});
		assertTrue(faults.isEmpty(), faults.size() + " places: " + faults.stream().limit(6).toList());
	}

	@Test
	void theBlockGoesBackToThePlayersPlaceWithThem() throws IOException {
		final int[] stopped = new int[1];
		ArenaMinionPlacesTest.everyLayout((hud, layout, where) -> {
			final String saved = TouchHudLayout.installed().toIni();
			ArenaMinionPlacesTest.showOuterSpells(hud, false);
			final float[] wanted = block(hud);
			final boolean fits = wouldFit(hud);
			ArenaMinionPlacesTest.showOuterSpells(hud, true);
			if (fits || where.contains(" A:0.0000,0.0000,1.000")) {
				assertArrayEquals(wanted, block(hud), 1f, where);
			}
			else {
				stopped[0]++;
			}
			ArenaMinionPlacesTest.showOuterSpells(hud, false);
			assertArrayEquals(wanted, block(hud), 0f, where);
			assertEquals(saved, TouchHudLayout.installed().toIni());
		});
		assertTrue(stopped[0] > 1000, "blocks stopped: " + stopped[0]);
	}

	@Test
	void theBlockGoesBackWhenAUnitWithoutThemIsShown() throws IOException {
		try (HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, true, 3)) {
			final TouchHudLayout left = new TouchHudLayout();
			left.set(TouchHudLayout.Element.ABILITIES, -1, 0, 1.5f);
			hud.setGroupButtons(1, left);
			ArenaMinionPlacesTest.showOuterSpells(hud, false);
			final float[] wanted = block(hud);
			ArenaMinionPlacesTest.showOuterSpells(hud, true);
			assertTrue(block(hud)[0] > (wanted[0] + 10));
			TestObjects.set(hud.stage.ui, "subMenuOrderIdStack", new ArrayList<>());
			TestObjects.set(hud.arenaHud(), "builtUnit", 7);
			TestObjects.call(hud.arenaHud(), "build", new Class<?>[] { ArenaHudModel.class, long.class }, null, 0L);
			assertArrayEquals(wanted, block(hud), 0f);
		}
	}

	@Test
	void theBlockStopsClearOfTheGroupButtons() throws IOException {
		final Set<String> faults = new TreeSet<>();
		ArenaMinionPlacesTest.everyLayout((hud, layout, where) -> {
			for (final boolean shown : new boolean[] { false, true }) {
				ArenaMinionPlacesTest.showOuterSpells(hud, shown);
				TestObjects.call(hud, "collect", new Class<?>[0]);
				for (final HudStage.Part button : hud.parts()) {
					final boolean outer = button.name.matches("arena spell [4-6]");
					if (!(shown || !outer) || !button.name.matches("arena (attack|deny|spell .)")) {
						continue;
					}
					for (int i = 0; i < 10; i++) {
						if (hud.overlap(button, hud.part("group " + i)) > HudPartsTest.SLACK) {
							faults.add(button.name + " over group " + i + ": " + where);
						}
					}
				}
			}
		});
		assertTrue(faults.isEmpty(), faults.size() + " places: " + faults.stream().limit(6).toList());
	}
}
