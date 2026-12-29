package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** What a unit does whose target goes out of its owner's sight while it attacks it. */
class OrderedTargetOutOfSightTest {
	private static final float X = 2000;
	private static final float Y = 3000;

	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CSimulation game;
	private CUnit unit;
	private CUnit target;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.game = this.world.game;
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		this.unit = this.world.unitAt(CUnitTargetChoiceTest.OWN, X, Y, CTargetType.GROUND,
				new HarmlessAttack(), true);
		this.target = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, X + 420, Y, CTargetType.GROUND, null, true);
		final Map<Integer, CUnit> units = new HashMap<>();
		units.put(this.target.getHandleId(), this.target);
		TestObjects.set(this.game, "handleIdToUnit", units);
		this.game.setFogEnabled(true);
		this.game.getPlayer(CUnitTargetChoiceTest.OWN).getFogOfWar().setFogStateRect(this.game.getPathingGrid(),
				new Rectangle(0, 0, 4095, 4095), CFogState.FOGGED);
	}

	private void order() {
		CUnitTargetChoiceTest.attack(this.game, this.unit, this.target);
		TestObjects.set(this.unit.orders, "lastStartedOrder",
				new COrderTargetWidget(CUnitTargetChoiceTest.OWN, 0, OrderIds.attack, this.target.getHandleId(), false));
		step(4);
		assertSame(this.unit.getAttackBehavior(), this.unit.getCurrentBehavior());
	}

	private void step(final int steps) {
		for (int i = 0; i < steps; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			CUnitUpdate.update(this.unit, this.game);
			for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(this.game);
				}
			}
		}
	}

	/** Nothing but the shared vision shows the target in this world. */
	@SuppressWarnings("unchecked")
	private void see(final boolean seen) {
		final EnumSet<CAllianceType> toOwn = ((EnumSet<CAllianceType>[]) TestObjects
				.get(this.game.getPlayer(CUnitTargetChoiceTest.ENEMY), "alliances"))[CUnitTargetChoiceTest.OWN];
		if (seen) {
			toOwn.add(CAllianceType.SHARED_VISION);
		}
		else {
			toOwn.remove(CAllianceType.SHARED_VISION);
		}
		assertEquals(seen, this.target.isVisible(this.game, CUnitTargetChoiceTest.OWN));
	}

	/** Takes the target away at once, as a teleport does, so that only its last sighting is left. */
	private void moveTargetTo(final float x) {
		this.target.setPoint(x, Y, this.game.getWorldCollision(), this.game.getRegionManager());
	}

	private boolean isIdle() {
		return this.unit.getCurrentBehavior() == this.unit.getStopBehavior();
	}

	@Test
	void anOrderedUnitWalksOnToWhereItSawTheTargetLast() {
		order();
		see(false);
		moveTargetTo(X + 1500);
		step(1);
		assertSame(this.unit.getMoveBehavior(), this.unit.getCurrentBehavior());
		assertEquals(0, this.unit.getCooldownEndTime(), "the dropped swing costs no cooldown");
		step(60);
		assertTrue(isIdle());
		assertEquals(X + 420, this.unit.getX(), 1);
		assertEquals(Y, this.unit.getY(), 1);
	}

	@Test
	void anAttackOnATargetNeverSeenEndsWhereItStoodAtTheOrder() {
		moveTargetTo(X + 900);
		see(false);
		CUnitTargetChoiceTest.attack(this.game, this.unit, this.target);
		TestObjects.set(this.unit.orders, "lastStartedOrder",
				new COrderTargetWidget(CUnitTargetChoiceTest.OWN, 0, OrderIds.attack, this.target.getHandleId(), false));
		// an order goes on to the walk at once, on a target it has not seen
		this.unit.orders.currentBehavior = this.unit.getMoveBehavior().reset(this.target, this.unit.getAttackBehavior(),
				false);
		step(2);
		moveTargetTo(X + 1900);
		step(120);
		assertTrue(isIdle());
		assertEquals(X + 900, this.unit.getX(), 1);
		assertEquals(Y, this.unit.getY(), 1);
	}

	@Test
	void aTargetFoundAgainNearbyIsAttackedAgain() {
		order();
		see(false);
		step(10);
		assertSame(this.unit.getMoveBehavior(), this.unit.getCurrentBehavior());
		see(true);
		step(1);
		assertSame(this.unit.getAttackBehavior(), this.unit.getCurrentBehavior());
		assertSame(this.target, this.unit.getAttackBehavior().getTarget());
	}

	@Test
	void aTargetFoundAgainOutOfRangeIsFollowed() {
		order();
		see(false);
		step(4);
		moveTargetTo(this.unit.getX() + 490);
		see(true);
		step(1);
		assertSame(this.unit.getMoveBehavior(), this.unit.getCurrentBehavior());
		step(20);
		assertSame(this.unit.getAttackBehavior(), this.unit.getCurrentBehavior());
	}

	@Test
	void aTargetSeenAgainFarAwayIsNotFollowed() {
		order();
		see(false);
		moveTargetTo(X + 1900);
		step(1);
		see(true);
		step(60);
		assertTrue(isIdle());
		assertEquals(X + 420, this.unit.getX(), 1);
	}

	@Test
	void aUnitThatMayNotWalkStaysAndStops() {
		order();
		this.unit.getAttackBehavior().setDisableMove(true);
		see(false);
		step(2);
		assertTrue(isIdle());
		assertEquals(X, this.unit.getX(), 0);
	}

	@Test
	void aTargetTakenAboardEndsTheOrderAtOnce() {
		order();
		this.target.setHidden(true);
		step(2);
		assertTrue(isIdle());
		assertEquals(X, this.unit.getX(), 0);
	}

	@Test
	void aUnitDoesNotTakeATargetItsOwnerDoesNotSee() {
		see(false);
		assertFalse(this.unit.autoAcquireAttackTargets(this.game, false));
		see(true);
		assertTrue(this.unit.autoAcquireAttackTargets(this.game, false));
	}

	private CUnit[] meleeUnitsAroundTheTarget(final int count) {
		final CUnit[] units = new CUnit[count];
		for (int i = 0; i < count; i++) {
			final double angle = (2 * Math.PI * i) / count;
			units[i] = this.world.unitAt(CUnitTargetChoiceTest.OWN,
					(float) (this.target.getX() + (300 * StrictMath.cos(angle))),
					(float) (Y + (300 * StrictMath.sin(angle))), CTargetType.GROUND, new HarmlessAttack(90), true);
			CUnitTargetChoiceTest.attack(this.game, units[i], this.target);
			units[i].orders.currentBehavior = units[i].getMoveBehavior();
			TestObjects.set(units[i].orders, "lastStartedOrder", new COrderTargetWidget(CUnitTargetChoiceTest.OWN, 0,
					OrderIds.attack, this.target.getHandleId(), false));
		}
		return units;
	}

	/** Steps the units until none of them has its attack order any more; the steps that took. */
	private int stepsUntilIdle(final CUnit... units) {
		for (int i = 0; i < 600; i++) {
			boolean idle = true;
			for (final CUnit each : units) {
				idle &= each.getCurrentBehavior() == each.getStopBehavior();
			}
			if (idle) {
				return i;
			}
			stepAll(units);
		}
		return 600;
	}

	private void stepAll(final CUnit... units) {
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		this.game.fireDueTimers();
		for (final CUnit each : units) {
			CUnitUpdate.update(each, this.game);
		}
		for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
			if (processor != null) {
				processor.update(this.game);
			}
		}
	}

	@Test
	void aMeleeUnitDoesNotWaitBesideATargetThatHidesAndStays() {
		final CUnit[] units = meleeUnitsAroundTheTarget(1);
		for (int i = 0; i < 40; i++) {
			stepAll(units);
		}
		assertSame(units[0].getAttackBehavior(), units[0].getCurrentBehavior());
		see(false);
		int walked = 0;
		int stood = 0;
		while (units[0].getCurrentBehavior() != units[0].getStopBehavior()) {
			final float x = units[0].getX();
			final float y = units[0].getY();
			stepAll(units);
			if ((units[0].getX() != x) || (units[0].getY() != y)) {
				walked += stood + 1;
				stood = 0;
			}
			else {
				stood++;
			}
			assertTrue((walked + stood) < 200, "never idle");
		}
		// the 95 units up to the target take 7 steps; one is lost to the order and a few to the target in the way
		assertTrue(walked <= 12, "walked for " + walked);
		// it stands blocked for 50 ticks and gives up in the next one
		assertEquals(51, stood);
		assertEquals(0, units[0].distance(this.target.getX(), this.target.getY()), 20);
	}

	@Test
	void aGroupDoesNotWaitAroundTheSpotWhereItsTargetHid() {
		final CUnit[] units = meleeUnitsAroundTheTarget(12);
		for (int i = 0; i < 40; i++) {
			stepAll(units);
		}
		see(false);
		moveTargetTo(X + 1900);
		final int steps = stepsUntilIdle(units);
		assertTrue(steps < 100, "idle after " + steps);
	}

	private boolean targetStillValid() {
		return (Boolean) TestObjects.call(this.unit.getAttackBehavior(), "checkTargetStillValid",
				new Class<?>[] { CSimulation.class }, this.game);
	}

	@Test
	void aSwingContinuedByAnOrderNoLongerSeesThroughTheFog() {
		order();
		this.unit.getAttackBehavior().setThroughFog(true);
		see(false);
		assertTrue(targetStillValid());
		this.unit.getAttackBehavior().continueSwing();
		assertFalse(targetStillValid());
	}

	/** Swings, but its hits do nothing: there is no terrain or damage table here. */
	private static final class HarmlessAttack extends CUnitAttackNormal {
		HarmlessAttack() {
			this(400);
		}

		HarmlessAttack(final int range) {
			super(0.5f, 0.5f, CAttackType.NORMAL, 1.35f, 10, 1, 1, 0, range, 250f, true, EnumSet.of(CTargetType.GROUND),
					"sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
		}

		@Override
		public void launch(final CSimulation simulation, final CUnit attacker, final AbilityTarget attacked,
				final float damage, final CUnitAttackListener attackListener) {
		}
	}
}
