package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDiseaseCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CBuffDisease;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Disease Cloud leaves the undead alone and moves a unit no more than once (1.29). */
class DiseaseCloudTest extends SimulationTestWorld {
	private static final War3ID CARRIER = War3ID.fromString("uabo");
	private static final War3ID LIVING = War3ID.fromString("hpea");
	private static final War3ID DEAD_ONE = War3ID.fromString("ugho");

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(CARRIER)) {
			final CAbilityDiseaseCloud cloud = new CAbilityDiseaseCloud(
					simulation.getHandleIdAllocator().createHandleId(), War3ID.fromString("Aap1"));
			cloud.setAreaOfEffect(176);
			cloud.setTargetsAllowed(EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES));
			TestObjects.set(cloud, "diseaseDuration", 75f);
			TestObjects.set(cloud, "damagePerSecond", 2f);
			TestObjects.set(cloud, "diseaseBuffId", War3ID.fromString("Bapl"));
			unit.add(simulation, cloud);
		}
	}

	@Test
	void theUndeadDoNotCatchItAndTheLivingRunOnlyOnce() throws Exception {
		type(CARRIER, false, 1, 0, 0);
		TestObjects.set(type(DEAD_ONE, false, 1, 0, 0), "classifications", EnumSet.of(CUnitClassification.UNDEAD));
		type(LIVING, false, 1, 0, 0);
		makeGame();
		this.game.getPlayer(OWNER).setAlliance(OWNER + 1, CAllianceType.PASSIVE, false);
		this.game.getPlayer(OWNER + 1).setAlliance(OWNER, CAllianceType.PASSIVE, false);
		create(CARRIER, OWNER + 1, 2560, 2560);
		final CUnit living = create(LIVING, OWNER, 2460, 2560);
		final CUnit undead = create(DEAD_ONE, OWNER, 2660, 2560);
		run(5 * SECOND);
		assertNotNull(living.getFirstAbilityOfType(CBuffDisease.class));
		assertNull(undead.getFirstAbilityOfType(CBuffDisease.class));
		final float x = living.getX();
		final float y = living.getY();
		final float life = living.getLife();
		run(5 * SECOND);
		assertTrue(living.getLife() < life, "the disease goes on");
		assertEquals(x, living.getX(), "and no longer moves the unit");
		assertEquals(y, living.getY());
	}

	@Test
	void itHurtsAtOnceAndThenEverySecond() throws Exception {
		type(CARRIER, false, 1, 0, 0);
		type(LIVING, false, 1, 0, 0);
		makeGame();
		final CUnit living = create(LIVING, OWNER, 2460, 2560);
		run(1);
		living.add(this.game, new CBuffDisease(this.game.getHandleIdAllocator().createHandleId(),
				War3ID.fromString("Bapl"), 75f, create(CARRIER, OWNER + 1, 4000, 2560), 2f));
		final float life = living.getLife();
		run(2);
		final float hurt = living.getLife();
		assertTrue(hurt < life);
		run(SECOND - 4);
		assertEquals(hurt, living.getLife());
		run(4);
		assertEquals(life - (2 * (life - hurt)), living.getLife(), 0.001f);
	}
}
