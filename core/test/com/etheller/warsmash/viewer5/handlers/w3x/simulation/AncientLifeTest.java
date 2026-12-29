package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.eattree.CAbilityEatTree;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.eattree.CBuffEatTree;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.upgrade.CAbilityUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** An ancient that takes root, tears itself out, is upgraded, stunned, given away and killed on the way between the two. */
class AncientLifeTest extends SimulationTestWorld {
	private static final War3ID TREE = War3ID.fromString("etol");
	private static final War3ID AGES = War3ID.fromString("etoa");
	private static final War3ID ROOT = War3ID.fromString("Aro1");
	private static final War3ID EAT = War3ID.fromString("Aeat");
	private static final float X = 2560;
	private static final float Y = 2560;
	private static final int CHANGE = 2 * SECOND;

	private CUnit tree;

	@BeforeEach
	void ancients() {
		for (final War3ID id : new War3ID[] { TREE, AGES }) {
			final CUnitType type = type(id, true, 0, 500, 100);
			TestObjects.set(type, "speed", 270);
			TestObjects.set(type, "movementType", MovementType.FOOT);
			TestObjects.set(type, "defenseType", CDefenseType.FORT);
			TestObjects.set(type, "unitsTrained", new ArrayList<>(List.of(WISP)));
			TestObjects.set(type, "abilityList", new ArrayList<>(List.of(EAT, ROOT)));
			TestObjects.set(type, "classifications", EnumSet.of(CUnitClassification.ANCIENT));
			TestObjects.set(type, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
			TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(type, "buildTime", 10);
			TestObjects.set(type, "goldCost", 100);
		}
		TestObjects.set(this.types.get(TREE), "upgradesTo", new ArrayList<>(List.of(AGES)));
		this.game.getPlayer(OWNER).setGold(1000);
		this.game.getPlayer(OWNER).setFoodCap(100);
		TestObjects.set(this.game.getGameplayConstants(), "foodCeiling", 100);
		this.tree = create(TREE, OWNER, X, Y);
	}

	@Override
	CAbility newAbility(final War3ID ability, final int handleId) {
		return ability.equals(ROOT) ? new CAbilityRoot(handleId, ROOT, ROOT, 0, 1, false, CDefenseType.LARGE, 2, 2)
				: new CAbilityEatTree(handleId, EAT);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(WISP)) {
			final War3ID renew = War3ID.fromString("Aren");
			unit.add(simulation, new CAbilityRepair(simulation.getHandleIdAllocator().createHandleId(), renew, renew,
					EnumSet.of(CTargetType.STRUCTURE, CTargetType.GROUND), 0f, 0.35f, 1.5f, 50f));
		}
		if (typeId.equals(TREE) || typeId.equals(AGES)) {
			unit.add(simulation, new CAbilityMove(simulation.getHandleIdAllocator().createHandleId()));
			unit.add(simulation, new CAbilityQueue(simulation.getHandleIdAllocator().createHandleId(), List.of(WISP),
					List.of()));
			unit.add(simulation, new CAbilityUpgrade(
					simulation.getHandleIdAllocator().createHandleId(),
					typeId.equals(TREE) ? List.of(AGES) : List.of()));
		}
	}

	private CPlayer owner() {
		return this.game.getPlayer(OWNER);
	}

	private void again() throws IOException {
		final int id = this.tree.getHandleId();
		saveAndLoad();
		this.tree = this.game.getUnit(id);
	}

	private void uproot() {
		assertTrue(this.tree.order(this.game, OrderIds.unroot, null));
		run(CHANGE + 2);
		assertUprooted("uprooted");
	}

	private void root(final float x) {
		assertTrue(this.tree.order(this.game, OrderIds.root, new AbilityPointTarget(x, Y)));
	}

	private boolean closed(final float x) {
		return !this.grid.isPathable(x, Y, MovementType.FOOT);
	}

	/** It walks, hits, eats, has the armour of a unit, and the ground under it is open. */
	private void assertUprooted(final String when) {
		assertTrue(this.tree.isUprooted(), when);
		assertFalse(this.tree.isBuilding(), when);
		assertEquals(CDefenseType.LARGE, this.tree.getDefenseType(), when);
		assertEquals(1, this.tree.getCurrentAttacks().size(), when);
		assertNotNull(this.tree.getFirstAbilityOfType(CAbilityEatTree.class), when);
		assertNull(this.tree.getFirstAbilityOfType(CAbilityQueue.class), when);
		assertFalse(closed(this.tree.getX()), when + " " + describe(this.tree));
		final float x = this.tree.getX();
		assertTrue(this.tree.order(this.game, OrderIds.move, new AbilityPointTarget(x + 600, Y)), when);
		final float y = this.tree.getY();
		run(SECOND);
		// not always straight on: beside a hall it walks around it
		assertTrue(this.tree.distance(x, y) > 50, when + " does not walk");
		this.tree.order(this.game, OrderIds.stop, null);
		run(1);
	}

	/** It stands, trains, hits nobody, has the armour of a building and closes the ground. */
	private void assertRooted(final String when) {
		assertFalse(this.tree.isUprooted(), when);
		assertTrue(this.tree.isBuilding(), when);
		assertEquals(CDefenseType.FORT, this.tree.getDefenseType(), when);
		assertEquals(0, this.tree.getCurrentAttacks().size(), when);
		assertNull(this.tree.getFirstAbilityOfType(CAbilityMove.class), when);
		assertNull(this.tree.getFirstAbilityOfType(CAbilityEatTree.class), when);
		assertNotNull(this.tree.getFirstAbilityOfType(CAbilityQueue.class), when);
		assertTrue(closed(this.tree.getX()), when);
		final float x = this.tree.getX();
		assertFalse(this.tree.order(this.game, OrderIds.move, new AbilityPointTarget(x + 600, Y)), when);
		final int gold = owner().getGold();
		assertTrue(this.tree.order(this.game, WISP.getValue(), null), when);
		assertTrue(this.tree.isBuildQueueActive(), when);
		this.tree.order(this.game, OrderIds.cancel, null);
		assertFalse(this.tree.isBuildQueueActive(), when);
		owner().setGold(gold);
		run(1);
	}

	@Test
	void goesThereAndBack() throws IOException {
		for (final boolean loaded : new boolean[] { false, true }) {
			assertRooted("new");
			assertTrue(this.tree.order(this.game, OrderIds.unroot, null));
			run(CHANGE / 2);
			if (loaded) {
				again();
			}
			run((CHANGE / 2) + 2);
			assertUprooted("uprooted");
			final float x = X + (loaded ? 1024 : 512);
			root(x);
			for (int i = 0; (i < 400) && (this.tree.getX() != x); i++) {
				run(1);
			}
			if (loaded) {
				again();
			}
			run((2 * CHANGE) + 4);
			assertEquals(x, this.tree.getX());
			assertRooted("rooted again");
		}
	}

	/** The order given once more, also a little beside, does not find its own ground taken. */
	@Test
	void takesRootWhenOrderedTwice() {
		for (final float beside : new float[] { 0, 64 }) {
			uproot();
			final float x = X + 512 + (beside * 8);
			root(x);
			for (int i = 0; (i < 400) && !closed(x); i++) {
				run(1);
			}
			run(3);
			root(x + beside);
			run(20 * SECOND);
			assertRooted("ordered twice, " + beside);
		}
	}

	/** Moved away while it takes root, it comes back and finds what was built there meanwhile. */
	@Test
	void looksAtThePlaceAgainWhenItWasMovedAway() {
		uproot();
		final float x = X + 512;
		root(x);
		for (int i = 0; (i < 400) && !closed(x); i++) {
			run(1);
		}
		this.tree.setPoint(x, Y + 900, this.game.getWorldCollision(), this.game.getRegionManager());
		run(2);
		create(AGES, OWNER, x, Y);
		run(20 * SECOND);
		assertTrue(this.tree.isUprooted());
	}

	@Test
	void walksAfterAnUpgradeThatWasCancelled() {
		assertTrue(this.tree.order(this.game, AGES.getValue(), null));
		run(SECOND);
		assertTrue(this.tree.isUpgrading());
		assertFalse(this.tree.order(this.game, OrderIds.unroot, null));
		this.tree.order(this.game, OrderIds.cancel, null);
		run(1);
		assertFalse(this.tree.isUpgrading());
		assertRooted("cancelled");
		uproot();
	}

	@Test
	void walksAfterAnUpgrade() {
		assertTrue(this.tree.order(this.game, AGES.getValue(), null));
		run(11 * SECOND);
		assertEquals(AGES, this.tree.getTypeId());
		assertRooted("upgraded");
		uproot();
		assertEquals(AGES, this.tree.getTypeId());
	}

	/** A script forbids the ability and allows it again while the tree walks about. */
	@Test
	void staysAsItIsWhileRootIsSwitchedOffAndOn() {
		uproot();
		owner().setAbilityEnabled(this.game, ROOT, false);
		run(1);
		owner().setAbilityEnabled(this.game, ROOT, true);
		run(1);
		assertUprooted("allowed again");
		root(X + 512);
		run(20 * SECOND);
		assertRooted("rooted");
	}

	@Test
	void staysUprootedWhenItsTypeChanges() {
		uproot();
		this.tree.setTypeId(this.game, AGES, true);
		assertUprooted("changed");
		root(X + 512);
		run(20 * SECOND);
		assertRooted("rooted");
	}

	/** What disarms it for a while does not give it the weapons of the other form. */
	@Test
	void keepsTheWeaponsOfItsForm() {
		for (final boolean uprooted : new boolean[] { false, true }) {
			if (uprooted) {
				uproot();
			}
			this.tree.addStateModBuff(new StateModBuff(StateModBuffType.DISABLE_ATTACK, 1));
			this.tree.computeUnitState(this.game, StateModBuffType.DISABLE_ATTACK);
			assertEquals(0, this.tree.getCurrentAttacks().size());
			((List<?>) TestObjects.get(this.tree, "stateModBuffs")).clear();
			this.tree.computeUnitState(this.game, StateModBuffType.DISABLE_ATTACK);
			assertEquals(uprooted ? 1 : 0, this.tree.getCurrentAttacks().size());
		}
	}

	/** Stunned in the change and told to do something else, it stays what it was and obeys. */
	@Test
	void obeysAfterAStunInTheChange() {
		assertTrue(this.tree.order(this.game, OrderIds.unroot, null));
		run(5);
		stunnedAndStopped();
		assertRooted("stunned while it tore itself out");
		uproot();
		final float x = this.tree.getX();
		root(x);
		run(5);
		stunnedAndStopped();
		assertUprooted("stunned before it took root");
	}

	private void stunnedAndStopped() {
		this.tree.addStateModBuff(new StateModBuff(StateModBuffType.STUN, 1));
		this.tree.computeUnitState(this.game, StateModBuffType.STUN);
		run(2);
		this.tree.order(this.game, OrderIds.stop, null);
		run(2);
		((List<?>) TestObjects.get(this.tree, "stateModBuffs")).clear();
		this.tree.computeUnitState(this.game, StateModBuffType.STUN);
		run(2 * CHANGE);
	}

	@Test
	void goesOnWithTheChangeAfterAStun() {
		assertTrue(this.tree.order(this.game, OrderIds.unroot, null));
		run(5);
		this.tree.addStateModBuff(new StateModBuff(StateModBuffType.STUN, 1));
		this.tree.computeUnitState(this.game, StateModBuffType.STUN);
		run(2);
		((List<?>) TestObjects.get(this.tree, "stateModBuffs")).clear();
		this.tree.computeUnitState(this.game, StateModBuffType.STUN);
		run(CHANGE);
		assertUprooted("after the stun");
	}

	@Test
	void changesHandsInTheMiddle() {
		assertTrue(this.tree.order(this.game, OrderIds.unroot, null));
		run(5);
		this.tree.changeOwner(this.game, OWNER + 1, true);
		run(2 * CHANGE);
		assertUprooted("given away while it tore itself out");
		final float x = this.tree.getX();
		root(x);
		run(CHANGE + 5);
		this.tree.changeOwner(this.game, OWNER, true);
		run(2 * CHANGE);
		assertRooted("given away while it took root");
	}

	@Test
	void leavesNothingBehindWhenItDies() {
		for (final int steps : new int[] { 0, 5, CHANGE + 5 }) {
			final CUnit dying = create(TREE, OWNER, 4096, Y);
			run(2);
			if (steps > 0) {
				assertTrue(dying.order(this.game, OrderIds.unroot, null));
				run(steps);
			}
			dying.kill(this.game);
			run(1);
			assertFalse(closed(4096), steps + "");
			run(2);
		}
	}

	/** An ability a script takes away does not come back with the change of form. */
	@Test
	void whatIsTakenAwayStaysAway() {
		this.tree.remove(this.game, this.tree.getFirstAbilityOfType(CAbilityQueue.class));
		uproot();
		root(X + 512);
		run(20 * SECOND);
		assertTrue(this.tree.isBuilding());
		assertNull(this.tree.getFirstAbilityOfType(CAbilityQueue.class));
	}

	@Test
	void takesNoRootWhereSomethingStands() {
		uproot();
		final CUnit other = create(HALL, OWNER, X + 768, Y);
		root(X + 768);
		run(20 * SECOND);
		assertUprooted("on a hall");
		other.kill(this.game);
		run(1);
		root(X + 768);
		run(20 * SECOND);
		assertRooted("on free ground");
	}

	@Test
	void twoTreesDoNotTakeRootOnOnePlace() {
		final CUnit second = create(TREE, OWNER, X, Y + 768);
		run(1);
		assertTrue(second.order(this.game, OrderIds.unroot, null));
		uproot();
		root(X + 768);
		assertTrue(second.order(this.game, OrderIds.root, new AbilityPointTarget(X + 768, Y)));
		run(30 * SECOND);
		assertTrue(this.tree.isBuilding() != second.isBuilding());
	}

	/** Its owner's units step aside, and what comes too late to the place it is taking finds it closed. */
	@Test
	void theGroundIsItsOwnWhileItTakesRoot() {
		uproot();
		final float x = X + 1024;
		final CUnit footman = create(GNOLL, OWNER, x + 40, Y);
		root(x);
		for (int i = 0; (i < 400) && (this.tree.getX() != x); i++) {
			run(1);
		}
		run(1);
		assertTrue(closed(x));
		run(SECOND);
		final float footmanX = footman.getX();
		assertFalse(closed(footmanX) && (Math.abs(footman.getY() - Y) < 128), describe(footman));
		assertTrue(footman.order(this.game, OrderIds.move, new AbilityPointTarget(3000, 5000)));
		run(20 * SECOND);
		assertTrue(footman.getY() > 4900, describe(footman));
		assertRooted("rooted");
	}

	@Test
	void theGroundIsFreeAgainWhenItGivesUp() {
		uproot();
		final float x = X + 512;
		root(x);
		for (int i = 0; (i < 400) && (this.tree.getX() != x); i++) {
			run(1);
		}
		run(3);
		this.tree.order(this.game, OrderIds.stop, null);
		run(2 * CHANGE);
		assertUprooted("stopped");
		assertFalse(closed(x));
	}

	/** A buff that was on it when it was upgraded has run out for good when it takes root again. */
	@Test
	void aBuffOfTheUpgradeDoesNotComeBack() {
		assertTrue(this.tree.order(this.game, AGES.getValue(), null));
		run(9 * SECOND);
		this.tree.add(this.game, new CBuffEatTree(this.game.getHandleIdAllocator().createId(), War3ID.fromString("Beat"), 1, 5, 0));
		run(2 * SECOND);
		assertEquals(AGES, this.tree.getTypeId());
		assertNotNull(this.tree.getFirstAbilityOfType(CBuffEatTree.class));
		uproot();
		run(5 * SECOND);
		assertNull(this.tree.getFirstAbilityOfType(CBuffEatTree.class));
		root(X + 512);
		for (int i = 0; i < (20 * SECOND); i++) {
			run(1);
			assertNull(this.tree.getFirstAbilityOfType(CBuffEatTree.class));
		}
		assertRooted("rooted");
	}

	/** What is ordered while it tears itself out waits, and finds nothing to do it with. */
	@Test
	void trainsNothingWhileItTearsItselfOut() {
		assertTrue(this.tree.order(this.game, OrderIds.unroot, null));
		run(5);
		this.tree.order(this.game, WISP.getValue(), null);
		this.tree.order(this.game, AGES.getValue(), null);
		run(2 * CHANGE);
		assertUprooted("ordered to train");
		assertFalse(this.tree.isBuildQueueActive() || this.tree.isUpgrading());
		assertEquals(1000, owner().getGold());
	}

	/** One that trains does not tear itself out. */
	@Test
	void staysWhileItTrains() {
		assertTrue(this.tree.order(this.game, WISP.getValue(), null));
		run(1);
		assertFalse(this.tree.order(this.game, OrderIds.unroot, null));
		run(2 * CHANGE);
		assertTrue(this.tree.isBuilding() && this.tree.isBuildQueueActive());
	}

	/** A Wisp goes on renewing it through both changes of form, and follows it. */
	@Test
	void isRenewedInBothForms() {
		final CUnitType type = this.types.get(TREE);
		TestObjects.set(type, "repairTime", 100);
		TestObjects.set(type, "goldRepairCost", 100);
		TestObjects.set(type, "lumberRepairCost", 100);
		owner().setLumber(1000);
		this.tree.setLife(this.game, 100);
		final CUnit wisp = create(WISP, OWNER, X - 300, Y);
		run(1);
		assertTrue(wisp.order(this.game, OrderIds.renew, this.tree));
		run(4 * SECOND);
		float life = this.tree.getLife();
		assertTrue(life > 110, describe(wisp));
		uproot();
		root(this.tree.getX() + 512);
		run(12 * SECOND);
		assertRooted("rooted");
		assertTrue(this.tree.getLife() > life);
		life = this.tree.getLife();
		run(3 * SECOND);
		assertEquals(life + 20, this.tree.getLife(), 0.5f, describe(wisp));
	}

	/** Killed, removed or loaded while it takes root: the ground is free again, or its own to the end. */
	@Test
	void theGroundFollowsItsFateWhileItTakesRoot() throws IOException {
		for (int fate = 0; fate < 3; fate++) {
			if (fate > 0) {
				this.tree = create(TREE, OWNER, X, Y + (fate * 1024));
			}
			run(1);
			assertTrue(this.tree.order(this.game, OrderIds.unroot, null));
			run(CHANGE + 2);
			final float x = X + 512;
			final float y = this.tree.getY();
			assertTrue(this.tree.order(this.game, OrderIds.root, new AbilityPointTarget(x, y)));
			for (int i = 0; (i < 400) && this.grid.isPathable(x, y, MovementType.FOOT); i++) {
				run(1);
			}
			run(3);
			assertTrue(this.tree.isUprooted() && !this.grid.isPathable(x, y, MovementType.FOOT));
			if (fate == 0) {
				this.tree.kill(this.game);
			}
			else if (fate == 1) {
				this.game.removeUnit(this.tree);
			}
			else {
				again();
			}
			run(2 * CHANGE);
			assertEquals(fate != 2, this.grid.isPathable(x, y, MovementType.FOOT), "fate " + fate);
			assertEquals(fate == 2, this.tree.isBuilding(), "fate " + fate);
		}
		this.tree.kill(this.game);
		run(1);
		assertTrue(this.grid.isPathable(X + 512, Y + 2048, MovementType.FOOT));
	}

	/** The spot itself can be walked to, but the tree would stand with a part of it in the hall. */
	@Test
	void takesNoRootWithAPartOfItInABuilding() {
		uproot();
		final CUnit other = create(HALL, OWNER, X + 1024, Y);
		final float x = (X + 1024) - 192;
		root(x);
		run(20 * SECOND);
		assertFalse(this.tree.isBuilding(), describe(this.tree));
		assertTrue(this.tree.isIdleForAttack());
		other.kill(this.game);
		run(1);
		root(x);
		run(20 * SECOND);
		assertRooted("on free ground");
	}

	/** The one that comes first has the ground, also while it still takes root. */
	@Test
	void theSecondTreeTakesNoRootInTheFirst() {
		final CUnit second = create(TREE, OWNER, X, Y + 768);
		run(1);
		assertTrue(second.order(this.game, OrderIds.unroot, null));
		uproot();
		final float x = X + 1024;
		root(x);
		for (int i = 0; (i < 400) && !closed(x); i++) {
			run(1);
		}
		second.setPoint(x - 260, Y, this.game.getWorldCollision(), this.game.getRegionManager());
		assertTrue(second.order(this.game, OrderIds.root, new AbilityPointTarget(x - 192, Y)));
		run(20 * SECOND);
		assertRooted("the first");
		assertFalse(second.isBuilding(), describe(second));
	}
}
