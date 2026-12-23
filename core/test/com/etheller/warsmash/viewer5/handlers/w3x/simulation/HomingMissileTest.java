package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CCollisionProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/**
 * A missile that follows a unit flies straight to where the unit was when it last looked, every 0.1 s from its launch,
 * and lands when that way is flown.
 */
class HomingMissileTest {
	private static final float STEP = 0.05f;

	static class Missile extends CProjectile {
		double hitAt = Double.NaN;

		Missile(final float speed, final AbilityTarget target) {
			super(0, 0, speed, target, true, null);
		}

		@Override
		protected void onHitTarget(final CSimulation game) {
			assertTrue(Double.isNaN(this.hitAt), "a second hit");
			this.hitAt = CTimer.currentTime(game);
		}
	}

	private final AutocastRig rig = new AutocastRig();
	private final AutocastRig.Unit target = this.rig.unit(1, 600, 0, AutocastRig.type(600, 0, 0));
	private final double start = CTimer.currentTime(this.rig.game);
	private float speedX;
	private float speedY;
	/** When the target stops, in seconds after the start. */
	private double stopsAfter = Double.POSITIVE_INFINITY;
	private final List<float[]> path = new ArrayList<>();
	private int steps;

	HomingMissileTest() {
		TestObjects.set(this.rig.game, "timerQueue", new CTimerQueue());
	}

	/** One step as the simulation makes it: the units move, then the missile, then the timers due in the step fire. */
	private boolean step(final CProjectile missile) {
		final double from = this.steps * STEP;
		final float moved = (float) Math.max(0, Math.min(STEP, this.stopsAfter - from));
		this.rig.place(this.target, this.target.getX() + (this.speedX * moved),
				this.target.getY() + (this.speedY * moved));
		final boolean over = missile.update(this.rig.game);
		this.path.add(new float[] { missile.getX(), missile.getY() });
		this.steps++;
		TestObjects.set(this.rig.game, "gameTurnTick", this.rig.tick() + 1);
		this.rig.game.fireDueTimers();
		return over;
	}

	private void fly(final CProjectile missile, final double seconds) {
		for (int i = 0; i < Math.round(seconds / STEP); i++) {
			assertTrue(!step(missile), "over after " + (this.steps * STEP));
		}
	}

	/** Seconds from the start to the hit. */
	private double land(final Missile missile) {
		for (int i = 0; i < 200; i++) {
			if (step(missile)) {
				if (Double.isNaN(missile.hitAt)) {
					// a hit on the clock of a spell can fall into the step after the flight
					TestObjects.set(this.rig.game, "gameTurnTick", this.rig.tick() + 1);
					this.rig.game.fireDueTimers();
				}
				return missile.hitAt - this.start;
			}
		}
		throw new AssertionError("never lands");
	}

	private Missile missile(final float speed) {
		return new Missile(speed, this.target);
	}

	private static double hitTime(final float speed, final float targetSpeed) {
		final HomingMissileTest test = new HomingMissileTest();
		test.speedX = targetSpeed;
		return test.land(test.missile(speed));
	}

	@Test
	void aStandingTargetIsHitWhenTheWayIsFlown() {
		assertEquals(0.600, hitTime(1000, 0), 1e-4);
		assertEquals(0.6667, hitTime(900, 0), 1e-4);
	}

	@Test
	void aTargetWalkingAwayIsHitWhereItWasAtTheLastLook() {
		assertEquals(0.660, hitTime(1000, 100), 1e-4);
		assertEquals(0.789, hitTime(1000, 270), 1e-4);
		assertEquals(1.4787, hitTime(900, 522), 1e-4);
	}

	@Test
	void aTargetComingCloserIsHitLater() {
		// a chase of its present place would end at 0.472
		assertEquals(0.492, hitTime(1000, -270), 1e-4);
	}

	@Test
	void theLooksCountFromALaunchInsideAStep() {
		for (final float lead : new float[] { 0.01f, 0.03f, 0.049f }) {
			final HomingMissileTest test = new HomingMissileTest();
			test.speedX = 270;
			final Missile missile = test.missile(1000);
			missile.setLaunchLead(lead);
			assertEquals(0.789, test.land(missile) + lead, 1e-4);
		}
	}

	@Test
	void thePathHasItsCornersAtTheLooks() {
		this.speedY = 400;
		final Missile missile = missile(1000);
		land(missile);
		assertEquals(0f, this.path.get(0)[1], 1e-3f);
		assertEquals(0f, this.path.get(1)[1], 1e-3f);
		for (int i = 2; (i + 1) < (this.path.size() - 1); i += 2) {
			final float[] corner = this.path.get(i - 1);
			final float[] middle = this.path.get(i);
			final float[] next = this.path.get(i + 1);
			final float place = 400 * STEP * i;
			// both steps lead from the corner to where the target was at that moment
			assertEquals((place - corner[1]) / (600 - corner[0]), (middle[1] - corner[1]) / (middle[0] - corner[0]), 1e-3f);
			assertEquals((place - corner[1]) / (600 - corner[0]), (next[1] - middle[1]) / (next[0] - middle[0]), 1e-3f);
		}
	}

	@Test
	void aTargetThatStopsIsSeenAtTheNextLook() {
		this.speedX = 270;
		this.stopsAfter = 0.65;
		assertEquals(0.7755, land(missile(1000)), 1e-4);
	}

	@Test
	void aTargetThatStopsAfterTheLastLookChangesNothing() {
		this.speedX = 270;
		this.stopsAfter = 0.75;
		assertEquals(0.789, land(missile(1000)), 1e-4);
	}

	@Test
	void aTargetThatBlinksIsFollowedFromTheNextLook() {
		final Missile missile = missile(1000);
		fly(missile, 0.25);
		this.rig.place(this.target, 2000, 0);
		fly(missile, 0.05);
		assertEquals(300f, missile.getX(), 1e-2f);
		this.rig.place(this.target, 300, 900);
		assertEquals(300f, missile.getX(), 1e-2f);
		fly(missile, 0.10);
		// the look at 0.3 saw it at 2000, the one at 0.4 sees it here
		assertEquals(400f, missile.getX(), 1e-2f);
		assertEquals(0.4 + (Math.hypot(100, 900) / 1000), land(missile), 1e-3);
	}

	@Test
	void aTargetThatBlinksAfterTheLastLookIsHitAllTheSame() {
		final Missile missile = missile(1000);
		fly(missile, 0.55);
		this.rig.place(this.target, 3000, 0);
		assertEquals(0.600, land(missile), 1e-4);
	}

	@Test
	void aTargetThatDiesIsStillFlownTo() {
		this.speedX = 270;
		this.stopsAfter = 0.3;
		final Missile missile = missile(1000);
		fly(missile, 0.3);
		TestObjects.set(this.target, "life", 0f);
		assertEquals(0.681, land(missile), 1e-4);
	}

	@Test
	void aTargetTakenOutOfTheGameTakesNoHit() {
		final int[] hits = new int[1];
		final CAbilityProjectile missile = new CAbilityProjectile(0, 0, 1000, this.target, true, null,
				new CAbilityProjectileListener() {
					@Override
					public void onLaunch(final CSimulation game, final CProjectile projectile,
							final AbilityTarget target) {
					}

					@Override
					public void onHit(final CSimulation game, final CProjectile projectile,
							final AbilityTarget target) {
						hits[0]++;
					}
				});
		this.speedX = 100;
		this.stopsAfter = 0.35;
		fly(missile, 0.35);
		TestObjects.set(this.target, "removedFromGame", true);
		fly(missile, 0.25);
		assertTrue(step(missile), "it ends at the place the target left the game");
		assertEquals(635f, missile.getX(), 1e-2f);
		assertEquals(0, hits[0]);
	}

	@Test
	void aNewTargetIsFlownToAtOnce() {
		final Missile missile = missile(1000);
		fly(missile, 0.25);
		missile.setTarget(this.rig.unit(1, 250, 500, AutocastRig.type(600, 0, 0)));
		fly(missile, 0.05);
		assertEquals(250f, missile.getX(), 1e-2f);
		assertEquals(50f, missile.getY(), 1e-2f);
	}

	@Test
	void aSpellKeepsItsClockOfFiveMilliseconds() {
		for (final float[] walk : new float[][] { { 0, 0.605f }, { 100, 0.665f }, { 270, 0.790f } }) {
			final HomingMissileTest test = new HomingMissileTest();
			test.speedX = walk[0];
			final Missile missile = test.missile(1000);
			missile.startMissileClock(test.start);
			assertEquals(walk[1], test.land(missile), 1e-4);
		}
	}

	@Test
	void aNetStillLandsOnItsBeat() {
		for (final float[] walk : new float[][] { { 0, 0.505f }, { 270, 0.705f }, { -270, 0.405f } }) {
			final HomingMissileTest test = new HomingMissileTest();
			test.rig.place(test.target, 580, 0);
			test.speedX = walk[0];
			final Missile missile = test.missile(1000);
			missile.setHitQuantum(0.1);
			missile.startMissileClock(test.start);
			assertEquals(walk[1], test.land(missile), 1e-4);
		}
	}

	@Test
	void aMissileThatHitsOnItsWayStillTurnsEveryStep() {
		final CCollisionProjectile missile = new CCollisionProjectile(0, 0, 1000, this.target, true, null, 1, 1, 0, 0,
				60f, null, false);
		this.rig.place(this.target, 600, 700);
		assertEquals(700f, missile.getTargetY());
	}

	static final class Flight {
		Missile missile;
		AutocastRig.Unit target;
	}

	/** Leaves the game and the units outside the save: they are the loading game's own. */
	private static final class Rules implements SavedObjectGraph.Rules {
		private final CUnit target;

		Rules(final CUnit target) {
			this.target = target;
		}

		@Override
		public String externalName(final Object object) {
			return (object == this.target) ? "target" : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return object instanceof CSimulation;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return this.target;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private Missile saveAndLoad(final Missile missile, final boolean fromBeforeTheLooks) throws IOException {
		final Flight flight = new Flight();
		flight.missile = missile;
		flight.target = this.target;
		final Rules rules = new Rules(this.target);
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(rules, bodies);
			writer.writeRoot(flight);
		}
		String table = new String(writer.finishTable(), StandardCharsets.ISO_8859_1);
		if (fromBeforeTheLooks) {
			table = table.replace("nextLook", "unknownX");
		}
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			final Flight loaded = (Flight) new SavedObjectGraph.Reader(rules,
					table.getBytes(StandardCharsets.ISO_8859_1), bodies).readRoot();
			assertNotNull(loaded.missile);
			return loaded.missile;
		}
	}

	@Test
	void aSavedMissileFliesOnAsIfNothingHappened() throws IOException {
		for (final double savedAt : new double[] { 0, 0.05, 0.25, 0.3, 0.7 }) {
			final HomingMissileTest test = new HomingMissileTest();
			test.speedX = 270;
			final Missile missile = test.missile(1000);
			test.fly(missile, savedAt);
			assertEquals(hitTime(1000, 270), test.land(test.saveAndLoad(missile, false)), 0, "saved at " + savedAt);
		}
	}

	@Test
	void aMissileOfAnOlderSaveLooksAtOnce() throws IOException {
		for (final double savedAt : new double[] { 0, 0.05, 0.25, 0.3, 0.5 }) {
			final HomingMissileTest test = new HomingMissileTest();
			test.speedY = 400;
			final Missile missile = test.missile(1000);
			// an older game left the place of the launch in the missile
			test.fly(missile, savedAt);
			TestObjects.set(missile, "initialTargetX", 600f);
			TestObjects.set(missile, "initialTargetY", 0f);
			final Missile loaded = test.saveAndLoad(missile, true);
			final float x = loaded.getX();
			final float y = loaded.getY();
			test.step(loaded);
			assertEquals((test.target.getY() - y) / (600 - x), (loaded.getY() - y) / (loaded.getX() - x), 1e-3f,
					"saved at " + savedAt);
			assertTrue(test.land(loaded) < 0.80);
		}
	}
}
