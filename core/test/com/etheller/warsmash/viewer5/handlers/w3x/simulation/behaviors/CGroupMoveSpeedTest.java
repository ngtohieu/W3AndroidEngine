package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** How fast the units of a group walk: a Footman and a Knight side by side, and what happens to the Footman. */
class CGroupMoveSpeedTest {
	private static final int CELLS = 128;
	private static final int SLOW = 270;
	private static final int FAST = 350;

	private WalkingWorld world;
	private CUnit footman;
	private CUnit knight;

	@BeforeEach
	void twoUnits() throws IOException {
		this.world = new WalkingWorld(CELLS, new short[CELLS * CELLS]);
		this.footman = this.world.unit(500f, 1000f, 0f, SLOW, 31f, 0.6f, 1.05f);
		this.knight = this.world.unit(500f, 1500f, 0f, FAST, 31f, 0.6f, 1.05f);
	}

	private void walk(final boolean keepsPace) {
		this.world.order(this.footman, new AbilityPointTarget(1500f, 1000f));
		this.world.order(this.knight, new AbilityPointTarget(1500f, 1500f));
		CGroupMove.linkMoving(Arrays.asList(this.footman, this.knight), keepsPace);
		steps(10);
		assertEquals(SLOW, knightSpeed(), 1f);
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.world.step();
		}
	}

	/** Units a second over the next six steps. */
	private float knightSpeed() {
		final float before = this.knight.getX();
		steps(6);
		return (this.knight.getX() - before) / 0.3f;
	}

	/** Closes the Footman's way with a unit that stands at it. */
	private void blockTheFootman() {
		this.world.unit(this.footman.getX() + 110f, 1000f, 0f, 0, 72f, 0.6f, 1.05f);
		this.world.unit(this.footman.getX() - 120f, 1000f, 0f, 0, 72f, 0.6f, 1.05f);
		this.world.unit(this.footman.getX(), 1130f, 0f, 0, 72f, 0.6f, 1.05f);
		this.world.unit(this.footman.getX(), 870f, 0f, 0, 72f, 0.6f, 1.05f);
		for (int i = 0; (i < 20) && !this.footman.getMoveBehavior().isHeldUp(); i++) {
			this.world.step();
		}
		assertTrue(this.world.isWalking(this.footman) && this.footman.getMoveBehavior().isHeldUp());
	}

	@Test
	void theOthersWalkAtTheirOwnSpeedWhileOneIsBlocked() {
		walk(false);
		blockTheFootman();
		final float before = this.knight.getX();
		this.world.step();
		assertEquals(FAST, (this.knight.getX() - before) / 0.05f, 1f);
	}

	@Test
	void withTheFormationButtonOnTheSlowestUnitSetsThePaceAllTheSame() {
		walk(true);
		blockTheFootman();
		final float before = this.knight.getX();
		this.world.step();
		assertEquals(SLOW, (this.knight.getX() - before) / 0.05f, 1f);
	}

	@Test
	void theOthersWalkAtTheirOwnSpeedWhileOneFights() {
		final CUnit fighter = this.world.unit(500f, 500f, 0f, SLOW, 31f, 0.6f, 1.05f);
		this.world.order(fighter, new AbilityPointTarget(1500f, 500f));
		this.world.order(this.footman, new AbilityPointTarget(1500f, 1000f));
		this.world.order(this.knight, new AbilityPointTarget(1500f, 1500f));
		CGroupMove.linkMoving(Arrays.asList(fighter, this.footman, this.knight), false);
		final CGroupMove group = this.knight.getMoveBehavior().getGroup();
		assertEquals(SLOW, group.limitSpeed(this.knight, FAST));
		final CBehaviorAttackMove attackMove = new CBehaviorAttackMove(fighter);
		attackMove.joinGroup(group, 0f, 0f);
		fighter.setAttackMoveBehavior(attackMove);
		TestObjects.set(TestObjects.get(fighter, "orders"), "currentBehavior",
				TestObjects.allocate(CBehaviorAttack.class));
		assertEquals(FAST, group.limitSpeed(this.knight, FAST));
	}

	@Test
	void theOthersWalkAtTheirOwnSpeedOnceTheSlowOneHasArrived() {
		this.world.order(this.footman, new AbilityPointTarget(600f, 1000f));
		this.world.order(this.knight, new AbilityPointTarget(1500f, 1500f));
		CGroupMove.linkMoving(Arrays.asList(this.footman, this.knight), false);
		for (int i = 0; (i < 40) && this.world.isWalking(this.footman); i++) {
			this.world.step();
		}
		steps(2);
		assertEquals(FAST, knightSpeed(), 1f);
	}
}
