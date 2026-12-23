package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;

/**
 * The Hero Arena lock: a tap on an enemy locks it, the stick walks the hero without letting go of it, and the stick
 * letting go gives the attack again only while the target can still be attacked.
 */
class ArenaTargetLockTest {
	private final Set<Integer> attackable = new HashSet<>();
	private final Map<Integer, Float> distances = new HashMap<>();
	/** The serial of the unit each handle names now; 1 unless a later unit took the handle. */
	private final Map<Integer, Integer> serials = new HashMap<>();
	private final ArenaTargetLock.Targets targets = new ArenaTargetLock.Targets() {
		@Override
		public boolean attackable(final int targetHandleId, final int targetSerial) {
			return ArenaTargetLockTest.this.attackable.contains(targetHandleId)
					&& (ArenaTargetLockTest.this.serials.getOrDefault(targetHandleId, 1) == targetSerial);
		}

		@Override
		public float distance(final int targetHandleId, final int targetSerial) {
			return ArenaTargetLockTest.this.distances.getOrDefault(targetHandleId, 100f);
		}

		@Override
		public float acquisitionRange() {
			return 600;
		}
	};
	private final ArenaTargetLock lock = new ArenaTargetLock();

	@Test
	void nothingIsLockedAtFirstAndAReleaseGivesNoAttack() {
		assertEquals(0, this.lock.target());
		this.lock.steered();
		assertEquals(0, this.lock.released(this.targets));
	}

	@Test
	void aTappedEnemyIsLockedAndTheStickWalkingKeepsIt() {
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		this.lock.steered();
		this.lock.steered();
		assertEquals(7, this.lock.target());
		assertTrue(this.lock.check(this.targets));
		assertEquals(7, this.lock.released(this.targets));
		assertEquals(7, this.lock.target());
	}

	@Test
	void aReleaseWithoutAWalkGivesNoAttackSoARestingThumbBreaksNothing() {
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		assertEquals(0, this.lock.released(this.targets));
		assertEquals(7, this.lock.target());
	}

	@Test
	void theAttackIsGivenOnceForEachWalk() {
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		this.lock.steered();
		assertEquals(7, this.lock.released(this.targets));
		assertEquals(0, this.lock.released(this.targets));
		this.lock.steered();
		assertEquals(7, this.lock.released(this.targets));
	}

	@Test
	void anotherEnemyTakesTheLockAndTheSameOneTappedAgainKeepsIt() {
		this.attackable.add(7);
		this.attackable.add(8);
		this.lock.attacked(7, 1);
		this.lock.attacked(7, 1);
		assertEquals(7, this.lock.target());
		this.lock.attacked(8, 1);
		assertEquals(8, this.lock.target());
		this.lock.steered();
		assertEquals(8, this.lock.released(this.targets));
	}

	@Test
	void aTargetThatCannotBeAttackedAnyMoreLetsTheLockGo() {
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		this.lock.steered();
		// died, went into the fog, turned invulnerable or got too far: the game says it cannot be attacked
		this.attackable.remove(7);
		assertEquals(0, this.lock.released(this.targets));
		assertEquals(0, this.lock.target());
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		this.attackable.clear();
		assertFalse(this.lock.check(this.targets));
		assertEquals(0, this.lock.target());
	}

	@Test
	void aLaterUnitGivenTheHandleOfTheLockedOneIsNotItsTarget() {
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		this.lock.steered();
		// the locked unit is gone and a new enemy got its handle
		this.serials.put(7, 2);
		assertEquals(0, this.lock.released(this.targets));
		assertEquals(0, this.lock.target());
		this.lock.attacked(7, 2);
		assertEquals(2, this.lock.targetSerial());
		assertTrue(this.lock.check(this.targets));
	}

	@Test
	void anOrderOfThePlayersOwnOrTheHerosDeathLetsTheLockGo() {
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		this.lock.steered();
		this.lock.otherOrder();
		assertEquals(0, this.lock.target());
		assertEquals(0, this.lock.released(this.targets));
		this.lock.attacked(7, 1);
		this.lock.clear();
		assertEquals(0, this.lock.target());
	}

	@Test
	void aWalkBeforeTheLockIsNoWalkWithIt() {
		this.attackable.add(7);
		this.lock.steered();
		this.lock.attacked(7, 1);
		assertEquals(0, this.lock.released(this.targets));
	}

	@Test
	void theHeroWalkingTwiceItsAcquisitionRangeAwayLetsTheLockGo() {
		this.attackable.add(7);
		this.lock.attacked(7, 1);
		assertTrue(this.lock.check(this.targets));
		this.distances.put(7, 1200f);
		assertTrue(this.lock.check(this.targets));
		this.distances.put(7, 1201f);
		assertFalse(this.lock.check(this.targets));
	}

	@Test
	void aTargetLockedFromAfarStaysWhileTheHeroComesAndLetsGoWhenItFallsARangeBehind() {
		this.attackable.add(7);
		this.distances.put(7, 4000f);
		this.lock.attacked(7, 1);
		assertTrue(this.lock.check(this.targets));
		this.distances.put(7, 3000f);
		assertTrue(this.lock.check(this.targets));
		this.distances.put(7, 3500f);
		assertTrue(this.lock.check(this.targets));
		this.distances.put(7, 3601f);
		assertFalse(this.lock.check(this.targets));
	}

	@Test
	void tappingTheSameTargetAgainKeepsHowCloseTheHeroCame() {
		this.attackable.add(7);
		this.distances.put(7, 3000f);
		this.lock.attacked(7, 1);
		assertTrue(this.lock.check(this.targets));
		this.lock.attacked(7, 1);
		this.distances.put(7, 3700f);
		assertFalse(this.lock.check(this.targets));
	}

	@Test
	void theMarkPulsesBetweenItsFaintestAndFullOncePerSecond() {
		assertEquals(0.35f, ArenaLockMarker.pulseAlpha(0), 0.001f);
		assertEquals(1f, ArenaLockMarker.pulseAlpha(500), 0.001f);
		assertEquals(0.35f, ArenaLockMarker.pulseAlpha(1000), 0.001f);
		for (long t = 0; t < 1000; t += 37) {
			final float a = ArenaLockMarker.pulseAlpha(t);
			assertTrue((a >= 0.35f) && (a <= 1f), Long.toString(t));
		}
	}

	@Test
	void theOutlineIsTheBarsOwnBoxAGapAndALineOut() {
		final Rectangle health = new Rectangle(100, 50, 60, 5);
		final Rectangle box = ArenaLockMarker.outline(health, health, new Rectangle());
		assertEquals(new Rectangle(95, 45, 70, 15), box);
		final Rectangle mana = new Rectangle(100, 45, 60, 5);
		assertEquals(new Rectangle(95, 40, 70, 20), ArenaLockMarker.outline(health, mana, new Rectangle()));
	}

	@Test
	void aBarTouchingAnyPartOfTheTopInterfaceIsHiddenAndOneBelowItIsNot() {
		final Rectangle menus = new Rectangle(0, 580, 300, 20);
		final Rectangle clock = new Rectangle(360, 560, 80, 40);
		final Rectangle resources = new Rectangle(500, 580, 300, 20);
		final Rectangle under = new Rectangle(380, 500, 60, 5);
		assertFalse(MeleeUI.reachesTopHud(under, Double.NaN, clock, menus, resources));
		assertTrue(MeleeUI.reachesTopHud(new Rectangle(380, 565, 60, 5), Double.NaN, clock, menus, resources));
		assertTrue(MeleeUI.reachesTopHud(new Rectangle(250, 578, 60, 5), Double.NaN, clock, menus, resources));
		assertFalse(MeleeUI.reachesTopHud(new Rectangle(310, 578, 40, 5), Double.NaN, clock, menus, resources),
				"between the menus and the clock the world is seen");
		assertTrue(MeleeUI.reachesTopHud(under, 503, clock, null, null), "the Hero Arena bar's bottom, across the width");
		assertFalse(MeleeUI.reachesTopHud(under, 505, clock, null, null));
	}

	@Test
	void nothingChangesWhileTheFrameDoesNotTellOfTheTargetYet() {
		final boolean[] known = new boolean[1];
		final ArenaTargetLock.Targets frame = new ArenaTargetLock.Targets() {
			@Override
			public boolean known(final int targetHandleId, final int targetSerial) {
				return known[0];
			}

			@Override
			public boolean attackable(final int targetHandleId, final int targetSerial) {
				return false;
			}

			@Override
			public float distance(final int targetHandleId, final int targetSerial) {
				return 0;
			}

			@Override
			public float acquisitionRange() {
				return 600;
			}
		};
		this.lock.attacked(7, 1);
		assertTrue(this.lock.check(frame));
		assertEquals(7, this.lock.target());
		known[0] = true;
		assertFalse(this.lock.check(frame));
	}
}
