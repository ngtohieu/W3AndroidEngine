package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** A broken bridge is repaired: it has no life until the work is complete, then stands with all of it (1.29). */
class DeadDestructableRepairTest extends SimulationTestWorld {
	private static final War3ID WORKER = War3ID.fromString("uaco");
	private static final War3ID BRIDGE = War3ID.fromString("YT00");
	private static final int LIFE = 500;
	private static final int REPAIR_TIME = 20;

	private CUnit worker;

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final War3ID restore = War3ID.fromString("Arst");
		unit.add(simulation, new CAbilityRepair(simulation.getHandleIdAllocator().createHandleId(), restore, restore,
				EnumSet.of(CTargetType.BRIDGE, CTargetType.ALIVE, CTargetType.DEAD), 175f, 0.35f, 1.5f, 50f));
	}

	@Test
	void aBrokenBridgeStandsAgainOnlyWhenTheWorkIsDone() throws Exception {
		type(WORKER, false, 1, 0, 0);
		final CDestructableType type = destructableType(BRIDGE, CTargetType.BRIDGE, LIFE, 0, null, null);
		TestObjects.set(type, "repairTime", REPAIR_TIME);
		makeGame();
		final CDestructable bridge = destructable(BRIDGE, 2560, 2560);
		bridge.setLife(this.game, 0);
		assertTrue(bridge.isDead());
		this.worker = create(WORKER, OWNER, 2460, 2560);
		run(1);
		assertTrue(this.worker.order(this.game,
				this.worker.getFirstAbilityOfType(CAbilityRepair.class).getBaseOrderId(), bridge));
		// repair time times the ratio of the ability is 30 s
		run(25 * SECOND);
		assertTrue(bridge.isDead(), "still broken while the work goes on");
		assertEquals(0, bridge.getLife());
		run(7 * SECOND);
		assertFalse(bridge.isDead());
		assertEquals(LIFE, bridge.getLife());
	}

	@Test
	void theNextWorkerToStartOnABrokenBridgeStopsTheOneBefore() throws Exception {
		type(WORKER, false, 1, 0, 0);
		TestObjects.set(destructableType(BRIDGE, CTargetType.BRIDGE, LIFE, 0, null, null), "repairTime", REPAIR_TIME);
		makeGame();
		final CDestructable bridge = destructable(BRIDGE, 2560, 2560);
		bridge.setLife(this.game, 0);
		final CUnit first = create(WORKER, OWNER, 2460, 2560);
		final CUnit second = create(WORKER, OWNER, 2660, 2560);
		run(1);
		final int repair = first.getFirstAbilityOfType(CAbilityRepair.class).getBaseOrderId();
		assertTrue(first.order(this.game, repair, bridge));
		run(20 * SECOND);
		assertTrue(second.order(this.game, repair, bridge));
		run(5 * SECOND);
		assertSame(first.getStopBehavior(), first.getCurrentBehavior());
		run(20 * SECOND);
		assertTrue(bridge.isDead(), "the work of the first is lost");
		run(12 * SECOND);
		assertFalse(bridge.isDead());
	}
}
