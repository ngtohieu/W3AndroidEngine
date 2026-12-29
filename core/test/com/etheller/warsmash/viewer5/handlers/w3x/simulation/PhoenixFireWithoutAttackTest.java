package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CAbilityPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CBuffPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Phoenix Fire needs no attack: whom it reaches is the ability's. */
class PhoenixFireWithoutAttackTest extends SimulationTestWorld {
	private static final War3ID UNARMED = War3ID.fromString("hphx");
	private static final War3ID ARMED = War3ID.fromString("hpha");
	private static final War3ID VICTIM = War3ID.fromString("hpea");
	private static final War3ID FIRE = War3ID.fromString("Apxf");

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(UNARMED) || typeId.equals(ARMED)) {
			unit.add(simulation, new CAbilityPhoenixFire(simulation.getHandleIdAllocator().createHandleId(), FIRE, FIRE, 7,
					5, 600, 1, 3, FIRE, EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES)));
		}
	}

	private CUnit firer(final War3ID typeId) throws Exception {
		type(UNARMED, false, 1, 0, 0);
		type(ARMED, false, 1, 0, 100);
		type(VICTIM, false, 1, 0, 0);
		makeGame();
		this.game.getPlayer(OWNER).setAlliance(OWNER + 1, CAllianceType.PASSIVE, false);
		this.game.getPlayer(OWNER + 1).setAlliance(OWNER, CAllianceType.PASSIVE, false);
		return create(typeId, OWNER + 1, 2560, 2560);
	}

	private void assertBurnsWhatItsAbilityReaches() {
		final CUnit near = create(VICTIM, OWNER, 2160, 2560);
		final CUnit friend = create(VICTIM, OWNER + 1, 2560, 2260);
		final CUnit far = create(VICTIM, OWNER, 2560, 3360);
		run(2 * SECOND);
		assertNotNull(near.getFirstAbilityOfType(CBuffPhoenixFire.class));
		assertTrue(near.getLife() < near.getMaxLife());
		assertNull(friend.getFirstAbilityOfType(CBuffPhoenixFire.class));
		assertNull(far.getFirstAbilityOfType(CBuffPhoenixFire.class));
	}

	@Test
	void aUnitThatNeverHadAnAttackFires() throws Exception {
		firer(UNARMED);
		assertBurnsWhatItsAbilityReaches();
	}

	@Test
	void aUnitWhoseAttackAScriptTookAwayFires() throws Exception {
		final CUnit unit = firer(ARMED);
		unit.remove(this.game, unit.getFirstAbilityOfType(CAbilityAttack.class));
		assertNull(unit.getAttackBehavior());
		assertBurnsWhatItsAbilityReaches();
	}
}
