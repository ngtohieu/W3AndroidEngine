package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/** What a structure that a script hides leaves standing on its ground. */
class HiddenStructureWayTest extends SimulationTestWorld {
	private static final War3ID SHOP = War3ID.fromString("nsho");
	private static final War3ID PEON = War3ID.fromString("opeo");
	private static final float X = 3072;
	private static final float Y = 1024;

	private CUnit shop;

	@BeforeEach
	void aShop() {
		for (final War3ID id : new War3ID[] { SHOP, TOWER }) {
			final CUnitType type = type(id, true, 0, 0, 0);
			TestObjects.set(type, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
			TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			type.setOccluderHeight(200);
		}
		type(PEON, false, 1, 0, 0);
		this.shop = create(SHOP, CREEPS, X, Y);
		run(1);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(PEON)) {
			unit.add(simulation, new CAbilityOrcBuild(simulation.getHandleIdAllocator().createHandleId(), List.of(TOWER)));
		}
	}

	/** How far from the straight line through the shop a unit walks from its west to its east. */
	private float detour(final String when) {
		final CUnit unit = create(MURLOC, OWNER, X - 400, Y);
		assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(X + 400, Y)));
		float most = 0;
		for (int i = 0; i < (8 * SECOND); i++) {
			run(1);
			most = Math.max(most, Math.abs(unit.getY() - Y));
		}
		assertEquals(X + 400, unit.getX(), 20f, when);
		this.game.removeUnit(unit);
		run(1);
		return most;
	}

	private boolean standsInTheWay() {
		return !this.grid.isPathable(X, Y, MovementType.FOOT, 16f);
	}

	private void saveAndLoadShop() throws IOException {
		final int id = this.shop.getHandleId();
		saveAndLoad();
		this.shop = this.game.getUnit(id);
	}

	@Test
	void unitsWalkThroughAHiddenOneAndRoundOneShownAgain() throws IOException {
		assertTrue(detour("standing") > 100);
		this.shop.setHiddenByScript(true);
		assertEquals(0, detour("hidden"), 1f);
		saveAndLoadShop();
		assertEquals(0, detour("hidden and loaded"), 1f);
		assertEquals(2, this.grid.getOccluderLevels(this.grid.getFogOfWarIndexX(X), this.grid.getFogOfWarIndexY(Y)),
				"it blocks sight while hidden");
		this.shop.setHiddenByScript(false);
		assertTrue(detour("shown again") > 100);
		saveAndLoadShop();
		assertTrue(detour("shown again and loaded") > 100);
	}

	@Test
	void aBuildingCanBeOrderedOnTheGroundOfAHiddenOne() {
		final CUnit peon = create(PEON, OWNER, X - 500, Y);
		final AbilityPointTarget site = new AbilityPointTarget(X, Y);
		assertFalse(peon.order(this.game, TOWER.getValue(), site));
		this.shop.setHiddenByScript(true);
		assertTrue(peon.order(this.game, TOWER.getValue(), site));
		run(5 * SECOND);
		assertEquals(1, this.game.getUnits().stream().filter(unit -> unit.getTypeId().equals(TOWER) && (unit.getX() == X)
				&& (unit.getY() == Y)).count());
		// the ground of the new one is its own, whatever becomes of the hidden one
		this.game.removeUnit(this.shop);
		run(1);
		assertTrue(standsInTheWay());
	}

	@Test
	void aUnitOnTheGroundOfOneShownAgainWalksOut() {
		this.shop.setHiddenByScript(true);
		final CUnit unit = create(MURLOC, OWNER, X + 60, Y);
		run(1);
		this.shop.setHiddenByScript(false);
		run(1);
		assertEquals(X + 60, unit.getX(), 1f);
		assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(X + 500, Y)));
		run(6 * SECOND);
		assertEquals(X + 500, unit.getX(), 20f);
	}

	@Test
	void oneRemovedWhileHiddenLeavesFreeGround() {
		this.shop.setHiddenByScript(true);
		this.game.removeUnit(this.shop);
		run(1);
		assertFalse(standsInTheWay());
	}
}
