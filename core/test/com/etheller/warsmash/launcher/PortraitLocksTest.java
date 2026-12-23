package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.lan.LanPortraitId;

/** The rules over made-up lists of achievements: no data of the game is in the tests. */
class PortraitLocksTest {
	/** Achievements that name the portraits 2, 2, 5 and 7, and one without a portrait. */
	private static AchievementDefs defs() {
		return parse("{ \"id\":9001, \"type\":\"melee\", \"subtype\":\"Human\", \"requiredWins\": 2, \"portrait\": 2 },"
				+ "{ \"id\":9002, \"type\":\"melee\", \"subtype\":\"Orc\", \"requiredWins\": 2, \"portrait\": 2 },"
				+ "{ \"id\":9003, \"type\":\"melee\", \"subtype\":\"Orc\", \"requiredWins\": 4, \"portrait\": 5 },"
				+ "{ \"id\":9004, \"type\":\"melee\", \"subtype\":\"Orc\", \"requiredWins\": 9, \"portrait\": 7 },"
				+ "{ \"id\":9005, \"type\":\"melee\", \"subtype\":\"Orc\", \"requiredWins\": 20 }");
	}

	private static AchievementDefs parse(final String achievements) {
		final AchievementDefs defs = AchievementDefs.parse("{ \"chapterList\" : [], \"campaignList\" : [],"
				+ "\"achievementList\" : [" + achievements + "] }");
		assertNotNull(defs);
		return defs;
	}

	private static ProfileProgress reached(final int... ids) {
		final ProfileProgress progress = new ProfileProgress();
		for (final int id : ids) {
			progress.achievements.put(String.valueOf(id), 1L);
		}
		return progress;
	}

	private static List<Integer> locked(final PortraitLocks locks, final boolean reforged) {
		final List<Integer> found = new ArrayList<>();
		for (int i = 0; i < SkinArt.portraitCount(reforged); i++) {
			assertEquals(locks.isLocked(i), locks.lockedBy(i) != null);
			if (locks.isLocked(i)) {
				found.add(i);
			}
		}
		return found;
	}

	private static int classic(final String button) {
		final int index = LanPortraitId.decode("c:" + button, false);
		assertTrue(index >= 0, button);
		return index;
	}

	@Test
	void withoutAListNothingIsLocked() {
		for (final boolean reforged : new boolean[] { false, true }) {
			final PortraitLocks locks = PortraitLocks.of(null, null, reforged, PortraitLocks.NO_PORTRAIT, i -> i >= 3);
			assertTrue(locked(locks, reforged).isEmpty());
			assertEquals(3, locks.first(), "the first portrait the data has");
		}
	}

	@Test
	void aRewardIsLockedUntilItsAchievementIsReached() {
		final PortraitLocks fresh = PortraitLocks.of(defs(), reached(), true, 0, i -> true);
		// The list counts the portraits from 1.
		assertEquals(List.of(1, 4, 6), locked(fresh, true));
		assertEquals(9003, fresh.lockedBy(4).id);
		assertNull(fresh.lockedBy(0));
		assertEquals(List.of(1, 6), locked(PortraitLocks.of(defs(), reached(9003), true, 0, i -> true), true));
	}

	@Test
	void anyOfSeveralAchievementsOpensAPortrait() {
		assertFalse(PortraitLocks.of(defs(), reached(9001), true, 0, i -> true).isLocked(1));
		assertFalse(PortraitLocks.of(defs(), reached(9002), true, 0, i -> true).isLocked(1));
		assertTrue(PortraitLocks.of(defs(), reached(9003, 9004, 9005), true, 0, i -> true).isLocked(1));
	}

	@Test
	void theProfilesOwnPortraitStaysOpen() {
		final PortraitLocks locks = PortraitLocks.of(defs(), reached(), true, 4, i -> true);
		assertEquals(List.of(1, 6), locked(locks, true));
	}

	@Test
	void aNewProfileStartsWithTheFirstPortraitThatIsNoReward() {
		final PortraitLocks locks = PortraitLocks.of(defs(), null, true, PortraitLocks.NO_PORTRAIT,
				i -> (i >= 1) && (i != 2));
		assertEquals(List.of(1, 4, 6), locked(locks, true));
		assertEquals(3, locks.first());
	}

	@Test
	void theClassicSkinLocksThePairedPortraits() {
		final AchievementDefs defs = AchievementDefs.classic();
		final PortraitLocks reforged = PortraitLocks.of(defs, reached(), true, 0, i -> true);
		final PortraitLocks classic = PortraitLocks.of(defs, reached(), false, 0, i -> true);
		int pairs = 0;
		for (int i = 0; i < SkinArt.portraitCount(true); i++) {
			final int paired = LanPortraitId.decode("r:" + (i + 1), false);
			if (reforged.isLocked(i) && (paired >= 0)) {
				assertTrue(classic.isLocked(paired), "pair of r:" + (i + 1));
				pairs++;
			}
		}
		assertTrue(pairs > 0);
		// Reaching the achievement a closed classic portrait names opens it.
		for (final int portrait : locked(classic, false)) {
			assertFalse(PortraitLocks.of(defs, reached(classic.lockedBy(portrait).id), false, 0, i -> true)
					.isLocked(portrait));
		}
		// A portrait that no reward is paired with stays open, and so does the one a new profile starts with.
		assertFalse(classic.isLocked(classic("BTNPeasant")));
		assertEquals(classic("BTNHeroPaladin"), classic.first());
		assertFalse(classic.isLocked(classic.first()));
	}

	@Test
	void theHintNamesAnAchievementTheProfileShows() {
		final AchievementDefs defs = AchievementDefs.classic();
		for (final boolean reforged : new boolean[] { false, true }) {
			final PortraitLocks locks = PortraitLocks.of(defs, reached(), reforged, 0, i -> true);
			for (final int portrait : locked(locks, reforged)) {
				assertFalse(defs.isHidden(locks.lockedBy(portrait).id), "portrait " + portrait);
			}
		}
	}

	@Test
	void theyAreNeverAllLocked() {
		final PortraitLocks locks = PortraitLocks.of(defs(), null, true, PortraitLocks.NO_PORTRAIT,
				i -> (i == 1) || (i == 4));
		assertTrue(locked(locks, true).isEmpty());
		assertEquals(1, locks.first());
		assertEquals(0, PortraitLocks.of(defs(), null, true, PortraitLocks.NO_PORTRAIT, i -> false).first());
	}
}
