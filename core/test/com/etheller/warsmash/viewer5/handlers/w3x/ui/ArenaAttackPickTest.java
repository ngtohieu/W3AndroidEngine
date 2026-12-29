package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ArenaAttackPickTest {
	/** Units as handle, x, y, hero (1) and structure (1). */
	private static ArenaAttackPick.Candidates units(final float[]... rows) {
		return new ArenaAttackPick.Candidates() {
			@Override
			public int count() {
				return rows.length;
			}

			@Override
			public int handleId(final int index) {
				return (int) rows[index][0];
			}

			@Override
			public float x(final int index) {
				return rows[index][1];
			}

			@Override
			public float y(final int index) {
				return rows[index][2];
			}

			@Override
			public boolean hero(final int index) {
				return rows[index][3] != 0;
			}

			@Override
			public boolean structure(final int index) {
				return rows[index][4] != 0;
			}

			@Override
			public boolean destructable(final int index) {
				return (rows[index].length > 5) && (rows[index][5] != 0);
			}
		};
	}

	@Test
	void aGateIsTakenOnlyWhenNoUnitIsInTheCircle() {
		final float[] gate = { 7, 30, 0, 0, 0, 1 };
		assertEquals(3, ArenaAttackPick.pick(0, false, 0, 0, 800, units(gate, new float[] { 3, 600, 0, 0, 1 })),
				"a structure further away still comes before a gate");
		assertEquals(7, ArenaAttackPick.pick(0, false, 0, 0, 800, units(gate)));
		assertEquals(0, ArenaAttackPick.pick(0, false, 900, 0, 800, units(gate)), "a gate outside the circle");
		assertEquals(7, ArenaAttackPick.pick(7, true, 0, 0, 800, units(new float[] { 2, 10, 0, 1, 0 })),
				"a gate the player chose wins as a chosen unit does");
	}

	@Test
	void theChosenTargetWinsWhileItCanBeAttacked() {
		final ArenaAttackPick.Candidates near = units(new float[] { 5, 10, 0, 1, 0 });
		assertEquals(77, ArenaAttackPick.pick(77, true, 0, 0, 800, near));
		assertEquals(5, ArenaAttackPick.pick(77, false, 0, 0, 800, near), "a chosen target lost goes to the search");
	}

	@Test
	void aHeroInTheCircleComesBeforeCloserCreepsAndStructuresLast() {
		final ArenaAttackPick.Candidates mixed = units(new float[] { 1, 50, 0, 0, 0 },
				new float[] { 2, 700, 0, 1, 0 }, new float[] { 3, 20, 0, 0, 1 });
		assertEquals(2, ArenaAttackPick.pick(0, false, 0, 0, 800, mixed));
		final ArenaAttackPick.Candidates noHero = units(new float[] { 1, 500, 0, 0, 0 },
				new float[] { 3, 20, 0, 0, 1 });
		assertEquals(1, ArenaAttackPick.pick(0, false, 0, 0, 800, noHero));
		assertEquals(3, ArenaAttackPick.pick(0, false, 0, 0, 800, units(new float[] { 3, 20, 0, 0, 1 })));
	}

	@Test
	void nothingOutsideTheCircleIsTaken() {
		final ArenaAttackPick.Candidates far = units(new float[] { 9, 601, 0, 1, 0 }, new float[] { 8, 450, 450, 0, 0 });
		assertEquals(0, ArenaAttackPick.pick(0, false, 0, 0, ArenaAttackPick.radius(450), far));
		assertEquals(9, ArenaAttackPick.pick(0, false, 2, 0, ArenaAttackPick.radius(450), far));
	}

	@Test
	void equalDistancesTakeTheLowerHandleWhateverTheOrder() {
		final ArenaAttackPick.Candidates a = units(new float[] { 12, 100, 0, 0, 0 }, new float[] { 4, -100, 0, 0, 0 });
		final ArenaAttackPick.Candidates b = units(new float[] { 4, -100, 0, 0, 0 }, new float[] { 12, 100, 0, 0, 0 });
		assertEquals(4, ArenaAttackPick.pick(0, false, 0, 0, 800, a));
		assertEquals(4, ArenaAttackPick.pick(0, false, 0, 0, 800, b));
	}

	@Test
	void theSearchReachesAFewStepsPastTheAttackRange() {
		assertEquals(128f + ArenaAttackPick.ACQUIRE_MARGIN, ArenaAttackPick.radius(128f));
		assertEquals(600f + ArenaAttackPick.ACQUIRE_MARGIN, ArenaAttackPick.radius(600f));
		assertEquals(ArenaAttackPick.ACQUIRE_MARGIN, ArenaAttackPick.radius(0f));
	}

	@Test
	void theButtonDeniesTheClosestAllyInTheCircle() {
		final ArenaAttackPick.Candidates allies = units(new float[] { 9, 300, 0, 0, 0 }, new float[] { 4, 0, 200, 0, 0 },
				new float[] { 6, 900, 0, 0, 0 });
		assertEquals(4, ArenaAttackPick.pickDeny(0, 0, 800, allies));
		assertEquals(0, ArenaAttackPick.pickDeny(0, 0, 100, allies), "none inside the circle");
		assertEquals(3, ArenaAttackPick.pickDeny(0, 0, 800,
				units(new float[] { 8, 100, 0, 0, 0 }, new float[] { 3, 0, 100, 0, 0 })), "equal distance keeps the lower handle");
	}

	@Test
	void onlyAHurtAllyThatIsNeitherHeroNorIllusionNorInvulnerableMayBeDenied() {
		assertTrue(ArenaAttackPick.deniable(false, false, false, false, false, 49, 100));
		assertFalse(ArenaAttackPick.deniable(false, false, false, false, false, 50, 100), "half is not under half");
		assertFalse(ArenaAttackPick.deniable(false, false, false, false, false, 100, 100));
		assertFalse(ArenaAttackPick.deniable(true, false, false, false, false, 10, 100), "heroes are not denied");
		assertFalse(ArenaAttackPick.deniable(false, true, false, false, false, 10, 100), "illusions are not denied");
		assertFalse(ArenaAttackPick.deniable(false, false, true, false, false, 10, 100), "invulnerable units are not");
		assertFalse(ArenaAttackPick.deniable(false, false, false, false, false, 10, 0), "no life data, no deny");
	}

	@Test
	void aTowerUnderHalfItsLifeMayBeDeniedButNoOtherBuilding() {
		assertTrue(ArenaAttackPick.deniable(false, false, false, true, true, 400, 1000));
		assertFalse(ArenaAttackPick.deniable(false, false, false, true, true, 600, 1000), "a healthy tower");
		assertFalse(ArenaAttackPick.deniable(false, false, false, true, false, 100, 1000), "a base or a shop");
	}

	@Test
	void theReachSettingScalesTheMarginPastTheAttackRange() {
		assertEquals(ArenaAttackPick.radius(600f), ArenaAttackPick.radius(600f, 1f), 0f);
		assertEquals(600f + (ArenaAttackPick.ACQUIRE_MARGIN * 2), ArenaAttackPick.radius(600f, 2f), 0.001f);
		assertEquals(600f + (ArenaAttackPick.ACQUIRE_MARGIN / 2), ArenaAttackPick.radius(600f, 0.5f), 0.001f);
	}

	@Test
	void withHeroesOnlyTheSearchSkipsCreepsAndStructures() {
		final ArenaAttackPick.Candidates mixed = units(new float[] { 1, 50, 0, 0, 0 }, new float[] { 3, 20, 0, 0, 1 });
		assertEquals(1, ArenaAttackPick.pick(0, false, 0, 0, 800, mixed, false));
		assertEquals(0, ArenaAttackPick.pick(0, false, 0, 0, 800, mixed, true));
		final ArenaAttackPick.Candidates withHero = units(new float[] { 1, 50, 0, 0, 0 },
				new float[] { 2, 700, 0, 1, 0 });
		assertEquals(2, ArenaAttackPick.pick(0, false, 0, 0, 800, withHero, true));
	}

	@Test
	void armorTakesTheGamesShareOfADamage() {
		assertEquals(1f, ArenaAttackPick.armorShare(0, 0.06f), 1e-6f);
		assertEquals(1f - ((5 * 0.06f) / (1 + (0.06f * 5))), ArenaAttackPick.armorShare(5, 0.06f), 1e-6f);
		assertTrue(ArenaAttackPick.armorShare(-3, 0.06f) > 1f, "negative armor takes more");
	}

	@Test
	void aUnitIsKillableByTheWeakestHitThatTakesAllItsLife() {
		assertTrue(ArenaAttackPick.killable(40, 50, 0.8f));
		assertTrue(ArenaAttackPick.killable(40, 50, 0.8f + 0f), "exactly the damage kills");
		assertFalse(ArenaAttackPick.killable(41, 50, 0.8f));
		assertFalse(ArenaAttackPick.killable(0, 50, 1f), "nothing left to kill");
		assertFalse(ArenaAttackPick.killable(10, 0, 1f), "a hit that does nothing");
	}

	@Test
	void lastHitTakesTheClosestOfTheUnitsOneHitKills() {
		final ArenaAttackPick.Candidates killable = units(new float[] { 4, 300, 0, 0, 0 },
				new float[] { 2, 100, 0, 0, 0 }, new float[] { 9, 900, 0, 0, 0 });
		assertEquals(2, ArenaAttackPick.pickLastHit(0, 0, 800, killable));
		assertEquals(0, ArenaAttackPick.pickLastHit(0, 0, 50, killable));
	}
}
