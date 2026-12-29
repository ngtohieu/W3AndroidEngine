package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorApproachEnemy;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** A Shade on its way to an enemy it found by itself goes on after a load. */
class IdleGhostSavedTest extends SimulationTestWorld {
	private static final War3ID SHADE = War3ID.fromString("ushd");
	private static final War3ID GHOST = War3ID.fromString("Agho");
	private static final War3ID OTHER = War3ID.fromString("hpea");

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(SHADE)) {
			unit.add(simulation, new CAbilityGenericDoNothing(GHOST, GHOST,
					simulation.getHandleIdAllocator().createId()));
		}
	}

	private static CBehaviorApproachEnemy walkOf(final CUnit unit) {
		return assertInstanceOf(CBehaviorApproachEnemy.class,
				((CBehaviorMove) unit.getCurrentBehavior()).getRangedBehavior());
	}

	@Test
	void itGoesOnToTheSameEnemyAfterALoad() throws IOException {
		TestObjects.set(type(SHADE, false, 1, 0, 0), "attacksEnabled", 0);
		TestObjects.set(type(OTHER, false, 1, 0, 0), "attacksEnabled", 0);
		final CUnit made = create(SHADE, OWNER, 1000, 1000);
		made.setAcquisitionRange(500);
		final CUnit enemy = create(OTHER, OWNER + 1, 1450, 1000);
		run(12);
		assertSame(enemy, walkOf(made).getTarget());
		saveAndLoad();
		final CUnit shade = this.game.getUnit(made.getHandleId());
		final CUnit found = this.game.getUnit(enemy.getHandleId());
		assertSame(found, walkOf(shade).getTarget());
		run(100);
		assertTrue(shade.distance(found) < 16, "left " + shade.distance(found));
	}
}
